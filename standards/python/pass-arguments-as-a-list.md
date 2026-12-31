---
name: python-pass-arguments-as-a-list
description: Use when a Python script starts another program, such as javac, java or git.
---

# Start programs with an argument list

Pass the program and its arguments to `subprocess` as a list. Never build one command string, and never set `shell=True`. A path with a space in it then needs no quoting, and no part of a file name can run as a command.

Pass `check=True`, or test `returncode`, so that a failed step stops the script.

## Bad

```python
subprocess.run(f"javac -d {classes} {' '.join(map(str, sources))}", shell=True)
```

A checkout in a folder named `My Mods` breaks the command, and the script carries on after a compile error.

## Good

```python
subprocess.run([JDK / "javac", *JAVAC_FLAGS, "-d", classes, *sources], check=True)
```

## Check

Review.
