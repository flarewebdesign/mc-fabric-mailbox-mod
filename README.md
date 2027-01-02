<div align="center">

<img src="art/mailbox.png" alt="A mailbox on a short spruce post with a flat copper roof, a sealed letter and a raised red flag" width="96">

# Overworld Post

**Physical mailboxes for Fabric servers. Write letters, send parcels and watch for the red flag.**

[![Mailbox checks](https://github.com/flarewebdesign/mc-fabric-mailbox-mod/actions/workflows/quality.yml/badge.svg)](https://github.com/flarewebdesign/mc-fabric-mailbox-mod/actions/workflows/quality.yml)
![Minecraft 26.4.1](https://img.shields.io/badge/Minecraft-26.4.1-62B47A)
![Fabric Loader 0.20.1](https://img.shields.io/badge/Fabric%20Loader-0.20.1-DBD0B4)
![Java 25](https://img.shields.io/badge/Java-25-E76F00)
![Server-side](https://img.shields.io/badge/environment-server--side-4C6EF5)
![Java and Bedrock players](https://img.shields.io/badge/players-Java%20%7C%20Bedrock-555555)
[![License: MIT](https://img.shields.io/badge/license-MIT-3DA639)](LICENSE)
![Status: beta](https://img.shields.io/badge/status-beta-E5C07B)

[Features](#features) · [Installation](#installation) · [Playing](#using-a-mailbox) · [Configuration](#configuration) · [Building](#building-from-source) · [Server guide](docs/server-admin.md) · [Contributing](CONTRIBUTING.md)

<img src="docs/media/mail-arrives.gif" width="406" alt="The red flag on a garden mailbox drops when a letter is read and rises when new mail arrives.">
<img src="docs/media/collect-parcel.gif" width="406" alt="A player opens a picnic parcel and selects Take all to collect bread, apples and honey bottles.">

[Watch a player write and send a letter in Java Edition](#writing-a-letter)

</div>

---

Overworld Post makes mail something you walk up to. Players craft a mailbox, place it in town, and use it to send letters and items to each other, even when the recipient is offline.

The mod runs on the server. Java players join with an unmodified client, and Bedrock players can join through Geyser.

> [!NOTE]
> Overworld Post is in beta. Try it on a copy of your world and [back up your mail](docs/server-admin.md) before upgrading.

## Features

- **Shared boxes, private mail.** Anyone can use any mailbox. Each player sees only their own inbox and their own flag.
- **Letters and parcels.** Send a subject of up to 60 characters, a message of up to 960 and up to four item stacks.
- **Offline delivery.** Write to players who have joined since Fabric Mail was installed, even while they are away.
- **Careful item handling.** Items stay in your inventory until you send. A parcel is collected in full or not at all.
- **No client mod.** Mail storage comes from [Fabric Mail](https://modrinth.com/mod/fabric-mail/version/MV1of8JC), and the mailbox model from [Polymer](https://modrinth.com/mod/polymer/version/OquOpVc8).
- **Java and Bedrock.** A separate resource pack shows Bedrock players the same mailbox.

## Requirements

| Component | Tested version |
| --- | --- |
| Minecraft server | 26.4.1 |
| Java | 25 |
| Fabric Loader | 0.20.1 |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.170.1+26.4.1 |
| [Fabric Mail](https://modrinth.com/mod/fabric-mail/version/MV1of8JC) | 2.2.2+26.4 (this exact version is required) |
| [Polymer bundled](https://modrinth.com/mod/polymer/version/OquOpVc8) | 0.19.1+26.4.1 |

Bedrock support is optional. It needs [Geyser Fabric](https://geysermc.org/download/) and Floodgate Fabric, and is tested with Geyser 2.13.0 build 1358 and Floodgate 2.2.8 build 72.

Overworld Post hooks into Fabric Mail and Minecraft internals, so it is built for these exact versions. Try any other version on a copy of your world first.

## Installation

The [Releases](https://github.com/flarewebdesign/mc-fabric-mailbox-mod/releases) page lists beta downloads under **Assets**. If no build is available, [build from source](#building-from-source).

1. Set up a Fabric server for Minecraft 26.4.1 and stop it.
2. Put Fabric API, Fabric Mail and Polymer in the server's `mods/` folder.
3. Add **one** of the two Overworld Post JARs:

   | File | Use it when |
   | --- | --- |
   | `overworld-post-<version>.jar` | You want the illustrated letter screens. This is the standard choice. |
   | `overworld-post-<version>-plain.jar` | Another resource pack or shader conflicts with the standard build. |

4. Start the server once, then turn on resource pack hosting in `config/polymer/auto-host.json`: set `enabled` to `true` and `type` to `polymer:automatic`.
5. Restart the server.

### Adding Bedrock support

1. Install Geyser Fabric and Floodgate Fabric.
2. Get `overworld-post-bedrock.mcpack` from the same release as the JAR, or build it with `python -B art/bedrock_mailbox.py`.
3. Copy the pack to `config/Geyser-Fabric/packs/`.
4. Restart the server and look for `Bedrock mailbox pack loaded: true` in the log.

The JAR and the Bedrock pack come as a pair. Always update them together. Bedrock players receive the pack when they join.

## Using a mailbox

### Craft it

Pick up a barrel to unlock **Overworld Post Mailbox** in the recipe book. The recipe is shapeless and fits in your inventory's 2×2 grid:

> 1 barrel + 1 copper ingot + 1 paper

Java players who decline the server's resource pack see a barrel icon with the same name.

### Place it

1. Choose grass or another flat, solid block with room for the roof.
2. Use the kit on the block. The short spruce post comes with it. You can stand on the copper roof.

Using the kit on an existing fence gives you the taller barrel style.

### Move it

1. In Survival, aim at the box, roof or post.
2. Hold the mine button to pick up the whole mailbox as one kit. Release early to cancel.

Mining takes as long as mining a barrel. An axe speeds it up.

Anyone with permission to build there can move a mailbox. Your mail stays in the world, and you can read it at any other mailbox.

## Playing on Java

Right-click a mailbox to open your inbox. Choose **Write Letter**, or sneak and right-click to go straight there. Accept the server's resource pack to get the illustrated screens.

### Reading mail

- The inbox shows four letters per page, newest first. A paper icon is a letter and a chest icon is a parcel with items to collect.
- Hover over a row to see the full subject and delivery time. A letter stops counting as new once you open it, even if its items are still inside, and the flag lowers when nothing is unread.
- **Search / Filter** shows all, unread, read, parcel or sent mail. You can search by player, subject or message, or jump to a page. **Inbox** clears the filter.

### Writing a letter

<p align="center">
  <img src="docs/media/write-letter.gif" width="840" alt="A player searches for a recipient by name, writes a letter about a picnic, reviews it and selects Send.">
</p>

1. **Choose a recipient.** Start typing a name in **To** and click a match. Up to three matches appear on the page, including offline players. **List ↑ ↓** shows all of them and works from the keyboard with the arrow keys or Tab, then Enter.
2. **Write.** Add a subject and message in plain text. Minecraft formatting symbols (`§`) are removed, and you are shown a warning so you can check the text.
3. **Attach items.** **Attach** lets you pick up to four stacks. Click a stack again to remove it, then close the picker to return to your letter. To send part of a stack, split it in your inventory first. Stay within reach of the mailbox.
4. **Review and send.** **Send** delivers immediately and costs nothing. **Edit letter** takes you back.

Closing an unfinished letter offers **Keep writing**, **Save draft** or **Discard draft**. A saved draft reopens with **Write Letter** at any mailbox until the server restarts.

Without the resource pack, recipient search uses Minecraft's rename screen. Type the start of a name and pause, or click the book to browse.

### Collecting and returning parcels

Open a parcel to see each attached stack before choosing **Take all**. Java shows the item icon, name and quantity. You see the same preview when you review a letter before sending it.

| Action | Result |
| --- | --- |
| **Take all** | Moves every item to your inventory. If they do not all fit, all of them stay in the letter. |
| **Reply** | Starts a letter with the recipient and subject filled in. |
| **Return to sender** | Moves the items to the sender's inbox, even if they are offline. |
| **Recall** (under **Sent**) | Takes back a letter, or a parcel that has not been collected. You need room for every stack. |

Delete, return and recall ask for confirmation. Letters from the system have no one to reply to.

When you join the server, a reminder counts your unread letters and uncollected parcels.

## Playing on Bedrock

Bedrock players use the front of the box and see each letter as a button. An open inbox picks up new mail about once a second and keeps your page and filter.

- **Previewing items.** Open a parcel or review your letter to see the name and quantity of each stack, such as **5 × Emerald**. Bedrock uses text for this preview.
- **Choosing a player.** Pick a name from the list. There is no live name search.
- **Using the menu.** The dropdown starts on **Review**. Pick an action, then press **Submit**. Sending is a second, separate step.
- **Writing longer letters.** Each box holds up to 100 characters. Choose **Long letter** and press **Submit** to keep your text and open ten numbered boxes. Continue in the next box, including any spaces between words. **Review** shows the whole letter, up to 960 characters.
- **Saving your work.** Scroll to **Close letter** at the bottom of the dropdown, press **Submit**, then choose **Save draft**. Closing the form with **X** or **Back** can lose changes made since your last **Submit**.

## Configuration

### Resource pack

Leave `required` set to `false` in `config/polymer/auto-host.json` if players may decline the pack. `mod_override` applies to every mod that uses Polymer's host, so check your other mods before changing it.

The standard JAR replaces Minecraft's core text shader to draw full-width highlights. If another pack conflicts with it, or if a Windows client with Iris closes when joining or leaving, try the plain JAR and regenerate the Polymer pack.

Players who decline the optional pack can still use mail and look up recipients. Minecraft shows the native controls without the illustrated stationery.

### Fabric Mail

Overworld Post is tested with these values in `config/FabricMail.properties`:

```properties
useMojangLookup=false
logCommandUsage=false
```

Players can still use Fabric Mail's commands, but only within reach of a mailbox they have just used. Fabric Mail's limit on uncollected parcels also applies.

### Permissions

All permissions are allowed for everyone by default, except the last.

| Permission | Controls |
| --- | --- |
| `fabricmail:mail.gui` | Opening the mailbox screens |
| `fabricmail:mail.send` | Sending letters |
| `fabricmail:mail.parcel` | Sending parcels |
| `fabricmail:mail.read` | Viewing, searching, opening and collecting received mail |
| `fabricmail:mail.list` | Viewing, searching and opening sent mail |
| `fabricmail:mail.delete` | Deleting received letters |
| `fabricmail:mail.revoke` | Recalling sent mail |
| `fabricmail:mail.parcel.bypass_limit` | Exceeding the parcel limit (game masters only by default) |

### Privacy

Players see their own mail. Server operators can read saved mail. Overworld Post keeps message text out of Fabric Mail's delivery log. Other mods, console command logging and chat logs follow their own rules.

## Known limitations

- **Drafts are temporary.** They are cleared when the server restarts, and text that has not been submitted can be lost on disconnect.
- **English only.** All in-game text is in English.
- **Exact versions.** The mod is built for the versions listed under [Requirements](#requirements). Other versions can fail to start.
- **Bedrock coverage.** Bedrock is tested on Windows. Phones, consoles and standalone Geyser proxies are untested.
- **Uninstalling needs care.** Read [Removing Overworld Post](docs/server-admin.md#removing-overworld-post) before you take the mod off a server.

Use the [issue tracker](https://github.com/flarewebdesign/mc-fabric-mailbox-mod/issues) for ordinary bugs. For item loss, duplication or access to someone else's mail, follow the [private reporting guide](SECURITY.md).

## Building from source

You need a Java 25 or 26 JDK and Python 3.10 or newer, available as `python`.

```sh
./gradlew build          # Linux and macOS
.\gradlew.bat build      # Windows PowerShell
```

This compiles the mod, runs the unit and game tests, and writes both JARs to `build/libs/`. [CONTRIBUTING.md](CONTRIBUTING.md) covers the other checks.

## Documentation

| Guide | For | Covers |
| --- | --- | --- |
| [Server guide](docs/server-admin.md) | Server owners | Saved data, backups, updating and safe removal |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contributors | Building, checks, commit format and releases |
| [Testing](docs/testing.md) | Contributors | Each kind of test and how to run it |
| [Architecture](docs/architecture.md) | Maintainers | How the mod works and what must stay true |
| [Standards](standards/README.md) | Contributors and agents | One skill for each coding and writing practice |
| [CHANGELOG.md](CHANGELOG.md) | Anyone upgrading | What changed in each version |

## Acknowledgements

Built on [Fabric](https://fabricmc.net/), [Fabric Mail](https://modrinth.com/mod/fabric-mail), [Polymer](https://modrinth.com/mod/polymer) and [Geyser](https://geysermc.org/).

## License

The [MIT License](LICENSE) covers Overworld Post, including its recipient picker shader. Minecraft supplies its shader libraries at runtime. See the [standard JAR notice](NOTICE).

Overworld Post is not an official Minecraft product and is not associated with Mojang or Microsoft.
