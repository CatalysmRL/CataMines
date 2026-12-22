# FAQ

## Does it work on Spigot?

No, CataMines 3 needs Paper 1.21 or newer, or a fork of Paper like Purpur, Pufferfish or Leaf. CataMines 2 is still
available for Spigot on [SpigotMC](https://www.spigotmc.org/resources/96457).

## My mine says it's suspended

A mine with problems in its file (a typo in a rule, a block that doesn't exist, a missing region) doesn't reset, and
players can't mine or build in it until they're fixed, so nobody gets the wrong drops. Creative mode and players with
`catamines-admin.bypass` still can. `/cm info <mine>` lists the problems with where they are. Fix the file and run
`/cm reload <mine>`.

## Resets lag my server

Install [FastAsyncWorldEdit](https://modrinth.com/plugin/fastasyncworldedit): mines then reset in the background.
Without it, resets are spread over several ticks; lower `reset-ms-per-tick` in `config.yml` for smoother resets of
big mines.

## My mine doesn't reset by itself

It needs a timer or an amount of blocks left: `/cm timer <mine> 10m`, `/cm remaining <mine> 20%`, or
`/cm remaining <mine> 0` to reset once it's fully mined. The **Reset conditions** menu sets them too. A suspended
mine (see above) doesn't reset either. `/cm info <mine>` shows both.

## Players get stuck in the mine after a reset

They're moved on top of the mine by default. If you set `reset-teleport: none`, they stay where they are. With
`location`, they go to `reset-teleport-location`. See [Settings](settings.md#players-and-drops).

## Can players farm rewards by placing and breaking blocks?

No. Blocks players place inside a mine give no rewards, rules or custom drops when broken, until the next reset.
To let placed blocks count like mine blocks, set `track-placed-blocks: false` in `config.yml`.

## My rule doesn't do anything

- Check `/cm info <mine>` for problems.
- `on-reset`, `on-warning` and `on-timer` have no player, so `@trigger` reaches nobody with a message. Use
  `@playersNearMine`.
- Rules on a variant only run while it's the mine's current variant.
- A `final: true` rule before it may have stopped it.
- Blocks players placed don't run rules.

## Can I edit mine files by hand?

Yes. Run `/cm reload <mine>` afterwards. Mistakes are listed with their place in the file. When CataMines saves the
mine (after a change in the menus or by command), the file is written anew and comments are lost.

## Can a builder manage only one mine?

Yes. Give the per-mine permissions, like `catamines.set.gold`, `catamines.reset.gold` and `catamines.gui`. See
[Commands and permissions](commands.md#permissions).

## How do I undo a mistake?

`/cm undo`. It works for changes from commands and the menus, including deleting a mine.

## What does CataMines send to bStats?

Anonymous numbers for the [public statistics](https://bstats.org/plugin/bukkit/CataMines/12889): how many mines, which
features and plugins are used (like "Rules" or "WorldGuard"), the `language` setting, and whether the mines came
from CataMines 2. No mine names, blocks or other details of your mines. Turn it off for all plugins in
`plugins/bStats/config.yml`.

## I found a bug

Report it on [GitHub](https://github.com/CatalysmRL/CataMines/issues). Run `/cm version`, click the last line to
copy the versions, and paste them into the report, with what you did and what happened (and errors from the console,
if any).
