# Agent instructions

These instructions apply to every coding agent that works in this repository. People follow the same rules through [CONTRIBUTING.md](CONTRIBUTING.md).

## Read the standards first

Before changing a file, read the index for its language and follow the skills that match the change. Each skill is one file with a rule, a bad example and a good example.

| Changing | Read |
| --- | --- |
| Java in `src/` | [standards/java/README.md](standards/java/README.md) |
| Python in any folder | [standards/python/README.md](standards/python/README.md) |
| The README, a guide or any other prose | [standards/docs/README.md](standards/docs/README.md) |
| Anything, before committing | [standards/git/README.md](standards/git/README.md) |

When a change needs a practice that has no skill yet, add the skill in the same commit, as described in [standards/README.md](standards/README.md#adding-a-skill).

## Commands

Run these from the repository root. `JAVA_HOME` must point to a Java 25 or 26 JDK.

| Purpose | Command |
| --- | --- |
| Quick checks | `python -B quality.py` |
| Fix Java formatting | `python -B quality.py --format` |
| Compile, run JUnit and Fabric GameTests and check both JARs | `./gradlew build` |
| Build and verify the Bedrock pack | `python -B art/bedrock_mailbox.py` then `python -B tests/compat/verify_jars.py --pack dist/overworld-post-bedrock.mcpack` |
| Delivery, restart and real-client checks | See [docs/testing.md](docs/testing.md#server-test-lab) |
| Python format, lint and types | See [CONTRIBUTING.md](CONTRIBUTING.md#python-checks) |
| Commit messages since `main` | `python -B tools/check_commit.py --base origin/main` |

## Rules

- **Commits.** Write `type(scope): summary`, a blank line, then one to six bullets of at most 80 characters. See [commit-messages.md](standards/git/commit-messages.md).
- **Changelog.** Add a line under `## [Unreleased]` in `CHANGELOG.md` when players or server owners would notice the change.
- **Guides.** Describe the product as it is. Test results, bug stories and notes to maintainers do not belong in a guide.
- **Private details.** Never write a person's name, a machine path, an address or a server's mod list into a tracked file, a commit message or an issue.
- **Staging.** Stage files by name. Never use `git add -A` or `git add -f`.
- **Servers.** Run server tests only in the disposable `lab/` folder described in [docs/testing.md](docs/testing.md#server-test-lab). Never start, stop or copy files to any other server.
- **Publishing.** Do not push, tag or publish a release unless the person you are working for asks.

## Reporting

State which checks you ran and what each one returned. If a check failed or was skipped, say so plainly.
