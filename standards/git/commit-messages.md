---
name: git-commit-messages
description: Use when writing any commit message. Covers the type prefix, the subject line and the bullet list.
---

# Write a typed subject and one to six short bullets

A commit message has a [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) subject, a blank line, and one to six bullets. The subject says what changed. The bullets tell a reviewer what they need to know.

## Format

```text
type(scope): summary

- First point.
- Second point.

Refs: #12
```

| Part | Rule |
| --- | --- |
| `type` | One of the types listed below. |
| `scope` | Optional. One lower-case word for the area, such as `mail`, `mailbox`, `bedrock`, `pack`, `build` or `docs`. |
| `!` | Goes before the colon when the change breaks saved data or configuration. |
| `summary` | Starts with a lower-case verb that gives an order: "add", "fix", "keep". It has no full stop. |
| Subject line | 72 characters at most. |
| Bullets | One to six. Each starts with `- `, fits on one line and is 80 characters at most. |
| Trailers | Optional, after a blank line: `Refs: #12`, `Co-Authored-By: ...` or `BREAKING CHANGE: ...`. |

## Types

| Type | Use it for |
| --- | --- |
| `feat` | A feature that a player or server owner can see |
| `fix` | A bug fix |
| `docs` | Documentation only |
| `test` | Tests only |
| `build` | Gradle, build scripts or dependencies |
| `ci` | GitHub Actions workflows |
| `refactor` | A code change that keeps behavior the same |
| `perf` | A change that makes something faster or lighter |
| `style` | Formatting only |
| `chore` | Housekeeping that fits nothing above |
| `revert` | Undoing an earlier commit |

## Reading level

Write for a reader at about a 1200 Lexile level, which is the level of a clear news article.

- Put one idea in each bullet.
- Use everyday words. Use a technical term only when it is the exact name of the thing.
- Say what changed and why it matters. Leave out how you found it.

## Bad

```text
Updated mail stuff and fixed bug

Was investigating why the draft kept getting wiped during the earlier Bedrock
testing session and it turned out that the validation path was rejecting the
entire payload, so this refactors the handling accordingly.
```

The subject has no type and names nothing. The body tells the story of the work, not the change.

## Good

```text
fix(mail): keep typed text when a letter has formatting codes

- Strip the symbols instead of rejecting the whole letter.
- Show a warning so the player can check the text.
- Cover Java and Bedrock drafts in the server tests.
```

## Check

[`tools/check_commit.py`](../../tools/check_commit.py) checks the subject, the bullet count and the line lengths. CI checks the non-merge commits in each branch push or pull request range and skips GitHub bot authors. A new branch uses the merge base with `origin/main`. An unresolved base fails the check. Release tags check the tagged commit even when it has no parent.

For a squash merge, keep the typed title and only the change bullets. The template headings and checklist belong in the pull request.

Enable the local hook once per clone.

```sh
git config core.hooksPath .githooks
```

Reading level is checked in review.
