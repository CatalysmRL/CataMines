# Actions

What a rule does. Each action runs once per [target](targeters.md). Other names that work the same are in brackets,
both for actions and their arguments.

## Messages

| Action | Arguments |
|---|---|
| `message` (`msg`) | `m` (`msg`, `message`, `text`): the text |
| `actionbar` | `m` (`msg`, `message`, `text`): the text above the hotbar |
| `title` | `t` (`title`): the title, `s` (`subtitle`): the subtitle, `in` (`fadein`), `stay`, `out` (`fadeout`): times in ticks, default 10, 40 and 10 |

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
| `sound` | `s` (`sound`): the sound, like `block.note_block.pling` (resource pack sounds work), `v` (`volume`): default 1, `p` (`pitch`): 0.5 to 2, default 1 |
| `particle` | `p` (`particle`): the particle, like `flame`, `happy_villager` or `dust`; `amount` (`a`): default 10, `spread` (`s`): default 0.3, `speed`: default 0. `color=#ff8800` and `size` for `dust`, `to=` (a second color) for `dust_color_transition`, `block=` for block particles, `item=` for `item` |
| `lightning` | Only the effect, unless `damage=true` |

```yaml
- sound{s=entity.player.levelup, p=1.5} @trigger
- particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
- particle{p=block, block=diamond_ore, amount=30} @origin
```

At a player, sounds play only for them. At a [place](targeters.md#places), everyone nearby hears them.

## Rewards

| Action | Arguments |
|---|---|
| `money` | `amount` (`a`): `10`, `2.5`, a random amount `5-20`, math like `"<var.mine.jackpot> * 0.1"`, or negative to take money. Needs Vault and an economy plugin |
| `give` | `item` (`i`): like in `/give`, or `@name` from the [item library](../drops.md#item-library); `amount` (`a`): 1 to 6400, default 1. What doesn't fit drops at the player |
| `drop` | `item` (`i`), `amount` (`a`): dropped at the broken block, or at the place. `at=player` drops it at each target player's feet instead: `drop{item=diamond, at=player} @playersNearMine{d=5}` gives every player near the mine a diamond on the ground |
| `canceldrops` | Nothing drops from the broken block: no vanilla drops and no [custom drops](../drops.md). In `on-break` |
| `command` (`cmd`) | `c` (`cmd`, `command`): the command, with or without `/`; `as=console` (default) or `as=player` |

```yaml
- money{amount=5-20} @trigger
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
| `teleport` (`tp`) | `to=origin` (where it happened), `to=center` (the mine's middle), `to=out` (out of the mine), or `x`, `y`, `z` (`~` and `~5` are relative to the player), `world` (`w`), `yaw`, `pitch` |
| `launch` (`velocity`) | `x`, `y`, `z`: added to their speed, -10 to 10; `forward` (`f`): where they look; `away`: away from the origin |

```yaml
- potion{effect=haste, duration=30s, level=2} @trigger
- teleport{to=center} @trigger
- launch{y=1.5} @trigger
```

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
| `cancel` (`cancelevent`) | none. The block isn't broken (`on-break`) or placed (`on-place`): it stays, nothing drops and it doesn't count as mined. The actions before it in the rule have already run, so put it first. See [deny breaks](examples.md#deny-breaks-with-your-own-checks) |
| `rule` (`call`) | `r` (`rule`): a rule of `rules.yml`, plus its parameters; `repeat` (1 to 1000) and `every` run it several times |
| `skript` | `function` (`f`): calls a Skript function with the player and the mine's name, then the values of `args` (`args="5, gold"`). Needs Skript 2.15 or newer |

See [Rule library and delays](rule-library.md).

!!! note "Other plugins"
    Other plugins can add their own actions, targeters and conditions. Check their pages.
