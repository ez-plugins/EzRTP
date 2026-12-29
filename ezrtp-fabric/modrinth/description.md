## Singleplayer mod (Fabric and Forge)

Want a fresh start, new terrain or a particular biome without walking for an hour?
Type `/rtp` and you are there.

The files tagged Fabric and Forge are EzRTP Singleplayer, a random teleport mod for your own worlds. It works with cheats
turned off, so you don't have to change your world's settings to use it.

The mod is separate from the plugin: it has no GUI menu, economy costs or claim protection,
and its settings are its own.

### Features

- **Safe landings.** No lava, water, fire, cactus, powder snow or treetops, and never on
  top of the Nether roof or over the End void.
- **All three dimensions**, each with its own radius.
- **Biome teleport.** `/rtp biome minecraft:cherry_grove` or `/rtp biome #minecraft:is_forest`.
- **A way home.** `/rtp back` returns you to where you left from.
- **Fair by default.** A short countdown and a cooldown, both adjustable or switched off.
- **Trails.** A particle spiral while you wait and a ring where you land.
- **Optional hotkey.** Bind "Random teleport" under Options, Controls.
- **No new content.** The mod adds no blocks or items, so you can remove it at any time.

### Commands

| Command | What it does |
| --- | --- |
| `/rtp` | Teleport to a random safe spot |
| `/rtp biome <biome>` | Teleport into a biome or biome tag |
| `/rtp back` | Return to where you were |
| `/rtp cancel` | Stop a teleport that is still pending |
| `/rtp reload` | Re-read the config file |

### Settings

Edit `config/ezrtp.json`, then run `/rtp reload`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `countdownSeconds` | 3 | Time to stand still before teleporting; 0 disables it |
| `cooldownSeconds` | 30 | Wait between teleports; 0 disables it |
| `maxAttempts` | 32 | Spots tried before giving up |
| `searchTimeoutSeconds` | 30 | Longest a search may run |
| `rejectLeaves` | true | Never land on leaves |
| `unsafeBlocks` | list | Blocks you will never land on or in |
| `trails` | see file | `loading` and `landing`: `enabled`, `particle`, size |
| `dimensions` | see file | `center` (`world_spawn`, `origin` or `player`), `minRadius`, `maxRadius` |

Default distances are 500 to 5000 blocks in the Overworld, 100 to 1000 in the Nether and
1000 to 3000 in the End.

### Good to know

- Biome teleport only looks inside your radius. If the biome is rare, raise `maxRadius`.
- Cave biomes can't be targeted, and ocean biomes usually have no dry place to stand.
- The cooldown and `/rtp back` reset when you close the world.
- The mod has no permissions: in a LAN world, every player can use `/rtp`.

### Requirements

Minecraft 26.4 or 26.4.1 and Java 25, with either Fabric Loader and Fabric API, or Forge. One
jar serves both loaders.

Running a server? The mod adds no command there. Use the plugin files, for Bukkit, Paper,
Spigot, Purpur and Folia.
