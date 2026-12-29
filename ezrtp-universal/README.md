# EzRTP Singleplayer (release jar)

The released mod is one jar that both Fabric and Forge load, for Minecraft 26.4 and 26.4.1.
[merge.py](merge.py) makes it from the [Fabric](../ezrtp-fabric/README.md) and
[Forge](../ezrtp-forge/README.md) builds. Older 26.x versions are not supported: Minecraft's
biome lookup code differs there and the mod does not compile.

## Build

Requires Java 25. From the repository root:

```bash
(cd ezrtp-fabric && ./gradlew build)
```

```bash
(cd ezrtp-forge && ./gradlew build)
```

```bash
python3 ezrtp-universal/merge.py ezrtp-fabric/build/libs/ezrtp-fabric-1.0.0.jar ezrtp-forge/build/libs/ezrtp-forge-1.0.0.jar ezrtp-singleplayer-1.0.0.jar
```

## Releasing

1. Add a `## X.Y.Z` section to [CHANGELOG.md](CHANGELOG.md) and merge it into `v3.x`.
2. Push a `singleplayer-vX.Y.Z` tag, or run the **Singleplayer Release** workflow with that
   version.

The workflow builds and tests both mods, merges them, creates a GitHub release and uploads the
jar to the [EzRTP Modrinth page](https://modrinth.com/plugin/ezplugins-ezrtp), next to the
plugin. It needs the `MODRINTH_TOKEN` secret. Running it again for a released version uploads
that release's jar.
