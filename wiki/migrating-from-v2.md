# Migrating from CataMines 2

Your mines are converted automatically. Replace the old jar with the new one and start the server.

!!! warning "Back up first"
    The original mine files are kept, but test the update on a copy of your server first, especially on a big one.
    CataMines 3 needs Paper (or a fork) 1.21 or newer and Java 21.

## What happens

When the mines load, every mine file of CataMines 2 is converted to the new format. The original goes to
`plugins/CataMines/mines/v2-backup/`. A CataMines 2 mine file added to `mines/` later is converted by `/cm reload`.

A mine name with characters that aren't allowed anymore (like spaces) gets `_` instead: `Gold Mine` becomes
`Gold_Mine`.

Anything that doesn't carry over exactly is listed in the console for that mine. Read it once after the first
start.

## What carries over

| CataMines 2 | CataMines 3 |
|---|---|
| Region | A cuboid region `main` |
| Composition | Variant `main` with one block list; the chances become the blocks' weights. Blocks with chance 0 are left out. |
| Replace mode | The step only refills mined-out blocks (`replace: air`) |
| Loot tables | Custom [drops](drops.md) of the block with chance, amount and Fortune. "Add loot table" keeps the vanilla drops. Items with a name, lore or enchantments are saved in the [item library](drops.md#item-library). |
| Reset mode, delay, percentage | The reset timer and/or the percentage of blocks left (0% becomes 0.1%) |
| Stopped mines | No reset conditions: they only reset by command |
| Teleport players, reset location | Where players inside go on a reset: on top, or to the location |
| Warnings, warn seconds, warn distance | Warnings, warning times, reset message and message distance in the [settings](settings.md) |
| Warn global | A very large message distance (everyone in the mine's world) |
| Hotbar | The countdown in the action bar |
| Own messages | Own warning, reset and countdown texts. `%mine%`, `%cm%`, `%seconds%`, `%remainingblocksper%` and `/n` become `<mine>`, `<prefix>`, `<time>`, `<mine.remaining-percent>` and `<newline>`. |
| Minimum Efficiency level | A break requirement: `enchant{e=efficiency, min=N}` |

## What doesn't

- The mine's own teleport location: `/cm teleport` goes to the top of the mine.
- The old `config.yml` and language files. Set the language and defaults in the new
  [config.yml](settings.md#configyml), and change texts in the new [language files](messages.md).

## After converting

- Check `/cm list`: mines with problems are marked, and `/cm info <mine>` lists them.
- Look at a mine in `/cm gui` to see the new options: variants, rules, drops, block health.
