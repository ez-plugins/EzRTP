---
title: Operations & Troubleshooting
nav_order: 6
---

# Operations, Tuning, and Troubleshooting

## Runtime behavior notes

- Cooldown and usage tracking are applied after successful RTPs.
- GUI-enabled servers can route `/rtp` into destination selection before teleport.
- Cache fallback can recover failed searches when enabled and data exists.
- Admin and bypass permissions can skip cooldown/limit checks.

## Recommended profiles

### Low-memory SMP

- Keep conservative `max-attempts`.
- Enable `chunk-loading` throttles.
- Use queue mode if traffic spikes.
- Leave heavy rare-biome background scans disabled.

### Biome exploration server

- Enable biome pre-cache.
- Enable rare-biome optimization.
- Tune cache sizes upward gradually while monitoring memory and TPS.

### Network/lobby server

- Enable GUI + network entries.
- Use permission-gated destinations.
- Verify proxy registration names match `bungee-server` values.

## Troubleshooting

### No safe location found

- Increase `max-attempts`.
- Adjust radius/center.
- Review `unsafe-blocks`.
- Enable fallback to cache.

### Biome RTP fails frequently

- Enable biome pre-cache.
- Enable rare-biome optimization.
- Increase biome attempt/safeguard budgets.

### RTP causes lag

Generating new terrain is the most expensive part of RTP, especially on Spigot
and Bukkit, where chunks load on the main thread.

- Pregenerate the RTP area (for example with [Chunky](integrations/chunky)).
- Then set `chunk-loading.only-generated-chunks: true` so RTP never generates terrain.
- On Paper, install the `ezrtp-paper` module so chunks load asynchronously.
- Enable queue mode.
- Lower `chunk-loading.legacy-throttle.max-chunks-per-tick` or raise `interval-ticks`.

### Searches fail or time out

Every search stops after 60 seconds or 32 chunk loads (rare biomes: 8 seconds
and 16 loads). Time spent waiting behind other searches counts too.

- Pregenerate the RTP area.
- With `only-generated-chunks: true`, check that pregeneration covers `radius.max`.
- Raise `max-total-time-ms` or `max-chunk-loads` under
  `biomes.biome-filtering.performance-budget`, or set `-1` for no limit.

### Players land on water

- Set `safety.water.reject-surface: true` in `rtp.yml`.

### GUI shows no options

- Verify entry permissions.
- Check cache filtering settings.
- Validate world names in each GUI entry.

### Network entries show offline

- Validate host/port and ping timeout.
- Confirm proxy-side server naming.
- Confirm plugin messaging path and network mode settings.
