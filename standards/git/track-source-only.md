---
name: git-track-source-only
description: Use when staging files, adding a new top-level file or folder, or changing .gitignore.
---

# Track source only

The repository holds source code, documentation and build configuration. Test servers, worlds, logs, keys, player data and built JARs stay out of it.

[`.gitignore`](../../.gitignore) ignores everything and then lists what is tracked. A new top-level file or folder is tracked only after it is added to that list, so adding one is a deliberate step.

## Bad

```sh
git add -A
git add -f lab/server.properties dev/run.log
```

`-A` stages whatever is in the checkout, and `-f` overrides the ignore list. Either can publish a world, a log or a key.

## Good

```sh
git add src/main/java/com/flarewebdesign/overworldpost/Letter.java CHANGELOG.md
git status --short
```

Stage files by name, then read the list before committing.

## Check

[`tests/compat/verify_jars.py`](../../tests/compat/verify_jars.py) checks each release JAR against compiled main class names, the [static resource list](../../tests/compat/release-resources.txt), generated paths and expected metadata. It rejects unexpected entries, including QA classes and world files. Review staged files by name and inspect their contents before approving new paths.
