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
| `display-name` | the name | Shown in messages, menus and holograms. Colors with `&` or MiniMessage. Texts around it (like a hologram line's colors) also apply to it; start it with `<reset>` (or `&r`) so they don't. |
| `icon` | picked | The item shown in the menus, in `/give` syntax (`diamond_pickaxe`) or a [library item](drops.md#item-library) (`@name`). Without it, CataMines picks one from the blocks. |
| `regions` | required | The regions, by name. |
| `variants` | required | The variants, by name. |
| `variants-roll` | `weighted` | How variants are picked, see [Roll modes](#roll-modes). |
| `reset` | none | When the mine resets, see [Reset conditions](#reset-conditions). |
| `on-...` | none | [Rules](rules/index.md) for the whole mine. |
| `settings` | from `config.yml` | See [Settings](settings.md). |
| `holograms` | none | Floating text at the mine, see [Holograms](#holograms). |
| `drops` | none | Extra drops for every block of the mine, see [Drops for the whole mine](drops.md#drops-for-the-whole-mine). |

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
[schematic](#schematics)), move one to your selection with `/cm redefine <mine:region>`, remove one with
`/cm region remove <mine:region>` and rename one with `/cm region rename <mine:region> <new-name>`. The **Regions**
menu adds and removes them too.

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

In the menus (**Blocks**), click a variant to open its steps, shift click it to move it up or down. In a variant, the
anvil is its weight and the button with its name renames it. With commands:
`/cm variant add <mine> <name>` adds one (`/cm variant add gold jackpot normal` copies the variant `normal`), then
`/cm set gold:jackpot diamond_block` fills it. `remove`, `rename` and `weight` work the same way.

## Steps

| Key | Default | |
|---|---|---|
| `fill` | required | The region it fills. |
| `blocks` | | A block list, see [Blocks](blocks.md). |
| `pattern` | | Instead of `blocks`: anything `//set` takes, like `##ores` or `50%stone,50%andesite`. |
| `chance` | `100` | In what percent of resets the step runs, e.g. a glass cube with a diamond core in 10% of resets. |
| `refill` | `all` | `air` only refills mined-out spots and keeps the blocks still there. |
| `regenerate`, `regenerate-block`, `regenerate-placeholder` | the mine's | Mined blocks grow back, for this step only. See [Blocks that grow back](#blocks-that-grow-back). |
| `on-...` | none | [Rules](rules/index.md) for this step. |

Set a step's pattern with `/cm pattern <mine[:variant[:region]]> <pattern>`. Patterns that a block list can do as
well become one, so you can give their blocks drops, rules, hits and experience in the menus:

- `65%stone,35%andesite`: those blocks, with those weights
- `##oak_logs` (a block tag): every block of the tag, all equally common, like WorldEdit places them

Anything else (`*oak_log` with random rotations, masks, noise, ...) stays a pattern. To give its blocks drops, see
[Drops for patterns](drops.md#drops-for-patterns).

In the menus, shift click a step to move it up or down (steps run in order). Its menu also changes the region it
fills, how often it runs and what it refills, and switches it between a block list, a pattern and the schematic. When you add a step or change its region, the region
list also has **New region**, so you can make one on the way.

## Roll modes

How `variants-roll` and `steps-roll` pick:

| Mode | |
|---|---|
| `weighted` | Exactly one, picked by weight. |
| `weighted{count=N}` | N different ones, picked by weight. |
| `weighted{count=N-M}` | N to M different ones (as many as there are at most), picked by weight. Steps can start at 0; a reset always picks at least one variant. |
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

## Blocks that grow back

Normally a mined block stays gone until the mine resets. With `regenerate`, a new block grows back in its place:

```yaml
settings:
  regenerate: instant      # none (default), instant, or a time like 5s
  regenerate-block: roll   # roll (default): a new pick from the step's blocks; same: the block that was mined
```

- **`instant`**: the block is back right away. A mine of one block is always there, and with a fast enough pickaxe
  players can mine the same spot over and over, also while standing on it. Drops, Fortune, experience and rules work like for any block.
- **A time** like `5s` or `1m`: the block grows back after that time, like ores that come back.
- A new block is picked from the blocks of the step that placed it, with their weights, so a rare block can still
  come up. `regenerate-block: same` always brings back the block that was mined, which also keeps
  [ore veins](blocks.md#ore-veins) in place.
- **A placeholder** stands in the spot until the block is back, like bedrock:

    ```yaml
    settings:
      regenerate: 10s
      regenerate-placeholder: bedrock   # none (default): the spot stays empty meanwhile
    ```

    Players can't mine the placeholder. After 10 seconds it turns into a new pick from the step's blocks (or the
    same block with `regenerate-block: same`). Not with `instant`.

A block doesn't grow back while a player or mob stands in its spot (it waits until they're out), after the mine
reset, or if something else was put there. Blocks that grow back don't count for the blocks left, so they never cause a `remaining` reset. In a mine where
everything grows back, use a `timer` to reset it.

Steps can have their own, for example in an arena only the ores grow back, not the floor on top:

```yaml
variants:
  arena:
    steps:
      - fill: ground
        regenerate: 10s
        blocks:
          - { block: stone, weight: 90 }
          - { block: iron_ore, weight: 10 }
      - fill: floor
        blocks:
          - { block: grass_block, weight: 1 }
```

In the menus: the **Regrow blocks** button in the mine settings, and in each step's menu for the step. Right click
it to set the time, what grows back and the placeholder.

## Holograms

Floating text at a mine that shows when it resets next, how much is left, the top miners, or anything else. Stand
where the text should be and run `/cm hologram add <mine>` (or `/cm hologram add <mine> <preset>`, see
[presets](#presets-and-defaults)); it appears at your eye height, facing whoever looks at
it. A mine can have several.

Without their own text, holograms show the `mine.hologram` lines of the language file:

```
Gold mine
────────────
Resets in 4m 12s
```

To give the hologram nearest to you its own text, separate the lines with `|`:

```
/cm hologram text gold <gold><bold>Gold mine|<gray>Next reset: <green><mine.next-reset>|<gray><mine.players> mining
```

`/cm hologram text gold default` goes back to the preset's or the language file's lines, `/cm hologram move gold` moves the
hologram nearest to you to your eye height, `/cm hologram remove gold` removes it. Add a number to pick one from
the list instead (`/cm hologram remove gold 2`). Any [placeholder](rules/placeholders.md) of the mine works, `<var...>` and PlaceholderAPI
too. `<mine.next-reset>` shows `-` for mines without a timer. The countdown changes on the same tick as the boss bar.

### In the menu

Sneak + right click a hologram to open its menu. Only players who can change it (permission
`catamines.hologram`, or `catamines.hologram.<mine>` for one mine) can click it; for everyone else holograms stay
something to look at and never get in the way of mining.

`/cm hologram edit <mine> [number]` opens it too: the hologram with that number (1 is the first one in the list),
or without a number the one nearest to you, or the list of the mine's holograms. In the mine's menu it's the
**Holograms** button. Click one to change it:

- **Preset:** pick one of the [presets](#presets-and-defaults) of `holograms.yml`.
- **Shown:** show or hide it for some variants, see [Holograms for some variants](#holograms-for-some-variants).
- **The look of its text:** size and alignment, outline and shadow, background, and visibility (opacity, brightness, seen
  through walls).
- **Lines:** add text lines, move them (shift click) and remove them (Q). Click an item in your inventory to add it as
  a floating item. Right click a text line to give it its own look, or several texts that take turns.
- **Facing**, **movement** (floating and spinning), **view range and line spacing**, and moving the hologram to
  where you stand.

Left click switches to the next common value, right click opens a window with all values of the button, and `Q` goes back
to the preset's or the default.

Each button says where its value comes from: set on this hologram, from its preset, or the default of `holograms.yml`.

### Big titles, items and animations

A big outlined title over a few small lines, with a spinning pickaxe, floating up and down:

```yaml
holograms:
  - world: world
    x: 100.5
    y: 72
    z: 100.5
    float: 0.2
    background: none
    lines:
      - text: "<gradient:#ffb000:#ff6a00><bold>MINE #1"
        size: 4
        outline: "#3b1f00"
        outline-width: 2
        shadow: false
      - frames: [ "<gray>Resets in <white><mine.next-reset>", "<gray><white><mine.remaining-percent>%</white> left" ]
        frame-time: 3s
      - { item: diamond_pickaxe, size: 0.75, spin: 4s }
```

The settings on the hologram itself (`background: none` here) are for all its text lines; a line can set its own.

| Setting | What it does |
|---|---|
| `size` | How big the text is: `1` is normal, `4` is a big title (0.1 to 10). |
| `outline`, `outline-width` | A border around the letters: a color name like `black` or `gold`, or `#rrggbb`. The width is 1 to 3. |
| `shadow` | The text's shadow, `true` or `false`. |
| `background` | `default` (see-through black), `none`, `#rrggbb`, or `#aarrggbb` where the first two digits say how solid it is (`ff` = fully). |
| `opacity` | How solid the text is, 10 to 100 percent. |
| `brightness` | `15` keeps it bright at night and in caves (0 to 15). |
| `see-through` | `true`: seen through blocks. |
| `align` | `left`, `center` or `right`, for text that wraps. |
| `line-width` | How wide a line gets before it wraps (default 200). |
| `frames`, `frame-time` | Instead of `text`: several texts that take turns, each for `frame-time` (default 3s). |

On the hologram:

| Setting | What it does |
|---|---|
| `facing` | `player` (always faces you, the default), `vertical` (turns sideways, stays upright), `horizontal` (only tilts) or `fixed` (doesn't move; `yaw` says where it faces, `pitch` tilts it). |
| `float`, `float-time` | Floats up and down by this many blocks, once every `float-time` (default 3s). |
| `spin` | Turns around once in this time, like `8s`. Looks best with `facing: fixed`. `off` turns off a preset's spin. |
| `view-range` | How far away it can be seen, in blocks (default 64). |
| `spacing` | Extra room between lines, in blocks. |

Items and blocks are lines too: `{ item: diamond_pickaxe }` (any item, also `"@name"` from `/cm item save`) or
`{ block: diamond_ore }`. Three words show the mine's icons instead, so one preset fits every mine:

- `{ item: icon }`: the mine's icon from the menus (its main block, unless you gave it another icon)
- `{ item: variant }`: the icon of the [variant](#variants) the mine has now
- `{ item: next-variant }`: the icon of the variant the next reset fills, like a gold block when the jackpot is next

The block changes by itself after each reset. Give a variant its own icon in its menu to choose what shows. Item lines
have `size` (1 = a block), `spin` (a time), `glow` (a color) and `brightness`.

Holograms need no other plugin. They're not saved in the world, so removing CataMines leaves nothing behind.

### Holograms for some variants

A hologram can show only for some [variants](#variants), or hide for them: by the variant the mine has **now**, or
the one the **next** reset fills. Two holograms in the same place swap when the jackpot is coming:

```yaml
holograms:
  - world: world
    x: 100.5
    y: 72
    z: 100.5
    preset: title
    hide: { next: jackpot }       # the normal one goes away while the jackpot is next
  - world: world
    x: 100.5
    y: 72
    z: 100.5
    show: { next: jackpot }       # and this one takes its place
    lines:
      - { text: "<gold><bold>JACKPOT NEXT!", size: 3, outline: black }
      - "<yellow>in <mine.next-reset>"
```

- `show: { next: jackpot }`: only while the next reset fills `jackpot`. Keep just this one for a hologram that only
  comes up before a special variant.
- `show: { now: jackpot }`: only while the mine has `jackpot`, like "JACKPOT ACTIVE".
- `hide:` works the same the other way around.
- A list is fine: `show: { next: [jackpot, mega] }` shows for either.
- `now` and `next` together must both match: `show: { now: main, next: jackpot }`.

In the menu it's the **Shown** button at the top: click each variant until it says what you want, press `Q` on
the button to always show it again. A hidden hologram can still be changed with `/cm hologram edit`. Renaming or deleting
a variant changes its holograms too.

### Presets and defaults

So that every hologram doesn't need its own settings, `holograms.yml` (next to `config.yml`) has the look all
holograms start with (`defaults`) and named looks to pick from (`presets`). These come with it:

| Preset | What it shows |
|---|---|
| `title` | The name big and outlined, the countdown and blocks left taking turns below. |
| `block` | The name over the mine's block, turning, and the countdown. |
| `crystal` | The mine's block small, floating and turning with a glow, over the name and countdown. |
| `board` | An info board on a dark panel: name, countdown, blocks left, players mining and the variant. |
| `progress` | How much is left as a big percentage, with the countdown below. |
| `ticker` | One small line that switches between the name, countdown, blocks left and players. |
| `top` | The mine's top 3 miners (needs [PlaceholderAPI](integrations.md#placeholderapi)). |
| `minimal` | Name and countdown on one line. |

Give a new hologram a preset right away:

```
/cm hologram add gold title
```

or later with `/cm hologram preset gold title` (`none` to take it off) or the **Preset** button in its menu.

A hologram shows what it sets itself first, then what its preset sets, then the default of `holograms.yml`. Lines go
as a whole: a hologram with its own lines shows only those, else its preset's, else the default's, else the
language file's. Changing one setting in a preset changes every hologram using it after `/cm reload`.

Presets take every setting from the tables above except the position, `preset`, `show` and `hide`. Make your own by copying one
in `holograms.yml` and giving it a new name (lowercase letters, digits, `-` and `_`):

```yaml
presets:
  shiny:
    background: none
    brightness: 15
    float: 0.1
    lines:
      - { text: "<aqua><bold><mine.display-name>", size: 2.5, outline: "#003344" }
      - "<gray>Resets in <white><mine.next-reset>"
      - { item: diamond, size: 0.75, spin: 4s, glow: aqua }
```

## Copying a mine

Servers often have many mines that only differ in their blocks. Build one, then copy it:

- `/cm copy gold iron`: a new mine `iron` with everything of `gold` (blocks, variants, rules, settings, timer,
  holograms) at your WorldEdit selection. Its first region becomes the selection; other regions and holograms move
  along.
- `/cm copy gold iron here`: the whole mine moves so the middle of its floor is where you stand. For mines whose first
  region is a schematic, and when the new place has no selection yet.

The copy is filled right away. Then change its blocks with `/cm set iron ...` or in the menus.

## Mining stats

CataMines counts the blocks every player mines, in total and per mine (not in creative mode). Counts are kept in
`data/stats.yml` and follow a mine when it's renamed.

- `/cm stats [player]`: your or a player's blocks, per mine.
- `/cm top [mine]`: the 10 players who mined the most, everywhere or in one mine.
- [Placeholders](integrations.md#placeholderapi) for scoreboards and leaderboard holograms, like
  `%catamines_top_1_name%` and `%catamines_top_1_blocks%`, and `<stats.blocks>` in [rules](rules/placeholders.md), for
  rewards like "every 1000 blocks".

The lines of a [hologram](#holograms) with the top 3 of a mine (with PlaceholderAPI):

```yaml
lines:
  - "<gold>Top miners"
  - "<yellow>1. %catamines_top_1_name_gold% <gray>%catamines_top_1_blocks_gold%"
  - "<yellow>2. %catamines_top_2_name_gold% <gray>%catamines_top_2_blocks_gold%"
  - "<yellow>3. %catamines_top_3_name_gold% <gray>%catamines_top_3_blocks_gold%"
```
