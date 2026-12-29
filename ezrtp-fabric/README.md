# EzRTP Singleplayer (Fabric)

A Fabric mod that brings `/rtp` to singleplayer and LAN worlds. There is also a
[Forge build](../ezrtp-forge/README.md); shared code lives in `ezrtp-mod-common/`. It is separate from the
EzRTP server plugin: it shares the name and the idea of safety-first teleporting, not the
code, because plugins cannot run without a Bukkit-based server.

## Build

Requires Java 25.

```bash
./gradlew build
```

The jar is written to `build/libs/ezrtp-fabric-<version>.jar`. `build` also runs the unit
tests and starts a headless Minecraft test server for the game tests in `src/gametest`,
which accepts the [Minecraft EULA](https://aka.ms/MinecraftEULA) for that server.

To try the mod in a development client:

```bash
./gradlew runClient
```

## Releasing

1. Set `version` in `gradle.properties` and add the changes to `CHANGELOG.md`.
2. Run `./gradlew build`.
3. Upload the jar to the [EzRTP Modrinth page](https://modrinth.com/plugin/ezplugins-ezrtp), as
   described in [modrinth/](modrinth/project.md).
