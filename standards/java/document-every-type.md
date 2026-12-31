---
name: java-document-every-type
description: Use when adding or renaming a Java class, record, interface or enum.
---

# Give every type a one-sentence Javadoc

Each top-level type starts with a Javadoc that states what the type is responsible for. A reader who opens the file should learn its job before reading any code.

Write one or two sentences. Do not repeat the name, and do not describe how the code works.

## Bad

```java
final class Mailbox {
```

```java
/** Mailbox class. */
final class Mailbox {
```

The first gives the reader nothing. The second repeats the name.

## Good

```java
/** Display model of one placed mailbox. Each viewer sees their own flag. */
final class Mailbox {
```

For a mixin, say what the mixin changes in its target:

```java
/** Hides mailbox barrels from hoppers. */
@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
```

## Check

Review.
