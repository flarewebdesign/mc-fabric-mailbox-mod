---
name: python-do-nothing-on-import
description: Use when writing a Python script, or adding code outside a function.
---

# Do nothing on import

Importing a script must not create files, change the working directory, read arguments or start a process. All of that belongs in `main()`, which runs only when the file is executed.

Module level holds imports, constants, functions and classes. Tests and other scripts can then reuse a function without side effects.

## Bad

```python
os.chdir(ROOT)
output = Path("dist/overworld-post.jar")
output.parent.mkdir(exist_ok=True)
args = parser.parse_args()
```

Importing this file moves the process to another folder and creates `dist/`.

## Good

```python
def main() -> None:
    args = parser().parse_args()
    output = ROOT / "dist" / f"overworld-post-{mod_version()}.jar"
    output.parent.mkdir(exist_ok=True)


if __name__ == "__main__":
    main()
```

## Check

[`tests/compat/test_tools.py`](../../tests/compat/test_tools.py) loads the non-test Python scripts from the root, `art`, `tools` and `tests/compat` in a sandbox. It checks the final directory and file list. Review transient writes, argument handling, network access and process starts separately.
