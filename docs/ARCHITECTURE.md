# ARCHITECTURE.md — CodingJudge Architecture

**Version:** 1.0
**Status:** Current
**Last Updated:** 2026-12-29

---

## 1. Overview

CodingJudge uses a **modular monolith** architecture. A single Spring Boot backend serves the REST API and orchestrates the judge. Judging runs in background workers and goes through a provider interface: DOMjudge in production, isolated Docker containers by default.

This architecture was chosen because:
- It is simpler to deploy and operate than a distributed system
- It avoids unnecessary infrastructure (Redis, message queues)
- It provides clear separation of concerns within a single codebase
- It can be decomposed later if scale demands it

---

## 2. System Context Diagram

```mermaid
graph TB
    Student[Student] -->|HTTPS| Frontend[React Frontend]
    Frontend -->|REST API| Backend[Spring Boot Backend]
    Backend -->|JDBC| DB[(PostgreSQL)]
    Backend -->|production| DOMjudge[DOMjudge on AWS EC2]
    Backend -->|local default| Docker[Docker sandbox containers]
    Backend -->|custom input, production| TIO[TIO runner]
    Backend -->|one-time codes| SendGrid[SendGrid]
```

---

## 3. Component Diagram

```mermaid
graph TB
    subgraph Frontend["React Frontend"]
        UI[UI Components]
        State[State Management]
        API[API Client]
    end

    subgraph Backend["Spring Boot Backend"]
        Auth[Auth Controller]
        Problem[Problem Controller]
        Submission[Submission Controller]
        Admin[Admin Controller]
        AuthService[Auth Service]
        ProblemService[Problem Service]
        SubmissionService[Submission Service]
        AdminService[Admin Service]
        Worker[Submission Worker]
    end

    subgraph Database["PostgreSQL"]
        Users[(users)]
        Problems[(problems)]
        TestCases[(test_cases)]
        Submissions[(submissions)]
        Results[(submission_test_results)]
    end

    subgraph Judge["Judge"]
        JudgeEngine[Judge Engine]
        Provider[CodeExecutionService]
        DockerSandbox[Docker Sandbox]
        Domjudge[DOMjudge]
        Judge0[Judge0]
    end

    UI --> API
    API --> Auth
    API --> Problem
    API --> Submission
    API --> Admin
    Admin --> AdminService
    Auth --> AuthService
    Problem --> ProblemService
    Submission --> SubmissionService
    Worker --> SubmissionService
    SubmissionService --> JudgeEngine
    JudgeEngine --> Provider
    Provider --> DockerSandbox
    Provider --> Domjudge
    Provider --> Judge0

    AuthService --> Users
    ProblemService --> Problems
    ProblemService --> TestCases
    AdminService --> Problems
    AdminService --> TestCases
    SubmissionService --> Submissions
    SubmissionService --> Results
```

---

## 4. Frontend Architecture

### 4.1 Technology

- **React 18** with functional components and hooks
- **TypeScript** for type safety
- **Vite** for build tooling
- **React Router** for client-side routing

### 4.2 Structure

```
frontend/src/
├── components/   # CodeEditor, CodeViewer, PracticeTimer, TestCaseResults, VerdictBanner
├── pages/        # Login, Register, VerifyEmail, ForgotPassword, ProblemList,
│                 # ProblemDetail, SubmissionHistory, SubmissionDetail, Admin
├── api/          # client, auth, problems, submissions, admin
├── context/      # AuthContext
├── hooks/        # useHeartbeat, usePracticeTimer
├── types/        # Shared TypeScript types
├── utils/        # duration, format, starterCode
├── App.tsx       # Routes and header
└── main.tsx
```

### 4.3 State Management

- Local component state via `useState` and `useReducer`
- React Context for authentication state
- No external state management library (keep it simple)

---

## 5. Backend Architecture

### 5.1 Technology

- **Spring Boot 3** with Java 17
- **Spring Security** for authentication
- **Spring Data JPA** for database access
- **Flyway** for database migrations
- **JWT** for stateless authentication

### 5.2 Structure

```
backend/src/main/java/com/codingjudge/
├── CodingJudgeApplication.java
├── config/        # SecurityConfig, DockerConfig, JudgeWorkerConfig
├── controller/    # Auth, Problem, Submission, Admin, Health
├── service/
│   ├── AuthService, EmailService
│   ├── ProblemService, AdminService
│   ├── SubmissionService      # submit, run, judge one queued submission
│   ├── SubmissionWorker       # polls the queue and recovers after a restart
│   └── RateLimiter            # per-user cooldowns
├── repository/    # Spring Data repositories and text-free test case projections
├── model/         # entity/, dto/, enums/
├── template/      # Function-only mode: starter and I/O code from a function spec
├── security/      # JWT provider and filter, UserDetailsService
├── judge/
│   ├── JudgeEngine            # verdict rules, shared by run and submit
│   ├── CodeExecutionService   # the provider interface
│   ├── DockerSandbox          # provider: local containers (default)
│   ├── DomjudgeExecutionService, DomjudgeProblemMirror, DomjudgeClient
│   ├── Judge0ExecutionService, Judge0Client
│   ├── Tio / Wandbox / Piston # optional custom-input runners
│   ├── OutputComparator
│   └── executor/              # JavaExecutor, CppExecutor, PythonExecutor
└── exception/     # GlobalExceptionHandler and typed exceptions
```

### 5.3 Layers

| Layer | Responsibility |
|-------|---------------|
| Controller | HTTP request handling, input validation, response formatting |
| Service | Business logic, transaction management |
| Repository | Database access via Spring Data JPA |
| Judge | Code execution, result determination |

---

## 6. Database

See [DATABASE.md](DATABASE.md) for the complete schema design.

---

## 7. Submission Flow

```mermaid
sequenceDiagram
    participant Student
    participant Frontend
    participant Backend
    participant DB
    participant Worker
    participant Judge

    Student->>Frontend: Write code & click Submit
    Frontend->>Backend: POST /api/submissions
    Backend->>DB: Save submission (PENDING)
    Backend-->>Frontend: 202 with the submission id
    Worker->>DB: Claim it (PENDING to JUDGING)
    Worker->>Judge: Source, language, problem
    Judge-->>Worker: Result for each test
    Worker->>DB: Save results and verdict
    loop Until the verdict is final
        Frontend->>Backend: GET /api/submissions/{id}
        Backend-->>Frontend: Status, queue position or verdict
    end
    Frontend->>Student: Display result
```

No database connection is held while the judge works, so slow judging cannot
block logins or page loads.

---

## 8. Judge Worker

### 8.1 Design

The worker runs **inside the Spring Boot application** and uses the `submissions` table as its queue.

- `SubmissionWorker` polls for `PENDING` rows every second, oldest first.
- Each row is claimed with one atomic `UPDATE ... WHERE status = PENDING`, so only one worker can win it.
- A bounded pool (2 threads, up to 4) does the judging. Bursts wait in the table.
- Any failure ends in `INTERNAL_ERROR`. Rows left in `JUDGING` by a crash go back to `PENDING` at startup.

**Rationale:** the database is already durable, so a separate broker such as Redis or RabbitMQ would add something to run without solving a present problem. `JUDGE_WORKER_ENABLED=false` judges inside the request instead; the tests use this.

### 8.2 Judging Providers

`EXECUTION_PROVIDER` selects exactly one implementation of `CodeExecutionService`:

| Value | Judge | Used for |
|-------|-------|----------|
| `docker` (default) | `DockerSandbox` | Local development |
| `domjudge` | DOMjudge server | Production |
| `judge0` | Judge0 server | Evaluated, not in use |

Docker and Judge0 run one input at a time and `OutputComparator` decides the verdict. DOMjudge judges a whole submission against its own copy of the problem and decides the verdict itself; see [DOMJUDGE_DESIGN.md](DOMJUDGE_DESIGN.md).

Custom-input runs can use a separate runner, set by `JUDGE_CUSTOMRUN_PROVIDER` (`tio`, `wandbox` or `piston`), because DOMjudge cannot run arbitrary input.

**Memory:** test suites reach about 70 MB, more than the production heap can spare. The worker therefore loads one test case at a time, and DOMjudge packages are built in a temporary file and streamed from disk.

### 8.3 Docker Judge Steps

1. Receive submission with source code, language, and test cases
2. Create a Docker container with resource limits
3. Copy source code into the container
4. Compile (if needed) using the language-specific executor
5. Execute the compiled program against each test case
6. Compare output with expected output
7. Determine the final result
8. Persist the result
9. Clean up the container

### 8.4 Language Execution Abstraction

`LanguageExecutor` describes a language: its source file name, whether it needs compiling, and the compile and run commands.

Each language implements this interface:
- `JavaExecutor` — compiles with `javac`, runs with `java`
- `CppExecutor` — compiles with `g++`, runs the binary
- `PythonExecutor` — runs with `python3` (no compilation)

---

## 9. Docker Sandbox

### 9.1 Container Configuration

| Setting | Value | Purpose |
|---------|-------|---------|
| Network | `none` | No network access |
| Memory | 256 MB (configurable) | Limit RAM usage |
| CPU | 1.0 core (configurable) | Limit CPU usage |
| Filesystem | Read-only (except `/tmp`) | Prevent host modification |
| Privileges | `--security-opt=no-new-privileges` | Prevent privilege escalation |
| Capabilities | `--cap-drop=ALL` | Drop all Linux capabilities |
| PID limit | `--pids-limit=64` | Prevent fork bombs |
| Timeout | 10 seconds (configurable) | Kill long-running processes |

### 9.2 Lifecycle

1. Create container with resource limits
2. Copy source code into container
3. Compile (if needed)
4. Execute against test cases
5. Capture output, exit code, runtime, memory
6. **Always** destroy container (even on failure)

---

## 10. Error Handling

### 10.1 API Errors

All API errors return a consistent format:

```json
{
  "success": false,
  "data": null,
  "error": {
    "code": "ERROR_CODE",
    "message": "Human-readable message",
    "details": {}
  }
}
```

### 10.2 Judge Errors

| Error | Handling |
|-------|----------|
| Docker daemon unavailable | Return `INTERNAL_ERROR` |
| Container creation failure | Return `INTERNAL_ERROR` |
| Compilation timeout | Return `COMPILATION_ERROR` |
| Execution timeout | Return `TIME_LIMIT_EXCEEDED` |
| Memory limit exceeded | Return `MEMORY_LIMIT_EXCEEDED` |
| DOMjudge unreachable or failing | Test results are marked as errors, shown as `RUNTIME_ERROR` |
| Unexpected exception | Return `INTERNAL_ERROR` |

---

## 11. Security Boundaries

See [SECURITY.md](SECURITY.md) for complete security requirements.

Key boundaries:
- Student code never runs on the backend host: it runs in sandbox containers locally, and on the DOMjudge judgehost in production
- Local sandbox containers have no network, limited resources and a read-only filesystem
- Hidden test cases are NEVER sent to the frontend
- All API endpoints except health, registration, login and one-time codes require JWT authentication
- Users can only access their own submissions

---

## 12. Deployment Architecture

### 12.1 Production

```mermaid
graph LR
    Browser -->|HTTPS| FE[Frontend: Render static site]
    Browser -->|HTTPS| BE[Backend: Render web service]
    BE --> Neon[(PostgreSQL: Neon)]
    BE -->|HTTPS| Caddy
    BE --> TIO[TIO]
    BE --> SendGrid
    subgraph EC2["AWS EC2 t3.micro"]
        Caddy --> Dom[DOMjudge server]
        Dom --> Maria[(MariaDB)]
        Judgehost -->|polls for work| Dom
    end
```

### 12.2 Local Docker Compose

```mermaid
graph TB
    subgraph Host["Docker Host"]
        PG[PostgreSQL Container]
        BE[Backend Container]
        FE[Frontend Container]
        DockerSocket[Docker Socket]
    end

    BE -->|mount| DockerSocket
    DockerSocket -->|creates| Sandbox[Sandbox Containers]
    BE --> PG
    FE --> BE
```

In this local setup the backend container mounts the Docker socket to create sandbox containers. This is a security consideration — see SECURITY.md for mitigation strategies.
