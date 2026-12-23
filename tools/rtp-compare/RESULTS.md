# RTP benchmark results and EzRTP optimization notes

## Current build (the chart in the listings)

EzRTP 3.7.0 with `ezrtp-paper`, built before the version number was raised from
3.6.1. Paper 1.21.11 build 133, seed `12345`, fresh world per run. The three 10-player
runs for LeafRTP, BetterRTP and EzRTP with `size: auto` were repeated because the
machine stalled during the first attempt. Every teleport time is in
[results/](results/); [README.md](README.md) says how to reproduce them.

![RTP speed compared with other plugins](../../docs/images/rtp-benchmark.png)

One player, 20 teleports (ms):

| Plugin                  | Success | Median | p90  | Max  |
|-------------------------|---------|--------|------|------|
| EzRTP, default          | 20/20   | 61     | 91   | 125  |
| EzRTP, pool `size: auto`| 20/20   | 63     | 96   | 103  |
| LeafRTP                 | 20/20   | 122    | 152  | 214  |
| BetterRTP               | 20/20   | 652    | 942  | 1319 |
| EzRTP, pool off         | 20/20   | 682    | 803  | 1022 |
| Simple RTP              | 20/20   | 2445   | 2845 | 3609 |

Ten players at once, 80 teleports (ms, successful teleports only):

| Plugin                  | Success | Median | p90   | Max   |
|-------------------------|---------|--------|-------|-------|
| EzRTP, pool `size: auto`| 80/80   | 84     | 111   | 165   |
| EzRTP, default          | 80/80   | 211    | 2928  | 3540  |
| LeafRTP                 | 72/80   | 233    | 11212 | 46433 |
| BetterRTP               | 80/80   | 1675   | 6121  | 33126 |
| EzRTP, pool off         | 80/80   | 3385   | 5276  | 5985  |
| Simple RTP              | 69/80   | 16451  | 18638 | 19857 |

The default pool holds 5 destinations, so in a burst of 10 about half the players
wait for a search. `size: auto` holds 10 with 10 players online.

## Earlier runs

Kept as history of how the numbers changed. They were measured on older builds,
so do not compare them with the current results above.

### Setup

- Paper 1.21.11 build 133, seed `12345`, fresh world per plugin, one machine.
- One headless bot, 20 sequential teleports, 30 s settle time before the first.
- Radius about 500 to 2000 blocks (Simple RTP has no inner radius set).
- GUI, countdown, warmup delay and cooldown disabled.
- EzRTP 3.6.1 with `ezrtp-paper` 3.6.1. LeafRTP 3.3.3 without its GUI and
  countdown add-ons, run as `/rtp world=world`. BetterRTP 3.6.8. Simple RTP
  1.0.10.

### Results (ms from command to teleport)

| Plugin     | Success | Median | Mean | p90  | Max  | First |
|------------|---------|--------|------|------|------|-------|
| LeafRTP    | 20/20   | 122    | 128  | 170  | 233  | 233   |
| BetterRTP  | 20/20   | 445    | 591  | 755  | 3729 | 3729  |
| EzRTP      | 20/20   | 707    | 788  | 1163 | 1763 | 849   |
| Simple RTP | 20/20   | 1541   | 1630 | 2122 | 2852 | 2852  |

All four ended at about 20 TPS. Run-to-run noise is large: BetterRTP's median
was 305 ms in an earlier run and 445 ms in this one.

The test does not separate the plugins on stability: none failed a teleport.
It does not cover concurrent players, the Nether or End, biome filters, claim
plugins, Spigot or Folia.

### Destination pool (item 1 below, now built)

Same setup, both runs on the build that adds `chunk-loading.destination-pool`
(off by default). Times in ms.

| EzRTP    | Success | Median | Mean | p90 | Max  | First |
|----------|---------|--------|------|-----|------|-------|
| Pool off | 20/20   | 583    | 591  | 764 | 1506 | 1506  |
| Pool on  | 20/20   | 58     | 57   | 79  | 110  | 110   |

This is the best case: one player teleporting every few seconds, so the pool of
5 never ran dry. When more players teleport at once than the pool holds, the
rest search as before. Concurrent players and Folia are not tested.

### Burst test: 10 players at once

`burst.js`: 10 bots send `/rtp` at the same moment, 8 rounds (80 teleports),
15 s idle before each round. EzRTP only. "Auto, 1 per player" is `size: auto`
with `players-per-extra: 1`, which gives 12 destinations here. Default `auto`
gives 3.

4 GB heap:

| Pool               | Success | Median | p90  | Max  |
|--------------------|---------|--------|------|------|
| Off                | 80/80   | 4763   | 5814 | 6072 |
| Fixed 5            | 80/80   | 126    | 3079 | 3656 |
| Auto (default)     | 80/80   | 3419   | 5231 | 6067 |
| Auto, 1 per player | 80/80   | 96     | 170  | 314  |

2 GB heap:

| Pool               | Success | Median | p90  | Max  |
|--------------------|---------|--------|------|------|
| Off                | 70/80   | 5138   | 6215 | 6671 |
| Fixed 5            | 80/80   | 122    | 3275 | 4687 |
| Auto (default)     | 66/80   | 3003   | 4308 | 4900 |
| Auto, 1 per player | 70/80   | 111    | 1164 | 3135 |

- A burst is served well only when the pool is at least as large as the burst.
  The `auto` defaults in the tables above (`min: 2`, `players-per-extra: 10`)
  were too small. They are now `min: 5` and `players-per-extra: 2`, which in a
  rerun with 4 GB gave 80/80, median 100, p90 155 and max 269.
- With 2 GB, EzRTP's low-memory guard reduced attempts, used cache-only mode or
  cancelled teleports, including with the pool off. It counts memory that the
  garbage collector has not reclaimed yet as used. This is worth fixing
  separately.
- One run per setting. MSPT stayed low on average in every run.

#### 2 GB after the memory check fix

The checks now count the eden space as available (`HeapHeadroom`).

| Pool             | Success | Median | p90  | Max  |
|------------------|---------|--------|------|------|
| Off              | 80/80   | 4212   | 5017 | 5518 |
| Auto (5, +1 per 2) | 70/80 | 80     | 203  | 303  |

With the pool on, one whole round was still cancelled at 44 MB available, so
the heap outside eden was nearly full at that moment. This run does not show
whether that was live data, such as the chunks the pool holds, or garbage in
the old generation. There was no `OutOfMemoryError`.

Follow-up, same 2 GB setup, two runs each, alternating:

| `keep-chunks-loaded` | Success      | Median   | p90       | Max       |
|----------------------|--------------|----------|-----------|-----------|
| `true`               | 80/80, 80/80 | 105, 105 | 147, 303  | 173, 652  |
| `false`              | 80/80, 80/80 | 834, 946 | 1339, 1887 | 1480, 1931 |

The cancelled round did not recur, so kept chunks are not shown to cause it: it
happened in one of three runs with them. Turning them off makes teleports
roughly eight to nine times slower at the median, so the default stays `true`.
GC logging was not captured in these runs.

#### Cause and fix

A reproduction with GC logging showed the heap filling with garbage within a
second, then a full collection taking it from 2048 MB to 585 MB. EzRTP read the
heap just before that collection, saw 53 MB available and cancelled the round.
`HeapHeadroom` now also considers the lowest heap use left after collections in
the last 60 seconds.

After the fix, pool `size: auto`:

| Runs        | Success | Median     | p90          | Full collections per run |
|-------------|---------|------------|--------------|--------------------------|
| 2 GB, 3x    | 240/240 | 89 to 107  | 154 to 175   | 2                        |
| 1.5 GB, 2x  | 160/160 | 116, 118   | 377, 4391    | 6                        |
| 2 GB, off   | 80/80   | 5024       | 6398         | 0                        |

No teleport was cancelled. The pool still adds memory pressure: full
collections (about 0.3 s pauses) occurred only with it on.

### All plugins rerun, one player and ten players

Same server, seed and settings as above, fresh world per run, 30 s settle time
for the single-player runs, 4 GB heap for the ten-player runs. EzRTP is the
3.6.1 build with the cached-location, teleport cleanup, world height and eden
lookup changes. "Pool on" is `size: auto` with default values.

One player, 20 teleports (ms):

| Plugin          | Success | Median | p90  | Max  |
|-----------------|---------|--------|------|------|
| EzRTP, pool on  | 20/20   | 63     | 85   | 110  |
| LeafRTP         | 20/20   | 114    | 171  | 188  |
| BetterRTP       | 20/20   | 227    | 638  | 796  |
| EzRTP, pool off | 20/20   | 671    | 801  | 1434 |
| Simple RTP      | 20/20   | 1818   | 2277 | 2552 |

Ten players at once, 8 rounds (ms, successful teleports only):

| Plugin          | Success | Median | p90   | Max   |
|-----------------|---------|--------|-------|-------|
| EzRTP, pool on  | 80/80   | 97     | 255   | 534   |
| LeafRTP         | 70/80   | 254    | 19668 | 39000 |
| BetterRTP       | 80/80   | 1167   | 1879  | 2226  |
| EzRTP, pool off | 80/80   | 4964   | 6197  | 6468  |
| Simple RTP      | 62/80   | 16856  | 18932 | 20128 |

LeafRTP and Simple RTP were run a second time with player messages captured:

| Plugin     | Success | Median | p90   | Max   |
|------------|---------|--------|-------|-------|
| LeafRTP    | 67/80   | 263    | 19091 | 47632 |
| Simple RTP | 36/80   | 19298  | 20254 | 24258 |

Every failure in the second run matched a "could not find a safe location"
message from the plugin. The failure count varies a lot between runs.

Reading these numbers:

- The other plugins run with their default search settings (only GUI, countdown,
  delay and cooldown are off). Tuning them may change the results.
- EzRTP's `auto` defaults were chosen using this same ten-player test. With ten
  players online the pool holds ten destinations, exactly one burst.
- Differences of the size seen between earlier runs (BetterRTP's single-player
  median was 445 ms before and 227 ms now) are noise.

## Optimizations, in order of expected value

These come from reading the code. Items 1 and 2 have been measured.

1. **Done: keep a pool of ready destinations for plain `/rtp`.** The location cache
   is only used and refilled when biome filters are set
   (`LocationFinder.findSafeLocationAsync`,
   `TeleportResultHandler.triggerCacheWarmup`), so an ordinary teleport
   searches and loads chunks while the player waits. Fill a small per-world
   pool in the background, hold chunk tickets for those entries, revalidate on
   use, and pause refilling when MSPT or free memory is poor. LeafRTP keeps
   cached locations, which is the likely reason for its lead.
2. **Use Paper async chunk loading by default.** Installing `ezrtp-paper` took
   the median from 961 to 661 ms and TPS from about 18.7 to 20 (earlier run,
   1.5 s settle time). Bundle it in the main jar or select it automatically.
3. **Done: never revalidate a cached location in an unloaded chunk.**
   `findSafeLocationAsync` calls `validator.isSafe` on the cached location,
   which reads blocks. On an unloaded chunk that loads it synchronously. Load
   the chunk asynchronously first. This matters more once item 1 exists.
4. **Time each search phase** (candidate pick, chunk load, validation, claim
   check, teleport) before tuning further, using the existing `Measurements`
   class.
5. **Extend this benchmark** with several concurrent bots, MSPT sampling,
   failure rate, Nether and biome-filter scenarios, and repeated runs.
