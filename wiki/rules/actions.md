# Actions

What a rule does. Each action runs once per [target](targeters.md). Aliases are in brackets.

## Messages

| Action | Arguments |
|---|---|
| `message` (`msg`) | `m` (or `msg`, `message`, `text`): the text |
| `actionbar` | `m`: the text above the hotbar |
| `title` | `t`: title, `s`: subtitle, `in`/`stay`/`out`: fade times in ticks (default 10/40/10) |

```yaml
- message{m="<gold><trigger.name> <gray>found a diamond!"} @playersNearMine
- actionbar{m="<green>+5 coins"} @trigger
- title{t="<red>5", s="<gray>until reset", in=0, stay=25, out=5} @playersInMine
```

Texts use MiniMessage (`<gold>`, `<gradient:...>`, hover and click) or `&` color codes. `<lang:key>` inserts a text
from the [language files](../messages.md), translated for each player.

## Sounds and effects

| Action | Arguments |
|---|---|
| `sound` | `s`: the sound (`block.note_block.pling`, resource pack sounds work), `v`: volume, `p`: pitch (0.5-2) |
| `particle` | `p`: the particle (`flame`, `happy_villager`, `dust`), `amount` (default 10), `spread` (default 0.3), `speed`; `color=#ff8800` and `size` for `dust`, `to=` for `dust_color_transition`, `block=` for block particles, `item=` for `item` |
| `lightning` | Only the effect, unless `damage=true` |

```yaml
- sound{s=entity.player.levelup, p=1.5} @trigger
- particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
```

At a player, sounds play only for them; at a [place](targeters.md#places), everyone nearby hears it.

## Rewards

| Action | Arguments |
|---|---|
| `money` | `amount` (or `a`): `10`, `2.5`, a random amount `5-20`, or negative to take money. Needs Vault and an economy plugin |
| `give` | `item` (like in `/give`, or `@name` from the [item library](../drops.md#item-library)), `amount` |
| `drop` | `item`, `amount`: dropped at the block, or at the place |
| `canceldrops` | No vanilla drops for this block |
| `command` (`cmd`) | `c` (or `cmd`, `command`): the command (with or without `/`), `as=console` (default) or `as=player` |

```yaml
- money{amount=5-20} @trigger
- give{item=diamond_pickaxe[enchantments={efficiency:5}]} @trigger
- command{c="lp user <trigger.name> permission set mines.vip"}
```

## Players

| Action | Arguments |
|---|---|
| `potion` | `effect` (`speed`, `haste`, `night_vision`, ...), `duration` (ticks or a time, default 10s), `level` (default 1), `particles=false`; `remove=true` takes the effect away |
| `teleport` (`tp`) | `to=origin` (where it happened), `to=center` (the mine's middle), `to=out` (out of the mine), or `x`, `y`, `z` (`~` and `~5` are relative), `world`, `yaw`, `pitch` |
| `launch` (`velocity`) | `x`, `y`, `z` (added to their speed, -10 to 10), `forward` (where they look), `away` (away from the origin) |

```yaml
- potion{effect=haste, duration=30s, level=2} @trigger
- launch{y=1.5} @trigger
```

## Variables

| Action | Arguments |
|---|---|
| `setvar` | `var`, `value`: math is worked out, anything else is stored as text |
| `addvar` | `var`, `amount` (default 1, negative to subtract) |
| `delvar` | `var`; `all=true` removes a player variable for every player |

See [Variables](variables.md).

## Flow

| Action | Arguments |
|---|---|
| `delay` (`wait`) | `t`: ticks or a time like `2s`. The lines after it run that much later. Short form: `delay 20` |
| `rule` (`call`) | `r`: a rule of `rules.yml` with its parameters; `repeat` (1-1000) and `every` run it several times |
| `skript` | `function` (or `f`): calls a Skript function with the player and the mine's name, then the values of `args` (`args="5, gold"`). Needs Skript 2.15+ |

See [Rule library and delays](rule-library.md).

!!! note "Other plugins"
    Other plugins can add their own actions, targeters and conditions. Check their pages.
