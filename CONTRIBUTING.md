# Contributing to Overworld Post

This guide covers how to build the mod, check a change and submit it.

- [Prerequisites](#prerequisites)
- [Build and check](#build-and-check)
- [Standards](#standards)
- [Commits](#commits)
- [Pull requests](#pull-requests)
- [Releases](#releases)

## Prerequisites

| Tool | Version |
| --- | --- |
| JDK | 25 or 26, with `JAVA_HOME` set |
| Python | 3.10 or newer, available as `python` |
| Git | Any recent version |

The build downloads Minecraft, Fabric and the pinned dependencies on its first run.

## Build and check

Run these commands from the repository root before you open a pull request.

```sh
python -B quality.py     # Java formatting, text rules, resource pack and tool tests
./gradlew build          # Compile, JUnit, Fabric GameTests and both JAR checks
python -B art/bedrock_mailbox.py
python -B tests/compat/verify_jars.py --pack dist/overworld-post-bedrock.mcpack
```

On Windows PowerShell, use `.\gradlew.bat build`. Both JARs are written to `build/libs/`.

To fix Java formatting, run `python -B quality.py --format`.

### Python checks

The lint tools are the only packages to install. Use a virtual environment.

```sh
python -m pip install -r requirements-dev.txt
python -m ruff format --check .
python -m ruff check .
python -m mypy --platform linux
python -m mypy --platform win32
```

### Server and client tests

A change to mail, items or mailbox blocks also needs the server test lab. A change to what players see needs a check on real clients. [docs/testing.md](docs/testing.md) describes both.

## Standards

The [standards](standards/README.md) folder holds one short skill for each practice, grouped by language. Each has a bad example and a good example. Read the index for the language you are changing:

- [Java](standards/java/README.md)
- [Python](standards/python/README.md)
- [Documentation](standards/docs/README.md)
- [Git](standards/git/README.md)

Coding agents follow the same standards through [AGENTS.md](AGENTS.md).

## Commits

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/): a typed subject, a blank line, then one to six short bullets.

```text
fix(mail): keep typed text when a letter has formatting codes

- Strip the symbols instead of rejecting the whole letter.
- Show a warning so the player can check the text.
```

[standards/git/commit-messages.md](standards/git/commit-messages.md) lists the types and limits. CI checks non-merge commits in the push or pull request range and skips GitHub bot authors. For a new or force-pushed topic branch, it checks commits since the branch split from `origin/main`. For a tag or the first push to `main`, it checks the commit at the tip.

Run `python -B tools/check_commit.py --base origin/main` to check a branch locally. The following command enables the commit hook for this clone.

```sh
git config core.hooksPath .githooks
```

For a squash merge, use the typed pull request title as the subject. After a blank line, copy only the change bullets. Leave out headings, checkboxes and the pull request number.

## Pull requests

1. Create a branch from `main`.
2. Make one logical change. Add or update tests with it.
3. Add a line to [CHANGELOG.md](CHANGELOG.md) under `## [Unreleased]` if players or server owners would notice the change.
4. Update the guides that describe the behavior you changed.
5. Run the checks above, then open the pull request and fill in the template.

## Releases

The release workflow publishes a GitHub prerelease marked **Beta** when a maintainer pushes a version tag. A stable release requires a separate change to that workflow.

1. Set `version` in [fabric.mod.json](src/main/resources/fabric.mod.json). The build reads it from there.
2. If the Bedrock pack changed, raise `VERSION` in [art/bedrock_mailbox.py](art/bedrock_mailbox.py) so that clients download the new pack.
3. In `CHANGELOG.md`, rename `## [Unreleased]` to `## [x.y.z] - YYYY-MM-DD` and add a new, empty `## [Unreleased]` above it.
4. Commit as `chore(release): prepare x.y.z` and run the [build and checks](#build-and-check) on that commit.
5. Run the [server lab](docs/testing.md#server-test-lab) and the [real-client checklist](docs/testing.md#real-client-checklist) on the same commit. Record the commit ID, build variant, client versions and outcomes privately. Resolve failures and repeat checks on any changed candidate.
6. [Review the sources of pack assets](standards/git/review-pack-sources.md) and [NOTICE](NOTICE). Confirm that **Security → Report a vulnerability** opens a private form on the public repository. Hold the release if rights or client results are unresolved.
7. Tag the verified commit `vx.y.z` and push the tag.

The [release workflow](.github/workflows/release.yml) calls the [quality workflow](.github/workflows/quality.yml) on the tag. It checks the tag against the mod version and changelog. Only the publish job can write a release. It downloads the checked JARs, Bedrock pack and notes from the same run. The maintainer verifies the lab, real clients and redistribution rights separately.
