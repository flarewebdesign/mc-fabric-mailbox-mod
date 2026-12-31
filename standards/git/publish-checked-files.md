---
name: git-publish-checked-files
description: Use when changing release checks, packaging release files or preparing a tag.
---

# Publish the checked files

Run branch quality checks on the tagged commit. Include both Java variants, the Bedrock pack and the release notes in the same run. A second build can produce different files.

## Bad

```yaml
publish:
  permissions:
    contents: write
  steps:
    - run: ./gradlew build
    - run: python -B art/bedrock_mailbox.py
```

Gradle can succeed when the pack test fails. An independent workflow can finish too late to stop publication.

## Good

```yaml
checks:
  uses: ./.github/workflows/quality.yml

publish:
  needs: checks
  permissions:
    contents: write
```

Only the publish job needs write access. It retrieves the checked artifacts from the same run.

## Check

Review the [release workflow](../../.github/workflows/release.yml) and [quality workflow](../../.github/workflows/quality.yml) together. Before tagging, follow the [release checklist](../../CONTRIBUTING.md#releases) and record both client results against the candidate commit.
