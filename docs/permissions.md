---
title: Permissions
nav_order: 4
---

# Permissions

## Declared permissions

| Permission | Default | Description |
| :--- | :--- | :--- |
| `ezrtp.use` | `true` | Use `/rtp` |
| `ezrtp.reload` | `op` | Reload configuration with `/rtp reload` |
| `ezrtp.stats` | `op` | View RTP statistics with `/rtp stats` |
| `ezrtp.heatmap` | `op` | View/save heatmap with `/rtp heatmap` |
| `ezrtp.heatmap.fake` | `op` | Add fake heatmap points with `/rtp fake` |
| `ezrtp.heatmap.claims` | `op` (recommended) | View claim border overlays on heatmaps (`claims-overlay`) |
| `ezrtp.queue.bypass` | `op` | Skip the teleport queue |
| `ezrtp.forcertp` | `op` | Force-teleport players with `/forcertp` |
| `ezrtp.setcenter` | `op` | Set or save a named RTP center |

## Nether and End menu buttons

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

## Additional permission usage

- `queue.yml` controls the queue bypass permission path.
- `gui.yml` and `network.yml` entries can require per-option permissions.
