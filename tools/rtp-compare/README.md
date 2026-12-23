# RTP plugin comparison benchmark

Measures the time from a `/rtp` command to a completed teleport on a real
Paper server, driven by headless [mineflayer](https://github.com/PrismarineJS/mineflayer)
bots. Each plugin gets its own server.

The numbers are in [RESULTS.md](RESULTS.md), and the time of every single
teleport behind the chart is in [results/](results/).

## Reproduce the published results

You need Java 25, Node 18 or newer, Python 3.10 or newer and about 16 GB of RAM.
Build EzRTP first (`mvn -DskipTests package` in the repository root), then:

```text
npm install
pip install pillow
python setup.py <workdir> \
  --ezrtp ../../ezrtp-bukkit/target/EzRTP-3.7.0.jar \
  --ezrtp-paper ../../ezrtp-paper/target/ezrtp-paper-3.7.0.jar \
  --accept-eula
python run_all.py <workdir>
```

`setup.py` downloads Paper and the other plugins, checks their SHA-256 and
applies the settings below. `--accept-eula` means you accept the
[Minecraft EULA](https://aka.ms/MinecraftEULA). `run_all.py` takes about an
hour and writes `results/` and `rtp-benchmark.png` in the work folder.

## Versions

| Software     | Version         |
|--------------|-----------------|
| Paper        | 1.21.11 build 133 |
| Java         | Temurin 25.0.2  |
| Node         | 18.20.4         |
| mineflayer   | 4.39.1          |
| EzRTP        | 3.7.0, with `ezrtp-paper` |
| LeafRTP      | 3.3.3           |
| BetterRTP    | 3.6.8           |
| Simple RTP   | 1.0.10          |

Hardware: AMD Ryzen 5 3600, 16 GB RAM, Windows 11. Server and bots ran on the
same machine.

## Settings

All servers: offline mode, seed `12345`, view distance 6, simulation distance 4,
connection throttle off. Every run starts with a fresh world. All bots are
operators.

Everything not listed here is the plugin's default.

| Plugin     | Changed |
|------------|---------|
| EzRTP      | countdown 0, GUI off, cooldowns 0. Radius 500 to 2000 is the default. |
| LeafRTP    | radius 2000 (default 4096), inner radius 500 (default 64), teleport delay 0, countdown add-on removed. Run as `/rtp world=world`. |
| BetterRTP  | radius 500 to 2000 (default 10 to 1000). |
| Simple RTP | radius 2000 (default 5000 to 30000), no inner radius, cooldown 0, countdown 0, GUI not opened on `/rtp`. |

BetterRTP and LeafRTP still have a delay or cooldown in their configs. Operators
skip it.

EzRTP runs in three ways: **default** (destination pool of 5), **pool size auto**
(`destination-pool.size: auto`) and **pool off**.

## The two tests

| Script     | Test | Heap | Settle time | Per teleport |
|------------|------|------|-------------|--------------|
| `bench.js` | 1 bot, 20 teleports in a row | 2 GB | 30 s after joining | 4 s pause between teleports |
| `burst.js` | 10 bots at the same moment, 8 rounds | 4 GB | 10 s after joining | 15 s idle before each round |

A teleport counts when the bot moves more than 50 blocks horizontally. It fails
after 60 seconds, and failed teleports are left out of the times.

```text
node bench.js <serverDir> <name> <trials> [command]
node burst.js <serverDir> <name> <bots> <rounds> [command]
```

In Git Bash, set `MSYS_NO_PATHCONV=1` when passing a command such as `/rtp`.

## Caveats

- Times depend on the hardware. Compare the plugins with each other, not with
  numbers from another machine.
- Each setup ran once, on one machine. Run-to-run variation is large for some
  plugins.
- The other plugins were not tuned beyond the settings above.
- Do not let the machine sleep during a run. It shows up as a few teleports that
  take tens of seconds, and as `The server has not responded` in the server log.
- Not covered: Nether, End, biome filters, claim plugins, Spigot and Folia.
- The benchmark is made and run by the EzRTP developers.
