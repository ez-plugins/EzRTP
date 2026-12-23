## Advanced Random Teleport Plugin


Production-ready random teleport plugin for modern Minecraft servers.

Latest release and docs: https://github.com/ez-plugins/EzRTP  
Java 17+, packaged for Bukkit/Paper/Spigot/Purpur/Folia.

[![Documentation](https://i.ibb.co/dskCvgLP/documentation-button-1.png)](https://github.com/ez-plugins/EzRTP/blob/main/README.md)
[![Support](https://i.ibb.co/Wpy2w1cH/support-button-1.png)](https://discord.gg/yWP95XfmBS)

[Modrinth](https://modrinth.com/plugin/ezplugins-ezrtp) • [SpigotMC](https://www.spigotmc.org/resources/1-19-1-21-%E2%AC%85%EF%B8%8F-ezrtp-%E2%9E%A1%EF%B8%8F-highly-configurable-rtp-plugin-for-minecraft-servers.129828/) • [Hangar](https://hangar.papermc.io/EzPlugins/EzRTP) • [Discord](https://discord.gg/yWP95XfmBS)

---

## New in 3.7.0

- **Faster `/rtp`:** safe destinations are searched ahead of time (`chunk-loading.destination-pool`).
- **No more tree-top landings:** `safety.reject-leaves`, on by default.
- **Clearer statistics:** unsafe-location causes say why no spot was found, and `/rtp stats` shows the pool.
- **Fixes:** repeat destinations with biome filters, the heatmap, `/rtp fake` and `/rtp setcenter`.

**Updating?** The destination pool is only on in newly generated `rtp.yml` files. Add the key to turn it on.

## New in 3.6.0

- **Keep players off water:** `safety.water.reject-surface: true`.
- **No terrain generation during RTP:** `chunk-loading.only-generated-chunks: true`, for pregenerated worlds.
- **Search limits:** every search stops after 60 seconds or 32 chunk loads.
- **Fixes:** less lag on Spigot after spikes, and no more freezes on Paper without the Paper module.

**Updating?** `0` for the search limits in `rtp.yml` now means the default, not unlimited. Use `-1` for unlimited.

---

## Feature Summary

- Safe random teleport with configurable unsafe-block filtering and recovery behavior.
- Optional water-free landings and pregenerated-chunks-only searching.
- Biome include/exclude filtering, pre-cache, and rare-biome optimization (weighted search + hotspot tracking).
- Search pattern control: `random`, `circle`, `square`, `triangle`, `diamond`.
- Queue controls and cooldown/usage limits per world and per group.
- GUI destination selector with per-destination permissions.
- Heatmap tools (`/rtp heatmap`, `/rtp heatmap save`) and simulated samples (`/rtp fake`).
- Named centers (`/rtp addcenter`, `/rtp <center-name>`) and center editing (`/rtp setcenter`).
- Optional network selector entries via `network.yml`.
- Optional Chunky pre-generation command (`/rtp pregenerate [world] [radius]`).
- TeamsAPI-powered faction claim RTP selection via `/rtp faction` and `/f rtp`.
- Optional performance and unsafe-location monitoring exports.
- Folia-compatible runtime behavior for modern server scheduling models.

### Performance

Median time from `/rtp` to teleport, measured by us on one machine with Paper 1.21.11.
The other plugins ran with their default search settings, so your results may differ. For busy servers, `size: auto` keeps more destinations ready.

![RTP speed compared with other plugins](https://raw.githubusercontent.com/ez-plugins/EzRTP/v3.x/docs/images/rtp-benchmark.png)

[Method and all numbers](https://github.com/ez-plugins/EzRTP/blob/v3.x/tools/rtp-compare/RESULTS.md)

### Feature Preview

#### Biome Statistics Dashboard

![Biome Statistics](https://i.ibb.co/YBy2z8vZ/image.png)

#### Heatmap Visualization

![RTP Heatmap](https://i.ibb.co/wZWfpn7B/image.png)

#### World Selector GUI

![World Selector GUI](https://i.ibb.co/fGCZwJFL/image.png)

---

## Subcommands

### Main Commands

| Command | Description | Permission |
|---|---|---|
| `/rtp` | Default RTP flow (GUI or direct teleport based on setup) | `ezrtp.use` |
| `/rtp faction` | Open claim GUI and RTP around selected faction claim center | `ezrtp.use` |
| `/forcertp <player> [world]` | Force RTP for a target player | `ezrtp.forcertp` |

### `/rtp` Subcommands

| Subcommand | Usage | Permission | Notes |
|---|---|---|---|
| `reload` | `/rtp reload` | `ezrtp.reload` | Reload configuration |
| `stats` | `/rtp stats` | `ezrtp.stats` | Overall RTP metrics |
| `stats biomes` | `/rtp stats biomes [page]` | `ezrtp.stats` | Biome activity + paging |
| `stats rare-biomes` | `/rtp stats rare-biomes` | `ezrtp.stats` | Rare-biome optimization stats |
| `stats performance` | `/rtp stats performance` | `ezrtp.stats` | Percentile/timing metrics |
| `unsafe-stats` | `/rtp unsafe-stats` | `ezrtp.stats` | Unsafe rejection breakdown |
| `heatmap` | `/rtp heatmap [biome]` | `ezrtp.heatmap` | Gives in-game heatmap map |
| `heatmap save` | `/rtp heatmap save` | `ezrtp.heatmap` | Saves heatmap PNG to plugin folder |
| `fake` | `/rtp fake <amount|clear> [world]` | `ezrtp.heatmap.fake` | Add/clear simulated heatmap samples |
| `setcenter` | `/rtp setcenter <x> <z>` or `/rtp setcenter <world> <x> <z>` | `ezrtp.setcenter` | Updates world center and reloads |
| `addcenter` | `/rtp addcenter <name>` | `ezrtp.setcenter` | Stores named center at player location |
| `pregenerate` | `/rtp pregenerate [world] [radius]` | `ezrtp.pregenerate` | Starts Chunky-assisted warmup tasks |

### Extra RTP Routing

- `/rtp <center-name>`: teleports using `centers.named.<name>` from `rtp.yml`.
- `/rtp <region-id>`: WorldGuard region-based RTP when `worldguard.region-command.enabled: true`.

---

## Permissions

### Declared in `plugin.yml`

| Permission | Default | Purpose |
|---|---|---|
| `ezrtp.use` | `true` | Use `/rtp` |
| `ezrtp.reload` | `op` | Use `/rtp reload` |
| `ezrtp.stats` | `op` | Use stats/unsafe-stats |
| `ezrtp.heatmap` | `op` | Use heatmap generation/export |
| `ezrtp.heatmap.fake` | `op` | Use `/rtp fake` |
| `ezrtp.queue.bypass` | `op` | Bypass queue |
| `ezrtp.forcertp` | `op` | Use `/forcertp` |

### Used by Runtime/Config

| Permission | Source | Purpose |
|---|---|---|
| `ezrtp.setcenter` | command code | Access `setcenter` and `addcenter` |
| `ezrtp.pregenerate` | command code | Access `/rtp pregenerate` |
| `ezrtp.bypass.cooldown` | `limits.yml` defaults | Cooldown bypass |
| `ezrtp.bypass.limit` | `limits.yml` defaults | Daily/weekly limit bypass |
| `ezrtp.gui.<name>` | `gui.yml` entries | Per-destination GUI access |

### Nether and End menu buttons

The default `gui.yml` requires `ezrtp.gui.nether` and `ezrtp.gui.end` for the Nether
and The End buttons. Only operators have these unless you grant them, and a button a
player has no permission for is hidden from the menu.

To give players access, either grant the permissions with your permissions plugin
(LuckPerms shown):

```text
/lp group default permission set ezrtp.gui.nether true
/lp group default permission set ezrtp.gui.end true
```

or remove the requirement in `gui.yml` and run `/rtp reload`:

```yml
worlds:
  nether:
    permission: ""   # was "ezrtp.gui.nether"
  end:
    permission: ""   # was "ezrtp.gui.end"
```

Each button's `settings.world` must match a world on your server (defaults:
`world_nether` and `world_the_end`).

---

## Configuration Files

EzRTP now splits configuration by concern.

| File | Scope | Example Keys |
|---|---|---|
| `config.yml` | Core plugin/global options | `message-prefix`, `language`, `enable-bstats`, `worldguard.region-command.*` |
| `rtp.yml` | RTP behavior and safety | `search-pattern`, `radius.*`, `countdown.*`, `unsafe-blocks`, `biomes.*`, `chunky-integration.*` |
| `limits.yml` | Cooldowns/usage/cost profiles | `rtp-limits.default`, `rtp-limits.worlds`, `allow-gui-during-cooldown` |
| `storage.yml` | Limits storage backend | `rtp-limits.storage`, `rtp-limits.mysql.*` |
| `gui.yml` | GUI layout and destinations | `enabled`, `rows`, `worlds.*.icon`, `disable-cache-filtering`, `rare_biomes.*` |
| `queue.yml` | Queue throttling | `enabled`, `max-size`, `start-delay-ticks`, `interval-ticks` |
| `network.yml` | Proxy/server selector | `enabled`, `lobby`, `servers.<name>.*` |
| `force-rtp.yml` | `/forcertp` behavior | `default-world`, `bypass.cooldown`, `bypass.permission`, `bypass.safety` |
| `performance.yml` | Optional perf monitoring | `performance.monitoring.enabled`, `warnings.*`, `metrics.*`, `percentiles.*` |
| `unsafe-location-monitoring.yml` | Optional unsafe tracking | `unsafe-location-monitoring.monitoring.enabled`, `logging.*`, `metrics.*` |
| `messages/en.yml` | User-facing text templates | `teleport-*`, `queue-*`, `forcertp-*`, `heatmap-*`, `fake-*`, `stats-*` |

### Current Core Defaults (selected)

```yaml
# config.yml
message-prefix: "&7[&bEzRTP&7] &r"
language: en
enable-bstats: true
worldguard:
  region-command:
    enabled: false
    autocomplete: false
```

```yaml
# rtp.yml
search-pattern: random
max-attempts: 16
countdown-seconds: 5
safety:
  water:
    reject-surface: false
chunk-loading:
  only-generated-chunks: false
heatmap:
  enabled: false
biomes:
  enabled: true
  pre-cache:
    enabled: false
  rare-biome-optimization:
    enabled: false
chunky-integration:
  enabled: false
```

```yaml
# limits.yml
rtp-limits:
  default:
    cooldown-seconds: 300
    daily-limit: 10
    weekly-limit: 50
  bypass-permissions:
    - ezrtp.bypass.cooldown
    - ezrtp.bypass.limit
  allow-gui-during-cooldown: true
```

```yaml
# storage.yml
rtp-limits:
  storage: yaml # yaml or mysql
```

---

## Requirements

- Java 17 or newer.
- Bukkit, Paper, Purpur, Spigot, or Folia 1.7+.
- Paper: install both `EzRTP-<version>.jar` and `ezrtp-paper-<version>.jar`.
- Optional: Vault/EzEconomy for pricing.
- Optional: WorldGuard/GriefPrevention for claim-aware behavior.
- Optional: Chunky for pre-generation workflows (recommended on Spigot).

## Support

- Discord: https://discord.gg/yWP95XfmBS
- Project and releases: https://github.com/ez-plugins/EzRTP

[![Try Other EzPlugins](https://i.ibb.co/PzfjNjh0/ezplugins-try-other-plugins.png)](https://modrinth.com/collection/Q98Ov6dA)
