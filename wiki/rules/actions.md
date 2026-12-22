# Actions

What a rule does. Each action runs once per [target](targeters.md). Other names that work the same are in brackets,
both for actions and their arguments.

## Messages

| Action | Arguments |
|---|---|
| `message` (`msg`) | `m` (`msg`, `message`, `text`): the text |
| `actionbar` | `m` (`msg`, `message`, `text`): the text above the hotbar |
| `popup` | `m` (`msg`, `message`, `text`): a text that floats up from where it happened and fades. Each target sees only their own; at a [place](targeters.md#places) everyone sees it. `duration` (`d`): default 1s; `rise`: how many blocks it goes up, default 1; `size` (`s`): default 1; `at=player`: over the player's head instead |
| `title` | `t` (`title`): the title, `s` (`subtitle`): the subtitle, `in` (`fadein`), `stay`, `out` (`fadeout`): times in ticks, default 10, 40 and 10 |
| `bossbar` | `m` (`text`): the text; `color`: pink, blue, red, green, yellow, purple or white (default); `style`: progress (default), notched_6, notched_10, notched_12 or notched_20; `duration` (`d`): default 5s; `progress`: 0 to 1 or math, default 1; `drain=true` empties it over the duration; `while=mine` keeps it while the player is in the mine, `while=10` while they are within 10 blocks of it (no duration needed). The text and progress are updated every second (`update=5t` for faster, down to `2t`, or `update=5s` for slower; faster costs a bit more per player), so placeholders like `<var.mine.jackpot>` stay current |
| `broadcast` (`bc`) | `m` (`text`): to everyone online. Runs once per target, so use it with `@trigger` (the default) |

```yaml
- message{m="<gold><trigger.name> <gray>found a diamond!"} @playersNearMine
- actionbar{m="<green>+5 coins"} @trigger
- title{t="<red>5", s="<gray>until reset", in=0, stay=25, out=5} @playersInMine
- bossbar{m="<gold>Jackpot!", color=yellow, duration=10s, drain=true} @playersNearMine
- bossbar{m="<gold>Jackpot <yellow><var.mine.jackpot> coins", progress="<mine.remaining-percent> / 100", while=mine} @trigger
```

Texts use MiniMessage (`<gold>`, `<gradient:...>`, hover and click) or `&` color codes. `<lang:key>` inserts a text
from the [language files](../messages.md), translated for each player.

## Sounds and effects

| Action | Arguments |
|---|---|
| `sound` | `s` (`sound`): the sound, like `block.note_block.pling` (resource pack sounds work), `v` (`volume`): default 1, `p` (`pitch`): 0.5 to 2, default 1 |
| `particle` | `p` (`particle`): the particle, like `flame`, `happy_villager` or `dust`; `amount` (`a`): default 10, `spread` (`s`): default 0.3, `speed`: default 0. `color=#ff8800` and `size` for `dust`, `to=` (a second color) for `dust_color_transition`, `block=` for block particles, `item=` for `item` |
| `lightning` | Only the effect, unless `damage=true` |
| `firework` | `type` (`t`): ball (default), ball_large, star, burst or creeper; `colors` (`c`): `"#ff0000,#ffd700"`; `fade`: colors it fades to; `flicker=true`, `trail=true`; `power` (`p`): 0 to 3, 0 (default) bursts right away. It can't hurt anyone unless `damage=true` |
| `explosion` (`explode`) | `power` (`p`): 0.5 to 8, default 2. Only the effect, unless `damage=true`: then it hurts and knocks back, but never breaks blocks or sets fire (it does destroy items on the ground) |

```yaml
- sound{s=entity.player.levelup, p=1.5} @trigger
- particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
- particle{p=block, block=diamond_ore, amount=30} @origin
- firework{type=star, colors="#ffd700,#ffffff", trail=true} @origin
```

At a player, sounds play only for them. At a [place](targeters.md#places), everyone nearby hears them.

## Rewards

| Action | Arguments |
|---|---|
| `money` | `amount` (`a`): `10`, `2.5`, a random amount `5-20`, math like `"<var.mine.jackpot> * 0.1"`, or negative to take money. Needs Vault and an economy plugin |
| `give` | `item` (`i`): like in `/give`, or `@name` from the [item library](../drops.md#item-library); `amount` (`a`): 1 to 6400, a random amount `1-3` (each player gets their own; `0-2` can give nothing), or math, default 1. What doesn't fit drops at the player. `table=gems` instead of `item` gives what a [drop table](../drops.md#drop-tables) rolls, `amount` times. |
| `xp` (`exp`) | `amount` (`a`): experience points, `5`, a random amount `2-6`, math, or negative to take; `levels` (`l`): whole levels, negative to take. `mending=false` keeps Mending from using it. At a [place](targeters.md#places) it drops orbs there |
| `take` (`takeitem`) | `item` (`i`), `amount` (`a`): takes these items from the player's inventory, only if they have that many. Without `[...]` only the type counts |
| `drop` | `item` (`i`), `amount` (`a`), also a random amount like `1-3`: dropped at the broken block, or at the place. `at=player` drops it at each target player's feet instead: `drop{item=diamond, at=player} @playersNearMine{d=5}` gives every player near the mine a diamond on the ground. `glow`, `beam`, `beam-style`, `name` and `owner` work like on [drops](../drops.md#rare-drop-effects): `drop{item=@key, glow=gold, beam=gold, name=true, owner=30s} @trigger`. `table=gems` instead of `item` drops what a [drop table](../drops.md#drop-tables) rolls (`amount` = how often): the table's items keep their own effects and `owner`, the action's fill in for items without: `drop{table=gems, glow=aqua} @trigger` |
| `canceldrops` | Nothing drops from the broken block: no vanilla drops and no [custom drops](../drops.md). In `on-break` |
| `command` (`cmd`) | `c` (`cmd`, `command`): the command, with or without `/`; `as=console` (default) or `as=player` |

```yaml
- money{amount=5-20} @trigger
- xp{amount=2-6} @trigger
- give{item=diamond_pickaxe[enchantments={efficiency:5}]} @trigger
- command{c="lp user <trigger.name> permission set mines.vip"}
```

!!! warning "Commands run as the console"
    Anyone who can edit rules can run any command, which is why editing rules in the menus needs
    `catamines-admin.rules`. Placeholder values from players (like names) are cleaned before they go into a
    command, see [Safe values](placeholders.md#others).

## Players

| Action | Arguments |
|---|---|
| `potion` | `effect` (`e`, `type`): like `speed`, `haste`, `night_vision`; `duration` (`d`): ticks or a time, default 10s; `level` (`l`): default 1; `particles=false` hides them; `remove=true` takes the effect away |
| `freeze` (`frost`) | Freezes them like powder snow: the frozen screen, shivering, and freeze damage once fully frozen. `amount` (`a`): how much more frozen, in ticks or a time (default 1s; fully frozen takes 7s; negative thaws). `slow`: how much slower they get the more frozen they are, in percent at full frost (100: they can't move at all). `damage`: extra damage each time once fully frozen, like `4` or a percent of their max health like `5%` (good against high health). `ramp`: added to the damage for each time they stay fully frozen, so it hurts more and more (`damage=5%, ramp=5%`: 5%, 10%, 15%, ...). Freeze damage goes through armor, but Protection and Resistance still lower it. As long as rules keep freezing them they stay frozen; after that they thaw by themselves |
| `teleport` (`tp`) | `to=origin` (where it happened), `to=center` (the mine's middle), `to=out` (out of the mine), or `x`, `y`, `z` (`~` and `~5` are relative to the player), `world` (`w`), `yaw`, `pitch` |
| `launch` (`velocity`) | `x`, `y`, `z`: added to their speed, -10 to 10; `forward` (`f`): where they look; `away`: away from the origin |
| `heal` | `amount` (`a`): health points (2 = one heart); without it, full health |
| `feed` | `amount` (`a`): food points, default 20 (full); `saturation` (`s`) |
| `damage` (`hurt`) | `amount` (`a`): default 1. Armor protects, unless `ignorearmor=true` |
| `ignite` (`burn`) | `duration` (`d`): how long they burn, default 3s |
| `extinguish` | Puts out the fire |
| `damagetool` (`tooldamage`) | `amount` (`a`): wears down the tool in their main hand, default 1. Unbreaking still counts |
| `hardness` | `h` (`hardness`): only in `on-interact` on a left click: how hard the mine's blocks are for this player (`10` takes ten times as long). It stays while they mine there, and each new click asks the rules again |
| `closeinventory` | Closes the menu or chest they have open |

```yaml
- potion{effect=haste, duration=30s, level=2} @trigger
- teleport{to=center} @trigger
- launch{y=1.5} @trigger
- damage{amount=4} @trigger
- heal @playersInMine
```

## The world

| Action | Arguments |
|---|---|
| `setblock` | `block` (`b`): a block with states, like `bedrock` or `oak_log[axis=y]`; `duration` (`d`): put back what was there after this time; `then`: with a duration, this block instead, or `then=original` for the block that was broken (its states too, not its NBT). At the [place](targeters.md#places), or for players at the origin (`at=player`: their feet) |
| `glow` | Makes the block at the place glow, seen through walls, like [glowing blocks](../blocks.md#glowing-blocks): `color` (`c`): a color like `gold` or `#55ff55`, default white; `duration` (`d`): how long, default until the block is broken or the mine resets; `for`: who sees it, `everyone`, `mine` (players in the mine) or `trigger` (only the player who caused it), default the mine's `glow-in-mine`; `range`: how close players must be (1 to 256). Use it with places, like `@blocksNear` or `@randomInMine` |
| `breakblocks` (`breakarea`) | The player who caused it breaks more blocks of the mine around the broken one, each as if they mined it (drops, rules, Fortune, blocks left). `shape` (`s`): `cube` (default), `sphere`, `layer` (the whole layer of the mine at this height), `line` (where the player looks) `mine` (the whole mine, nearest first) or `vein` (the connected blocks of the same type, at most 64 unless you set `max`; `corners=false` leaves out blocks that only touch at a corner or edge), see [Vein mining](examples.md#vein-mining); `radius` (`r`): 0 to 10, default 1 (1 = 3x3x3); `length` (`l`): for lines, 1 to 100, default 5; `chance` (`c`): each block breaks with this percent chance, default 100; `max`: at most this many blocks, default 1000; `damage-tool=true`: every block wears down the tool (default: only the first). `region`: only blocks in these regions (`region=shell` or `region="shell,casing"`); `only` and `except`: only these blocks, or all but these, like `except=beacon` or a block tag; `drops=false`: the blocks vanish, nothing drops (they still count as mined). Blocks broken this way don't run `breakblocks` again. See [Explosive pickaxes](examples.md#explosive-pickaxes) |
| `summon` (`spawn`) | `mob` (`type`): like `zombie`, or a [MythicMobs](../integrations.md#mythicmobs) mob like `mythic:SkeletonKing`; `amount` (`a`): 1 to 50; `level` (`l`): the MythicMobs level, default 1, math works; `name` (`n`): a name over its head; `id`: a name for [`mob`](conditions.md) to tell it apart in `on-kill`; `despawn`: `reset` (it goes when the mine resets) or a time like `5m`, until then it stays even with nobody near. At the place, or for players at the origin (`at=player`: at them) |
| `mythicskill` (`mmskill`) | `skill` (`s`): casts a [MythicMobs](../integrations.md#mythicmobs) skill, cast by the target player (for places: the player who caused it); `power` (`p`): default 1. Its origin and target location are the place, or for players the origin (`at=player`: them) |
| `reset` (`resetmine`) | `mine` (`m`): resets this mine, or the one named. `variant` (`v`): fills that variant instead of the rolled one (the rolled one still comes next). Once, even with several targets. A mine's own `on-reset` can't reset it again |
| `nextvariant` (`setnextvariant`) | `variant` (`v`): the mine's next reset fills this variant, whenever that is. The rolled one comes after it. `mine` (`m`): another mine. Countdowns, holograms and `<mine.next-variant>` show it right away |

```yaml
# The broken ore turns to bedrock for 10 seconds, then grows back
- setblock{block=bedrock, duration=10s, then=original} @origin
- summon{mob=silverfish, amount=3} @origin
- reset{mine=Bonus}
```

On a broken block, `setblock` changes it once it's gone. A block put back by `then` is a mine block again: mining it
runs its rules and drops, and it counts for the [blocks left](../mines.md#reset-conditions) once more, so `remaining` resets come a
little sooner (the count is right again after the next reset). `setblock` only puts back what it changed itself,
not after a reset or after someone else changed the block.

## Variables

| Action | Arguments |
|---|---|
| `setvar` | `var`, `value` (`v`): math is worked out, anything else is stored as text |
| `addvar` | `var`, `amount` (`a`): default 1, negative to subtract |
| `delvar` | `var`; `all=true` removes a player variable for every player |

See [Variables](variables.md).

## Flow

| Action | Arguments |
|---|---|
| `delay` (`wait`) | `t` (`time`, `ticks`): ticks, or a time like `2s`. The lines after it run that much later. Short form: `delay 20` |
| `cancel` (`cancelevent`) | none. The block isn't broken (`on-break`), placed (`on-place`), mined or used (`on-interact`: doors and chests stay shut): it stays, nothing drops and it doesn't count as mined. The actions before it in the rule have already run, so put it first. See [deny breaks](examples.md#deny-breaks-with-your-own-checks) |
| `rule` (`call`) | `r` (`rule`): a rule of `rules.yml`, plus its parameters; `repeat` (1 to 1000) and `every` run it several times |
| `random` | `rules` (`r`): runs one of these rules of `rules.yml`, by weight: `random{rules="treasure:10, trap:30, nothing:60"}`. See [Random rules](rule-library.md#random-rules) |
| `skript` | `function` (`f`): calls a Skript function with the player and the mine's name, then the values of `args` (`args="5, gold"`). Needs Skript 2.15 or newer |

See [Rule library and delays](rule-library.md).

!!! note "Other plugins"
    Other plugins can add their own actions, targeters and conditions. Check their pages.
