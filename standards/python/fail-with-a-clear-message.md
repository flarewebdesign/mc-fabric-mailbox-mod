---
name: python-fail-with-a-clear-message
description: Use when a script checks its inputs or surroundings and must stop.
---

# Stop with a message that says what to do

When a script cannot continue, it stops with one sentence that names what is wrong and the next step to take. The person running it should not need to read the source or a traceback to recover.

Do not use `assert` for these checks. It gives no message, and Python removes it when run with `-O`. An `assert` that only narrows a type for the type checker is fine.

## Bad

```python
assert server.is_file()
```

The reader sees `AssertionError` and a line number.

## Good

```python
if not server.is_file():
    raise SystemExit(
        f"Missing {server}. Start the isolated Fabric lab once as described in docs/testing.md."
    )
```

## Check

The quick tests cover missing and malformed versions, unresolved commit ranges, missing lab files and conflicting launchers or staged variants. Review new diagnostics for a specific next step.
