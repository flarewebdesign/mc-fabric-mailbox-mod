---
name: docs-leave-out-volatile-facts
description: Use when a guide is about to include a number, a version, a commit hash or a date that someone would have to keep up to date by hand.
---

# Leave out facts that go stale

A guide does not copy a value that a file or a tool already holds. A copied value is correct on the day it is written and wrong soon after, and no check catches it.

Leave out:

- Test counts and timings.
- Commit hashes and the dates of test runs.
- The mod's own version number, which lives in [`fabric.mod.json`](../../src/main/resources/fabric.mod.json).
- Names and details of the machine a test ran on.

Say what a passing result looks like, and name the file or command that holds the current value.

Two places keep exact dependency versions for a reason. The README states tested compatibility. The [lab setup](../../docs/testing.md#server-test-lab) names reproducible inputs. Review both against the build pins and update them together when dependencies change.

## Bad

```markdown
The combined lab passed 212 checks, then 14 after restart, on commit 1a2b3c4.
Copy `overworld-post-0.1.2.jar` to the server.
```

## Good

```markdown
Each pass must log `OVERWORLD_TEST_DONE PASS`.
Copy `overworld-post-<version>.jar` from `build/libs/` to the server.
```

## Check

Review.
