# Publishing on Modrinth

The mods are published on the plugin's page,
[ezplugins-ezrtp](https://modrinth.com/plugin/ezplugins-ezrtp). Add
[description.md](description.md) to that page's description, so visitors can tell the plugin
and the mod apart.

| Field | Fabric | Forge |
| --- | --- | --- |
| Version number | `1.0.0+fabric` | `1.0.0+forge` |
| Loader | Fabric | Forge |
| Game version | 26.4.1 | 26.4.1 |
| Required dependency | Fabric API | none |
| Featured | no | no |

Forge versions are uploaded by the Forge Release workflow. Upload Fabric versions by hand,
using the matching section of [CHANGELOG.md](../CHANGELOG.md) as the notes.

Never tag a mod file with a plugin loader (Bukkit, Folia, Paper, Purpur or Spigot). The
plugin's update checker would then offer the mod to server owners as a plugin update.
