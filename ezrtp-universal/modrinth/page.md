**EzRTP is free, open-source random teleport (RTP) for Minecraft, now as a server plugin and as
a singleplayer mod.** Type `/rtp` and land at a random safe location, with fresh land to explore
and build on.

| | Plugin | Mod (EzRTP Singleplayer) |
| --- | --- | --- |
| **For** | Servers | Singleplayer and LAN worlds |
| **Runs on** | Paper, Purpur, Spigot, Bukkit, Folia | Fabric, Forge |
| **Minecraft** | 1.13 to 26.4 | 26.4 and 26.4.1 |
| **Java** | 17 or newer | 25 |
| **Required dependencies** | None | Fabric API (Fabric only) |

Both are free and MIT licensed. When downloading, pick the file tagged with your server software
for the plugin, or with Fabric or Forge for the mod. They are separate: the mod has no GUI menu,
economy costs or claim protection, and its settings are its own.

[![Documentation](https://i.ibb.co/dskCvgLP/documentation-button-1.png)](https://ez-plugins.github.io/EzRTP)
[![Support](https://i.ibb.co/Wpy2w1cH/support-button-1.png)](https://discord.gg/yWP95XfmBS)

## Plugin features for server owners

### Safe random teleport

Lava, fire, magma, powder snow and water are unsafe by default, and players are not dropped on
tree tops. You can also forbid landing on a water surface, and keep players out of WorldGuard
regions, GriefPrevention claims and TeamsAPI team claims.

### Fast, with low server lag

Safe destinations can be searched before anyone asks, so `/rtp` does not wait for a search.
Every search has a time and chunk-load limit, and can be restricted to pregenerated chunks to
avoid terrain generation lag.

### Cooldowns, limits and economy

Set cooldowns, daily and weekly limits and a price per world and per permission group, such as a
shorter cooldown for VIP. Payments use Vault or EzEconomy. A queue spreads out busy moments.

### World selector GUI and more

- Menu to choose the Overworld, Nether, End, a resource world or another server on your proxy
- Biome include and exclude filters, with rare-biome optimization
- Random teleport on first join, or on every join
- Countdown that cancels when the player moves or enters combat, with boss bar and particles
- Teleport around named centers, WorldGuard regions or your team's claims
- Search patterns: random, circle, square, triangle and diamond
- `/forcertp` for staff, scripts and NPCs
- Statistics, unsafe-location reports and heatmaps that show where players land
- PlaceholderAPI, Chunky, EzCountdown, CombatLogX and PvPManager support

## Screenshots

**World selector GUI**

![EzRTP random teleport world selector GUI](https://i.ibb.co/fGCZwJFL/image.png)

**Heatmap of teleport destinations**

![Heatmap of random teleport destinations](https://i.ibb.co/wZWfpn7B/image.png)

**Biome statistics**

![Random teleport biome statistics](https://i.ibb.co/YBy2z8vZ/image.png)

## Plugin performance compared with other RTP plugins

Median time from `/rtp` to teleport in milliseconds, lower is better:

| Plugin | 1 player | 10 players at once |
| --- | --- | --- |
| EzRTP 3.7.0, pool `size: auto` | 63 | 84 (80 of 80 succeeded) |
| EzRTP 3.7.0, default settings | 61 | 211 (80 of 80 succeeded) |
| LeafRTP | 122 | 233 (72 of 80 succeeded) |
| BetterRTP | 652 | 1675 (80 of 80 succeeded) |
| Simple RTP | 2445 | 16451 (69 of 80 succeeded) |

We measured this ourselves on one machine with Paper 1.21.11. The other plugins ran with their
default search settings, so your results may differ.

![Random teleport speed: EzRTP, LeafRTP, BetterRTP and Simple RTP](https://raw.githubusercontent.com/ez-plugins/EzRTP/v3.x/docs/images/rtp-benchmark.png)

[Method and all numbers](https://github.com/ez-plugins/EzRTP/blob/v3.x/tools/rtp-compare/RESULTS.md)

## Singleplayer mod (Fabric and Forge)

Want new terrain or a particular biome without walking for an hour? The mod works with cheats
turned off, so you don't have to change your world's settings.

- **Safe landings.** No lava, water, fire, cactus, powder snow or treetops, and never on top of
  the Nether roof or over the End void.
- **All three dimensions**, each with its own radius.
- **Biome teleport**, such as `/rtp biome minecraft:cherry_grove`.
- **A way home.** `/rtp back` returns you to where you left from.
- **Countdown, cooldown and particle trails**, all adjustable.
- **Optional hotkey.** Bind "Random teleport" under Options, Controls.
- **No new blocks or items**, so you can remove it at any time.

### Install the mod

Install Fabric Loader and Fabric API, or Forge, and put the jar in your `mods` folder. One jar
serves both loaders. On a dedicated server the mod adds no command, so use the plugin there.

### Mod commands

| Command | What it does |
| --- | --- |
| `/rtp` | Teleport to a random safe spot |
| `/rtp biome <biome or #tag>` | Teleport into a biome or biome tag |
| `/rtp back` | Return to where you were |
| `/rtp cancel` | Stop a pending teleport |
| `/rtp reload` | Re-read the config file |

The mod has no permissions, so in a LAN world every player can use `/rtp`.

### Mod settings

Edit `config/ezrtp.json`, then run `/rtp reload`. The defaults are a 3 second countdown, a
30 second cooldown and a distance of 500 to 5000 blocks in the Overworld, 100 to 1000 in the
Nether and 1000 to 3000 in the End. Biome teleport only looks inside your radius, so raise
`maxRadius` for rare biomes. Cave biomes can't be targeted, and ocean biomes usually have no dry
place to stand.

## How to install the plugin

| Server | Put in `plugins/` |
| --- | --- |
| Spigot or Bukkit | `EzRTP-<version>.jar` |
| Paper | `EzRTP-<version>.jar` and `ezrtp-paper-<version>.jar` |
| Purpur | `EzRTP-<version>.jar` and `ezrtp-purpur-<version>.jar` |

Start the server once, then edit the files in `plugins/EzRTP/` and run `/rtp reload`.
By default, `/rtp` picks a spot 500 to 2000 blocks from the center of `world`, counts down
5 seconds and has a 5 minute cooldown. See the
[installation guide](https://ez-plugins.github.io/EzRTP/overview-installation.html).

## Plugin commands and permissions

| Command | What it does | Permission |
| --- | --- | --- |
| `/rtp` | Random teleport, or open the world selector | `ezrtp.use` |
| `/rtp <center or region>` | Teleport around a named center or WorldGuard region | `ezrtp.use` |
| `/rtp faction` | Teleport around one of your team's claims | `ezrtp.use` |
| `/forcertp <player> [world]` | Randomly teleport another player | `ezrtp.forcertp` |
| `/rtp reload` | Reload the configuration | `ezrtp.reload` |
| `/rtp stats`, `/rtp unsafe-stats` | View statistics | `ezrtp.stats` |
| `/rtp heatmap [biome]`, `/rtp heatmap save` | Map or PNG of destinations | `ezrtp.heatmap` |
| `/rtp setcenter <x> <z>`, `/rtp addcenter <name>` | Manage centers | `ezrtp.setcenter` |
| `/rtp pregenerate [world] [radius]` | Pregenerate with Chunky | `ezrtp.pregenerate` |

All players have `ezrtp.use` by default. See the
[permissions reference](https://ez-plugins.github.io/EzRTP/permissions.html).

## Plugin FAQ

### How do I change the RTP radius?

Set `radius.min` and `radius.max` in `rtp.yml`, and the middle point with `center.x` and
`center.z`.

### How do I teleport new players to a random location on first join?

In `rtp.yml`:

```yaml
on-join:
  enabled: true
  only-first-join: true
```

### How do I stop players landing in water or in claims?

In `rtp.yml`:

```yaml
safety:
  water:
    reject-surface: true
protection:
  avoid-claims: true
```

### Why can't players see the Nether and End buttons?

The default menu requires `ezrtp.gui.nether` and `ezrtp.gui.end`. Grant these permissions, or
clear the `permission` line in `gui.yml`.

### How do I reduce lag from random teleporting?

On Paper, install the `ezrtp-paper` jar. On Spigot and Bukkit, pregenerate the RTP area with
Chunky, then set `chunk-loading.only-generated-chunks: true` in `rtp.yml`.

### Does EzRTP work on Folia?

Yes. The destination pool has not been tested on Folia, so we advise turning it off there.

## Support

Questions or bugs: [Discord](https://discord.gg/yWP95XfmBS) or
[GitHub issues](https://github.com/ez-plugins/EzRTP/issues).
Release notes are in the [plugin changelog](https://github.com/ez-plugins/EzRTP/blob/v3.x/CHANGELOG.md) and the
[mod changelog](https://github.com/ez-plugins/EzRTP/blob/v3.x/ezrtp-universal/CHANGELOG.md).

![Usage of the RTP plugin](https://bstats.org/signatures/bukkit/ezrtp.svg)

[![Try Other EzPlugins](https://i.ibb.co/PzfjNjh0/ezplugins-try-other-plugins.png)](https://modrinth.com/collection/Q98Ov6dA)
