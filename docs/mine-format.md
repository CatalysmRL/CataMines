# CataMines v3 mine format

Design spec for mine files. Work in progress: the format stays at `format-version: 1` and may change freely
until the first public release.

## Concepts

| Term | Meaning |
|---|---|
| **Mine** | A named set of regions that regenerate. One file per mine: `plugins/CataMines/mines/<name>.yml`. |
| **Region** | A named shape: any WorldEdit selection, or a schematic placement. Defined once per mine. |
| **Variant** | One possible outcome of a reset. A reset rolls one variant (by default by weight) and runs its steps. |
| **Step** | "Fill region X with this content." Steps run in order; later steps overwrite earlier ones where regions overlap. |
| **Block entry** | One block in a step's `blocks:` list, with a chance and optional triggers. |
| **Reset conditions** | When a mine resets: timer, percentage of blocks left, manually. |
| **Trigger** | An event in a mine (`on-break`, `on-reset`, ...) that runs **rules**. |
| **Rule** | **Actions** run at **targets** if **conditions** hold. MythicMobs-style lines. |

## Full example

```yaml
format-version: 1
name: Diamond_Mine
display-name: "&bDiamond Mine"

regions:
  cube:
    type: cuboid
    world: world
    min: [100, 50, 100]
    max: [120, 70, 120]
  center:
    type: cuboid
    world: world
    min: [109, 59, 109]
    max: [111, 61, 111]

variants:
  normal:
    weight: 90
    steps:
      - fill: cube
        blocks: &ores
          - { block: stone, chance: 65 }
          - { block: diamond_ore, chance: 35 }

  jackpot:
    weight: 10
    steps:
      - fill: cube
        blocks: *ores
      - fill: center
        blocks:
          - block: diamond_block
            chance: 100
            on-break:
              - "message{m=\"&bYou found a rare diamond block!\"} @trigger"

reset:
  timer: 10m
  remaining-below: 25%

on-reset:
  - "message{m=\"&7<mine.display-name> &7has been reset.\"} @playersInMine"
```

## Mine

| Key | Type | Default | |
|---|---|---|---|
| `format-version` | int | required | Used by migrations. |
| `name` | string | file name | `[A-Za-z0-9_-]+`, unique. |
| `display-name` | string | `name` | `&` colors. |
| `regions` | map name → region | required | |
| `variants` | map name → variant | required | Rolled with `variants-roll`. |
| `variants-roll` | roll mode | `weighted` | See [Roll modes](#roll-modes). |
| `reset` | reset conditions | none | Without any, the mine only resets manually. |
| `on-<trigger>` | rules | none | Mine-level triggers, see [Triggers](#triggers). |
| `flags` | map | none | Mine settings (teleport players out on reset, ...). Defined later. |

## Regions

Any WorldEdit selection type, plus schematics. Coordinates are `[x, y, z]` (or `[x, z]` where noted).

| `type` | Keys |
|---|---|
| `cuboid` | `min`, `max` |
| `poly2d` | `points: [[x, z], ...]`, `min-y`, `max-y` |
| `ellipsoid` | `center`, `radius: [rx, ry, rz]` (a sphere is an ellipsoid with equal radii) |
| `cylinder` | `center`, `radius: [rx, rz]`, `min-y`, `max-y` |
| `convex` | `points: [[x, y, z], ...]` |
| `schematic` | `file` (in `plugins/CataMines/schematics/`), `origin`, optional `rotate: 0/90/180/270` |

All regions also take `world`. Region names follow the same rules as mine names.

A `schematic` region is filled by pasting the schematic. Steps that use it take no `blocks:`/`pattern:`.

## Variants

| Key | Type | Default | |
|---|---|---|---|
| `weight` | number > 0 | `1` | Relative: `90`/`10` and `9`/`1` are the same odds. |
| `steps` | list of steps | required | |
| `steps-roll` | roll mode | `all` | `all` runs every step in order. |
| `on-<trigger>` | rules | none | Variant-level triggers. |

## Steps

| Key | Type | | |
|---|---|---|---|
| `fill` | region name | required | |
| `blocks` | list of block entries | one of `blocks`/`pattern` | Editable in the GUI; supports per-block triggers. |
| `pattern` | WorldEdit pattern | one of `blocks`/`pattern` | Anything `//set` accepts (`##ores`, `#clipboard`, ...). Passed to WorldEdit/FAWE as is. |
| `chance` | 0-100 | `100` | Only for `steps-roll: each`. |
| `on-<trigger>` | rules | none | Step-level triggers. With `pattern:`, rules use `match:` to pick blocks. |

A `pattern` that is only `N%block,N%block,...` is read as a `blocks:` list (so the GUI can show it) and saved
as `blocks:`.

### Block entries

| Key | Type | | |
|---|---|---|---|
| `block` | block | required | WorldEdit block syntax incl. states and NBT: `oak_stairs[facing=north]`, `player_head{profile:{name:"Notch"}}`. |
| `chance` | number > 0 | required | Relative weight within the step. |
| `on-<trigger>` | rules | none | Only fire for this block **as placed by this step**. |

## Roll modes

Used by `variants-roll`, `steps-roll` and, later, drop tables.

| Mode | Behavior |
|---|---|
| `weighted` | Pick exactly one entry by `weight`. |
| `weighted{count=N}` | Pick N different entries by `weight`. |
| `each` | Every entry rolls its own `chance` independently. |
| `all` | Every entry, in order. |
| `cycle` | The next entry each time, round-robin. |

## Reset conditions

```yaml
reset:
  timer: 10m              # s, m, h, d
  remaining-below: 25%    # blocks left in the mine
```

Any condition that is met resets the mine. "Blocks left" is counted on reset and decremented on each break
(cheap; blocks placed or removed by other means aren't tracked).

## Triggers

A trigger is a key `on-<name>` whose value is a list of rules. It can sit on the mine, a variant, a step or a
block entry.

| Trigger | Fires when | `@trigger` is |
|---|---|---|
| `on-break` | A player breaks a block in the mine. | the player |
| `on-reset` | The mine has been reset. | nobody |

More triggers (`on-empty`, `on-reset-warning`, `on-enter`, ...) use the same rule format.

### Which rules run on a break

When a block breaks, CataMines finds the step that placed it: the last step of the last reset whose region
contains the block. Rules are then evaluated from most to least specific:

1. the block entry (for `blocks:` steps)
2. the step
3. the variant
4. the mine

Rules run in order. A rule with `final: true` that runs stops all further rules for that event.

### Rules

A rule is either a single line (shorthand) or an object:

```yaml
on-break:
  # shorthand: one action line
  - "message{m=\"&bYou found a rare diamond block!\"} @trigger"

  # full form
  - match: "diamond_ore"                 # WorldEdit mask, only on pattern steps and higher levels
    if: [ "permission{p=mines.vip}" ]    # all must hold
    do:
      - "message{m=\"&6VIP bonus!\"} @trigger"
      - "money{amount=1000} @trigger"
    final: true
```

| Key | | |
|---|---|---|
| `match` | WorldEdit mask | Only blocks matching it. Not needed on block entries. |
| `if` | list of conditions | All must hold for the rule to run. |
| `do` | list of action lines | Run in order. |
| `final` | boolean, default `false` | Stop evaluating further rules if this rule ran. |

### Action lines

MythicMobs style:

```
action{arg=value,...} @targeter{arg=value} ?condition{arg=value} ?!negatedCondition
```

- **Action:** what happens. Args in `{}`; quote values with spaces or commas: `m="a, b"`.
- **Targeter:** who or where it applies to. Defaults to `@trigger`.
- **Inline conditions:** `?cond` must hold, `?!cond` must not. Checked per target.

Placeholders in args: `<trigger.name>`, `<mine.name>`, `<mine.display-name>`, `<variant.name>`,
`<block.type>`, `<block.x>`/`.y`/`.z`, and PlaceholderAPI `%...%` when installed.

### Built-in components (first set)

| Kind | Name | Args |
|---|---|---|
| Action | `message` | `m` (aliases `msg`, `message`) |
| Action | `actionbar` | `m` |
| Action | `command` | `c` (aliases `cmd`, `command`), `as=console\|player` |
| Action | `give` | `item` |
| Action | `drop` | `item`, `amount` |
| Action | `canceldrops` | none: no vanilla drops for this block |
| Action | `money` | `amount` (needs Vault) |
| Targeter | `@trigger` | the player that caused the event |
| Targeter | `@playersInMine` | players inside any region of the mine |
| Targeter | `@playersInRadius` | `r` |
| Condition | `permission` | `p` |
| Condition | `chance` | `c` (0-100) |

Other plugins can register actions, targeters and conditions through the API.

## Migrations

Each file has `format-version`. On load, older files are upgraded step by step by migrators, after backing up
the original. v2 mine files get a migrator once the v3 format is final.

## Build order

Status: phases 1-3 are done and the old code is gone. Phase 4 is partly done (commands on the new core, no GUI
and no commands for adding regions/variants yet).

1. **Model and file format.** Plain data classes for mines, regions, variants, steps, block entries and roll
   modes; load/save this format with clear errors (file, path, reason). No WorldEdit in the model, so it can be
   unit tested.
2. **Reset engine.** Turn regions/steps into WorldEdit operations, roll variants, run steps in order. Remember
   which step filled each region (for rule lookup) and count blocks left. FAWE: async. WorldEdit: main thread,
   spread over ticks for large mines.
3. **Reset conditions.** Timer and remaining-below, manual reset.
4. **Commands on the new core.** Targets (`mine:region`, `mine:variant:step`), create/set/redefine/delete,
   undo. Then a basic GUI for the simple case (one region, one variant, one `blocks:` step).
5. **Rule engine.** Action-line parser (from the existing reward parser), `on-break`/`on-reset`, evaluation
   order and `final`, placeholders, the built-in components above.
6. **Integrations.** Vault, PlaceholderAPI, Bukkit events (`CataMineBlockBreakEvent`, `CataMineResetEvent`),
   then the optional Skript addon and `skript{function=...}` action.
7. **Extras.** Drop tables (with roll modes), reset warnings, teleporting players out, more triggers, the
   block health mechanic.
8. **v2 migrator.**
