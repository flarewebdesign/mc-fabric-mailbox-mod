# Testing

This guide is for contributors. It describes each kind of test, what it proves and how to run it.

- [Test layers](#test-layers)
- [Quick checks](#quick-checks)
- [Full build](#full-build)
- [Server test lab](#server-test-lab)
- [Real-client checklist](#real-client-checklist)
- [Reporting a failure](#reporting-a-failure)

## Test layers

| Layer | What it proves | Command | Runs in CI |
| --- | --- | --- | :---: |
| Python checks | Formatting, lint and types of the scripts | See [CONTRIBUTING.md](../CONTRIBUTING.md#python-checks) | Yes |
| Quick checks | Java formatting, the text rules, the resource packs and the repository tools | `python -B quality.py` | Yes |
| Full build | The mod compiles and packages, and mailboxes, parcels and delivery work in a game world | `./gradlew build` | Yes |
| Server test lab | Complete mail flows on a real server with simulated players, across a restart | `python -B tests/compat/run_lab.py` | No |
| Real clients | Controls and rendering as players see them | By hand | No |

A change needs every layer that can observe it. The first three are enough for a change to tooling or documentation. A change to mail, items or mailbox blocks also needs the lab. A change to what players see also needs real clients.

## Quick checks

```sh
python -B quality.py
```

This checks Java formatting in `src` and `tests`, compiles the text rules with warnings as errors, and runs the JUnit tests and the Python tests in `tests/compat`.

The first run downloads its tools from Maven Central into `dev/tools`. Each run verifies their SHA-256 hashes. None of the tools is packaged with the mod.

## Full build

```sh
./gradlew build          # Linux and macOS
.\gradlew.bat build      # Windows PowerShell
```

The build runs these steps:

1. **Resolve.** Loom resolves Minecraft, Fabric Loader and Fabric API. [`build_support.py`](../build_support.py) downloads Fabric Mail, Polymer and Geyser and verifies their SHA-256 hashes.
2. **Compile.** Enabled compiler warnings are errors. The [warning policy](../standards/java/fix-warnings.md) explains the exception for dependency binaries. The lab harness in `src/qa` is compiled too, so an error in it fails the build, but it is never packaged.
3. **Test.** JUnit covers the text rules. [Fabric GameTests](https://docs.fabricmc.net/develop/automatic-testing) start a server and cover crafting, placement, mining, automation, parcel packing and delivery.
4. **Package.** The standard and plain JARs are written to `build/libs/`.
5. **Verify.** [The package check](../tests/compat/verify_jars.py) matches each JAR against the main class output and [approved resources](../tests/compat/release-resources.txt). It checks the entry point, registered mixins and license. Only the standard JAR carries the shader, marker and shader notice.

### Check the Bedrock pack

CI also runs these commands separately. They generate the distribution file and check its archive integrity, bridge UUID and license.

```sh
python -B art/bedrock_mailbox.py
python -B tests/compat/verify_jars.py --pack dist/overworld-post-bedrock.mcpack
```

## Server test lab

The lab is a disposable Fabric server inside the checkout. A test mod, `qa.jar`, drives simulated players through complete mail flows and then checks the saved state after a restart.

> [!CAUTION]
> The test mod clears mail, changes inventories and breaks blocks. Run it only in a new folder named `lab` inside this checkout. Never point it at a real server, world or player profile.

### 1. Set up loopback before first launch

1. Create a fresh `lab/` and download one [Fabric server launcher](https://fabricmc.net/use/server/) for Minecraft 26.4.1 and Loader 0.20.1. Keep its `fabric-server-mc*.jar` name.
2. Review Minecraft’s EULA and follow the launcher instructions if you agree.
3. Before starting the server, create `lab/server.properties` with the following settings.

```properties
server-ip=127.0.0.1
server-port=28967
online-mode=true
white-list=true
enable-rcon=false
enable-query=false
management-server-enabled=false
spawn-protection=0
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
```

4. Start the launcher from `lab/` with Java 25 and an empty mods folder. Wait for startup and enter `stop`. Confirm that `libraries/` and `versions/26.4.1/server-26.4.1.jar` exist under `lab/`.

### 2. Configure Geyser before adding mods

1. Create `lab/config/Geyser-Fabric/config.yml` by hand with the following minimal configuration for the Geyser build below. Keep the game, Bedrock and signaling ports private.

```yaml
bedrock:
  address: 127.0.0.1
  port: 28968
  webrtc-port: 28969
  transport: nethernet
  clone-remote-port: false
  signaling:
    mode: builtin
    stun-discovery: false
java:
  auth-type: floodgate
enable-metrics: false
notify-on-new-bedrock-update: false
config-version: 12
```

2. Create `lab/config/FabricMail.properties` with `useMojangLookup=false` and `logCommandUsage=false` on separate lines.
3. Disable any optional web server before loading its mod.

### 3. Add the dependencies

1. Place exactly one copy of each dependency in `lab/mods/`.
2. Move any older Overworld Post build or plain variant out of the lab before staging the standard build.

| Dependency | File name |
| --- | --- |
| [Fabric API](https://modrinth.com/mod/fabric-api) | `fabric-api-0.170.1+26.4.1.jar` |
| [Fabric Mail 2.2.2+26.4](https://modrinth.com/mod/fabric-mail/version/MV1of8JC) | `FabricMail.jar` |
| [Polymer bundled](https://modrinth.com/mod/polymer/version/OquOpVc8) | `polymer-bundled-0.19.1+26.4.1.jar` |
| [Geyser Fabric 2.13.0 build 1358](https://geysermc.org/download/) | `Geyser-Fabric-2.13.0-b1358.jar` |
| Floodgate Fabric 2.2.8 build 72 | As downloaded |

Fabric Mail includes BorisLib and SGUI. The Geyser JAR is needed to compile the mod, even for a Java-only server.

### 4. Build and run

```sh
python -B art/bedrock_mailbox.py
python -B build.py --test
```

1. Copy the generated `dist/overworld-post-bedrock.mcpack` to `lab/config/Geyser-Fabric/packs/`. Repeat this step whenever the pack changes.
2. Check that `build.py --test` staged one standard mod JAR and `qa.jar` in `lab/mods`. It runs the quick checks before compiling.
3. Run the lab from the checkout root.

```sh
python -B tests/compat/run_lab.py
```

The runner checks for one launcher, one standard Overworld Post JAR matching its copy in `dist/`, the current pack and the loopback settings. It starts a new world, waits for the tests, and stops the server. It then starts the same world again to check what was saved. Logs are written to `dev/`.

Each pass requires Geyser to load the pack and start its listener, followed by `OVERWORLD_TEST_DONE PASS`. The runner also checks for Geyser shutdown, saves for all three dimensions and player data, and a clean process exit.

If shutdown times out, the runner tries to record a JVM thread dump beside the log in `dev/`. It then stops the stalled test process and fails the run. Keep the dump private and use a fresh disposable world for the next run.

### Java-only lab

The combined runner requires Geyser. A separate disposable checkout with its own `lab/` allows a Java-only run.

1. Stop the combined lab. Repeat the loopback setup in the second checkout. Copy the same Java dependencies, Fabric Mail settings, standard JAR and `qa.jar` into the corresponding folders. Leave out Geyser and Floodgate.
2. Start the first pass from the lab folder, with a world name that does not exist yet:

   ```sh
   java -Dpost.isolated=true -jar fabric-server-mc.26.4.1-loader.0.20.1-launcher.<launcher-version>.jar nogui --world <new-world>
   ```

3. Wait for `OVERWORLD_TEST_DONE PASS`, then enter `stop`.
4. Start the same world again with `-Dpost.isolated=true -Dpost.restart=true`.
5. Wait for `OVERWORLD_TEST_DONE PASS` again, then enter `stop`.

The tests run only when `post.isolated` is set, and they skip the Bedrock checks when Geyser is absent.

## Real-client checklist

Simulated players cannot show how a screen looks or how a control feels. Before a release, and after any change to what players see, check the items below on real clients.

1. Use a separate disposable Survival lab with one candidate JAR and no `qa.jar`. Connect one Java client and one Bedrock client. Keep all listeners local.
2. Record each result privately against the tested commit, JAR variant and client versions. Include any skipped checks. Resolve failures and retest before tagging.

**Mailbox**

- [ ] The recipe appears in the recipe book, and the kit shows the mailbox icon.
- [ ] A kit places on grass and on a fence, and the model matches on both editions.
- [ ] The box is solid, and a player can stand on the roof.
- [ ] Mining shows cracks, takes as long as a barrel, and drops one kit.
- [ ] Each player sees a raised flag only for their own unread mail.

**Inbox**

- [ ] An inbox opens with no letters, with one letter and with 99 letters.
- [ ] Paging, search and each filter show the right letters.
- [ ] An open inbox shows a letter that arrives while it is open.

**Letters**

- [ ] A 960-character letter stays clear of the buttons, and **Send** stays visible.
- [ ] Recipient search finds an offline player by the start of their name.
- [ ] A saved draft reopens at another mailbox with its text and attachments.
- [ ] A formatting symbol is removed and the warning appears.

**Parcels**

- [ ] Four stacks arrive intact in both directions between Java and Bedrock.
- [ ] **Take all** moves nothing when the inventory is one slot short.
- [ ] A waiting parcel survives a restart and can be collected once.
- [ ] **Return to sender** and **Recall** each move the whole parcel.

**Java**

- [ ] The screens work with the resource pack accepted and with it declined.
- [ ] The screens fit at several GUI scales.
- [ ] With shaders active, the client can reload resources repeatedly with F3+T, disconnect and rejoin in the same session. If the standard JAR fails, repeat with the plain JAR and a freshly generated Polymer pack. Record which combination passed.

**Bedrock**

- [ ] The action menu and **Submit** work on every screen.
- [ ] A full first box prompts you to check the ending. **Long letter** keeps the first box, and a 960-character message reaches Java with its final word intact.
- [ ] **Close letter**, then **Save draft**, keeps the text and attachments.

**Shutdown and restart**

- [ ] With a parcel waiting and both clients connected, `save-all flush` finishes before `stop`. The server then saves all three dimensions and player data and exits cleanly.
- [ ] Both clients can rejoin the same world after restart. The parcel is still available for a single pickup.

If shutdown stalls, capture the thread dump described below. Compare separate runs with only Java connected, only Bedrock connected and both clients disconnected. A Geyser shutdown message alone cannot confirm that Minecraft saved the world.

## Reporting a failure

1. For sensitive issues, follow the [private reporting procedure](../SECURITY.md#reporting-a-vulnerability).
2. For ordinary bugs, include the relevant mod and game versions, reproduction steps and expected and actual results.
3. Keep raw logs and dumps private. If a lab hangs during shutdown, collect `jcmd <pid> Thread.print` locally while the process is still running.
4. Share only a minimal excerpt after removing names, player IDs, addresses, paths, credentials, inventory details and letter content.
