---
name: java-log-ids-not-letters
description: Use when adding or changing a log line in the mod.
---

# Log with placeholders, and never log a letter

The mod logs through `Post.LOGGER`, an SLF4J logger. Pass values as `{}` placeholders so that the message is built only when the level is enabled.

A log line identifies what happened by ID or position. It never contains the text of a letter or the contents of a parcel. Mail is private between players, and server logs are often shared when asking for help.

## Bad

```java
System.out.println("Cannot convert parcel " + mail.uuid() + ": " + mail.message());
```

It bypasses the logger, builds the string every time and writes a private letter to the console.

## Good

```java
Post.LOGGER.error(
        "Cannot convert parcel {}. Kept original data. Do not remove Overworld Post.",
        mail.uuid());
```

The line says what failed, what the mod did about it and what the server owner should do.

## Check

Review. This applies to `src/main`. The lab test harness prints fixed markers to standard output because the lab runner searches the server log for them.
