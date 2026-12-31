---
name: git-update-the-changelog
description: Use when a change alters what a player or server owner sees, installs or configures.
---

# Record user-visible changes in the changelog

When a change is one that a player or server owner would notice, add a line to [`CHANGELOG.md`](../../CHANGELOG.md) under `## [Unreleased]` in the same commit. The changelog follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

| Section | Holds |
| --- | --- |
| Added | New features |
| Changed | Changes to existing behavior |
| Deprecated | Features that will be removed |
| Removed | Features that were removed |
| Fixed | Bug fixes |
| Security | Fixes for item loss, duplication or access to another player's mail |

Write each line for the person who installs the mod. Refactors, test changes and tooling do not belong here. The commit history covers those.

## Bad

```markdown
### Changed

- Refactored LetterComposer.edit() to call MailText.display (see 152d3d5).
```

It names classes and a commit, and a server owner cannot tell what is different.

## Good

```markdown
### Fixed

- A letter keeps its text when a formatting symbol is removed from it.
```

## Check

Review. At release, `## [Unreleased]` becomes the version's section and [`tools/release_notes.py`](../../tools/release_notes.py) extracts the notes for the release workflow.
