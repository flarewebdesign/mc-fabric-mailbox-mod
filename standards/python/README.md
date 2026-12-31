# Python standards

These skills apply to the build scripts, the art scripts in `art/`, the repository tools in `tools/` and the Python tests. Formatting and import order are not listed because a tool owns them: run `python -m ruff format .` before committing.

| Skill | Use when |
| --- | --- |
| [Open each module with what it does](describe-each-module.md) | Creating a file |
| [Annotate every function](annotate-every-function.md) | Adding or changing a function |
| [Do nothing on import](do-nothing-on-import.md) | Adding code outside a function |
| [Use pathlib and name the encoding](name-the-encoding.md) | Reading or writing a text file |
| [Start programs with an argument list](pass-arguments-as-a-list.md) | Running another program |
| [Pin every download and verify its hash](pin-and-verify-downloads.md) | Downloading a tool or dependency |
| [Build with the standard library alone](use-the-standard-library.md) | Adding an import |
| [Stop with a message that says what to do](fail-with-a-clear-message.md) | A script must stop |
