---
name: java-move-items-all-or-nothing
description: Use when code moves item stacks between a letter, a parcel and a player's inventory.
---

# Move items all or nothing

A failed move must leave the player’s stacks and the parcel intact. Keep the checks and move on the server thread.

- **Send.** Match each selected slot against its snapshot. Extract the exact stacks in one Fabric transaction. Commit only if storage accepts the message. On a mismatch or refusal, leave the draft intact and roll back every extraction.
- **Claim or recall.** Insert every stack in one transaction. If any stack fails to fit, abort. After commit, detach the claimed parcel or remove the recalled letter.
- **Return.** Store the new letter before removing the original. Undo the new entry if the original cannot be removed.

These guarantees cover rejected operations in a running server. Player inventories and Fabric Mail save separately, so a crash between saves still requires recovery checks.

## Bad

```java
for (var stack : stacks) {
    if (!player.getInventory().add(stack)) player.drop(stack, false);
}
storage().removeMail(mail.uuid());
```

A full inventory splits the parcel between the player and the ground, where anyone can take it.

## Good

```java
var inventory = PlayerInventoryStorage.of(player);
try (var tx = Transaction.openOuter()) {
    for (var stack : stacks) {
        int count = stack.getCount();
        if (inventory.insert(ItemVariant.of(stack), count, tx) != count) return Claim.FULL;
    }
    tx.commit();
}
```

Leaving the block without `commit()` undoes every insert, so a parcel that does not fit stays in the letter.

## Check

`MailboxGameTest` covers a claim with too little space and a repeated claim. The separate lab covers full inventories, restart persistence, duplicate message IDs and a changed slot after an earlier extraction. Review each new failure path.
