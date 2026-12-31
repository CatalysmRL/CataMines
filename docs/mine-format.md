# CataMines v3 mine format

Design spec for mine files (`format-version: 1`). Changes to the format after the first release raise the version
and come with a migration.

## Concepts

| Term | Meaning |
|---|---|
| **Mine** | A named set of regions that regenerate. One file per mine: `plugins/CataMines/mines/<name>.yml`. |
| **Region** | A named shape: any WorldEdit selection, or a schematic placement. Defined once per mine. |
| **Variant** | One possible outcome of a reset. A reset rolls one variant (by default by weight) and runs its steps. |
| **Step** | "Fill region X with this content." Steps run in order; later steps overwrite earlier ones where regions overlap. |
| **Block entry** | One block in a step's `blocks:` list, with a weight and optional triggers. |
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
          - { block: stone, weight: 65 }
          - { block: diamond_ore, weight: 35 }

  jackpot:
    weight: 10
    steps:
      - fill: cube
        blocks: *ores
      - fill: center
        blocks:
          - block: diamond_block
            weight: 100
            on-break:
              - message{m="&bYou found a rare diamond block!"} @trigger

reset:
  timer: 10m
  remaining: 25%

on-reset:
  - message{m="&7<mine.display-name> &7has been reset."} @playersNearMine{d=10}
```

## Mine

| Key | Type | Default | |
|---|---|---|---|
| `format-version` | int | required | Used by migrations. |
| `name` | string | file name | `[A-Za-z0-9_-]+`, unique. |
| `display-name` | string | `name` | `&` colors. |
| `icon` | item | picked | The item shown for the mine in the menus, in `/give` syntax (`diamond_pickaxe`, `player_head[profile={...}]`) or a library item (`@name`). Without it, the icon of the variant picked most often. In the mine menu, click an item in your inventory to use it. |
| `regions` | map name → region | required | |
| `variants` | map name → variant | required | Rolled with `variants-roll`. |
| `variants-roll` | roll mode | `weighted` | See [Roll modes](#roll-modes). |
| `reset` | reset conditions | none | Without any, the mine only resets manually. |
| `on-<trigger>` | rules | none | Mine-level triggers, see [Triggers](#triggers). |
| `settings` | settings | defaults | See [Settings](#settings). |
| `holograms` | list | none | Floating text, items and blocks at the mine (display entities, not saved in the world), see "Holograms". Set with `/cm hologram` or the menu. |
| `drops` | list or section | none | Extra drops for every block of the mine (also pattern and schematic steps), on top of the blocks' own: like a block's `drops`, but they never replace the vanilla drops (no `replace`). See "Drops". |
| `block-settings` | list | none | Drops, rules, hits, hardness, xp and glow for blocks that aren't in the `blocks:` list of the step that placed them: from `pattern:` and schematic steps, or put there by rules (`setblock`). Block entries without `weight`. See "Block settings". |

## Regions

Any WorldEdit selection type, plus schematics. Coordinates are `[x, y, z]` (or `[x, z]` where noted).

| `type` | Keys |
|---|---|
| `cuboid` | `min`, `max` |
| `poly2d` | `points: [[x, z], ...]`, `min-y`, `max-y` |
| `ellipsoid` | `center`, `radius: [rx, ry, rz]` (a sphere is an ellipsoid with equal radii); optional `min-y`, `max-y` cut it: only the layers from `min-y` to `max-y` (both included) belong to it, like a dome on the ground. Set with `/cm region cut <mine:region> below\|above <y\|here>` or `none` |
| `cylinder` | `center`, `radius: [rx, rz]`, `min-y`, `max-y` |
| `convex` | `points: [[x, y, z], ...]` |
| `schematic` | `file` (in `plugins/CataMines/schematics/`), `origin`, optional `rotate: 0/90/180/270` |

All regions also take `world`. Region names follow the same rules as mine names.

A step on a `schematic` region without `blocks:`/`pattern:` pastes the schematic as it is. With `blocks:` or a
`pattern:`, it fills the schematic's shape (its non-air blocks, rotated and placed like a paste) instead, so a
dome or statue can refill with ores. Regions are added with `/cm region add <mine> <name> [clipboard|schematic]`
(your WorldEdit selection, or a schematic, see below), moved with `/cm redefine` and removed with
`/cm region remove <mine:region>` (only when no step uses them), or in the GUI.

The schematic argument of `/cm create` and `/cm region add` is one of:

- `clipboard`: the player's WorldEdit clipboard, saved as `schematics/<mine or region>.schem` (`-2`, `-3`, ... if
  taken). A clipboard turned with `//rotate` keeps that as `rotate:`; flipped, or turned by an angle that isn't a
  multiple of 90, is refused.
- a file in `plugins/CataMines/schematics/`.
- a file in WorldEdit's schematics folder (with FAWE also the player's own folder in it), copied into
  `plugins/CataMines/schematics/` on use.

It's placed where `//paste` would put it: the clipboard's origin (where you stood when copying) goes to where you
stand.

A step is filled with a pattern with `/cm pattern <mine[:variant[:region]]> <pattern>` (a region no step of the
variant fills yet gets a new step), or in the GUI.

## Variants

| Key | Type | Default | |
|---|---|---|---|
| `weight` | number > 0 | `1` | Relative: `90`/`10` and `9`/`1` are the same odds. |
| `icon` | item | picked | The item shown for the variant in the menus, like the mine's `icon`. Without it, the rarest block of its last step. |
| `steps` | list of steps | required | May be empty (`steps: []`): the variant places nothing. |
| `steps-roll` | roll mode | `all` | `all` runs every step in order, each with its own `chance`. |
| `on-<trigger>` | rules | none | Variant-level triggers. |

## Steps

| Key | Type | | |
|---|---|---|---|
| `fill` | region name | required | |
| `blocks` | list of block entries | one of `blocks`/`pattern` | Editable in the GUI; supports per-block triggers. |
| `pattern` | WorldEdit pattern | one of `blocks`/`pattern` | Anything `//set` accepts (`##ores`, `50%stone,50%andesite`, ...). Passed to WorldEdit/FAWE as is. Set with `/cm pattern` or in the menus, `N%block,...` and a block tag (`##oak_logs`, weight 1 per block) become a block list instead; in the file only `N%block,...` does. |
| `chance` | 0-100 | `100` | Percent of resets the step runs in (`100` = every reset), e.g. a glass cube with a diamond core in 10% of resets. With `steps-roll: weighted` it is the weight. |
| `refill` | `all` / `air` | `all` | `air`: only refill mined-out (air) spots, keep blocks that are still there. Not for steps that paste a schematic. |
| `regenerate` | `none` / `instant` / a time | the mine's | This step's own `regenerate` (see Settings), e.g. only the ore layer of an arena grows back. |
| `regenerate-block` | `roll` / `same` | the mine's | This step's own `regenerate-block`. |
| `regenerate-placeholder` | a block / `none` | the mine's | This step's own `regenerate-placeholder`. |
| `on-<trigger>` | rules | none | Step-level triggers. With `pattern:`, rules use `match:` to pick blocks. |

A `pattern` that is only `N%block,N%block,...` is read as a `blocks:` list (so the GUI can show it) and saved
as `blocks:`.

### Block entries

| Key | Type | | |
|---|---|---|---|
| `block` | block | required | WorldEdit block syntax incl. states and NBT: `oak_stairs[facing=north]`, `player_head{profile:{name:"Notch"}}`, or a plugin block by id (`oraxen:ruby_ore`, see below). |
| `weight` | number > 0 | required | Relative weight within the step. |
| `vein` | `N` or `N-M` (1-10000) | none | Blocks of this kind lie together in veins of this many blocks instead of scattered, see below. |
| `on-<trigger>` | rules | none | Only fire for this block **as placed by this step**. |
| `drops` | list or section | none | Custom drops, see below. |
| `match-by` | `type`, `states`, `nbt` | `type` | Which broken blocks count as this entry (for its rules, drops and the blocks left), see below. |
| `hardness` | number 0.01-1000 | `1` | How long one hit takes compared to normal: `2` twice as long, `0.5` half. Efficiency, Haste and the tool still count. |
| `hits` | whole number 1-10000 | `1` | How many times the block must be mined before it breaks, see below. |
| `xp` | `vanilla`, `N` or `N-M` | the mine's `xp` setting | The experience it drops: what vanilla drops, a number of points, a random amount in a range, or `0` for none. Silk Touch and Fortune don't change a set amount. |
| `glow` | `true` or a color | none | A glowing outline on its blocks, seen through walls (`reset/GlowingBlocks`): a block display of the block while a player sees it (shared by all who do), a little smaller and inside it, glowing in the color (`true` white, chat color names, `#rrggbb` exactly). Looked for after every reset, on mine changes and when chunks load (3 ms per tick), removed when the block is broken or changes (checked every 2 s). Each player sees the nearest ones (`glow-range`, `glow-limit`). Not for `pattern:` steps. |
| `glow-range`, `glow-in-mine` | like the settings | the mine's | The settings for this entry's glow only. Only with `glow`. |

In the block list menu, a block can be added from an item in the inventory (the item components the game turns
into block data when placing it: `profile`, `container`, `block_entity_data`, `block_state`) or from the block the
player looks at (read with WorldEdit: states that differ from the default, and the block entity NBT without its
position). Empty lists and compounds are left out of the NBT. A block of a type the list already has gets
`match-by: nbt` (with NBT) or `states` (with states).

**Hardness and hits.** With `hardness`, a player digging the block breaks it slower or faster (the game itself shows
it, with the normal cracks). With `hits: 5`, mining the block four times only cracks it more; the fifth time it
breaks. Every hit but the last runs `on-hit` rules (`<hit.number>`, `<hit.left>`, `<hit.total>`) and wears the tool
down; only the last hit runs `on-break`, gives drops and counts for the blocks left. Everyone near sees the cracks; the
players hitting it (and with `hit-range` everyone near) also see the hits left, which changes for all of them with
every hit (`hit-display` in the settings). The damage stays until the block breaks or
the mine resets, not over restarts. In creative mode blocks break right away. Both work together: `hardness: 2` with
`hits: 5` is five slow hits.

```yaml
- block: player_head{profile:{name:"Ruby"}}
  match-by: nbt
  weight: 1
  hardness: 2
  hits: 5
  on-hit:
    - sound{s=block.anvil.land, volume=0.3}
```

**Veins.** `vein: 6-14` groups an entry's blocks into uneven patches of that size, at new spots every reset
(`engine/VeinPlanner`, planned per step and reset, `worldedit/VeinPattern`). The entry keeps its share: veins are
placed until it has as many blocks of the step's region (or schematic shape) as its weight says. The last vein is
placed whole or not at all, by chance, so in a small region the share is only right on average. Entries without
`vein` are scattered over the rest by their weights; if every entry has one, the one with the highest weight fills
the rest. Veins of the same block can touch, and end at the region's edge. With `refill: air` they're planned over the
whole region but only fill the mined-out spots. A block that grows back (`regenerate-block: roll`) is picked on its
own by the weights. Not in `block-settings`.

```yaml
blocks:
  - { block: stone, weight: 85 }
  - { block: andesite, weight: 8, vein: 20-40 }
  - { block: coal_ore, weight: 5, vein: 6-14 }
  - { block: diamond_ore, weight: 2, vein: 2-6 }
```

**`match-by`.** By default a broken block is this entry if it has the same type: redstone ore that lit up when it was
hit is still the `redstone_ore` entry, a log is still the log whatever way it faces. Two entries with the same type
in one step can't be told apart that way, so that's an error if one of them has rules or drops.

- `states`: the type and the block states written in `block` must match; states not written there don't matter.
  `note_block[instrument=basedrum,note=5]` is that note block whether it's powered or not.
- `nbt`: like `states`, and the NBT written in `block` must be on the block. More NBT may be there (the game adds
  some). Lists only need the written elements somewhere in them. For heads with skins:
  `player_head{profile:{name:"Ruby"}}`.

The most specific entry wins: `nbt` entries are checked first, then `states`, then `type`. Among those, entries that
name more states (and NBT) come first, then file order decides. So `oak_stairs[waterlogged=true]` is checked before
a plain `oak_stairs` with `match-by: states`, and a plain `note_block` entry catches all note blocks that none of the
`states` entries matched.

Blocks of plugins like ItemsAdder, Oraxen or Nexo are vanilla block states with their own texture (mostly note
blocks, mushroom blocks or tripwire). They can be written by id: `itemsadder:namespace:id`, `oraxen:id`, `nexo:id`,
`mmoitems:N` (`items/ItemHooks` resolves the id to the plugin's block state when the mine is compiled, and such an
entry always matches by all states of it). For other plugins, write the state they use for the block (F3 shows it)
and set `match-by: states`. WorldEdit places it, the plugin gives it its texture, hardness and drops, and CataMines
tells the blocks apart for rules and drops. Furniture (entities) can't be placed in a mine.

```yaml
blocks:
  - block: redstone_ore            # lit or not
    weight: 60
    drops:
      - item: redstone
        amount: 4-6
  - block: note_block[instrument=basedrum,note=5,powered=false]
    match-by: states               # a custom ore of a resource pack plugin
    weight: 5
  - block: player_head{profile:{name:"Ruby"}}
    match-by: nbt
    weight: 1
```

### Block settings

Only `blocks:` steps have block entries. Blocks from a `pattern:` step, a schematic, or a rule (`setblock`) can get
the same options from the mine's `block-settings:` list: entries like a block entry, without `weight` and `vein` (`block`,
`match-by`, `hardness`, `hits`, `xp`, `glow`, `glow-range`, `glow-in-mine`, `drops`, `on-<trigger>`). A broken
block uses the entry of the step it came from if it has one, else the first matching `block-settings` entry (most
specific first, like a step's entries), else none. The step, variant and mine rules run either way. A block can
only be listed once. `glow` works for these blocks in every step's region, and for blocks `setblock` puts there.

```yaml
variants:
  main:
    steps:
      - fill: main
        pattern: "##stone_ore_replaceables"   # from a block tag: no entries
block-settings:
  - block: amethyst_block                     # spawned by a rule
    hits: 5
    glow: light_purple
    drops:
      - item: amethyst_shard
        amount: 2-4
  - block: deepslate
    xp: 2
```

In the menus: **Block settings** in the mine menu. A pattern or schematic step's menu lists the blocks it places, a
click sets one up.

### Drops

```yaml
- block: diamond_ore
  weight: 35
  drops:                                  # a list replaces the vanilla drops
    - item: diamond
      amount: 1-2
      fortune: true
      if: [ "!enchant{e=silk_touch}" ]
    - item: diamond_ore
      if: [ "enchant{e=silk_touch}" ]
    - item: "@legendary_key"
      chance: 0.01
      on-drop:                            # rules that run when it drops
        - sound{s=ui.toast.challenge_complete} @trigger
        - title{t="<gold>Legendary key!", s=""} @trigger
    - { item: emerald, chance: 5 }
- block: stone
  weight: 65
  drops:                                  # a section can keep them
    replace: false                        # default true
    roll: each                            # each (default) or weighted, see below
    items: [ { item: coal, chance: 10 } ]
```

| Item key | Type | Default | |
|---|---|---|---|
| `item` | item | required | Vanilla `/give` syntax: `diamond`, `diamond_sword[enchantments={sharpness:5}]`. Also `@name` (item library) and other plugins' items: `itemsadder:namespace:id` (the namespace may be left out), `oraxen:id`, `nexo:id`, `mmoitems:TYPE:ID` (items/ItemHooks, one class per plugin in items/hooks; only used when that plugin is enabled). The same everywhere an item goes (`give`, `drop`, `holding`, `hasitem`, `icon`); `holding`/`hasitem` match them by their id, not exactly. Mines are compiled again once ItemsAdder, Oraxen or Nexo finished loading their items. A plain string works for `item` alone. |
| `table` | name | instead of `item` | A table of `drop-tables.yml` (see "Drop tables"): its items are rolled like they were here. `amount` is how often it rolls. No `fortune`, `owner`, `glow`, `beam`, `beam-style`, `show-name` or `on-drop` (the table's items have their own). |
| `amount` | `N`, `N-M` or math | `1` | Random within the range. Math with placeholders (`"1 + <var.player.luck>"`) is worked out for the player who mined; a fraction is a chance for one more, 0 or less drops nothing. |
| `chance` | 0-100 or math | `100` | Percent chance this item drops (every item rolls on its own). With `roll: weighted` it is the weight. `5%` works too. Math with placeholders (`"0.5 * (1 + <var.player.luck>)"`) is worked out on every break: 100 or more always drops, 0 or less never. |
| `owner` | `true` or a time | none | Only the player who mined it can pick it up: until it's gone (`true`) or for a while (`30s`, `5m`). Mobs and hoppers still can. Only for items on the ground (`drops-to: inventory` puts them in the inventory). |
| `pity` | tries | none | Bad luck protection: drops at the latest on this try (2 to 1000000). A try is every roll of this item (its `if` held); a drop (by chance or pity) starts the count over. Counted per player and `item` (or `table:<name>`), the same in every mine, kept in `pity.yml`. Only in lists that roll `each`. `<drop.tries>` in `on-drop` is the try it dropped on. |
| `glow` | `true` or a color | none | A glowing outline while it lies on the ground: `true` for the color of its name (white for plain items), one of the 16 chat colors (`gold`, `light_purple`, ...) or `#rrggbb` (glows in the nearest of those). Uses teams on the main scoreboard (`catamines_glow_<color>`): players shown another scoreboard see white. |
| `beam` | `true` or a color | none | A column of particles above it while it lies there (64 blocks around), any `#rrggbb`. At most 100 at once, the oldest stops. |
| `beam-style` | `particles` or `pillar` | `particles` | `pillar`: instead of particles, a full-bright stained glass pillar 40 blocks tall (a block display riding the item, the nearest of the 16 glass colors, seen about 250 blocks away). Needs `beam`. |
| `show-name` | `true` or text | none | A name floating above it: `true` for the item's own, or MiniMessage with rule placeholders (no command clicks). |
| `fortune` | boolean | `false` | Fortune multiplies the amount like vanilla ores (1 to level + 1, Fortune III averages 2.2x). |
| `if` | conditions | none | All must hold, e.g. `enchant{e=silk_touch}`, `tool{type=pickaxe}`, `permission{p=vip}`. |
| `on-drop` | rules | none | Run when this item drops, after it was handed out (like `on-break`, `@trigger` is the player). `<drop.item>` and `<drop.amount>` say what dropped, `<drop.tries>` the try it dropped on (with `pity`, else 1). No `match:`. |

`roll` in the section form picks the items: `each` (default) rolls every item's `chance` on its own, so several
or none can drop; `weighted` (or `weighted{count=N}`, `weighted{count=N-M}`) drops exactly one (N, N to M) of the items whose `if` holds, with
the chances as weights. A beacon that drops itself 90% of the time and an enchanted beacon otherwise:

```yaml
drops:
  roll: weighted
  items:
    - { item: beacon, chance: 90 }
    - { item: "@enchanted_beacon", chance: 10 }
```

`chance` (more than 0, up to 100, default 100) in the section form rolls the whole list only that often, before
the items: `{ roll: weighted, chance: 5, items: [...] }` drops one item on 5% of breaks. Also for a mine's drops and
drop tables. A list that misses doesn't count tries for `pity`.

### Item library

Detailed items (names, lore, enchantments, custom data, player heads) don't need to be written out. Hold the
item and run `/cm item save <name>`; it's stored in `plugins/CataMines/items.yml` and keeps working
across Minecraft updates. Items can also be written there by hand in `/give` syntax
(`my_item: { item: "diamond[...]" }`). Use them anywhere an item goes as `@name`:

```yaml
drops:
  - { item: "@rare_pickaxe", chance: 1 }       # quotes are needed: YAML can't start a value with @
on-break:
  - give{item=@vip_key}
```

`/cm item give <name> [player] [amount]`, `/cm item list`, `/cm item delete <name>`. Saving or deleting an item
updates the mines that use it; after editing `items.yml` by hand, `/cm reload`. `holding{item=@name}` matches the
item exactly.

Drops follow `settings.drops-to`, don't drop in creative mode, and don't depend on the tool (use `if:` or
`break-requires`). Vanilla XP still drops. The `drop`/`give`/`canceldrops` actions still work for rewards in rules.

### Drops for the whole mine

A mine's own `drops:` (at the top of the file) and `drops:` under `mine-defaults` in `config.yml` drop from every
block of the mine, also of pattern and schematic steps, on top of the block's own drops. The block's own roll first,
then the mine's, then the defaults'. They never replace the vanilla drops; `canceldrops` stops them too. A list rolls
`each`; the section form takes `roll` and `items`.

```yaml
drops:
  - { item: "@mine_key", chance: 0.5, owner: 30s }
```

### Drop tables

`plugins/CataMines/drop-tables.yml` holds named drop lists, written like a mine's `drops:`. Any drops use one with
`table: <name>`; tables can use other tables (not themselves). Mines are checked with the tables they use, and
`/cm reload` re-reads the file.

```yaml
# drop-tables.yml
keys:
  - { item: "@vote_key", chance: 1, owner: 30s }
  - { item: "@rare_key", chance: 0.1, owner: true }
gems:
  roll: weighted
  items:
    - { item: emerald, chance: 70 }
    - { item: diamond, chance: 30 }

# config.yml: keys from every block of every mine
mine-defaults:
  drops:
    - table: keys
```

## Holograms

`holograms:` is a list. Only `world`, `x`, `y` and `z` are needed; the position is the bottom of the hologram (lines
stack up from there). Text display, item display and block display entities, never saved with the world, plus an
interaction entity over it that only players with `catamines.hologram` (or `catamines.hologram.<mine>`) see: they
sneak + right click it to open the hologram's menu.

```yaml
holograms:
  - world: world
    x: 100.5
    y: 72
    z: 100.5
    facing: vertical          # player (default) | vertical | horizontal | fixed
    float: 0.2                # floats up and down by this much (blocks)
    background: none          # the style keys here are the default for every text line
    lines:
      - text: "<gold><bold>MINE #1"
        size: 4
        outline: "#3b1f00"
        outline-width: 2
        shadow: false
      - frames: [ "<gray>Resets in <white><mine.next-reset>", "<gray><mine.remaining-percent>% left" ]
        frame-time: 3s
      - { item: diamond_pickaxe, size: 0.75, spin: 4s, glow: aqua }
      - "<gray>A plain line"
```

| Hologram key | Type | Default | |
|---|---|---|---|
| `world`, `x`, `y`, `z` | | required | Where its bottom is. |
| `preset` | name | none | A preset from `holograms.yml` (see "Hologram presets and defaults"). Keys the hologram sets itself go over the preset's. |
| `show` | `{ now: ..., next: ... }` | none | Only shown for these variants: `now` the ones the mine has (filled by the last reset), `next` the ones the next reset fills. Each is a variant or a list of them, one is enough; with both keys both must match. Renaming or deleting a variant changes them too. |
| `hide` | `{ now: ..., next: ... }` | none | The same the other way around: hidden when it matches. A hologram is shown when `show` matches (or isn't set) and `hide` doesn't (or isn't set), checked every second and after each reset. |
| `lines` | list | the language file's `mine.hologram` | Top to bottom. A line is a string (MiniMessage with rule placeholders, worked out without a player), a text line (below) or an item line (below). |
| `facing` | `player`, `vertical`, `horizontal`, `fixed` | `player` | `player`: always faces the viewer. `vertical`: turns sideways to them, stays upright. `horizontal`: tilts up and down only. `fixed`: doesn't move, faces `yaw`. Items that don't spin turn sideways like `vertical` (flat items would be invisible from the side); blocks never turn. |
| `yaw`, `pitch` | degrees | 0 | With `facing: fixed`: where it faces (0 = south, 90 = west) and its tilt. |
| `view-range` | 1-512 blocks | 64 | How far away it's seen (scaled by the client's entity distance). |
| `spacing` | -1 to 2 blocks | 0 | Extra room between lines. |
| `float` | 0-5 blocks | 0 | Floats up and down by this much, smoothly. |
| `float-time` | time | `3s` | How long up and down once takes. |
| `spin` | time or `off` | `off` | The whole hologram turns around once in this time (`8s`). Text turns edge-on on the way; looks best with `facing: fixed`. `off` also turns off a preset's or default's spin. |
| style keys | | | The look of every text line (below); lines can set their own. |

Text line keys (a map with `text` or `frames`):

| Key | Type | Default | |
|---|---|---|---|
| `text` | text | | The line. |
| `frames` | list of texts | | Instead of `text`: they take turns. |
| `frame-time` | time | `3s` | How long each frame shows (at least `0.5s`). |
| `size` | 0.1-10 | 1 | Text size. |
| `shadow` | boolean | `true` | Drop shadow. |
| `outline` | color or `none` | `none` | A border around the letters: a chat color name (`black`, `gold`, ...) or `#rrggbb`. Drawn as 8 copies of the text in that color, a pixel around it and just behind it. |
| `outline-width` | 1-3 | 1 | How thick, in the font's pixels. |
| `background` | `default`, `none`, `#rrggbb`, `#aarrggbb` | `default` | Minecraft's see-through black, none, a color drawn just as see-through, or a color with its own opacity (`ff` = solid). |
| `opacity` | 10-100 | 100 | How solid the text is, in percent. |
| `brightness` | 0-15 | the light there | A fixed light level (`15` = full bright, also at night). |
| `see-through` | boolean | `false` | Seen through blocks. |
| `align` | `left`, `center`, `right` | `center` | How the rows of one text block line up (text that wraps, or several lines with the same look). |
| `line-width` | 10-1000 | 200 | How wide a row gets (in the font's pixels) before it wraps. |

Consecutive text lines with the same look are one text display. A line's style keys go over the hologram's; the
hologram's over the defaults. A text with `<br>` has more rows; a row that wraps (longer than `line-width`) makes
the stack overlap, so give long lines a bigger `line-width`.

Item line keys (a map with `item` or `block`):

| Key | Type | Default | |
|---|---|---|---|
| `item` | item | | Anything an item string can be (`diamond_pickaxe`, `"@my_item"`, `nexo:ruby`, a player head with its profile), or one of the mine's icons, so one preset fits every mine: `icon` (the mine's icon from the menus: its own `icon:`, else picked from its blocks), `variant` (the icon of the variant it has now) or `next-variant` (the icon of the variant the next reset fills, so the hologram shows what's coming, like a jackpot). With several variants in one reset, the first one's. Redrawn when it changes. |
| `block` | block | | Instead of `item`: a block with states, no NBT (`oak_log[axis=x]`). |
| `size` | 0.1-10 | 1 | 1 = a block. |
| `spin` | time | none | Turns around once in this time (at least `0.5s`). |
| `glow` | color | none | A glowing outline: a chat color name or `#rrggbb`. |
| `brightness` | 0-15 | the light there | A fixed light level. |

Floating and spinning send each display its next position every 5 ticks; the client moves it smoothly. The text is
updated every second, on the tick a countdown second changes and when a frame changes.

### Hologram presets and defaults

`holograms.yml` (next to `config.yml`) has the look every hologram starts with under `defaults`, and named looks
under `presets`. Both take every hologram key except `world`, `x`, `y`, `z`, `preset`, `show` and `hide`:

```yaml
defaults:
  background: none
presets:
  title:
    float: 0.1
    lines:
      - { text: "<gold><bold><mine.display-name>", size: 3, outline: black }
      - "<gray>Resets in <mine.next-reset>"
```

A hologram shows its own keys, then its preset's, then the `defaults`, then the defaults in the tables above.
`lines` count as one key: a hologram with its own lines shows only those, one without shows its preset's, then the
`defaults`', then the language file's `mine.hologram`. Line style keys go over the merged hologram's.

Preset names are lowercase letters, digits, `-` and `_`. A hologram whose preset isn't in `holograms.yml` shows the
default look (the console says so once). The file is made with the bundled presets when it's missing and never
changed by updates. `/cm reload` re-reads it and redraws the holograms; with problems, the previous looks stay in use.


## Roll modes

Used by `variants-roll` and `steps-roll`.

| Mode | Behavior |
|---|---|
| `weighted` | Pick exactly one entry by `weight`. |
| `weighted{count=N}` | Pick N different entries by `weight`. |
| `weighted{count=N-M}` | Pick a random number from N to M (each as likely, at most the number of entries), then that many by `weight`. N can be 0, except for `variants-roll`. Counts go up to 1000. |
| `each` | Every entry rolls its own `chance` independently. |
| `all` | Every entry, in order. For steps: each still rolls its `chance` (default 100, so always). |
| `cycle` | The next entry each time, round-robin. |

## Reset conditions

```yaml
reset:
  timer: 10m              # s, m, h, d
  remaining: 25%          # blocks left: a percent (25%) or a number of blocks (100)
```

Any condition that is met resets the mine. `remaining` resets once that many blocks or fewer are left, so `0` resets
when the mine is fully mined. "Blocks left" is counted on reset and decremented on each break (cheap; blocks placed
or removed by other means aren't tracked).

## Settings

```yaml
settings:
  reset-teleport: top                  # top | none | location
  reset-teleport-location: { world: world, x: 110.5, y: 125, z: 110.5, yaw: 0, pitch: 0 }
  reset-style: rising                  # instant | rising | falling | from-north | from-east | from-south | from-west | outward | inward | random
  reset-time: 3s                       # how long a reset that isn't instant takes
  regenerate: none                     # none | instant | a time like 5s: mined blocks grow back
  regenerate-block: roll               # roll | same
  regenerate-placeholder: bedrock      # shown while a mined block grows back; none = empty
  drops-to: ground                     # ground | inventory
  full-inventory: drop                 # drop | owned | stop (drops-to: inventory)
  warnings: true                       # chat countdown before a timer reset
  warning-times: [60s, 20s, 5s]
  reset-message: true                  # a message after each reset
  countdown: bossbar                   # actionbar | bossbar | none (mines with a timer)
  bossbar-color: purple                # the boss bar: pink | blue | red | green | yellow | purple | white
  bossbar-style: notched-10            # progress | notched-6 | notched-10 | notched-12 | notched-20
  messages-to: "@server"               # who gets the warnings and reset message (a targeter)
  countdown-to: "@playersNearMine{d=10}" # who sees the countdown (a targeter)
  warning-text: "<aqua><mine> <gray>resets in <green><time>"   # optional, see "Language system"
  break-requires: [ "permission{p=mines.use}" ]
  break-denied: "&cYou can't mine here yet!"
  break-denied-display: actionbar      # chat | actionbar | subtitle
  break-denied-cooldown: 3s            # none = on every denied break
```

| Key | Default | |
|---|---|---|
| `reset-teleport` | `top` | Players inside a region that gets refilled: `top` puts them on top of that region (and of any layer the same reset fills there), `location` sends them to `reset-teleport-location`, `none` leaves them. |
| `reset-teleport-location` | none | Required for `reset-teleport: location`. `yaw`/`pitch` default to 0. |
| `reset-style` | `instant` | How a reset fills the mine: `instant` (all at once), `rising` (from the bottom up, a layer at a time), `falling` (from the top down), `from-north`, `from-east`, `from-south`, `from-west` (from that side across), `outward` (from the middle of the mine out, in growing shells), `inward` (from the outside in to the middle), `random` (block by block in random order). The middle is the middle of the whole mine. Every piece goes through all steps in order. Only while a player is within 96 blocks of the mine; without anyone around, it fills at once. Players in the way are moved like after any reset; with `rising` and `reset-teleport: top` they're lifted with each layer. Blocks mined while it fills don't count for the blocks left. The timer starts over when filling starts; `on-reset` rules and the reset message come when it's full, so they see the new blocks. |
| `reset-time` | `3s` | How long a `reset-style` other than `instant` takes, up to `10m`. |
| `regenerate` | `none` | What a mined block does until the next reset: `none` (stays gone), `instant` (a new block on the next tick, a one-block mine that is always there) or a time like `5s` (it grows back after that). It waits while a player or mob stands in the spot (`instant` puts who sank into it back on top instead, if there's room), and is skipped once the mine resets or something else is there. Placed without WorldEdit and without physics, NBT included. Blocks that grow back don't count as mined for the blocks left, so they never trigger a `remaining` reset (it only counts steps without `regenerate`). Steps can set their own. Blocks still waiting come back when the server stops. |
| `regenerate-block` | `roll` | What grows back: `roll` (a new pick from the step that placed the block, by the weights; a pattern block; for a pasted schematic its own block) or `same` (the broken block). |
| `regenerate-placeholder` | `none` | A block (no NBT) that stands in a mined block's place while it grows back after a time, like `bedrock`; not with `instant`. Players can't mine it (except in creative). When the time is up, the real block replaces it; a placeholder a reset left in place (`refill: air`) is replaced too. `none`: the spot is empty meanwhile. |
| `drops-to` | `ground` | `inventory` puts the drops of mine blocks into the player's inventory (what doesn't fit drops). Works with Fortune, Silk Touch and other plugins' drop changes. | The experience goes straight to the player too (Mending repairs with it).
| `full-inventory` | `drop` | With `drops-to: inventory`, what doesn't fit: `drop` (on the ground), `owned` (on the ground, owned by the player), `stop` (breaks are cancelled while the inventory has no free slot). The player gets the warning in the action bar (`mine.full-inventory`). |
| `full-inventory-text` | none | Own text for that warning instead of the language file's; `""` = none. |
| `glow-range` | `64` | How close (1-256 blocks, from the eyes to the middle of the block) players must be to see the mine's glowing blocks (`glow` entries and the `glow` action). It's the display's view range (64 blocks per 1), so the client shows and hides the glow, scaled by its entity distance. The server loads the displays earlier: half the range on top, 6 to 16 blocks. Loaded ones stay 2 blocks longer. |
| `glow-in-mine` | `false` | Glowing blocks are only shown to players while they are inside the mine (checked every 5 ticks). |
| `glow-limit` | `500` | How many of the mine's glowing blocks each player sees at most (1-5000), the nearest ones; `glow` entries and the `glow` action together. Blocks loaded early count too, after all that are in range. Worked out again every 5 ticks for players who moved or when the glowing blocks changed (`engine/GlowSpots`). |
| `xp` | `vanilla` | The experience mine blocks drop: `vanilla`, a number (`5`), a range (`2-6`) or `0` for none. A block entry's own `xp` goes first. Blocks of `pattern:` steps use this. |
| `drop-multiplier` | `1` | Multiplies the item drops of mine blocks (vanilla after Fortune, and `drops:`), 0 to 100; fractions are a chance for one more. Math with placeholders is worked out for the player who mined (unset variables are 0). Rule actions' items aren't multiplied. |
| `default-drops` | `true` | Whether `mine-defaults.drops` drop in this mine too, on top of its own. |
| `warnings` | `false` | Chat countdown at each of `warning-times` before a timer reset. |
| `warning-times` | 60s, 20s, 5s | When the warnings come. |
| `reset-message` | `false` | A message after each reset (any cause). |
| `countdown` | `none` | A countdown to the next reset for mines with a reset timer: `actionbar` (above the hotbar), `bossbar` (a boss bar that empties as the reset gets closer) or `none`. The action bar one waits 2 seconds after another CataMines text there (hits left, a full inventory, the `actionbar` action). PlaceholderAPI: `%catamines_countdown%` is the text for the mine the player is in or near. |
| `bossbar-color` | `green` | The color of the countdown's boss bar: `pink`, `blue`, `red`, `green`, `yellow`, `purple` or `white`. |
| `bossbar-style` | `progress` | The style of that boss bar: `progress` (solid), or with notches: `notched-6`, `notched-10`, `notched-12` or `notched-20`. |
| `messages-to` | `"@playersNearMine{d=5}"` | Who gets the warnings and the reset message: any player targeter (see the components table below), like `@playersInMine`, `@playersNearMine{d=10}`, `@playersInRegion{r=top}`, `@world` or `@server`. Run like an `on-warning` rule (no trigger player, from the middle of the mine). |
| `countdown-to` | `"@playersNearMine{d=5}"` | Who sees the countdown, a targeter like `messages-to`. Placeholders without a mine name (`%catamines_countdown%`, `%catamines_nextreset%`, ...) use the mine whose `countdown-to` picks the player: the one they're in, else the closest. Older files' `broadcast-distance: N` still loads as `@playersNearMine{d=N}` for both. |
| `warning-text`, `reset-text`, `countdown-text` | language file | Own texts instead of the language file's `mine.*` texts (the same for every player). `<mine>` is the display name, `<time>`/`<time-short>`/`<time-long>` the time left (see "Times"); rule placeholders like `<mine.next-reset>` work too. |
| `hit-display` | `text` | How the hits left of a block with `hits` are shown to the players hitting it: `text` (floating at the block, each player sees their own), `bossbar`, `actionbar` or `none` (only the cracks). The action bar stays while the player digs the block and is cleared as soon as they stop. |
| `hit-text` | language file | Own text for that display instead of `mine.hit` (blocks with up to 10 hits) and `mine.hit-many` (more, where the bar of at most 10 squares needs the count). `<hp>` is the hits left, `<max-hp>` all hits, `<bar>` a bar of them. |
| `hit-range` | none | Players within this many blocks (1 to 64) of a block that was hit see its hits left too, not only the players hitting it; every hit updates it for all of them, and near several such blocks they see the closest one. Without it, only the players hitting a block see it. |
| `break-requires` | none | Conditions (rule syntax) that must all hold to break a mine block, checked after protection plugins. Bypass: `catamines-admin.bypass` (not in `catamines.*`). |
| `break-denied` | none | Message when `break-requires` denies a break. |
| `break-denied-display` | `chat` | Where that message is shown: `chat`, `actionbar` or `subtitle` (the smaller title line). |
| `break-denied-cooldown` | `3s` | How long until the same player can get it again in the same mine; `none` or `0` sends it on every denied break. `on-break-denied` rules don't use it, they have their own `cooldown`. |

All settings are optional. What a mine doesn't set comes from `mine-defaults`, then from the defaults above.

## Mine defaults

`config.yml` has a `mine-defaults` section with `settings:`, mine-level triggers (`on-reset`, `on-warning`,
`on-break`) and `drops:`, written like in a mine file (hologram looks are in `holograms.yml`, see "Hologram presets
and defaults"). Settings and triggers apply to every mine that doesn't set
them itself; drops come on top of every mine's own (see "Drops for the whole mine"):

- settings key by key: a mine with only `drops-to: inventory` still gets the default countdown;
- triggers per trigger: a mine with its own `on-reset` doesn't get the default one. `on-warning: []` turns the
  default warnings off for a mine, `countdown: none` the default countdown, `default-drops: false` the default drops.

The defaults are never copied into mine files, so changing them changes every mine that uses them.
`/cm reload` re-reads them; with problems, the previous defaults stay in use and the problems are listed.

## Triggers

A trigger is a key `on-<name>` whose value is a list of rules. The "Levels" column says where it can be used. On a
variant, mine-wide triggers only run while that variant is the mine's current one (picked by the last reset). Drop
items have their own `on-drop` (see "Drops").

| Trigger | Fires when | `@trigger` is | Levels |
|---|---|---|---|
| `on-break` | A player breaks a block in the mine. | the player | all |
| `on-break-denied` | The mine's `break-requires` stopped a break (after the `break-denied` message, if there is one). On a variant: for blocks that variant placed. Not for breaks stopped by a protection plugin, a full inventory or `cancel`. | the player | mine, variant |
| `on-hit` | A player mines a block with `hits` and it doesn't break yet. | the player | all |
| `on-place` | A player places a block in the mine (if protection allows it). | the player | mine, variant |
| `on-interact` | A player left clicks (starts mining) or right clicks a block of the mine, once per click. `click{c=left}` or `click{c=right}` limits a rule to one. `cancel` stops the mining (left) or doors and chests opening and blocks being placed against it (right). `<interact.click>` is `left` or `right`, `<interact.face>` the clicked side (`up`, `north`, ...). | the player | all |
| `on-enter` | A player walks into the mine's regions, or teleports, respawns or logs in there. | the player | mine, variant |
| `on-leave` | A player walks or teleports out of them (also when a reset moves them out). Logging out doesn't count. | the player | mine, variant |
| `on-kill` | A player kills a mob (not a player or armor stand) in the mine's regions. Mobs `summon` made for this mine count wherever they die, unless the rule has `region`. `@origin` is where it died; `<mob.type>`, `<mob.name>`, `<mob.id>`. | the killer | mine, variant |
| `on-death` | A player dies in the mine's regions, by anything. `<killer.name>` is the player or mob that killed them (empty without one), `@killer` the player; `<mob.*>` if a mob did it. | the player who died | mine, variant |
| `on-remaining` | The blocks left drop to an amount in `at:`: percents and numbers of blocks (`[50%, 100, 0]`; `0` is empty). Each amount fires once until the next reset. | the player whose break did it | mine, variant |
| `on-timer` | Every `every:` (`30s`, `5m`), whether players are around or not. | nobody | mine, variant |
| `on-warning` | The timer is about to reset the mine. Every rule needs `at:`. On a variant: only while it's the next one. | nobody | mine, variant |
| `on-reset` | The mine has been reset (before players stuck in the new blocks are moved out). | nobody | all |

`match:` only works in `on-break`, `on-break-denied`, `on-hit`, `on-place` and `on-interact`. `<mine.players>` counts the players inside the mine, so a timer
that should only run while someone is mining can use `if: [ "<mine.players> > 0" ]` (`<mine.players-near>` for someone close by):

```yaml
on-enter:
  - title{t="<aqua><mine.display-name>", s="<gray><mine.remaining-percent>% left"} @trigger
on-remaining:
  - at: [ 50%, 10% ]
    do:
      - message{m="<gold><mine.display-name> <gray>is down to <mine.remaining-percent>%"} @playersNearMine
  - at: 0%
    do:
      - message{m="<gold><trigger.name> <gray>mined the last block!"} @playersNearMine
      - money{amount=250} @trigger
on-timer:
  - every: 1m
    if: [ "<mine.players> > 0" ]
    do:
      - money{amount=5} @playersInMine
```

### Warnings

```yaml
on-warning:
  - at: [60s, 30s, 10s]
    do:
      - message{m="&b<mine.display-name> &7resets in &a<warning.time>"} @playersNearMine{d=10}
  - at: [5s, 4s, 3s, 2s, 1s]
    do:
      - title{t="&c<warning.seconds>", s="&7until reset", in=0, stay=25, out=5} @playersNearMine{d=10}
      - sound{s=block.note_block.pling, p=2} @playersNearMine{d=10}
```

Each rule runs once per countdown at each of its `at` times (a lag spike that skips seconds doesn't skip warnings).
Only timer resets are warned about; `remaining` resets can't be predicted. Extra placeholders:
`<warning.time>` (`1:30`, also `-short` `1m30s` and `-long` `1 minute 30 seconds`) and `<warning.seconds>`.

The next reset's variant is rolled right after a reset (and kept in the mine's state), so it's known during the
whole countdown. Moving, adding or removing steps rolls it again. `on-warning` on a variant only runs while that
variant is the next one; `<variant.name>` and the `variant` condition in warnings are about the next one too:

```yaml
variants:
  special-beacon:
    weight: 10
    on-warning:
      - at: [60s]
        do:
          - message{m="<gold>Special Beacon <gray>resets in 1 minute! Come quick for extra rewards"} @server
```

`/cm reset mine:variant` fills that variant once; the variant rolled for the next reset still comes after it.

### Which rules run on a break

When a block breaks, CataMines finds the step it came from: the last step of the last reset whose region
contains the block and that could have placed it (one of the entries of a `blocks:` step matches it, see
`match-by`; `pattern:` steps could place anything). With `refill: air`, blocks can be left over from an earlier
step or an earlier reset, so if no step of the last reset fits, the other steps of its variants are checked, then
the other variants in file order. A diamond block a jackpot left behind keeps its jackpot rewards after a normal
reset. If nothing fits, the step that filled the spot last is used. Rules are then evaluated from most to least
specific:

1. the block entry it matches (for `blocks:` steps), else its `block-settings` entry
2. the step
3. the variant
4. the mine

Rules run in order. A rule with `final: true` that runs stops all further rules for that event.

Blocks players placed in the mine aren't mine blocks: breaking one (while it's still the block they placed) runs no
rules, checks no `break-requires`, gives no custom drops and doesn't lower the blocks left. Vanilla drops stay. So
placing and breaking a block over and over doesn't farm rewards. Placed blocks are remembered until the next reset,
also over restarts; `track-placed-blocks: false` in `config.yml` turns this off. Blocks moved by pistons, falling
sand or explosions aren't followed.

### Rules

A rule is either a single line (shorthand) or an object:

```yaml
on-break:
  # shorthand: one action line
  - message{m="&bYou found a rare diamond block!"} @trigger

  # full form
  - match: "diamond_ore"                 # WorldEdit mask, only on pattern steps and higher levels
    if: [ "permission{p=mines.vip}" ]    # all must hold
    do:
      - message{m="&6VIP bonus!"} @trigger
      - money{amount=1000} @trigger
    final: true
```

| Key | | |
|---|---|---|
| `match` | WorldEdit mask | Only blocks matching it (`on-break`, `on-break-denied`, `on-hit`, `on-place` and `on-interact`). Not needed on block entries. |
| `if` | list of conditions | All must hold for the rule to run. |
| `do` | list of action lines | Run in order. |
| `final` | boolean, default `false` | Stop evaluating further rules if this rule ran. |
| `else` | list of action lines | Run instead of `do` when the match holds but the conditions (or the cooldown) don't. A `final` rule also stops the rest when its `else` ran. |
| `cooldown` | duration (`30s`, `5m`) | After running, the rule doesn't run again for the same player until this much time passed (for triggers without a player, for the whole mine). Not kept over restarts. |
| `at` | durations, or amounts of blocks left | `on-warning`: how long before the reset (`[60s, 10s]`). `on-remaining`: blocks left, as percents or numbers (`[50%, 100, 0]`). |
| `every` | duration (`30s`, `5m`) | `on-timer` only: how often the rule runs. |
| `distance` | 1-100 | `on-enter`/`on-leave`/`on-kill`/`on-death` only: the rule watches the area this many blocks around the mine (the bounding boxes of its regions, grown in every direction, like `@playersNearMine`) instead of the mine. Leaving fires inner areas first, entering outer areas first. |
| `region` | region name or list | `on-enter`/`on-leave`/`on-kill`/`on-death` only: the rule watches only these regions (with `distance`, the area around them). Without it, the whole mine: moving between its regions doesn't count. Unknown regions are a compile problem. |

### Action lines

MythicMobs style:

```
action{arg=value,...} @targeter{arg=value} ?condition{arg=value} ?!negatedCondition ?~triggerCondition
```

- **Action:** what happens. Args in `{}`, separated with `,` or `;`; quote values with spaces, commas, semicolons or
  braces: `m="a, b"` (`\"` escapes a quote). Unquoted values may contain nested `{}`/`[]`, so item syntax works as is.
- **Targeter:** who or where it applies to. Defaults to `@trigger`.
- **Inline conditions:** `?cond` must hold, `?!cond` must not. Checked per target. With `~` (`?~cond`, `?~!cond`) they
  are checked once for the trigger, before the targets are picked; if one fails, the line does nothing.
- Rule-level `if:` entries are conditions (`permission{p=vip}`, negated with a leading `!`), checked for the
  trigger. An entry that doesn't start with a name is a comparison (see "Variables and comparisons"):
  `if: [ "<var.mine.player.blocks> % 100 == 0" ]`. All entries must hold. Within one entry, conditions can be joined
  with `||` (or) and `&&` (and), grouped with parentheses and negated with `!`; `&&` binds tighter than `||`:
  `"permission{p=vip} || <var.player.level> >= 10"`, `"tool{t=pickaxe} && !(chance{c=50} || permission{p=x})"`.
  The same works in `break-requires` and drop conditions.
- Names and argument keys are case-insensitive. Unknown actions, targeters, conditions and arguments are reported
  when the mine loads (in the console and in `/cm info`), with the path to the line.

In the mine file, lines don't need YAML quotes when they're in a `-` list (like in MythicMobs), so quotes inside
them need no escaping:

```yaml
do:
  - message{m="<gold>Nice find!"} @trigger
  - 'message{m="<gold>Reward: 5 coins"} @trigger'   # wrap in '...' if the line has ": " or " #"
```

Wrap a line in `'...'` if it contains `: ` or ` #`, starts with `!`, `@`, `&` or `*`, or sits in a `[ ... ]`
list. Inside a line, values can be quoted with `"` or `'`. CataMines writes lines this way when it saves a file.

Placeholders in args: `<trigger.name>`, `<trigger.uuid>`, `<stats.blocks>`, `<stats.mine-blocks>`, `<stats.mine-total>`, `<target.name>`, `<mine.name>`, `<mine.display-name>`,
`<var.scope.name>` (a variable, `0` if not set), `<mine.remaining>`, `<mine.total>`, `<mine.mined>`,
`<mine.remaining-percent>`, `<mine.players>` (players inside the mine), `<mine.players-near>` (players within 10 blocks, inside too; `<mine.players-near-20>` for another distance), `<mine.variant>` (the variant of the last reset), `<mine.next-variant>` (the one the next reset fills), `<mine.next-reset>` (`4:10`; `-short`
and `-long` too; `-` without a timer), `<mine.next-reset-seconds>`, `<variant.name>`, `<block.type>`,
`<block.x>`/`.y`/`.z`, the trigger's own
(like `<warning.time>`; `<reset.cause>` in `on-reset`: `timer`, `remaining`, `command`, `plugin` or `rule`; `<drop.item>`,
`<drop.amount>` in `on-drop`; `<hit.number>`, `<hit.left>`, `<hit.total>` in `on-hit`; `<interact.click>`, `<interact.face>` in `on-interact`; `<mob.type>`, `<mob.name>`, `<mob.id>`, `<killer.name>` in `on-kill` and `on-death`), and PlaceholderAPI `%...%`
when installed (for the target's player).

In texts shown to players (`message`, `actionbar`, `title`, `warning-text`, `reset-text`, `countdown-text`,
`break-denied`), placeholder values are plain text: tags in a value (a renamed item, a nickname) show as written
instead of formatting the message, so players can't sneak in click events. Color codes in PlaceholderAPI values (like
rank prefixes) still work, and `<mine.display-name>` and `<param.x>` keep their formatting. In commands, items and
numbers, PlaceholderAPI values lose quotes, brackets, backslashes and line breaks (`"` `'` `` ` `` `\` `{` `}` `[`
`]`), so a value a player wrote can't add JSON to a `tellraw` or components to an item; CataMines' own placeholders
(names, numbers) are put in as they are.

Display names and the texts in `settings` can't have click events that run or suggest commands (links and copying
still work): they are shown to everyone, and whoever may change them shouldn't get to run commands as the player
clicking.

Permissions: editing rules in the GUI needs `catamines-admin.rules` (rules can run console commands), blocks and
patterns with NBT (`{...}`) in `/cm set`, `/cm pattern` and the GUI need `catamines-admin.nbt` (command blocks,
signs with click events). Both default to op. They have their own name, so `catamines.*` never grants them (also not
with permission plugins that grant everything starting with `catamines.`): they give console access and have to be
granted on purpose. `catamines-admin.rules.<mine>` works for one mine.

When nobody triggered the event (`on-reset`), `@trigger` runs the action once without a player: console commands
work, messages go nowhere. To message players on reset (or warn them), use `@playersNearMine` for everyone in or
around the mine, or `@playersInMine` for only those inside it.

Some targeters pick places instead of players (`@origin`, `@mineCenter`, `@randomInMine`, `@randomNear`, `@ring`).
`particle`, `sound`, `drop`, `lightning` and console commands work there; actions for players (`message`, `give`,
`money`, `potion`, `teleport`, `launch`, ...) skip places:

```yaml
on-break:
  - if: [ "chance{c=1}" ]
    do:
      - particle{p=totem_of_undying, amount=40, spread=0.5} @origin
      - sound{s=entity.player.levelup} @origin
      - particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
      - potion{effect=haste, duration=30s, level=2} @trigger
    else:
      - particle{p=smoke, amount=3} @origin
```

### Variables and comparisons

Rules can remember numbers and text in variables. A variable's name starts with its scope:

| Scope | One value per | Example |
|---|---|---|
| `global.` | server | `global.diamonds-found` |
| `mine.` | mine | `mine.jackpot` |
| `player.` | player, the same in every mine | `player.level` |
| `mine.player.` | player in each mine | `mine.player.blocks` |

Player variables belong to the action's target (in `if:`, the player who triggered the rule); without a player they
are skipped. Variables are kept in `plugins/CataMines/data/variables.yml` and survive restarts. Read them anywhere
placeholders work with `<var.mine.jackpot>`. PlaceholderAPI: `%catamines_var_global.x%`, `%catamines_var_player.x%`,
and with the mine first for mine scopes: `%catamines_var_gold:mine.jackpot%`, `%catamines_var_gold:mine.player.blocks%`.

Math and comparisons work in `compare`, in `setvar`/`addvar` values and in number arguments (`money`, `title`
times, ...): `+ - * / %`, parentheses, `== != < <= > >=`, `&&` (and), `||` (or), `!` (not). Text compares with
`==` and `!=`, ignoring case (`<block.type> == diamond_ore`).

```yaml
on-break:
  # Count every block, and fill the jackpot a little
  - do:
      - addvar{var=mine.player.blocks}
      - addvar{var=mine.jackpot, amount=0.5}
  # Every 100th block of a player in this mine
  - if: [ "<var.mine.player.blocks> % 100 == 0" ]
    do:
      - message{m="<gold>That's <var.mine.player.blocks> blocks!"} @trigger
  # A 1 in 1000 chance to win the jackpot, at most once a minute per player
  - if: [ "chance{c=0.1}" ]
    cooldown: 60s
    do:
      - money{amount=<var.mine.jackpot>} @trigger
      - setvar{var=mine.jackpot, value=0}
on-reset:
  - delvar{var=mine.player.blocks, all=true}
```

### Rule library

Rules used in many places can be written once in `plugins/CataMines/rules.yml` and called from any rule line with
`rule{r=<name>, <parameter>=<value>}`, like MythicMobs' `skill{s=...}`:

```yaml
# rules.yml
jackpot:
  params:                          # name: default; ~ means it must be given
    amount: 100
    sound: entity.player.levelup
  cooldown: 10s
  do:
    - money{amount=<param.amount>} @trigger
    - sound{s=<param.sound>} @trigger
    - message{m="<gold><trigger.name> <gray>hit the jackpot of <gold><param.amount>!"} @playersNearMine
announce:
  params: [ text ]                 # a list: all must be given
  do:
    - message{m="<param.text>"} @playersNearMine
cheer:                             # just actions, no parameters
  - sound{s=entity.villager.yes} @trigger
```

```yaml
# a mine
on-break:
  - if: [ "chance{c=0.1}" ]
    do:
      - rule{r=jackpot, amount=<var.mine.jackpot>} @trigger
      - rule{r=announce, text="<trigger.name> found the jackpot!"}
```

- The called rule runs once per target of the line. Inside it, `@trigger` (and `<trigger.name>`, player variables,
  `if:` and the cooldown) is that target. The block, mine and trigger placeholders stay those of the event.
- Parameter values are filled in by the caller, for its target: `finder=<trigger.name>` passes the name of the
  player who broke the block, even when the rule is called for others.
- `if:`, `do:` and `cooldown:` work like in mine files (the cooldown counts per player in each mine); `match:` and
  `at:` don't. Rules can call other rules.
- Unknown rule names, unknown or missing parameters and `<param.x>` without a parameter `x` are reported when the
  mines load. `/cm reload` reloads `rules.yml`.

### Delays and sequences

A `delay` line pauses the rule: the lines after it run that much later. The time is in ticks (20 ticks = 1 second)
like in MythicMobs, or with a unit: `delay 20`, `delay 1.5s`, `delay 1m` (`wait` works too):

```yaml
on-break:
  - if: [ "chance{c=0.5}" ]
    do:
      - title{t="<gold>Jackpot!"} @trigger
      - delay 1s
      - sound{s=entity.firework_rocket.launch} @trigger
      - delay 10
      - money{amount=500} @trigger
```

To run a rule of `rules.yml` several times, give the call `repeat` and, to space the runs out, `every`. Inside the
rule, `<repeat.number>` counts the runs (from 1) and `<repeat.total>` is how many there are:

```yaml
# rules.yml
countdown:
  - title{t="<red>Resetting soon", s="<gray><repeat.number>/<repeat.total>"} @playersNearMine
  - sound{s=block.note_block.pling} @playersNearMine

# a mine
on-warning:
  - at: [ 5s ]
    do:
      - rule{r=countdown, repeat=5, every=1s}
```

- Lines after a delay see the mine and players as they are then: `<mine.remaining>` has changed, and targeters look
  again (`@playersNearMine` finds whoever is near the mine by then). The block placeholders keep the broken block.
- What's waiting is dropped if the player who triggered the rule leaves, the mine is deleted or `/cm reload` runs.
- A `delay` written as a rule of its own in a trigger's list (`- delay 2s`, or a rule whose only line is a delay,
  without `if`, `else` or `match`) holds back the rules after it in that list (not the lists of other levels): they
  become its own and run when the delay is over, checked then, with `match:` checked at the break. A `final` rule
  before it stops them too; a `final` rule among them stops the rest of them. At the end of a list it's a problem, and
  so is a delay as the only line of a rule with `if`, `else` or `match`, or of `else`.
- `cancel` and `canceldrops` can't come after a delay, and a delay line has no `@targeter` or `?conditions`.
- A rule with a `cooldown` checks it for every run, so `repeat` on such a rule only runs it once.

### Built-in components

| Kind | Name | Args |
|---|---|---|
| Action | `message` (`msg`) | `m` (aliases `msg`, `message`, `text`) |
| Action | `actionbar` | `m` |
| Action | `popup` | `m`: a text display that rises and fades; `duration` (`d`, default 1s), `rise` (blocks, default 1), `size` (`s`, default 1). Player targets each see their own at the origin (`at=player`: over their head), at places everyone sees it. At most 300 at once |
| Action | `title` | `t` (title) and/or `s` (subtitle), `in`/`stay`/`out` in ticks (default 10/40/10) |
| Action | `sound` | `s` (sound id like `block.note_block.pling`, resource pack sounds work), `v` volume, `p` pitch (0.5-2); for a place it plays there for everyone nearby |
| Action | `command` (`cmd`) | `c` (aliases `cmd`, `command`), `as=console\|player` (default console) |
| Action | `give` | `item` (vanilla `/give` syntax, e.g. `diamond_sword[enchantments={sharpness:5}]`), `amount` (a number, math or a range of whole numbers like `1-3`, rolled per target; from 0), or `table` (a table of `drop-tables.yml` instead of `item`, rolled `amount` times; Fortune of the player's tool, conditions and pity like on drops, `on-drop` rules of its items run) |
| Action | `drop` | `item`, `amount` (as with `give`); dropped at the block, or at the place for place targeters. `at=player` drops at each target player's feet. `glow`, `beam`, `beam-style`, `name` (`true` or as on drops) and `owner` (`true` or a time; the target player, else `@trigger`) like on drops. `table` instead of `item`: what the table rolls (as with `give`); its items keep their own effects and `owner`, the action's fill in for items without |
| Action | `canceldrops` | none: no drops for this block, vanilla or custom (`on-break` only) |
| Action | `cancel` (`cancelevent`) | none: the block isn't broken (`on-break`), placed (`on-place`), mined or used (`on-interact`). Nothing drops and it doesn't count as mined. Actions before it in the rule have already run |
| Action | `money` | `amount` (alias `a`): `10`, `2.5`, a random amount in a range `5-20`, or negative to take money. Needs Vault and an economy plugin (like EssentialsX) |
| Action | `skript` | `function` (alias `f`): calls a Skript function with the target player and the mine's name, then the values of `args` (comma-separated, e.g. `args="5, gold"`). Values are converted to the parameter types (player, text, number). Needs Skript 2.15 or newer |
| Action | `setvar` | `var`, `value`: math is worked out (`value="<var.mine.x> * 2"`, quoted because of the spaces), anything else is stored as text (`value=<trigger.name>`) |
| Action | `addvar` | `var`, `amount` (default 1, negative to subtract, math works). A variable that isn't a number counts as 0 |
| Action | `delvar` | `var`; `all=true` removes a `player.`/`mine.player.` variable for every player |
| Action | `rule` (`call`) | `r`: a rule of `rules.yml`, plus its parameters (see "Rule library"); `repeat` (1-1000) and `every` (a time) run it several times |
| Action | `random` | `rules` (`r`): rules of `rules.yml` with weights (`"treasure:10, trap:30, nothing:60"`, weight 1 if left out, math and placeholders work): one is picked per target. `nothing` runs none. Other arguments are parameters, passed to the rules that have them |
| Action | `delay` (`wait`) | `t`: ticks or a time like `2s`; the lines after it run that much later. Short form: `delay 20` |
| Action | `particle` | `p` (particle id like `flame`, `happy_villager`, `dust`), `amount` (default 10), `spread` (default 0.3), `speed`; `color=#ff8800` and `size` for `dust` (`to=` for `dust_color_transition`), `block=` for block particles (default: the broken block), `item=` for `item`. At the target: a player's body, or the place |
| Action | `potion` | `effect` (like `speed`, `haste`, `night_vision`), `duration` (ticks or a time, default 10s), `level` (default 1), `particles=false`; `remove=true` takes the effect away |
| Action | `freeze` (`frost`) | `amount` (ticks or a time added to the frost, default 1s, negative thaws; full frost = 140 ticks), `slow` (percent of speed and jump gone at full frost), `damage` (each time while fully frozen; a number or a percent of max health like `5%`), `ramp` (added to `damage` for each time they stay fully frozen, same units). Rules hold the frost; 2s after the last one it thaws like vanilla frost |
| Action | `teleport` (`tp`) | `to=origin` (where the event happened), `to=center` (the mine's middle), `to=out` (out of the mine like after a reset), or `x`, `y`, `z` (`~` and `~5` are relative to the player), `world`, `yaw`, `pitch` |
| Action | `launch` (`velocity`) | `x`, `y`, `z` (added to the player's speed, -10 to 10), `forward` (where they look), `away` (away from the origin) |
| Action | `lightning` | at the target; only the effect unless `damage=true` |
| Action | `heal` | `amount` (health points, 2 = one heart); without it, full health |
| Action | `feed` | `amount` (food points, default 20 = full), `saturation` |
| Action | `damage` (`hurt`) | `amount` (default 1; armor counts unless `ignorearmor=true`) |
| Action | `ignite` (`burn`) | `duration` (ticks or a time, default 3s): sets the player on fire |
| Action | `extinguish` | none: puts out the fire |
| Action | `xp` (`exp`, `experience`) | `amount`: points (`5`, a range `2-6`, math, negative takes), and/or `levels` (negative takes); `mending=false` doesn't repair with it. At a place it drops orbs |
| Action | `bossbar` | `m` (the text), `color` (pink, blue, red, green, yellow, purple, white), `style` (progress, notched_6/10/12/20), `progress` (0-1 or math, default 1), `duration` (default 5s); `drain=true` empties it over that time; `while=mine` (while the player is in the mine) or `while=<1-100>` (within that many blocks of it) instead of a duration. Text and progress are worked out again every second (`update=<time>`, at least 2 ticks). One `while` bar per player, mine and text |
| Action | `broadcast` (`bc`) | `m`: to everyone online and the console, once per target (use it with `@trigger`) |
| Action | `take` (`takeitem`) | `item`, `amount` (default 1): takes them from the inventory, only if the player has that many. Without `[...]` only the type counts |
| Action | `damagetool` (`tooldamage`) | `amount` (default 1): wears down the tool in the main hand (Unbreaking counts) |
| Action | `hardness` | `h`: in `on-interact` on a left click, the hardness of the mine's blocks for this player (like a block's `hardness`). It stays while they mine there (and within 8 blocks of where they clicked) and is decided again on each new click. |
| Action | `closeinventory` | none |
| Action | `setblock` | `block` (with states, like `oak_log[axis=y]`; no NBT), `duration` (a time: put back after it), `then` (with a duration: this block instead of what was there; `then=original`: the broken block, with its states but not its NBT); at the place, or the origin for players (`at=player`: their feet). On the broken block it changes it once it's gone. Only puts back what it changed itself (not after a reset or another change) |
| Action | `glow` | `color` (`c`: a chat color or `#rrggbb`, default white), `duration` (`d`, default: until the block is broken or the mine resets), `for` (`everyone`, `mine` or `trigger`: only the trigger player sees it; default the mine's `glow-in-mine`), `range` (1-256, default the mine's `glow-range`), `at`. On the block at each target; air and already glowing blocks are skipped |
| Action | `reset` (`resetmine`) | `mine` (default this mine): resets it on the next tick with cause `rule`, once even with several targets. `variant` (`v`): fills that variant instead of the rolled one. Skipped in a mine's own `on-reset` |
| Action | `nextvariant` (`setnextvariant`) | `variant` (`v`): the next reset fills only this variant; the rolled plan comes after it. `mine` (`m`, default this mine). Saved with the mine's state |
| Action | `firework` | `type` (ball, ball_large, star, burst, creeper), `colors` (`"#ff0000,#ffd700"`), `fade`, `flicker=true`, `trail=true`, `power` (0-3, 0 bursts right away); `damage=true` lets it hurt. At the player or the place |
| Action | `summon` (`spawn`) | `mob` (like `zombie`, or `mythic:Name` for a MythicMobs mob), `amount` (1-50), `level` (1-10000, MythicMobs mobs only), `name` (MiniMessage), `id` (letters, numbers, `_`, `-`; for the `mob` condition), `despawn` (`reset`: with the mine's next reset, before its `on-reset` rules; or a time; until then it doesn't despawn on its own); at the place, or the origin for players (`at=player`: at them) |
| Action | `mythicskill` (`mmskill`) | `skill` (`s`), `power` (`p`, default 1): casts a MythicMobs skill with the target player as caster (for places: the triggering player; skipped without one), the place or origin (`at=player`: the player) as origin and target location, the target player as entity target. `rules/mythic/MythicMobs` (API only touched while MythicMobs is enabled) |
| Action | `explosion` (`explode`) | `power` (0.5-8, default 2): the effect only, unless `damage=true` (hurts and knocks back; never breaks blocks or sets fire, but destroys dropped items). At the place, or the origin for players |
| Action | `breakblocks` (`breakarea`) | The trigger player breaks more mine blocks (`Player#breakBlock`: a real break event each, so drops, rules, blocks left and protection plugins apply): `shape` cube (default) | sphere | layer (all of the mine's regions at the broken block's y) | line (from the block where the player looks: up, down or a side) | mine (every position of its regions, nearest first) | vein (connected blocks of the same type; `corners=false`: only through faces; `max` defaults to 64; with `only`, the broken block must be one of these and every listed type or tag is its own vein); `radius` 0-10 (default 1), `length` 1-100 (default 5), `chance` 0-100 per block, `max` 1-5000 (default 1000), `damage-tool` (default false: the extra breaks don't wear the tool). `region` (comma separated): only blocks in these regions; `only` / `except`: block types or tags like `blocktype`; `drops=false`: no item drops, custom drops or xp for these breaks (rules still run, they count as mined). Only blocks inside the mine, not air, liquids or unbreakable ones; nearest first. Nested area breaks (from the breaks it causes) do nothing. Needs a player |
| Targeter | `@trigger` | the player that caused the event |
| Targeter | `@killer` | `on-kill` and `on-death`: the player who killed; nobody if it was no player |
| Targeter | `@playersInMine` | players inside any region of the mine (not players standing on top of it) |
| Targeter | `@playersMining` (`@miners`) | players mining a block of the mine right now, wherever they stand |
| Targeter | `@playersNearMine` (`@pnm`) | `d` (default 10): players inside the mine or within `d` blocks of any region's bounding box |
| Targeter | `@playersInRadius` (`@pir`) | `r` (default 10), around the broken block, or the center of the reset area |
| Targeter | `@origin` (`@block`) | the place where the event happened: the middle of the broken or placed block, the player for `on-enter`/`on-leave`, the mine's middle for the rest |
| Targeter | `@mineCenter` (`@center`) | the middle of the mine (of the area the last reset filled) |
| Targeter | `@randomInMine` (`@rim`) | `amount` (default 1, max 200): random blocks in the mine; `air=true` only picks mined-out (air) blocks |
| Targeter | `@blocksNear` (`@bnear`) | `b` (blocks or tags like `blocktype`), `r` (1-16, default 5), `amount` (max 200): blocks of these types in the mine within `r` of the origin, nearest first |
| Targeter | `@blocksInMine` (`@binmine`) | `b` (blocks or tags like `blocktype`), `region` (`r`), `amount` (max 200): blocks of these types anywhere in the mine (or these regions), in random order |
| Targeter | `@adjacent` (`@touching`) | `b` (blocks or tags), or `air=true`; `corners=true` (26 instead of 6), `amount`: the blocks touching the origin that are in the mine (by default all but air), in random order |
| Targeter | `@vein` | the vein of the block at the origin (as `breakblocks{shape=vein}`), nearest first, without that block: `b` (like `only` there), `corners` (default true), `amount` (default 64, max 200) |
| Targeter | `@randomNear` (`@rnear`) | `amount` (default 1), `r` (default 5): random places within `r` blocks of the origin |
| Targeter | `@ring` | `amount` (default 12), `r` (default 3): places in a flat circle around the origin |
| Targeter | `@server` (`@everyone`, `@all`) | everyone online |
| Targeter | `@world` | players in the origin's world |
| Targeter | `@nearestPlayer` (`@nearest`) | `r` (default 100): the player closest to the origin |
| Targeter | `@randomPlayer` (`@rp`) | `amount` (default 1), `from=near` (default, with `d`, default 10), `mine`, `world` or `server` |
| Targeter | `@playersInRegion` (`@pinr`) | `r`/`region`: players inside these regions of the mine (comma-separated) |
| Targeter | `@regionCenter` | `r`/`region`: the middle of these regions' bounding boxes |
| Targeter | `@sphere` | `r` (default 2), `amount` (default 40): places evenly on a sphere around the origin |
| Targeter | `@line` | `amount` (default 20): places from the origin to the trigger player's eyes (`to=center`: the mine's middle) |
| Targeter | `@spiral` (`@helix`) | `r` (default 1), `height` (default 2), `turns` (default 2), `amount` (default 40): places winding up around the origin |
| Condition | `permission` (`perm`) | `p` |
| Condition | `chance` | `c` (0-100) |
| Condition | `resetcause` (`cause`) | `c`: `timer`, `remaining`, `command`, `plugin` or `rule`, several comma-separated in quotes. Only in `on-reset` |
| Condition | `enchant` (`enchantment`) | `e` (e.g. `silk_touch`, `fortune`, datapack enchantments as `ns:id`), `min` (default 1), `max`: the tool in the main hand has it at that level |
| Condition | `tool` | `t`/`type`: `pickaxe`, `axe`, `shovel`, `hoe`, `sword`, `hand` (empty hand), an item id (`shears`) or an item tag (`#minecraft:pickaxes`); several comma-separated in quotes (`type="pickaxe,shears"`). `tier`: the tool is at least `wood`, `gold` (the same as wood), `stone`, `copper`, `iron`, `diamond` or `netherite` |
| Condition | `compare` (`check`) | `v`: a comparison like `"<var.player.level> >= 5"`; in `if:` it can be written without `compare{...}` |
| Condition | `holding` | `item` (vanilla syntax; without `[...]` only the type must match, with `[...]` the item must match exactly), `hand=main\|off\|any` (default main) |
| Condition | `correcttool` (`propertool`) | none: the tool in the main hand makes the broken block drop (no stone pickaxe for diamond ore). Only for block triggers |
| Condition | `click` | `c` (`click`): `left` or `right`, the button of an `on-interact` click. False in other triggers. |
| Condition | `mob` | the killed mob in `on-kill`, the mob that killed the player in `on-death`: `type` (`t`; `zombie` or `mythic:Name`, several comma-separated), `id` (of `summon`, several too), `summoned` (true/false: made by a `summon` action). Without arguments: a mob is involved |
| Condition | `pvp` | `on-death`: a player killed them |
| Condition | `gamemode` | `m`: `survival`, `adventure`, `creative`, `spectator`, several comma-separated |
| Condition | `sneaking`, `sprinting`, `flying`, `swimming`, `gliding`, `inwater`, `onground` | none |
| Condition | `mining` (`digging`) | none: the player is mining a block of this mine right now. Mostly for `?mining` after other targeters; `@playersMining` targets them directly. |
| Condition | `health` | `min`, `max` (health points) |
| Condition | `food` (`hunger`) | `min`, `max` (0-20) |
| Condition | `level` (`xplevel`) | `min`, `max` |
| Condition | `haseffect` (`effect`) | `effect`, `level` (at least, default 1) |
| Condition | `frozen` (`freezing`) | `min` (percent of full frost, default 100) |
| Condition | `nearblock` (`nearblocks`) | `b` (types or tags), `r` (radius, default 3, 1 to 16), `amount` (`a`, at least this many, default 1). Only blocks of the mine count; checks the target, or the trigger player in `if:` |
| Condition | `hasitem` (`inventory`) | `item`, `amount` (at least, default 1): in the inventory or the off hand. Without `[...]` only the type counts |
| Condition | `money` (`balance`) | `min`, `max`. Needs Vault and an economy plugin |
| Condition | `world` | `w`: world names, comma-separated. Where the target is (a player's feet or the place) |
| Condition | `y` (`height`) | `min`, `max`: the target's height |
| Condition | `biome` | `b`: biome ids like `plains`, `minecraft:desert`, datapack ones as `ns:id` |
| Condition | `daytime` | `t`: `day` or `night` |
| Condition | `weather` | `w`: `clear`, `rain` (also true in a thunderstorm) or `thunder` |
| Condition | `blocksleft` (`remaining`) | `min`, `max`: blocks left in the mine, as a number (`100`) or percent (`50%`) |
| Condition | `variant` | `v`: the block's variant; in `on-warning` the next reset's; else any variant of the last reset. Several comma-separated |
| Condition | `nextvariant` | `v`: the variant the next reset will fill (rolled right after the last one). Several comma-separated |
| Condition | `inregion` | `r`/`region`: the broken or placed block (else the target) is in these regions |
| Condition | `blocktype` (`block`) | `b`: the broken block is one of these (`diamond_ore`, a block tag like `#minecraft:diamond_ores`) |

Examples: `break-requires: [ "tool{type=pickaxe}", "enchant{e=efficiency, min=3}" ]` (v2's min-efficiency),
`if: [ "enchant{e=silk_touch}" ]` / `if: [ "!enchant{e=silk_touch}" ]` for Silk Touch rewards.

Other plugins can register actions, targeters and conditions through `CataMines#getRuleRegistry()` in their
`onEnable`.

### Events for other plugins

In `me.catalysmrl.catamines.api.event`, all on the main thread:

| Event | When | Cancelling |
|---|---|---|
| `CataMineResetEvent` | before a reset; `getCause()` | skips the reset (a timer reset waits a full timer cycle) |
| `CataMineResetCompleteEvent` | after the reset and its `on-reset` rules; `getVariants()`, `getBlocks()` | - |
| `CataMineBlockBreakEvent` | a player breaks a mine block, before `on-break` rules and custom drops; `getBreakEvent()` | skips the rules and drops (the block still breaks) |

Other plugins reset a mine with `CataMines.getInstance().getResetter().reset(mine, ResetCause.PLUGIN)`.

### Skript

With Skript 2.15 or newer installed, CataMines adds this syntax. An unsupported Skript version only turns it off,
with a line in the console.

| Kind | Syntax |
|---|---|
| Event | `on mine reset [of %strings%]` (cancellable), `on mine reset complete [of %strings%]`, `on mine block break [in %strings%]` (cancellable: skips the rules and drops). `event-string` is the mine's name; the break event also has `event-player` and `event-block` |
| Effect | `reset mine %strings%` (reset cause `plugin`) |
| Expression | `reset cause` (in the reset events), `blocks left in mine %string%`, `total blocks in mine %string%`, `percent left in mine %string%`, `time until reset of mine %string%` (none without a timer), `all mines` |
| Condition | `%locations% is in mine %string%`, `%locations% is not in mine %string%` |

From a mine's rules, `skript{function=reward, args="5"}` calls for example
`function reward(p: player, mine: text, n: number)`.

## Language system

**Files.** One file per language in `plugins/CataMines/lang/` (`en.yml`, `de.yml`, ...), grouped by area
(`command`, `gui`, `mine`, `error`). The bundled files are copied once; edits are never overwritten. After a
plugin update, new keys are added with their default text, and texts the admin never changed get the new default
(the plugin remembers which defaults it gave the file in `data/lang-defaults/<lang>.yml`; the previous file is kept
as `<lang>.yml.old`). `/cm reload` re-reads the files and lists problems.

**Lookup.** A key is looked up in the player's language, then the server's `language`, then the bundled English
text, so a missing or broken key never shows up as a raw key. `language: auto` uses each player's client language
when a file for it exists.

**Texts.** MiniMessage (`<gold>`, `<gradient:...>`, hover/click), with `&` color codes still accepted. Named
placeholders (`<mine>`, `<player>`, `<time>`) instead of `{0}`. `<prefix>` inserts the prefix, defined once per
language. Lore and other multi-line texts are YAML lists. A `custom:` section holds the server's own keys.

**In rules.** `<lang:key>` inserts a language text in any rule line, e.g. `message{m="<lang:custom.vip-bonus>"}`,
translated for each target player.

**Mine messages, four layers.** The built-in mine messages (warning, reset message, countdown) are switched on
with settings (below) and their text is found in this order:

1. the mine's own `settings` (`warning-text`, `reset-text`, `countdown-text`), for that mine only
2. `mine-defaults.settings` in `config.yml`, for all mines, the same text for every player
3. the language file (`mine.warning`, `mine.reset`, `mine.countdown`), translated per player
4. the bundled English text

So changing one message for everyone is a single line in `mine-defaults`; translating it means editing the
language files.

**Message switches.** Off by default, so a new mine doesn't start broadcasting:

```yaml
settings:
  warnings: false              # chat countdown before a reset
  warning-times: [60s, 20s, 5s]
  reset-message: false         # "<mine> has been reset!"
  countdown: none              # actionbar, bossbar or none
  messages-to: "@playersNearMine{d=10}"   # who gets the warnings and reset message
  countdown-to: "@playersInMine"          # who sees the countdown
  # warning-text, reset-text, countdown-text: optional texts (layer 1/2 above)
```

One switch in `mine-defaults` turns a message on for every mine, the same switch in a mine's `settings` for one
mine. `on-warning`/`on-reset` stay for anything beyond that (titles, sounds, commands) and run in addition.

**Times.** Every time in a message comes in three styles: `<time>` is a clock (`7:45`, `1:02:03`, just `5` under a
minute), `<time-short>` uses the unit letters from `time.short.*` (`7m45s`), `<time-long>` the words from
`time.long.<unit>.*` (`7 minutes 45 seconds`). Each unit has a text per number (`1`), per range (`2-4`) or for `other` numbers, with `<n>` for the
number, so languages with several plural forms can be translated. `/cm timer` takes the short style (`7m30s`).

**Counts.** A number placeholder also picks the word that fits it: `<count> <count:rule:rules>` is "1 rule" or
"5 rules". Languages with more forms give them per number or range, the last one for all other numbers:
`<count:'1=reguła':'2-4=reguły':'reguł'>`.

**In code.** `lang/Message` constants declare each key with its placeholder names (`of("command.reset.success",
"mine")`); call sites pass arguments in that order. A unit test checks every key exists in every bundled
language and uses all its placeholders.

## Migrations

Each file has `format-version`. On load, older files are upgraded step by step by migrators, after backing up
the original.

Mine files of CataMines 2 (a `Mine:` section) are converted when the mines load (on startup, or `/cm reload <mine>`
for a file put there later). The original is kept in `mines/v2-backup/`. A name with characters that aren't allowed
anymore (spaces) gets `_` instead. What carries over:

| CataMines 2 | Now |
|---|---|
| region | cuboid region `main` |
| composition | variant `main` with one `blocks:` step; the chances become the `weight`s. Blocks with chance 0 are left out. A block type that is in the list more than once gets `match-by: states` on those entries |
| replace mode | `refill: air` on the step |
| loot table | `drops:` of the block, with chance, amount and fortune. "Add loot table" keeps the vanilla drops. Items with a name, lore, enchantments and the like are saved in the item library (`items.yml`) as `@<mine>_<block>_<n>`, so they keep working after Minecraft updates |
| reset mode, delay, percentage | `reset.timer` and/or `reset.remaining` (0% becomes `0`, fully mined) |
| stopped | no `reset:` (the mine only resets by command) |
| teleport players, reset location | `settings.reset-teleport: top` or `location` with `reset-teleport-location` |
| warn, warn seconds, warn distance | `warnings`, `reset-message`, `warning-times`, `messages-to` and `countdown-to` as `@playersNearMine{d=<warn distance>}` |
| warn global | `messages-to: "@server"` (the countdown stays near the mine) |
| hotbar | `countdown: actionbar` |
| own messages | `warning-text`, `reset-text`, `countdown-text`; `%mine%`, `%cm%`, `%seconds%`, `/n` and the like become `<mine>`, `<prefix>`, `<time>`, `<newline>`; "default" uses the language file |
| minimum Efficiency level | `break-requires: enchant{e=efficiency, min=N}` |

The PlaceholderAPI placeholders of CataMines 2 (`%catamines_countdown_<mine>%`, `remainingblocks`, ...) keep working
next to the new names.

The mine's own teleport location isn't taken over (`/cm teleport` goes to the top of the mine). Anything that
doesn't carry over exactly is listed in the console for that mine. The old `config.yml` and language files aren't
converted.

