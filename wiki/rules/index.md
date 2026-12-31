# How rules work

Rules make things happen in a mine: a message when someone finds a diamond, money for every block, a title before
a reset, fireworks for the last block. If you know MythicMobs skills, you'll feel at home.

```yaml
on-break:
  - message{m="<aqua>You found a diamond!"} @trigger
```

That's a **rule** under a **trigger** (`on-break`): when a player breaks a block, send *them* (`@trigger`) a
message.

!!! tip "Menus"
    Rules can also be written in the menus: open a mine in `/cm gui` and click **Rules**. Editing rules needs the
    permission `catamines-admin.rules`, because rules can run console commands. When you add an action or
    condition, you can pick from everything there is, with an explanation and an example to change.

## Triggers

A trigger is when rules run. Write it as a key with a list of rules, on the mine, a variant, a step or a block:

| Trigger | Runs when | `@trigger` is | Where |
|---|---|---|---|
| `on-break` | A player breaks a block in the mine. | the player | everywhere |
| `on-break-denied` | A player can't break a block because they don't meet the mine's [`break-requires`](../settings.md#who-can-mine). See [When players can't mine](examples.md#when-players-cant-mine). | the player | mine, variant |
| `on-hit` | A player hits a [block with hits](../blocks.md#tougher-blocks) and it doesn't break yet. | the player | everywhere |
| `on-place` | A player places a block in the mine (if protection allows it). | the player | mine, variant |
| `on-interact` | A player left clicks (starts mining) or right clicks a block of the mine. [`click`](conditions.md) picks one. With `cancel`, they can't mine it (left), or doors and chests don't open and nothing is placed against it (right). | the player | everywhere |
| `on-enter` | A player walks into the mine, or teleports, respawns or logs in there. With [`distance:`](#near-the-mine), when they come near it. | the player | mine, variant |
| `on-leave` | A player walks or teleports out of the mine (also when a reset moves them out). | the player | mine, variant |
| `on-kill` | A player kills a mob in the mine. Mobs a rule [summoned](actions.md) for the mine count outside too. See [A mine boss](examples.md#a-mine-boss). | the killer | mine, variant |
| `on-death` | A player dies in the mine, no matter how. See [Fighting in a mine](examples.md#fighting-in-a-mine). | the player who died | mine, variant |
| `on-remaining` | The blocks left drop to an amount in `at:`: percents or numbers of blocks, like `[50%, 100, 0]` (`0` is the last block). | the player whose break did it | mine, variant |
| `on-timer` | Every `every:` (like `30s`), whether players are around or not. | nobody | mine, variant |
| `on-warning` | Before a timer reset, at the times in `at:`. On a variant: only when that variant is the next one. | nobody | mine, variant |
| `on-reset` | After the mine has been reset. | nobody | everywhere |
| `on-drop` | A [custom drop](../drops.md) drops. | the player | drops |

Rules on a variant only run while that variant is the mine's current one (picked by the last reset). Rules on a step
or block only run for the blocks that step placed.

For example, a mine that needs a strong pickaxe: with a weaker one its blocks are ten times as hard, and players
lose health every second while they mine:

```yaml
on-interact:
  - if: [ "click{c=left} && !enchant{e=efficiency, min=30}" ]
    do:
      - hardness{h=10} @trigger
      - actionbar{m="<red>Your pickaxe isn't strong enough!"} @trigger
on-timer:
  - every: 1s
    do:
      - damage{amount=2} @playersMining ?!enchant{e=efficiency, min=30}
```

### Near the mine

In the menus, an on-enter or on-leave rule has **Distance** and **Regions** buttons for this and the next part.

With `distance:`, an `on-enter` rule runs when a player comes that close to the mine, and an `on-leave` rule when
they go further away again. So players can feel the cold before they reach an ice mine:

```yaml
on-enter:
  - distance: 10
    do:
      - actionbar{m="<aqua>It's getting chilly..."} @trigger
      - potion{effect=slowness, duration=3s, particles=false} @trigger
  - title{t="<aqua>Frozen Depths", s=""} @trigger      # without distance: walking into the mine
on-leave:
  - distance: 10
    do:
      - actionbar{m="<gold>You warm up again."} @trigger
```

`on-kill` and `on-death` can have a `distance:` too. Without it, only what happens inside the mine counts: players
standing on top of a full mine are not in it, so `distance: 3` is a good idea for mines players fight on.

The distance is measured from the box around the mine, up and down too. A mine can use several distances.

### Single regions

Without `region:`, `on-enter` means walking into any region of the mine, and walking from one of its regions into
another doesn't count. With `region:`, the rule only watches those regions, so a mine can greet players at its
edge and warn them again at its heart:

```yaml
on-enter:
  - region: heart
    do:
      - title{t="<red>The heart beats louder...", s=""} @trigger
  - region: heart
    distance: 3                # 3 blocks around the heart
    do:
      - sound{s=entity.warden.heartbeat} @trigger
```

## Writing a rule

A rule is either one line, or a few keys:

```yaml
on-break:
  # one line
  - message{m="<aqua>Nice!"} @trigger

  # the full form
  - match: diamond_ore                    # only for these blocks
    if: [ "permission{p=mines.vip}" ]     # only if these hold
    do:                                    # the actions
      - message{m="<gold>VIP bonus!"} @trigger
      - money{amount=100} @trigger
    else:                                  # instead, if the conditions don't hold
      - message{m="<gray>VIPs get a bonus here."} @trigger
    cooldown: 10s                          # at most every 10 seconds per player
    final: true                            # if this rule ran, skip the rules after it
```

| Key | |
|---|---|
| `do` | The [actions](actions.md), run in order. |
| `if` | [Conditions](conditions.md) that must all hold. |
| `else` | Actions that run instead when the conditions (or the cooldown) stop the rule. |
| `match` | A WorldEdit mask: only for these blocks (`on-break`, `on-break-denied`, `on-hit`, `on-place` and `on-interact`). Not needed on blocks themselves. `diamond_ore` is only that block: `##diamond_ores` is the deepslate one too. |
| `cooldown` | After running, the rule waits this long before it runs again for the same player. |
| `final` | When this rule ran, the rules after it don't. |
| `at` | `on-warning`: how long before the reset (`[60s, 10s]`). `on-remaining`: percents or numbers of blocks (`[50%, 100, 0]`). |
| `every` | `on-timer`: how often (`30s`, `5m`). |
| `distance` | `on-enter`, `on-leave`, `on-kill` and `on-death`: the rule watches the area this many blocks around the mine (1 to 100) instead of the mine itself, see below. |
| `region` | `on-enter`, `on-leave`, `on-kill` and `on-death`: the rule only watches these regions of the mine (`heart` or `[heart, core]`), see below. |

## Action lines

Every action is one line:

```
action{arg=value, ...} @targeter{arg=value} ?condition{arg=value} ?!condition ?~condition
```

- **[Action](actions.md):** what happens, with its arguments in `{}`.
- **[Targeter](targeters.md):** who or where. Without one, it's `@trigger`.
- **[Conditions](conditions.md)** after `?` are checked for each target; `?!` means "must not". `?~` checks the
  player who caused it instead, see [Who is checked](conditions.md#who-is-checked).

Arguments are separated with `,` or `;` (like in MythicMobs): `drop{item=diamond, amount=2}` or `drop{item=diamond; amount=2}`.
Values with spaces, commas, semicolons or braces go in quotes: `m="Hello, world"`. Names are not case-sensitive.

```yaml
- message{m="<gold>Jackpot!"} @playersNearMine ?permission{p=mines.notify}
```

!!! tip "Quotes in YAML"
    Lines in a `-` list need no extra quotes. Wrap a line in `'...'` only if it contains `: ` or ` #`, starts with
    `!`, `@`, `&` or `*`, or sits in a `[ ... ]` list.

Mistakes (an unknown action, a typo in an argument) are reported when the mine loads, in the console and in
`/cm info <mine>`, with the line they're in. A mine with problems doesn't reset and can't be mined until they're fixed.

## Which rules run on a break

When a block breaks, CataMines finds the step that placed it, then runs the rules from the most specific to the
least:

1. the block in the block list
2. the step
3. the variant
4. the mine

So a rule on `diamond_ore` runs before the mine's general rules, and a `final: true` rule on it can stop them.

Blocks players placed in the mine aren't mine blocks: breaking them runs no rules (unless
`track-placed-blocks: false` in `config.yml`).

## Where to go next

- [Examples](examples.md) to copy from
- [Placeholders](placeholders.md) like `<trigger.name>` and `<mine.remaining-percent>`
- [Variables](variables.md) for counters and jackpots
- [Rule library](rule-library.md) for rules used in many mines, delays and repeats
