"""Check commit messages against standards/git/commit-messages.md."""

import argparse
import re
import subprocess
import sys
from pathlib import Path

TYPES = (
    "feat",
    "fix",
    "docs",
    "test",
    "build",
    "ci",
    "refactor",
    "perf",
    "style",
    "chore",
    "revert",
)
MAX_SUBJECT = 72
MAX_BULLETS = 6
MAX_BULLET = 80
SUBJECT = re.compile(r"^(?P<type>[a-z]+)(\((?P<scope>[a-z0-9][a-z0-9-]*)\))?!?: (?P<summary>.+)$")
TRAILER = re.compile(r"^(BREAKING CHANGE|[A-Za-z][A-Za-z-]*): \S")
BOT_AUTHOR = "[bot]@users.noreply.github.com"
NO_COMMIT = "0" * 40


def problems(message: str) -> list[str]:
    """Return every rule the message breaks, in the order a reader meets them."""
    lines = [line.rstrip() for line in message.splitlines() if not line.startswith("#")]
    while lines and not lines[-1]:
        lines.pop()
    if not lines:
        return ["The message is empty."]
    found = []
    subject = lines[0]
    match = SUBJECT.match(subject)
    if match is None:
        found.append("Write the subject as type(scope): summary, for example fix(mail): ...")
    else:
        summary = match["summary"]
        if match["type"] not in TYPES:
            found.append(f"Use one of these types: {', '.join(TYPES)}.")
        if not summary[0].islower():
            found.append("Start the summary with a lower-case verb.")
        if summary.endswith("."):
            found.append("Leave the full stop off the subject.")
    if len(subject) > MAX_SUBJECT:
        found.append(f"Keep the subject within {MAX_SUBJECT} characters.")
    if len(lines) < 3 or lines[1]:
        return [*found, f"Add a blank line, then 1 to {MAX_BULLETS} bullets that start with '- '."]

    body = lines[2:]
    bullets = []
    while body and body[0].startswith("- "):
        bullets.append(body.pop(0))
    if not 1 <= len(bullets) <= MAX_BULLETS:
        found.append(f"Describe the change in 1 to {MAX_BULLETS} bullets, not {len(bullets)}.")
    for bullet in bullets:
        if len(bullet) > MAX_BULLET:
            found.append(
                f"Keep each bullet on one line of {MAX_BULLET} characters: {bullet[:30]}..."
            )
    if body and body[0]:
        found.append("After the bullets, leave a blank line before any trailers.")
    for line in body:
        if line and not TRAILER.match(line):
            found.append(f"Only trailers such as 'Refs: #12' may follow the bullets: {line[:30]}")
    return found


def git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args], capture_output=True, text=True, encoding="utf-8", check=True
    )
    return result.stdout


def exists(commit: str) -> bool:
    probe = subprocess.run(["git", "cat-file", "-e", commit + "^{commit}"], capture_output=True)
    return probe.returncode == 0


def commits(base: str, head: str) -> list[str]:
    """List the commits to check, oldest first, leaving out merges."""
    if not exists(head):
        raise SystemExit(f"Cannot resolve {head}. Fetch the commit before checking it.")
    if not base:
        return [git("rev-parse", head).strip()]
    if base == NO_COMMIT:
        try:
            base = git("merge-base", "origin/main", head).strip()
        except subprocess.CalledProcessError as error:
            raise SystemExit(
                "Fetch origin/main or specify the branch point with --base."
            ) from error
    elif not exists(base):
        raise SystemExit(f"Cannot resolve {base}. Fetch it or supply the correct --base.")
    return git("rev-list", "--reverse", "--no-merges", f"{base}..{head}").split()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--message-file", type=Path, help="Check one message, as a Git hook does")
    parser.add_argument("--base", default="", help="Check the commits after this one")
    parser.add_argument("--head", default="HEAD", help="Last commit to check")
    args = parser.parse_args()

    failed = False
    if args.message_file:
        found = problems(args.message_file.read_text(encoding="utf-8"))
        failed = bool(found)
        for problem in found:
            print(problem, file=sys.stderr)
    else:
        for commit in commits(args.base, args.head):
            if git("log", "-1", "--format=%ae", commit).strip().endswith(BOT_AUTHOR):
                continue
            message = git("log", "-1", "--format=%B", commit)
            subject = message.partition("\n")[0][:50] or "(empty)"
            for problem in problems(message):
                failed = True
                print(f"{commit[:9]} {subject}: {problem}", file=sys.stderr)
    if failed:
        raise SystemExit("See standards/git/commit-messages.md for the format and an example.")


if __name__ == "__main__":
    main()
