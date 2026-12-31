---
name: docs-keep-instructions-in-procedures
description: Use when a sentence in a guide tells the reader to do something, or when a paragraph mixes explanation with commands.
---

# Explain in prose and instruct in numbered steps

A guide uses two voices, and keeps them apart.

- **Explanation** is in the third person and the present tense: "The server checks the parcel again before it moves any item."
- **Instruction** is a numbered list under a heading that names the task. Each step starts with a verb and speaks to the reader: "Stop the server."

Keep multi-step procedures in order. A standalone tip, safety warning or command can stand alone when it states a single action and clearly identifies when it applies. Give recovery instructions their own heading if they need more than one step.

## Bad

```markdown
A two-player stop once stalled between Geyser reporting success and Minecraft
saving players. Later stops exited normally. Use normal launcher settings for
future tests.
```

## Good

```markdown
Geyser can report a successful shutdown before Minecraft has saved the world.

## Stopping a server safely

1. Ask players to disconnect, and confirm with `list`.
2. Run `save-all flush` and wait for **Saved the game**.
3. Run `stop`.
```

## Check

Review the order of each procedure, especially actions required before the first start. Keep standalone advice brief and separate from explanation.
