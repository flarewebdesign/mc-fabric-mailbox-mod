---
name: docs-describe-the-present
description: Use when writing or editing any guide, including the README. Applies whenever a sentence mentions a past version, a fix or a test run.
---

# Describe the product as it is now

A guide states what the mod does today. It does not tell how the mod came to work that way, which bugs were fixed on the way, or what a test run once showed. A reader who installs the current version needs none of that, and cannot tell which parts still apply.

Each kind of history has its own home:

| Content | Where it goes |
| --- | --- |
| What changed between versions | [`CHANGELOG.md`](../../CHANGELOG.md) |
| A bug that is still open | A GitHub issue |
| Evidence that a release was tested | The release notes |
| Why the code is written a certain way | A comment in the code, or [`docs/architecture.md`](../../docs/architecture.md) |

## Bad

```markdown
On a fence, the barrel is opaque. Sampling light inside it made Bedrock boxes
appear black in daylight. Starting with pack 0.1.5, the virtual entity sits one
block higher.
```

It tells the story of a bug, and names a pack version that no reader has.

## Good

```markdown
On a fence, the Bedrock model is anchored one block above the barrel, because
Bedrock lights a model from the block that holds its anchor.
```

## Check

Review. Search a changed guide for "previously", "used to", "now", "no longer" and "starting with".
