# Changelog (singleplayer mod)

## 1.0.0

First release: one jar for Fabric and Forge, on Minecraft 26.4 and 26.4.1. Fabric also needs
Fabric API.

- `/rtp` to a safe random spot in the Overworld, the Nether or the End.
- `/rtp biome <biome or #tag>` to land in a chosen biome.
- `/rtp back` to return, and `/rtp cancel` to stop a pending teleport.
- Animated trails while a teleport is pending and on arrival, configurable in
  `config/ezrtp.json`.
- Optional key binding, countdown, cooldown and per-dimension radius.
- Works in worlds with cheats turned off.
- On a dedicated server the mod adds no command, so the EzRTP plugin's `/rtp` is used.
