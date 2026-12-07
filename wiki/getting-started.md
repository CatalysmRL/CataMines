# Getting started

## Installing

1. Install [WorldEdit](https://enginehub.org/worldedit) or
   [FastAsyncWorldEdit](https://modrinth.com/plugin/fastasyncworldedit). With FastAsyncWorldEdit, mines reset in the
   background without lagging the server.
2. Put the CataMines jar into your `plugins` folder and restart the server.

CataMines creates `plugins/CataMines/` with:

| File or folder | What's in it |
|---|---|
| `config.yml` | The language and defaults for all mines, see [Settings](settings.md) |
| `mines/` | One file per mine, see [Mine files](mines.md) |
| `lang/` | All texts, see [Messages and languages](messages.md) |
| `items.yml` | Saved items, see [Item library](drops.md#item-library) |
| `rules.yml` | Shared rules, see [Rule library](rules/rule-library.md) |
| `schematics/` | Schematics for mines |

## Your first mine

1. **Select the area** with the WorldEdit wand (`//wand`), like any WorldEdit selection.
2. **Create the mine:** `/cm create gold`
3. **Add blocks** with their chances: `/cm set gold stone 70`, `/cm set gold gold_ore 30`
4. **Reset it** to fill it: `/cm reset gold`
5. **Reset it on a timer:** `/cm timer gold 10m`, and/or when it's mined out: `/cm resetpercentage gold 20`

That's a working mine. Players inside it are moved on top of it when it resets.

!!! tip "Chances are weights"
    `stone 70` and `gold_ore 30` means 70 out of 100 blocks are stone. `7` and `3` would be the same. Add up to any
    number you like.

## The same in the menus

Open `/cm gui`, click your mine, and you'll find everything:

- **Blocks:** the mine's variants, their steps and block lists. Add a block by clicking it in your inventory.
- **Regions:** add, move or remove the mine's areas.
- **Reset conditions:** the timer and the percentage of blocks left.
- **Settings:** warnings, the countdown, the reset message, where drops go and more.
- **Rules:** rewards and effects, see [How rules work](rules/index.md).

The bottom of each item explains its clicks. Every change in the menus can be undone with `/cm undo`.

## Next steps

- Make the mine announce resets: switch on warnings, the countdown or the reset message in the mine's settings.
- Give rewards for mining: [Examples](rules/examples.md)
- Change what blocks drop: [Drops and items](drops.md)
- Use a different language: [Messages and languages](messages.md)
