# EzRTP Singleplayer (Forge)

The Forge build of EzRTP Singleplayer, for Minecraft 26.4 and 26.4.1. Its features and settings are
those of the [Fabric build](../ezrtp-fabric/README.md); both compile the code in
`ezrtp-mod-common/`.

## Build

Requires Java 25.

```bash
./gradlew build
```

The jar is written to `build/libs/ezrtp-forge-<version>.jar`.

## Releasing

The Forge build is released inside the combined jar; see
[ezrtp-universal](../ezrtp-universal/README.md).
