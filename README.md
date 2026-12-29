# CodingJudge

An online judge where university students practise problems from their weekly coding contests after the contest is over. They read the problem, write Java, C++ or Python in the browser, and get a verdict against the full hidden test suite.

**[Open the live app](https://codingjudge-frontend.onrender.com/)** · [API health](https://sitare-coding-platform-w0fa.onrender.com/api/health) · [Architecture](docs/ARCHITECTURE.md) · [API reference](docs/API_SPEC.md)

> The live app runs on a free tier, so the first request can take a minute or more. Signing up needs an email address for a one-time code; the demo below shows the whole flow without an account.

## Demo

The same problem solved both ways: students choose how much of the program they want to write.

### 1. Full program

The student writes everything, including reading the input and printing the answer.

![Picking a problem, writing a complete Python program, running it on the samples, submitting it, and seeing it Accepted in the history](docs/images/demo-full-program.gif)

### 2. Function only

The student writes just the function. The input/output code is provided and can be viewed at any time.

![Switching to Function Only, viewing the provided I/O code, writing only the function, running it, and getting Accepted](docs/images/demo-function-only.gif)

*Recorded on a local copy with a demo account and the real Docker judge; waiting time is shortened.*

### Screenshots

| Problem list with progress | Submission history |
|---|---|
| ![Problem list with solved counts by difficulty](docs/images/problem-list.png) | ![Submission history with Accepted, Wrong Answer, Runtime Error and Time Limit Exceeded verdicts](docs/images/submission-history.png) |

| Coding workspace | Professor's admin panel |
|---|---|
| ![Problem statement, function-only editor and an Accepted verdict side by side](docs/images/workspace.png) | ![Admin panel with live traffic and the problem catalogue](docs/images/admin-panel.png) |

## Why it exists

Students sit weekly graded contests in a locked-down exam browser. Afterwards they get the problem statements, but have no way to check whether a new solution would pass. CodingJudge gives them that check, with the same kind of verdicts and hidden tests as a real contest.

It is deliberately a practice tool: no live contests, rankings or scoring.

## Features

**For students**

- Problem library with search, week and difficulty filters, and solved progress
- Browser editor with syntax highlighting for Java, C++ and Python, plus file upload
- Two ways to code: write the **full program**, or **only the function**, with the input/output code provided
- **Run** against the visible samples, or against your own custom input
- **Submit** against the full suite, with queue position shown while waiting
- Submission history with source code, runtime and memory
- Optional practice timer
- Email verification and password reset by one-time code

**For professors**

- Import a whole contest as one ZIP, with statements, sample tests and hidden tests
- Live view of users online, submissions being judged and queue length

## Engineering highlights

- **Untrusted code never runs on the host.** The local judge starts a throwaway container per submission: no network, read-only filesystem, no capabilities, and limits on memory, CPU and processes. Escape attempts and a fork bomb were [tested against the real sandbox](docs/SECURITY.md#9-security-testing).
- **A job queue without a broker.** PostgreSQL holds the queue. A small worker pool claims each submission with one atomic `UPDATE`, so it is judged once, and jobs interrupted by a restart are put back in the queue.
- **Swappable judges.** Docker, Judge0 and DOMjudge sit behind one `CodeExecutionService` interface. Production moved from local Docker to DOMjudge through configuration, because Render does not offer a Docker daemon.
- **Judging 70 MB test suites in a small heap.** Large suites used to run a 512 MB server out of memory. The backend now reads one test case at a time, builds the package on disk and streams the upload. The ten affected problems all judge correctly on the live site.
- **One function description, three languages.** Function-only mode generates the starter and input/output code for Java, C++ and Python from one small JSON file. The judge still receives an ordinary full program, so [nothing in the judge had to change](docs/FUNCTION_MODE.md).
- **Hidden tests stay hidden.** No API response contains hidden inputs or expected outputs, and *Run* never loads them.

## Architecture

```mermaid
flowchart LR
    UI["React SPA<br/>Render static site"] -->|"REST + JWT"| API["Spring Boot API<br/>Render"]
    API --> DB[("PostgreSQL<br/>Neon")]
    API --- W["Worker pool<br/>2–4 threads"]
    W -->|"claims PENDING rows"| DB
    W --> P{"CodeExecutionService"}
    P -->|"production"| DJ["DOMjudge 9<br/>AWS EC2"]
    P -->|"local default"| DS["Docker sandbox"]
    API -->|"custom input"| TIO["TIO runner"]
```

What happens on **Submit**:

1. The API saves the submission as `PENDING` and returns its id straight away.
2. A worker claims it (`JUDGING`) and hands it to the configured judge.
3. On DOMjudge, the problem's test suite is uploaded the first time it is needed and reused after that.
4. The worker stores the verdict for each test and overall, while the browser polls until it is final.

Verdicts are Accepted, Wrong Answer, Compilation Error, Runtime Error, Time Limit Exceeded, Memory Limit Exceeded and Internal Error. DOMjudge has no memory verdict, so there an out-of-memory crash shows as a Runtime Error.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 18, TypeScript, Vite, React Router, CodeMirror 6 |
| Backend | Java 17, Spring Boot 3.3, Spring Security, Spring Data JPA, Flyway |
| Database | PostgreSQL (Neon in production) |
| Judging | DOMjudge 9 on AWS EC2 in production; Docker sandbox locally |
| Auth and email | JWT, BCrypt, one-time codes through SendGrid |
| Hosting | Render (API and static site), HTTPS on the judge through Caddy and Let's Encrypt |
| Tests | JUnit 5, Mockito, H2; Vitest, Testing Library |

## Run it locally

You need Docker with Compose. For development without containers you also need Java 17, Maven 3.8+ and Node.js 18+.

```bash
git clone https://github.com/amansingh1207/Sitare_Coding_Platform.git
cd Sitare_Coding_Platform
cp .env.example .env          # then set DB_PASSWORD and JWT_SECRET

docker build -t codingjudge/sandbox:latest docker/sandbox   # image student code runs in
docker compose up -d
```

The app is at http://localhost:3000 and the API at http://localhost:8080/api.

New accounts need a verified email, and the Compose setup does not send any. After registering, mark your local account as verified by hand:

```bash
docker exec codingjudge-postgres psql -U codingjudge \
  -c "UPDATE users SET email_verified = TRUE WHERE email = 'you@example.com'"
```

To import problems, also set that user's `role` to `PROFESSOR`, sign in again and open **Admin**.

<details>
<summary>Run the backend and frontend outside Docker</summary>

```bash
docker compose up -d postgres

cd backend && mvn spring-boot:run     # terminal 1
cd frontend && npm install && npm run dev   # terminal 2
```

The dev server also uses http://localhost:3000. The backend reads `DB_PASSWORD`, `JWT_SECRET` and the rest from environment variables, not from `.env`.

</details>

## Tests

```bash
cd backend && mvn test                              # 313 tests
cd frontend && npm test -- --run && npm run type-check   # 114 tests
```

The backend suite needs no Docker daemon: a stub stands in for the sandbox, so every verdict path can be tested. The real judges are checked separately; results are in [JUDGE_DESIGN.md](docs/JUDGE_DESIGN.md) and [DOMJUDGE_AWS.md](docs/DOMJUDGE_AWS.md). On 29 December 2026 a correct solution was accepted for all 36 problems on the live site, across the three languages.

## Known limitations

- On free hosting, the first request after a quiet period is slow, and a verdict usually takes 15–45 seconds.
- The first submission to a problem with a very large test suite can take over two minutes while the suite is uploaded.
- Login has no rate limit yet; submit and run do. See [SECURITY.md](docs/SECURITY.md#11-known-residual-risks).
- Custom-input runs in production use TIO, a public third-party service.

## Documentation

| Document | What it covers |
|---|---|
| [PRODUCT_SPEC.md](docs/PRODUCT_SPEC.md) | Requirements and scope |
| [ARCHITECTURE.md](docs/ARCHITECTURE.md) | Components, submission flow, deployment |
| [API_SPEC.md](docs/API_SPEC.md) | REST endpoints |
| [FUNCTION_MODE.md](docs/FUNCTION_MODE.md) | Function-only mode and its `function.json` format |
| [DATABASE.md](docs/DATABASE.md) | Schema and migrations |
| [JUDGE_DESIGN.md](docs/JUDGE_DESIGN.md) | Docker judge and verdict rules |
| [DOMJUDGE_DESIGN.md](docs/DOMJUDGE_DESIGN.md) | DOMjudge integration |
| [SECURITY.md](docs/SECURITY.md) | Threat model, sandbox tests, open risks |
| [DEPLOYMENT.md](DEPLOYMENT.md) | Production setup and operations |
| [DEVELOPMENT_PLAN.md](docs/DEVELOPMENT_PLAN.md) | What was built, phase by phase |

Earlier evaluations are kept for the record: [Judge0](docs/JUDGE0.md), [Judge0 proof of concept](docs/JUDGE0_POC.md), [DOMjudge proof of concept](docs/DOMJUDGE_POC.md) and [DOMjudge on AWS](docs/DOMJUDGE_AWS.md).

## Author

[Aman Singh](https://github.com/amansingh1207), B.Tech CSE, Sitare University

## License

Private project. All rights reserved.
