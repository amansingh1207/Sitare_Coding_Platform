# FUNCTION_MODE.md — Function-Only Mode

Students can write either the **full program** (including input and output) or
**only the function**, with the I/O code provided. The choice appears above the
editor on problems that have a function spec.

The judge is unaware of the mode. The browser appends the provided I/O code to
the student's code and sends one ordinary program. The student's code goes first
so that line numbers in compiler errors match the editor.

## Adding it to a problem

Put a `function.json` next to `statement.html` in the problem pack:

```json
{
  "name": "minPathSum",
  "returns": "int",
  "input": [
    {"name": "m", "type": "int", "pass": false},
    {"name": "n", "type": "int", "pass": false},
    {"name": "grid", "type": "int[][]", "rows": "m", "cols": "n"}
  ]
}
```

`input` lists the values in the order they appear in the test files. The starter
code and I/O code for Java, C++ and Python are generated from it.

| Field | Meaning |
|-------|---------|
| `returns` | `int`, `long`, `bool`, `string`, `int[]`, `long[]`, `string[]` |
| `input[].type` | `int`, `long`, `string` (one word), `line` (whole line, may be blank), `int[]`, `long[]`, `string[]`, `int[][]`, `long[][]` |
| `input[].size` | Array length: an earlier `int` input or a number |
| `input[].rows`, `cols` | Grid dimensions, same rule |
| `input[].pass` | `false` to read a value without passing it to the function |
| `multiTest` | `true` when the input starts with a test count T |
| `until` | Cases repeat until the first value (a `string`) equals this, e.g. `"0"` |
| `trueText`, `falseText` | What a `bool` prints; default `true` / `false` |
| `separator` | Joins array results: `space` (default) or `newline` |

An invalid file rejects the import with a message naming it. To add function mode
to a problem that already exists, import a pack containing its folder with
`statement.html` and `function.json`; its statement and tests are left unchanged.

Problems without their own spec fall back to
`backend/src/main/resources/function-specs.json`, keyed by slug, which covers the
Week 1 and Week 2 packs and `seed/practice_problems.sql`.

Decimal numbers are not supported, because the three languages print them differently.
