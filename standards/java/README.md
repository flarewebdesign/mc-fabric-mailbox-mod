# Java standards

These skills apply to the mod in `src/main`, its mixins and the Java tests. Formatting is not listed because a tool owns it: run `python -B quality.py --format` before committing.

| Skill | Use when |
| --- | --- |
| [Give every type a one-sentence Javadoc](document-every-type.md) | Adding or renaming a type |
| [Comment the reason, not the action](comment-the-reason.md) | Writing a comment inside a method |
| [Import types instead of spelling out their packages](import-types.md) | Referring to a library type |
| [Keep mutable state private](keep-state-private.md) | Adding a field |
| [Name mixins after their targets and keep them thin](name-mixins-after-targets.md) | Adding or changing a mixin |
| [Check again when the player acts](check-again-on-action.md) | Handling a click or command |
| [Move items all or nothing](move-items-all-or-nothing.md) | Moving item stacks |
| [Change game state on the server thread only](stay-on-the-server-thread.md) | Touching the world, or handling a library callback |
| [Log with placeholders, and never log a letter](log-ids-not-letters.md) | Adding a log line |
| [Fix the cause of a compiler warning](fix-warnings.md) | The compiler warns |
| [Keep rules that need no game in plain classes](keep-rules-testable.md) | Adding a rule or choosing where to test |
