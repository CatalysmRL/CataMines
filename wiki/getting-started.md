# Getting started

## Installing

1. Install [WorldEdit](https://enginehub.org/worldedit) or
   [FastAsyncWorldEdit](https://modrinth.com/plugin/fastasyncworldedit). With FastAsyncWorldEdit, mines reset in the
   background without lagging the server.
2. Put the CataMines jar into your `plugins` folder and restart the server.

CataMines creates `plugins/CataMines/` with:

| File or folder | What's in it |
|---|---|
| `config.yml` | The language and defaults for all mines, see [Settings](settings.md#configyml) |
| `mines/` | One file per mine, see [Mine files](mines.md) |
| `lang/` | All texts, see [Messages and languages](messages.md) |
| `items.yml` | Saved items, see [Item library](drops.md#item-library) |
| `rules.yml` | Shared rules, see [Rule library](rules/rule-library.md) |
| `drop-tables.yml` | Shared drop lists, see [Drop tables](drops.md#drop-tables) |
| `holograms.yml` | How holograms look by default, and presets to pick from, see [Holograms](mines.md#presets-and-defaults) |
| `schematics/` | Schematics for mines |
| `data/` | What CataMines keeps track of by itself: mined blocks per player (`stats.yml`), tries for drops with `pity` (`pity.yml`), [variables](rules/variables.md) (`variables.yml`) and the state of each mine. Don't edit it |

By default only operators can use CataMines. To let others build mines, see
[Commands and permissions](commands.md#permissions).

## Your first mine

1. **Select the area** with the WorldEdit wand (`//wand`), like any WorldEdit selection.
2. **Create the mine:** `/cm create gold`
3. **Add blocks** with their weights (how common each is): `/cm set gold stone 70`, `/cm set gold gold_ore 30`
4. **Fill it:** `/cm reset gold`
5. **Make it reset by itself:** on a timer with `/cm timer gold 10m`, and/or when it's mostly mined out with
   `/cm remaining gold 20%` (at 20% of the blocks left; `0` resets once it's fully mined).

That's a working mine. Players inside it are moved on top of it when it resets.

!!! tip "WorldGuard"
    If WorldGuard protects your world, players can't mine yet. Once the mine is ready, `/cm worldguard gold` creates
    a WorldGuard region for it that lets them. See [WorldGuard](integrations.md#worldguard-and-other-protection).

!!! tip "Weights, not percents"
    `stone 70` and `gold_ore 30` means 70 out of 100 blocks are stone. `7` and `3` would be the same, so the numbers
    don't need to add up to 100.

## The same in the menus

Open `/cm gui` and click your mine:

| Button | |
|---|---|
| **Blocks** | The mine's variants, their steps and block lists. Add a block by clicking it in your inventory. |
| **Regions** | Add, move or remove the mine's areas. |
| **Reset conditions** | The timer and the percentage of blocks left. |
| **Settings** | Warnings, the countdown, the reset message, who can mine, where drops go and more. **More settings** in there has your own texts, the drop multiplier and the glow settings. In there too: the mine's [holograms](mines.md#holograms). |
| **Rules** | Rewards and effects, see [How rules work](rules/index.md). |
| **Drops of every block** | [Drops](drops.md#drops-for-the-whole-mine) every block of the mine has, on top of its own. |
| **Block settings** | Drops, rules and more for [blocks that aren't in a block list](blocks.md#blocks-from-patterns-schematics-and-rules): from patterns, schematics or rules. |
| **Name**, **Icon** | How the mine is shown in messages and menus. |
| **Reset mine**, **Teleport to mine**, **Delete** | The same as the commands. |

Every menu has the same bar at the bottom: back on the left, close in the middle with the page arrows next to it,
the chance or weight of what you have open and its **Rules** book on the left, its icon and how entries are picked
on the right, and **Add** in the bottom right corner. In lists, the right end of the row above the bar holds the
settings of what the list belongs to, like a step's region or a block's hardness, with help last.

Every item lists its clicks at the bottom. The same keys work in all lists:

| Key | |
|---|---|
| Left / right click | Open it, or switch the setting. |
| Shift click | Change a number up or down, or move an entry up or down. |
| Number key (`1`-`9`) | Type a number in chat. |
| Swap hands (`F`) | The rules of a step, block or drop. |
| Drop (`Q`) | Delete it. |

Every change in the menus can be undone with `/cm undo`.

## Next steps

- See the main features in action, step by step: [Quick tour](tour.md)
- Announce resets: switch on warnings, the countdown or the reset message in the mine's [settings](settings.md).
- Give rewards for mining: [Examples](rules/examples.md)
- Change what blocks drop: [Drops and items](drops.md)
- Several outcomes per reset, like a rare jackpot: [Mine files](mines.md#how-a-mine-is-built)
- Use another language or change the texts: [Messages and languages](messages.md)
