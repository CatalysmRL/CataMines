# Targeters

Who or where an action applies to. Without a targeter, it's `@trigger`.

## Players

| Targeter | |
|---|---|
| `@trigger` | The player who caused it: who broke the block, entered the mine, ... |
| `@killer` | In `on-kill` and `on-death`: the player who killed. Nobody if it wasn't a player |
| `@playersInMine` | Players inside the mine (not those standing on top of it) |
| `@playersMining` (`@miners`) | Players mining a block of the mine right now, wherever they stand. Good in `on-timer` to do something while they mine |
| `@playersNearMine` (`@pnm`) | Players in the mine or within `d` (`distance`) blocks of it, default 10. "Of it" means of the box around each region: for a round or uneven region, players a bit outside its corners count too. With regions far apart, players near any of them count |
| `@playersInRadius` (`@pir`) | Players within `r` (`radius`) blocks of where it happened (the broken block, otherwise the mine's middle), default 10 |
| `@playersInRegion` (`@pinr`) | Players inside these [regions](../mines.md#regions) of the mine: `r` (`region`), several in quotes |
| `@nearestPlayer` (`@nearest`) | The player closest to where it happened, within `r` (`radius`) blocks, default 100 |
| `@randomPlayer` (`@rp`) | `amount` (`a`) random players, default 1: `from=near` (default: in or within `d` blocks of the mine, default 10), `mine`, `world` or `server` |
| `@world` | Players in the same world as the mine |
| `@server` (`@everyone`, `@all`) | Everyone online |

```yaml
on-reset:
  - message{m="<gold><mine.display-name> <gray>has been reset!"} @playersNearMine{d=20}
```

!!! note "Triggers without a player"
    `on-reset`, `on-warning` and `on-timer` have no player. There, `@trigger` runs the action once without one:
    console commands work, but messages go nowhere. Use `@playersNearMine` or `@playersInMine` to reach players.

## Places

These pick places instead of players. Particles, sounds, drops, lightning and console commands work there; actions
for players (messages, money, potions, ...) skip places.

| Targeter | |
|---|---|
| `@origin` (`@block`) | Where it happened: the broken or placed block, the player for `on-enter`/`on-leave`, otherwise the mine's middle |
| `@mineCenter` (`@center`) | The middle of the mine |
| `@randomInMine` (`@rim`) | `amount` (`a`) random blocks in the mine, default 1, at most 200; `air=true` only picks mined-out ones |
| `@blocksNear` (`@bnear`) | Blocks of these types (`b`, like `diamond_ore` or a block tag) in the mine within `r` (`radius`) blocks of where it happened, nearest first. Radius 1 to 16, default 5; `amount` (`a`) at most 200 |
| `@blocksInMine` (`@binmine`) | Blocks of these types (`b`) anywhere in the mine, in random order; `region` (`r`): only in these regions; `amount` (`a`) at most 200 (default). Looks through the whole mine, so use it on a timer of a few seconds, not on every break. With [`rule`](actions.md) each block runs a rule from where it is: see [Spreading infection](examples.md#spreading-infection) |
| `@adjacent` (`@touching`) | The blocks touching where it happened, in random order: its 6 sides, or all 26 with `corners=true`. Only blocks in the mine, and by default only solid ones: `b` picks only these types, `air=true` only empty ones. `amount` (`a`) |
| `@vein` | The connected blocks of the same type as the block where it happened, nearest first, without that block itself. `amount` (`a`): default 64, at most 200; `corners=false`: only blocks touching with a side; `b`: only for these types, each its own vein (a tag like `#minecraft:diamond_ores` joins an ore and its deepslate form) |
| `@randomNear` (`@rnear`) | `amount` (`a`) random places within `r` (`radius`) blocks of the origin, defaults 1 and 5 |
| `@ring` | `amount` (`a`) places in a flat circle of radius `r` (`radius`) around the origin, defaults 12 and 3 |
| `@sphere` | `amount` (`a`) places spread evenly on a ball of radius `r` around the origin, defaults 40 and 2 |
| `@line` | `amount` (`a`) places in a line from the origin to the trigger player's eyes (`to=center`: to the mine's middle), default 20 |
| `@spiral` (`@helix`) | `amount` (`a`) places winding up around the origin: `r` (radius, default 1), `height` (default 2), `turns` (default 2); default 40 places |
| `@regionCenter` | The middle of these regions: `r` (`region`) |

```yaml
on-break:
  - if: [ "chance{c=1}" ]
    do:
      - particle{p=totem_of_undying, amount=40, spread=0.5} @origin
      - sound{s=entity.player.levelup} @origin
      - particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
      - particle{p=end_rod, amount=1, spread=0} @spiral{r=1, height=3, amount=60}
      - particle{p=electric_spark, amount=1, spread=0} @line
```
