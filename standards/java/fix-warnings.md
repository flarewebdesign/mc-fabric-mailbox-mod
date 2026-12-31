---
name: java-fix-warnings
description: Use when the Java compiler reports a warning, or when tempted to add @SuppressWarnings.
---

# Fix the cause of a compiler warning

Treat compiler warnings as errors. Fix the cause in source and keep path checks enabled. Avoid adding `@SuppressWarnings` or disabling lint categories.

`quality.py` uses `-Xlint:all -Werror` for the standalone text rules and unit tests. Gradle and the lab compiler exclude only `classfile` because the pinned Geyser and JOML binaries reference annotations missing from the compiler classpath. Recheck that exception when updating those dependencies.

An unchecked cast is the usual case. Test the type and then cast, so the compiler can see that the cast is safe.

## Bad

```java
@SuppressWarnings("unchecked")
var payload = ((Optional<CompoundTag>) (Optional<?>) packet.payload()).orElseGet(CompoundTag::new);
```

The warning is hidden, and a payload of another type fails later with a `ClassCastException`.

## Good

```java
var payload =
        packet.payload()
                .filter(CompoundTag.class::isInstance)
                .map(CompoundTag.class::cast)
                .orElseGet(CompoundTag::new);
```

## Check

`./gradlew build` and `python -B quality.py` both compile with warnings as errors. CI runs both.
