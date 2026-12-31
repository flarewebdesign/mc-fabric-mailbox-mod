---
name: java-comment-the-reason
description: Use when writing or reviewing a comment inside a Java method.
---

# Comment the reason, not the action

A comment explains why the code is written this way: a constraint, an ordering rule, or behavior in Minecraft or a dependency that the reader cannot see. Code that needs no such explanation gets no comment.

## Bad

```java
// Remove the items from the inventory.
items.keySet().forEach(inventory::removeItemNoUpdate);
```

The comment says what the next line already says.

## Good

```java
// A duplicate message ID must roll back every extraction.
if (!storage().addMail(message)) return SendResult.DELIVERY_FAILED;
tx.commit();
```

```java
// Geyser restores the previous form on NONE, racing the new screen.
var after = Post.bedrock(player) ? DialogAction.CLOSE : DialogAction.NONE;
```

Each tells the reader something the code cannot: when it is safe to run, and why one platform differs.

## Check

Review.
