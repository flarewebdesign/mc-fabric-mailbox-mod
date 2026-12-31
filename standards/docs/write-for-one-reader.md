---
name: docs-write-for-one-reader
description: Use when adding a section to a guide, or when deciding which file a piece of information belongs in.
---

# Write each guide for one reader

Every guide has one reader and answers that reader's questions. Before adding a section, decide who needs it, then put it in that reader's guide.

| Guide | Reader | Answers |
| --- | --- | --- |
| [`README.md`](../../README.md) | Players and server owners | What is it, how do I install it, how do I use it? |
| [`docs/server-admin.md`](../../docs/server-admin.md) | Server owners | How do I back up, update and remove it safely? |
| [`CONTRIBUTING.md`](../../CONTRIBUTING.md) | Contributors | How do I build, test and submit a change? |
| [`docs/testing.md`](../../docs/testing.md) | Contributors | How do I run each kind of test? |
| [`docs/architecture.md`](../../docs/architecture.md) | Maintainers | How does it work, and what must stay true? |
| [`CHANGELOG.md`](../../CHANGELOG.md) | Anyone upgrading | What changed? |

## Bad

```markdown
## Acknowledgements

Built on Fabric, Fabric Mail, Polymer and Geyser.

The identifier `overworld_post` is used in saved data and resource packs, so it
should stay the same across versions.
```

The second paragraph is a rule for maintainers, placed in a section that players read.

## Good

In `docs/architecture.md`, under **Saved data**:

```markdown
Saved data and resource packs use the identifier `overworld_post`. Changing it
would orphan every placed mailbox and read receipt.
```

## Check

Review.
