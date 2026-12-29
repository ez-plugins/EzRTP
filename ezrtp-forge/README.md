# EzRTP Singleplayer (Forge)

The Forge build of EzRTP Singleplayer, for Minecraft 26.4.1. Its features and settings are
those of the [Fabric build](../ezrtp-fabric/README.md); both compile the code in
`ezrtp-mod-common/`.

## Build

Requires Java 25.

```bash
./gradlew build
```

The jar is written to `build/libs/ezrtp-forge-<version>.jar`.

## Releasing

1. Add a `## X.Y.Z` section to [CHANGELOG.md](CHANGELOG.md) and merge it into `v3.x`.
2. Push a `forge-vX.Y.Z` tag, or run the **Forge Release** workflow with that version.

The workflow builds and tests the mod, creates a GitHub release and uploads the jar to the
[EzRTP Modrinth page](https://modrinth.com/plugin/ezplugins-ezrtp), next to the plugin. It
needs the `MODRINTH_TOKEN` secret. Running it again for a released version uploads that
release's jar.
