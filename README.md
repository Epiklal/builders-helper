# Builder's Helper

Builder's Helper is a Paper plugin and a server-side mod for Fabric, NeoForge and Forge. It adds slabs and stairs for every full block that has none in vanilla (wool, logs, dirt, grass, ores, glass and about 360 more), plus vertical stairs, diagonal fences, rope bridges, wall lanterns and sitting on slabs. Players don't need a mod. An optional resource pack gives the slabs and stairs real block models.

## Requirements (plugin)

For the mod see [Fabric, NeoForge and Forge](#fabric-neoforge-and-forge).

- Paper or a Paper fork (Purpur, Pufferfish). Spigot, Bukkit and Folia are not supported.
- Tested on Minecraft 1.21.11, 26.2 and 26.3. Blocks that don't exist in your version are skipped (1.21.11: 365 block types, 26.3: 375).
- Java 21 or newer.

Optional:

- ViaVersion/ViaBackwards: players on older clients see the slabs as well.
- Geyser + Floodgate: Bedrock players get the nearest vanilla slab or stair instead.

## Installation

1. Put `BuildersHelper-<version>.jar` into `plugins/` and restart the server.
2. Optional, for real models: upload `buildershelper-pack.zip` somewhere with a direct download link (for example as a GitHub release file). Enter the link as `resource-pack.url` and the SHA-1 of the zip (`sha1sum buildershelper-pack.zip`) as `resource-pack.sha1` in `plugins/BuildersHelper/config.yml`.

   Then run `/bh pack` in the console or restart. Players who decline the pack still see the slabs, drawn from small cubes.

## Fabric, NeoForge and Forge

There is one file per Minecraft version, for example `BuildersHelper-mod-<version>+mc26.4.1.jar`. That file runs on all three loaders. Put it into `mods/` on the server. Players join with a normal client and don't need the mod.

| Minecraft | Fabric | NeoForge | Forge |
|---|---|---|---|
| 26.4.1 | Loader 0.20.1 | 26.4.1.5-beta | 68.0.1 |
| 26.3 | Loader 0.20.1 | 26.3.0.119 | 66.1.13 |

These are the versions it was tested with. Fabric API is not needed. Quilt has not been tested; it loads Fabric mods. The mod needs Java 25, like Minecraft 26.3 and 26.4.1 themselves. Singleplayer has not been tested.

Differences to the plugin:

- The config file is `config/buildershelper/config.yml`, with the same keys as below.
- Permissions: `buildershelper.use` is open to everyone, all other commands need op. On Fabric, the mod asks the Fabric Permissions API when it is installed, for example together with LuckPerms. This has not been tested yet.
- ViaVersion and Geyser have not been tested with the mod.

## How players use it

| What | How |
|---|---|
| Slabs | 3 blocks in a row on the crafting table give 6 slabs |
| Stairs | 6 blocks in a stair shape give 4 stairs |
| Vertical stairs | Stairs in hand, press F to switch, or `/bh vertical` |
| Diagonal fences | Place a fence diagonally next to another one. Sneak while placing to skip it |
| Wall lanterns | Place a lantern on a wall. Sneak to always get a wall lantern |
| Sitting | Right-click a slab or stair with an empty hand, sneak to stand up |
| Rope bridge | Craft a bridge rope (lead + 2 chains), hold the deck material in your off hand, click two blocks. Sneak + scroll changes the width |

Every player can switch lanterns, fences and sitting off for themselves: `/bh lantern off`, `/bh fence off`, `/bh sit off`. All commands also work in German (`/bh laterne aus`). Messages appear in German for German clients and in English for everyone else.

## Commands and permissions

| Command | Permission | Default |
|---|---|---|
| `/bh` (also `/buildershelper`), toggles above | `buildershelper.use` | everyone |
| `/bh slab <material\|all> [amount]`, `/bh stairs ...` | `buildershelper.give` | op |
| `/bh bridge` gives the bridge rope | `buildershelper.give` | op |
| `/bh cleanup` removes leftover displays (after WorldEdit or `/fill`) | `buildershelper.admin` | op |
| `/bh pack` sends the resource pack again | `buildershelper.admin` | op |
| `/bh convert-wool` takes over real 26.3 wool/concrete slabs | `buildershelper.give` | op |

`/bauhilfe`, the original German name, works as well.

## Configuration

`plugins/BuildersHelper/config.yml`:

| Key | Default | Meaning |
|---|---|---|
| `bridge.max-parts-per-chunk` | 800 | Limit for bridge parts per chunk, 0 = no limit. A bridge 64 long and 5 wide has about 2000 parts over 4 to 6 chunks. |
| `resource-pack.url` / `sha1` / `required` | empty / empty / false | See installation |
| `hidden-bases.convert-real-blocks` | true | See below |
| `debug` | false | Console test commands, only for development |

Builder's Helper places petrified oak slabs and waxed oxidized cut copper stairs as the invisible base under its slabs and stairs; the resource pack hides these two blocks. Real ones in your world are therefore changed to oak slabs and unwaxed oxidized cut copper stairs, which look the same (fully oxidized copper doesn't change any more). If you never use the resource pack you can switch this off.

## How it works

The slab you place is a vanilla slab or stair with the right shape and collision. Builder's Helper draws the real material on top with display entities and stores which material belongs where in the chunk, so it survives restarts. Mining speed, the needed tool, drops and picking (middle click) follow the real material. Slime slabs bounce, ice slabs are slippery, soul sand and honey slabs slow you down.

Before Builder's Helper builds something itself (a bridge, a diagonal fence piece, the second half in a mixed block), it fires a test block place event, so protection plugins can deny it like a normal block.

## License

All rights reserved. You may run Builder's Helper on your servers and read the source code, but not upload it elsewhere, publish changed versions or reuse the code. Details are in [LICENSE](LICENSE). How to build it yourself is described in [BUILDING.md](BUILDING.md).
