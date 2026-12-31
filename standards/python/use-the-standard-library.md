---
name: python-use-the-standard-library
description: Use when a build, art or repository script needs a new import.
---

# Build with the standard library alone

The scripts that build the mod, draw its artwork and check the repository import only Python's standard library. Anyone with Python 3.10 can then build the mod without installing a package.

Lint and type-check tools are the only third-party packages. They are pinned to exact versions in [`requirements-dev.txt`](../../requirements-dev.txt) and are needed only to run those checks.

## Bad

```python
from PIL import Image

Image.new("RGBA", (64, 64)).save(path)
```

The build now fails on a machine without Pillow, and the output can change with the Pillow version.

## Good

```python
from png_writer import png

path.write_bytes(png(64, 64, pixels, alpha=True))
```

## Check

CI installs the lint tools in a separate virtual environment, then runs `quality.py` and the Gradle build with the system Python, which has no extra packages.
