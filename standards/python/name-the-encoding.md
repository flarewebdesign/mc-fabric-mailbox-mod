---
name: python-name-the-encoding
description: Use when a Python script reads or writes a text file.
---

# Use pathlib and name the encoding

Read and write text through `pathlib.Path`, and always pass `encoding="utf-8"`. Without it, Python uses the system's encoding, which differs between Windows and Linux. A file with a `§` or a `×` in it then reads correctly on one and fails on the other.

When a script writes a file that is tracked in Git, also pass `newline="\n"` so that the output is the same on every system.

## Bad

```python
recipe = json.loads(open("src/main/resources/data/overworld_post/recipe/mailbox.json").read())
```

The file is never closed, and its encoding depends on the machine.

## Good

```python
recipe = json.loads(Path(path).read_text(encoding="utf-8"))
```

```python
font.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")
```

## Check

Review.
