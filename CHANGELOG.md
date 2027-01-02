# Changelog

All notable changes to Overworld Post are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- The mailbox and its recipe icon show a faint envelope flap above the red seal.

## [0.1.2] - 2026-12-31

**Beta for Minecraft Java 26.4.1 on Fabric.** Test on a copy of your world first.

### Choosing a download

- Install one Java server JAR. The standard JAR includes the illustrated picker. Choose the plain JAR if another pack replaces the text shader.
- For Bedrock, also install the matching `overworld-post-bedrock.mcpack` on the Geyser server.
- Check the [requirements and installation steps](https://github.com/flarewebdesign/mc-fabric-mailbox-mod#requirements) before starting the server.

### Known issues

- On Windows, Java clients using Iris and Complementary can close while loading or unloading the standard pack. Try the plain JAR and regenerate the Polymer pack, or decline the optional pack when joining.
- A server running Geyser can stall during shutdown with players connected. The cause is still under investigation. Before a planned restart, have players disconnect, run `save-all flush` and wait for the save to finish.

### Fixed

- Bedrock players can write up to 960 characters with **Long letter**. When the first box fills up, the review screen prompts them to check the ending.
- The Bedrock action menu shows **Close letter** once. Players can choose **Save draft** to keep the text and attachments.
- Fence-mounted mailboxes on Java now use the light above the barrel so the front and flag stay visible in daylight.

### Changed

- The illustrated Java picker uses a new shader for full-row highlights. The plain JAR keeps the native controls.

### Security

- The mailbox checks permission before showing or searching any folder. Players with send-only access can still write letters.
- A failed parcel send restores every selected stack if an inventory slot changes or the mail store refuses delivery.

### Added

- Craftable mailbox kit that stands on a short spruce post or mounts on a fence.
- Shared mailboxes with a private inbox and a private red flag for each player.
- Letters with a subject of up to 60 characters and a message of up to 960.
- Parcels of up to four item stacks, collected in full or not at all.
- Delivery to offline players, with a reminder when they next join.
- Return to sender and recall, each with a confirmation step.
- Inbox search, filters for unread, read, parcel and sent mail, and paging.
- Drafts that can be saved and resumed at any mailbox until the server restarts.
- Illustrated letter screens for Java players who accept the server resource pack.
- Bedrock support through Geyser, with a matching mailbox model and text forms.
- A plain JAR for servers where the text shader conflicts with another pack.
- Access checks that limit Fabric Mail's commands to players at a mailbox.

[Unreleased]: https://github.com/flarewebdesign/mc-fabric-mailbox-mod/commits/main
[0.1.2]: https://github.com/flarewebdesign/mc-fabric-mailbox-mod/releases/tag/v0.1.2
