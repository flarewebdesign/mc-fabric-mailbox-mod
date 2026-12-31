---
name: java-name-mixins-after-targets
description: Use when adding or changing a mixin, an accessor or the mixin configuration file.
---

# Name mixins after their targets and keep them thin

A mixin's code is copied into another class, so its names must be predictable and must not clash.

- Name the class after its target: `<Target>Mixin`, or `<Target>Accessor` for an accessor interface.
- Register production mixins in [`overworld_post.mixins.json`](../../src/main/resources/overworld_post.mixins.json). Register test-only mixins separately in [`overworld_post_qa.mixins.json`](../../src/qa/resources/overworld_post_qa.mixins.json).
- Mark a helper method `@Unique`, so it cannot replace a method of the target.
- Prefix an accessor method with the mod ID: `overworld_post$setParcel`.
- Set `require` when one injector must match several methods.
- Keep the logic in an ordinary class. The mixin checks its inputs and hands over.

## Bad

```java
@Mixin(value = FabricMail.class, remap = false)
abstract class MailCommands {
    private static void check(
            CommandContext<CommandSourceStack> ctx, CallbackInfoReturnable<Integer> cir) {
```

The name hides the target. `check` is copied into `FabricMail`, where a method of that name could already exist.

## Good

```java
/** Limits Fabric Mail's commands to players at a mailbox and keeps letter text out of its log. */
@Mixin(value = FabricMail.class, remap = false)
abstract class FabricMailMixin {
    @Unique
    private static void check(
            CommandContext<CommandSourceStack> ctx, CallbackInfoReturnable<Integer> cir) {
        var sender = ctx.getSource();
        if (sender.isPlayer() && !Post.allowed(sender.getPlayer())) {
```

The decision itself, `Post.allowed`, lives in an ordinary class that tests can call.

## Check

[`tests/compat/verify_jars.py`](../../tests/compat/verify_jars.py) compares the declared production configuration with the compiled mixins and both JARs. The lab loads the QA configuration. The game tests fail at startup if an injector finds no target. Names are checked in review.
