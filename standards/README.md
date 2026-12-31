# Engineering standards

Each file in this folder is one skill: a single practice with a rule, a bad example, a good example and how it is checked. People and coding agents follow the same files.

| Folder | Applies to |
| --- | --- |
| [`java/`](java/README.md) | The mod, its mixins and the Java tests |
| [`python/`](python/README.md) | Build scripts, art scripts, repository tools and Python tests |
| [`docs/`](docs/README.md) | The README, the guides and all other prose |
| [`git/`](git/README.md) | Commit messages, the changelog, tracked files and releases |

## Using a skill

Before changing a file, read the folder index. Each skill’s `description` says when to apply it.

## What tools enforce

CI runs the [quality workflow](../.github/workflows/quality.yml) for branch pushes, pull requests and release tags. An automated check covers the scope named below. Partial checks still need review.

| Practice | Coverage | Scope and check |
| --- | --- | --- |
| Java formatting | Automated | `python -B quality.py` checks Java in `src` and `tests`. |
| Java warnings | Automated | Quick text checks use all categories. Gradle compiles main, unit, game and QA sources with [one binary exception](java/fix-warnings.md). Both treat enabled warnings as errors. |
| Permissions and transfers | Partial | Fabric GameTests run in `./gradlew build`. Run the [separate lab](../docs/testing.md#server-test-lab) for revocation, rollback and restart cases. Test controls with real clients. |
| Python style and types | Automated | [Ruff and strict mypy](../CONTRIBUTING.md#python-checks) cover the configured scripts, tools and tests for Linux and Windows types. |
| Python imports and input errors | Partial | `python -B quality.py` runs isolated imports and malformed input fixtures. Review other side effects and messages. |
| Java packages | Partial | Gradle checks both release JARs against compiled main classes, mixin metadata, notices and the [resource list](../tests/compat/release-resources.txt). Review new entries and file contents. |
| Bedrock package | Partial | Quick tests generate a pack. CI also checks the finished pack against the bridge UUID and license. Verify rendering on a client. |
| Commit messages | Partial | [Range checks](git/commit-messages.md#check) cover structure and length. Review the wording. |
| Skill structure | Partial | Quick tests check names, descriptions, index links, example length and section order. Review substance and examples. |
| [Release workflow](git/publish-checked-files.md) | Partial | Tag checks produce the files consumed by the publish job. Review the job dependency, permissions and candidate evidence before tagging. |
| Other rules | Manual review | Review staged files, data privacy, Java design, Python library choices, guide accuracy, changelog coverage and release evidence. |

## Adding a skill

1. Create `<folder>/<rule-as-a-short-phrase>.md`. Use a new folder for a new language.
2. Start with the front matter: `name` as `<folder>-<file-name>`, and a `description` that begins "Use when".
3. Write the sections in this order: the rule and its reason, **Bad**, **Good**, **Check**.
4. Take both examples from this codebase where possible, and keep each under 15 lines.
5. Add the skill to the folder's `README.md`.
6. Make the code follow the skill in the same commit. A standard that the code breaks is not a standard.
