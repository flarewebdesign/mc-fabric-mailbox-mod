# Architecture

This guide is for maintainers. It explains how Overworld Post works and which rules a change must keep.

- [Overview](#overview)
- [Repository layout](#repository-layout)
- [Components](#components)
- [Invariants](#invariants)
- [Mailbox blocks](#mailbox-blocks)
- [Screens](#screens)
- [Parcels](#parcels)
- [Resource pack](#resource-pack)
- [Bedrock bridge](#bedrock-bridge)
- [Saved data](#saved-data)
- [Version coupling](#version-coupling)

## Overview

A mailbox is a way to reach your own mail. Fabric Mail stores the letters in world data, so a mailbox holds nothing, and breaking one removes an access point and nothing else.

Overworld Post adds three things on top of Fabric Mail: a block that players walk up to, screens for reading and writing, and stricter rules for moving items.

```mermaid
flowchart LR
    Player -->|uses| Box[Mailbox block]
    Box --> Post[Overworld Post]
    Post -->|letters and parcels| Mail[Fabric Mail and BorisLib]
    Post -->|read receipts| Read[read.dat]
    Post -->|block displays| Model[Polymer model]
    Model -.->|Bedrock players| Bridge[Geyser bridge]
```

The mod runs only on the server. Java clients need no mod, and the resource pack is optional.

## Repository layout

| Path | Contents |
| --- | --- |
| `src/main` | The mod and its resources |
| `src/test` | JUnit tests for rules that need no game |
| `src/gametest` | Fabric GameTests |
| `src/qa` | Server test harness, built into `qa.jar` for the [test lab](testing.md#server-test-lab) only |
| `tests/compat` | Python tests, the package check and the lab runner |
| `art` | Artwork, and the scripts that generate sprites and the Bedrock pack |
| `tools` | Repository tools: the commit message check and release notes |
| `standards` | One skill for each coding and writing practice |

Python runs the build and art tooling. The server runs only the compiled JAR.

## Components

All classes are in [`com.flarewebdesign.overworldpost`](../src/main/java/com/flarewebdesign/overworldpost).

| Area | Class | Responsibility |
| --- | --- | --- |
| Core | `Post` | Entry point. Tracks placed mailboxes, open sessions and drafts, and decides who may use a mailbox. |
| Core | `Letter` | A draft, and the rules for sending, collecting, returning and recalling mail. |
| Core | `Parcels` | Packs two to four stacks into one item that Fabric Mail can store. |
| Core | `ReadLetters` | Saved set of letters that their recipients have opened. |
| Core | `Contacts` | Names of the players who can receive mail. |
| Core | `MailText` | Text limits and name matching. It imports no game code. |
| Screens | `MailScreen` | Builds one dialog and owns its click handlers. |
| Screens | `MailList` | One page of a folder, with search, filters and paging. |
| Screens | `LetterReader`, `LetterComposer` | Reading one letter, and writing and sending one. |
| Screens | `RecipientSearch`, `AttachmentPicker` | Live name search in an anvil screen, and picking stacks in a chest screen. |
| Screens | `Stationery` | Text components for the illustrated screens. |
| Block | `Mailbox` | The display model of one placed mailbox, with a flag for each viewer. |
| Block | `MailboxTop` | The solid upper block of a standing mailbox. |
| Bedrock | `Bedrock` | Geyser bridge for the Bedrock models and kit icon. |

The mixins are in the `mixin` package. Each is named after the class it changes.

| Mixin | Target | Change |
| --- | --- | --- |
| `BlockItemMixin` | `BlockItem` | Places a kit as a marked sign or barrel. |
| `StandingSignBlockMixin` | `StandingSignBlock` | Gives a mailbox post the mining time of a barrel. |
| `ServerPlayerGameModeMixin` | `ServerPlayerGameMode` | Breaks the whole mailbox when its upper block is mined. |
| `HopperBlockEntityMixin` | `HopperBlockEntity` | Hides mailbox barrels from hoppers. |
| `ServerCommonPacketListenerImplMixin` | `ServerCommonPacketListenerImpl` | Routes dialog clicks to the player's open screen. |
| `FabricMailMixin` | Fabric Mail's `FabricMail` | Limits its commands to players at a mailbox, and keeps letter text out of its log. |
| `MailGuiMixin` | Fabric Mail's `MailGui` | Applies the access checks to clicks in Fabric Mail's own screen. |
| `MailMessageMixin` | Fabric Mail's `MailMessage` | Marks a letter as read when its contents are handed over. |
| `MailMessageAccessor` | Fabric Mail's `MailMessage` | Replaces the parcel stored on a message. |

## Invariants

Every change must keep these rules. The [Java standards](../standards/java/README.md) show each one with an example.

- **Game state changes on the server thread.** The one exception is the Bedrock bridge's entity map, which Geyser reads from its network threads.
- **Every action is checked again when the player acts.** `Post.allowed` confirms that the player is alive, in the same world, within reach, and using a mailbox that still exists. `Letter` then checks the recipient, the permissions and each selected stack.
- **A draft holds no claim on an item.** Attached stacks stay in the sender's inventory until the letter is sent, and the sender must still have them at that moment.
- **Parcels move all or nothing.** Sending extracts the selected slots in a Fabric transaction and commits only after Fabric Mail accepts the message. Collecting and recalling also use inventory transactions. These operations do not make separate save files crash-atomic.
- **Each dialog owns its handlers.** The list, the reader and the composer each build a new `MailScreen`, so a click from an old dialog cannot act on a later letter.
- **Runtime state belongs to one server.** The mailbox registry, sessions, screens and drafts are created when a server starts and are never saved.
- **Mail stays private.** Each player sees only their own inbox and flag, and no log line contains the text of a letter.
- **A mailbox grants no ownership.** The marker on a placed mailbox records the builder's UUID for save compatibility only. Normal block protection decides who may break it.

## Mailbox blocks

A kit is a barrel item with a marker. `BlockItemMixin` turns it into one of two forms when it is placed.

| Form | Blocks | Model |
| --- | --- | --- |
| Standing | A marked sign, with `MailboxTop` in the block above | Short spruce post, box and copper roof |
| On a fence | A marked barrel | Barrel-sized box |

| Piece | Location |
| --- | --- |
| Recipe | [`mailbox.json`](../src/main/resources/data/overworld_post/recipe/mailbox.json) |
| Recipe unlock | [`advancement`](../src/main/resources/data/overworld_post/advancement/recipes/decorations/mailbox.json) |
| Placement | `BlockItemMixin` |
| Access checks and drops | `Post` |

- **Collision.** `MailboxTop` is solid and 6/16 of a block tall. Polymer sends clients the daylight detector, which has the same shape, so movement and targeting match on an unmodified client. The server block has no detector logic, redstone output or loot.
- **Placement.** A standing mailbox needs a clear block above the sign. Placement never overwrites a neighboring block.
- **Mining.** The post and the top both mine at barrel speed. Polymer times mining on the server, because the client sees a softer sign and detector. Mining the top breaks the post, and the post supplies the one drop and takes the tool damage.
- **Drops.** When a mailbox breaks, its one vanilla drop is replaced with a new kit.
- **Automation.** Hoppers and Fabric transfers cannot see a mailbox barrel.

Once a second, `Post` refreshes open inboxes, drops read receipts for deleted letters, and updates each mailbox. The update adds a missing top where the space is clear and sets each viewer's flag.

The sign and barrel tests in `MailboxGameTest` also check that ordinary signs and barrels are unchanged.

## Screens

Java players see Minecraft dialogs. `MailScreen` builds each one and registers its buttons under unique IDs, and `ServerCommonPacketListenerImplMixin` routes a click to the handler for that ID.

A dialog's text field reports its value only on submit. `RecipientSearch` therefore uses an anvil screen, whose rename box reports each keystroke, to search names as the player types.

Bedrock players see Geyser forms built from the same dialogs: one button for each letter, text previews in place of item icons, and a list of names in place of live search. The previous form is closed before the next one opens, because Geyser would otherwise restore it over the new screen.

## Parcels

`Parcels` stores a single stack as itself. It packs two to four stacks into one vanilla chest with a count marker, so Fabric Mail can still deliver the parcel if this mod is removed. A send is accepted only if packing and then unpacking returns exactly the same stacks. An ordinary chest sent as an item stays sealed.

Each claim detaches only that delivery, even where Fabric Mail shares one parcel between several recipients. A returned parcel arrives as a new system letter.

At startup, `Parcels.migrate` attempts to convert legacy parcels. If decoding fails, it retains the original data and logs the parcel ID. The [server guide](server-admin.md#removing-overworld-post) covers recovery.

## Resource pack

Polymer builds the Java resource pack from [`src/main/resources/assets`](../src/main/resources/assets).

- **Kit icon.** The [item selector](../src/main/resources/assets/minecraft/items/barrel.json) shows the mailbox icon for a kit and the vanilla model for every other barrel.
- **Stationery.** [`draw_letter.py`](../art/draw_letter.py) generates the letter sprites and the font that places them.
- **Text shader.** The standard JAR replaces Minecraft's core text vertex shader to draw full-width highlights. This affects all text in the game, so it can conflict with other packs and shaders.

The plain JAR leaves out the shader and the marker file `overworld-post-stationery`. `Stationery` checks for that marker, and without it the screens use Minecraft's own controls.

The kit icon and the project icon are rendered from the standing model:

```sh
python -B art/bedrock_mailbox.py --refresh-icon
```

## Bedrock bridge

Java draws the mailbox with Polymer block displays, which Bedrock does not have. `Bedrock` uses Geyser's [custom entity API](https://geysermc.org/wiki/geyser/custom-entities/) to show a custom model in place of each virtual entity that `Mailbox` tracks. `Post` loads the class only when Geyser Fabric is installed.

- **Models.** Each form has two models, one for each flag position, and each viewer sees exactly one.
- **Targeting.** Both editions aim at the blocks. The model has no interaction entity, because one would block mining.
- **Lighting.** Bedrock lights a model from the block that holds its anchor. A fence mailbox is an opaque barrel, so its model is anchored one block higher and its cubes are offset down by 16 units.
- **Pairing.** The JAR and the pack share the pack UUID, the model names and the anchor offset. They are released together.

To change a model:

1. Edit [`art/bedrock_mailbox.py`](../art/bedrock_mailbox.py), and keep its dimensions equal to those in `Mailbox`. Bedrock's front faces the opposite Z direction.
2. Raise `VERSION` so that clients download the new pack.
3. Build the pack and run its tests:

   ```sh
   python -B art/bedrock_mailbox.py --refresh-icon
   python -B -m unittest discover -s tests/compat -v
   ```

4. Copy `dist/overworld-post-bedrock.mcpack` to the lab and run the [server test lab](testing.md#server-test-lab).
5. Check the model on a Bedrock client. A loaded pack shows only that Geyser found the file.

## Saved data

Saved data and resource packs use the identifier `overworld_post`. Changing it would orphan every placed mailbox and read receipt.

| Data | Format |
| --- | --- |
| Read receipts | `ReadLetters`, a `SavedData` set of letter UUIDs in `overworld_post/read.dat` |
| Mailbox marker | Custom data on the sign or barrel block entity |
| Mailbox top | The block `overworld_post:mailbox_top` |
| Parcels | Fabric Mail's own storage, in the format described under [Parcels](#parcels) |

The [server guide](server-admin.md#saved-data) lists the file locations.

## Version coupling

The mod is built for exact versions because it hooks into code that has no stable API.

| Depends on | Through | Breaks when |
| --- | --- | --- |
| Minecraft | Five mixins and the dialog packets | A target method is renamed or its signature changes |
| Fabric Mail | Four mixins, one of which targets a compiler-generated method | Any release changes those classes, which is why the dependency is pinned with `=` |
| Polymer | Virtual entities, block overlays and pack hosting | Its API changes |
| Geyser | The custom entity API, which Geyser marks as experimental | Its API changes |

To move to a new version:

1. Update the versions in [`build.gradle`](../build.gradle) and [`fabric.mod.json`](../src/main/resources/fabric.mod.json), the pinned downloads and hashes in [`build_support.py`](../build_support.py), and the file names in [`build.py`](../build.py), in one commit.
2. Run `./gradlew build`. A mixin whose target has moved fails the game tests at startup.
3. Run the [server test lab](testing.md#server-test-lab) and the [real-client checklist](testing.md#real-client-checklist).
4. Update the versions in the README and add a changelog entry.
