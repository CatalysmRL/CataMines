# Placeholders

Placeholders are filled in when a rule runs. They work in every argument, in comparisons, and in the own texts of
the [settings](../settings.md).

## Players

| Placeholder | |
|---|---|
| `<trigger.name>`, `<trigger.uuid>` | The player who caused it |
| `<target.name>` | The player the action runs for |
| `<stats.blocks>`, `<stats.mine-blocks>` | Blocks the player who caused it mined, everywhere and in this mine |
| `<stats.mine-total>` | Blocks everyone mined in this mine |

## The mine

| Placeholder | |
|---|---|
| `<mine.name>` | The mine's name |
| `<mine.display-name>` | Its display name, with its colors |
| `<mine.remaining>`, `<mine.total>` | Blocks left, and blocks after a reset |
| `<mine.mined>` | Blocks mined since the reset |
| `<mine.remaining-percent>` | Blocks left in percent, rounded |
| `<mine.players>` | Players inside the mine |
| `<mine.players-near>` | Players within 10 blocks of the mine (inside counts too). `<mine.players-near-20>` for another distance |
| `<mine.next-reset>` | Time until the timer reset: `4:10`; `-short` (`4m10s`) and `-long` (`4 minutes 10 seconds`) too; `-` without a timer |
| `<mine.next-reset-seconds>` | The same in seconds |
| `<variant.name>` | The current variant (in `on-warning`: the one the coming reset fills) |
| `<mine.variant>` | The variant of the last reset |
| `<mine.next-variant>` | The variant the next reset will fill. It's picked right after a reset, so it can be announced |

## The block

| Placeholder | |
|---|---|
| `<block.type>` | The broken or placed block, like `diamond_ore` |
| `<block.x>`, `<block.y>`, `<block.z>` | Its position |

## Per trigger

| Placeholder | Where |
|---|---|
| `<warning.time>` (and `-short`, `-long`), `<warning.seconds>` | `on-warning` |
| `<reset.cause>`: `timer`, `remaining`, `command`, `plugin` or `rule` | `on-reset` |
| `<hit.number>`, `<hit.left>`, `<hit.total>` | `on-hit` |
| `<interact.click>`: `left` or `right`; `<interact.face>`: the clicked side, `up`, `down`, `north`, `east`, `south` or `west` | `on-interact` |
| `<mob.type>`: like `cave_spider`; `<mob.name>`: the name over its head, else its type; `<mob.id>`: its `id` from `summon` | `on-kill`; `on-death` if a mob did it |
| `<killer.name>`: the player or mob that killed, empty if nobody did | `on-kill`, `on-death` |
| `<drop.item>`, `<drop.amount>` | `on-drop` |
| `<repeat.number>`, `<repeat.total>` | Rules called with `repeat` |
| `<param.x>` | Rules of the [rule library](rule-library.md) |

## Others

| Placeholder | |
|---|---|
| `<var.scope.name>` | A [variable](variables.md) (`0` if not set) |
| `<lang:key>` | A text from the [language files](../messages.md), in each player's language |
| `%...%` | PlaceholderAPI placeholders, when installed, for the target player |

!!! info "Safe values"
    Placeholder values are put into messages as plain text: a player who renames an item to `<click:...>` can't add
    click events to your messages. Color codes in PlaceholderAPI values (like rank prefixes) still work. In commands,
    PlaceholderAPI values lose quotes, brackets and backslashes, so a player can't sneak JSON into a `tellraw` or components into an item.
