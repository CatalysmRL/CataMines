# Mine files

Every mine is a file in `plugins/CataMines/mines/<name>.yml`. The menus and commands write these files for you, but
you can also edit them by hand and load the changes with `/cm reload <mine>`.

!!! note
    When CataMines saves a mine, it writes the file anew: comments and YAML anchors in hand-written files are lost.

## How a mine is built

| Part | What it is |
|---|---|
| **Region** | An area: any WorldEdit selection, or a schematic. A mine can have several. |
| **Variant** | One possible outcome of a reset. Each reset picks one (by default by weight) and runs its steps. |
| **Step** | "Fill this region with these blocks." Steps run in order; later steps overwrite earlier ones where regions overlap. |
| **Block list** | The blocks of a step with their weights, see [Blocks](blocks.md). |

A simple mine has one region, one variant and one step. Here's one with a rare jackpot variant:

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
        blocks:
          - { block: stone, weight: 65 }
          - { block: diamond_ore, weight: 35 }
  jackpot:
    weight: 10
    steps:
      - fill: cube
        blocks:
          - { block: stone, weight: 65 }
          - { block: diamond_ore, weight: 35 }
      - fill: center
        blocks:
          - block: diamond_block
            weight: 100
            on-break:
              - message{m="&bYou found a rare diamond block!"} @trigger

reset:
  timer: 10m
  remaining: 25%
```

## Mine

| Key | Default | |
|---|---|---|
| `format-version` | required | Always `1` for now. |
| `name` | the file name | Letters, numbers, `-` and `_`. |
| `display-name` | the name | Shown in messages and menus. Colors with `&` or MiniMessage. |
| `icon` | picked | The item shown in the menus, in `/give` syntax (`diamond_pickaxe`) or a [library item](drops.md#item-library) (`@name`). Without it, CataMines picks one from the blocks. |
| `regions` | required | The regions, by name. |
| `variants` | required | The variants, by name. |
| `variants-roll` | `weighted` | How variants are picked, see [Roll modes](#roll-modes). |
| `reset` | none | When the mine resets, see [Reset conditions](#reset-conditions). |
| `on-...` | none | [Rules](rules/index.md) for the whole mine. |
| `settings` | from `config.yml` | See [Settings](settings.md). |

## Regions

Any WorldEdit selection type, plus schematics. Coordinates are `[x, y, z]`, or `[x, z]` where noted. Every region
also has a `world`.

| `type` | Keys |
|---|---|
| `cuboid` | `min`, `max` |
| `poly2d` | `points: [[x, z], ...]`, `min-y`, `max-y` |
| `ellipsoid` | `center`, `radius: [rx, ry, rz]` (a sphere has equal radii), optional `min-y`, `max-y` (see [Domes](#domes-and-bowls)) |
| `cylinder` | `center`, `radius: [rx, rz]`, `min-y`, `max-y` |
| `convex` | `points: [[x, y, z], ...]` |
| `schematic` | `file` (in `plugins/CataMines/schematics/`), `origin`, optional `rotate: 0/90/180/270` |

Add regions with `/cm region add <mine> <name> [clipboard|schematic]` (your selection, or a
[schematic](#schematics)), move one to your selection with `/cm redefine <mine:region>` and remove one with
`/cm region remove <mine:region>`. The **Regions** menu does the same.

### Domes and bowls

A sphere region can be cut, so only its top or bottom part is the mine: a dome on the ground, or a bowl dug into
it.

1. Select a sphere with WorldEdit: `//sel sphere`, left click the middle (on the ground), right click a block as far
   out as the dome should go.
2. Create the mine (`/cm create dome`) or add the region to one.
3. Stand on the ground and run `/cm region cut dome below here`. Or shift right click the region in the **Regions**
   menu.

`below` keeps that height and up, `above` that height and down (for a bowl, `above here` keeps the block you stand on
and below). Instead of `here`, give a height: `/cm region cut dome below 64`. In the mine file it's `min-y` and
`max-y`:

```yaml
regions:
  dome: { type: ellipsoid, world: world, center: [0, 64, 0], radius: [10, 10, 10], min-y: 64 }
```

The cut stays when you move the sphere with `/cm redefine`. `/cm region cut dome none` makes it whole again.

### Schematics

A schematic region is a build that the mine pastes: a dome, a statue, a whole themed mine. A step on it without
blocks pastes the schematic as it is. With a block list or a pattern, it fills only the schematic's shape (its
non-air blocks) instead, so a statue can refill with ores.

The easiest way to make one is your WorldEdit clipboard:

1. Copy the build with `//copy`. Where you stand while copying matters, like for `//paste`.
2. Stand where it should go (the same spot to keep it where it is) and run `/cm create <mine> clipboard`, or
   `/cm region add <mine> <name> clipboard` for an extra region. In the **Regions** menu, **New region** has a
   **[Use clipboard]** button.

The clipboard is saved as `plugins/CataMines/schematics/<name>.schem` and placed where `//paste` would put it. If
you turned it with `//rotate`, the region keeps that turn.

Instead of `clipboard`, you can name a schematic file: one in `plugins/CataMines/schematics/`, or one saved with
WorldEdit's `//schem save` (it's copied over). Tab completion lists them. Turn a schematic region in steps of 90
degrees with right click in the **Regions** menu, and move it to where you stand with `/cm redefine <mine:region>`.

## Variants

| Key | Default | |
|---|---|---|
| `weight` | `1` | How often it's picked compared to the others: `90` and `10` is the same as `9` and `1`. |
| `icon` | picked | Like the mine's icon. |
| `steps` | required | The steps. May be empty (`steps: []`): the variant places nothing. |
| `steps-roll` | `all` | How steps are picked, see [Roll modes](#roll-modes). |
| `on-...` | none | [Rules](rules/index.md) for this variant. |

In the menus (**Blocks**), click a variant to open its steps, right click it to rename it.

## Steps

| Key | Default | |
|---|---|---|
| `fill` | required | The region it fills. |
| `blocks` | | A block list, see [Blocks](blocks.md). |
| `pattern` | | Instead of `blocks`: anything `//set` takes, like `##ores` or `50%stone,50%andesite`. |
| `chance` | `100` | In what percent of resets the step runs, e.g. a glass cube with a diamond core in 10% of resets. |
| `refill` | `all` | `air` only refills mined-out spots and keeps the blocks still there. |
| `on-...` | none | [Rules](rules/index.md) for this step. |

Set a step's pattern with `/cm pattern <mine[:variant[:region]]> <pattern>`. Patterns that a block list can do as
well become one, so you can give their blocks drops, rules, hits and experience in the menus:

- `65%stone,35%andesite`: those blocks, with those weights
- `##oak_logs` (a block tag): every block of the tag, all equally common, like WorldEdit places them

Anything else (`*oak_log` with random rotations, masks, noise, ...) stays a pattern. To give its blocks drops, see
[Drops for patterns](drops.md#drops-for-patterns).

In the menus, shift click a step to move it up or down (steps run in order). Its menu also changes the region it
fills and switches it between a block list, a pattern and the schematic.

## Roll modes

How `variants-roll` and `steps-roll` pick:

| Mode | |
|---|---|
| `weighted` | Exactly one, picked by weight. |
| `weighted{count=N}` | N different ones, picked by weight. |
| `each` | Every one rolls its own chance (the weight as a percent). |
| `all` | All of them, in order. Steps still roll their `chance`. |
| `cycle` | The next one each reset, in turn. |

## Reset conditions

```yaml
reset:
  timer: 10m              # s, m, h, d, like 1h30m
  remaining: 25%          # or a number of blocks, like 100
```

Whichever comes first resets the mine. Without either, the mine only resets by command (`/cm reset`).

`remaining` resets the mine once that many blocks or fewer are left: a percent of the mine (`25%`) or a number of
blocks (`100`). `remaining: 0` resets it as soon as the last block is mined.

Set them with `/cm timer <mine> <time|off>` and `/cm remaining <mine> <amount|off>`, or in the **Reset conditions**
menu.

The blocks left are counted on each reset and go down with every block a player breaks. Blocks players placed
don't count.
