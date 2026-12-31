---
name: python-annotate-every-function
description: Use when adding or changing a Python function, method or module-level constant with a non-obvious type.
---

# Annotate every function

Every function states the type of each parameter and of its result. The type checker then catches a wrong argument before the script runs, on both Windows and Linux.

Use built-in generics such as `list[Path]` and `X | None`. The scripts target Python 3.10.

## Bad

```python
def fetch(path, url, checksum):
    ...
```

A caller can pass a string where a `Path` is needed, and nothing fails until the script reaches that line.

## Good

```python
def fetch(path: Path, url: str, checksum: str) -> None:
    ...
```

## Check

CI runs `python -m mypy` in strict mode for `linux` and for `win32`. Strict mode rejects a function without annotations.
