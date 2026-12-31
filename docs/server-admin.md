# Server guide

This guide is for server owners. It covers what Overworld Post saves, and how to back up, update and remove it without losing mail.

The [README](../README.md) covers installation and configuration.

- [Saved data](#saved-data)
- [Backing up](#backing-up)
- [Stopping the server safely](#stopping-the-server-safely)
- [Updating](#updating)
- [Rolling back](#rolling-back)
- [Removing Overworld Post](#removing-overworld-post)
- [Log messages](#log-messages)

## Saved data

Letters and parcels belong to Fabric Mail. They are stored in the world, not in a mailbox, so breaking a mailbox never deletes mail.

| Data | Owner | Location in the world folder |
| --- | --- | --- |
| Letters and parcels | Fabric Mail | `dimensions/minecraft/overworld/data/minecraft/borislib_global.dat` |
| Read receipts | Overworld Post | `dimensions/minecraft/overworld/data/overworld_post/read.dat` |
| Placed mailboxes | Overworld Post | The world's chunks |

Drafts are held in memory and are cleared when the server stops.

A parcel with one stack is stored as that item. A parcel with two to four stacks is stored as a single chest that holds them, so Fabric Mail can still deliver it if Overworld Post is removed.

## Backing up

Mail, inventories and mailboxes are saved in different files, and they only make sense together. Restoring one without the others can duplicate or lose items.

1. [Stop the server](#stopping-the-server-safely).
2. Copy the entire server folder, including every world and dimension, `config/`, `mods/` and the launcher.
3. Keep the copy with the exact JARs that were in `mods/` when it was taken.
4. Restore the copy in isolation and confirm that the restored server starts, saves and stops.

## Stopping the server safely

1. Ask players to disconnect, and confirm with `list`.
2. Run `save-all flush` and wait for **Saved the game**.
3. Run `stop`.
4. Wait for the player and dimension save messages, and for the process to exit.

With Geyser installed, Geyser reports its own shutdown before Minecraft saves the world. That message alone does not mean the world was saved.

If shutdown stalls, a thread dump can help diagnose the problem. Keep the dump private.

1. Capture the dump while the server is still running.

   ```sh
   jcmd <pid> Thread.print
   ```

2. Share only the relevant stack frames. Remove names, IDs, paths, addresses, credentials, inventory and letter contents. See [private reporting](../SECURITY.md) for sensitive problems.

## Updating

The [README](../README.md#requirements) lists the tested dependencies for its revision. Check the README at the release tag for the versions that go with that build.

1. [Back up](#backing-up) the stopped server.
2. Restore the backup to a separate test server, apply the update there, and check that mail opens and a parcel can be collected.
3. On the live server, replace the Overworld Post JAR. Keep only one Overworld Post JAR in `mods/`.
4. If you use Bedrock support, replace `overworld-post-bedrock.mcpack` in `config/Geyser-Fabric/packs/` with the one from the same release.
5. Start the server and read the [log messages](#log-messages).

Polymer builds the Java resource pack from the installed mods, so Java players are offered the updated pack when they next join.

## Rolling back

A rollback loses changes made since the backup, including new mail. A partial restore can duplicate or lose items.

1. Stop the server and preserve a separate copy of its current state.
2. Restore the complete pre-update backup, including its original JARs.
3. Test the restore in isolation before reopening the server.

## Removing Overworld Post

> [!WARNING]
> Practice the removal on a copy of the server first. Fabric Mail deletes a parcel that it cannot read, and a mistake here cannot be undone without a backup.

After a successful conversion and removal, Fabric Mail still holds the letters and parcels, and players reach them with Fabric Mail's own commands and screen. There are no mailboxes, flags, reach checks or all-or-nothing claims. A parcel with several stacks arrives as a chest that holds them.

1. [Back up](#backing-up) the stopped server, and keep the Overworld Post JAR.
2. Start the server once with Overworld Post still installed, and find this line in the log:

   ```text
   Legacy parcels converted: 0, unresolved: 0
   ```

   **Stop removal if any parcel is unresolved or the summary is missing.** Keep Overworld Post installed. Preserve the complete backup and investigate the affected parcel on an isolated copy. The original bytes may be present even when collection fails. Keep identifiers private.
3. Ask players to mine their mailboxes. A ground mailbox includes the block `overworld_post:mailbox_top`, which only this mod provides, and a mailbox left in the world no longer opens mail.
4. [Stop the server](#stopping-the-server-safely) and back it up again.
5. Remove the Overworld Post JAR and the Bedrock pack. Leave Fabric Mail installed.
6. Start the server and collect a multi-stack parcel to confirm that the chest holds every stack.

## Log messages

| Message | Meaning |
| --- | --- |
| `Legacy parcels converted: N, unresolved: M` | Logged at every start. Conversions are expected during migration. Removal requires zero unresolved parcels. |
| `Cannot convert parcel <id>. Kept original data. Do not remove Overworld Post.` | The original data was retained. Collection may be unavailable. Follow the [removal precautions](#removing-overworld-post). |
| `Bedrock mailbox pack loaded: true` | Geyser loaded a pack with the expected header UUID. For `false`, check `config/Geyser-Fabric/packs/`, the pack ID and the matching release. A match alone does not verify client rendering. |
| `Invalid mailbox marker at <position>` | A block carries damaged mailbox data and is treated as an ordinary block. |
