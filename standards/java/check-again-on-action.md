---
name: java-check-again-on-action
description: Use when handling a button click, a command or any request that comes from a player's screen.
---

# Check again when the player acts

A screen shows what was true when it opened. By the time the player clicks, they may have walked away, the letter may have been recalled, or their inventory may have changed. The server checks everything again at the moment it acts, and never trusts what the screen displayed.

Check reach and GUI access before handling a screen. Check `list` before loading or searching Sent and `read` before loading or searching incoming mail, including refresh and paging. Recheck existence, ownership and the action permission before changing a letter or inventory.

## Bad

```java
var stacks = Letter.unpack(player, mail);
screen.button("Take all", () -> stacks.forEach(player.getInventory()::add));
```

The handler acts on a list read when the screen was built. A second click, or a recall in between, duplicates the items.

## Good

```java
static Claim collect(ServerPlayer player, MailMessage mail, boolean returnToSender) {
    boolean sender = player.getUUID().equals(mail.senderId());
    if (!Post.allowed(player)
            || storage().getMail(mail.uuid()) != mail
            || !(sender || player.getUUID().equals(mail.recipientId()))
            || !permitted(player, sender ? "revoke" : "read")) return Claim.UNAVAILABLE;
    var stacks = unpack(player, mail);
```

The handler reads the parcel only after every check has passed.

## Check

The game tests and the lab tests click from out of reach, claim twice and change the inventory between screens. The separate lab revokes folder access with the screen open. Add a case for each new action and review which checks precede data access.
