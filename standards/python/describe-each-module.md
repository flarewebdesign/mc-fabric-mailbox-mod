---
name: python-describe-each-module
description: Use when creating a Python file or changing what a script does.
---

# Open each module with what it does

The first line of every Python file is a docstring of one sentence that says what the script does. A script with command-line options passes it to `argparse` as `description=__doc__`, so `--help` and the source stay the same.

Give a function a docstring when its name and types do not already explain it.

## Bad

```python
"""Utilities."""
```

```python
import argparse

parser = argparse.ArgumentParser()
```

Neither tells the reader what running the file will do.

## Good

```python
"""Check Java style and run the game-independent tests using pinned tools."""


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
```

## Check

Review.
