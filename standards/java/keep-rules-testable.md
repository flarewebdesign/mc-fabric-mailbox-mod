---
name: java-keep-rules-testable
description: Use when adding a rule about text, limits or matching, or when deciding where a new test belongs.
---

# Keep rules that need no game in plain classes

A rule that can be stated without Minecraft, such as a length limit or how a name matches a search, lives in a class that imports no game code. A JUnit test can then check it in milliseconds.

Behavior that needs a world, such as placing, mining or moving items, is covered by a Fabric GameTest. Name each test for the behavior it proves.

## Bad

```java
private void edit(Letter draft, CompoundTag data, Edit action) {
    String subject = data.getStringOr("subject", draft.subject());
    if (subject.length() > 60 || subject.contains("\n")) {
```

The limit sits inside dialog code, so only a running server can test it, and the next screen will copy the number.

## Good

```java
if (!MailText.valid(subject, body)) {
```

```java
@Test
void onlyBodyCanContainLineBreaks() {
    assertThat(MailText.valid("Two\nlines", "")).isFalse();
    assertThat(MailText.valid("One line", "Two\nlines")).isTrue();
}
```

| Kind of behavior | Test location |
| --- | --- |
| Text rules and matching | `src/test`, JUnit |
| Blocks, items and delivery in a world | `src/gametest`, Fabric GameTest |
| Full flows with simulated players | `src/qa`, run in the [test lab](../../docs/testing.md#server-test-lab) |

## Check

CI runs the JUnit tests and the game tests in `./gradlew build`.
