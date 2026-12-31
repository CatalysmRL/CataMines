# Blocks

A step's block list says which blocks fill its region and how often:

```yaml
blocks:
  - { block: stone, weight: 65 }
  - { block: coal_ore, weight: 30 }
  - { block: diamond_ore, weight: 5 }
```

Add blocks with `/cm set <mine> <block> [weight]`, or in a block list menu by clicking a block in your inventory. A
block added in the menu is as common as the blocks already there, so clicking three blocks gives each a third.
Remove them with `/cm unset <mine> <block>` (from every variant and step it's in; `*` removes all of them), or with `Q` in the menu.
To change a block (another state, NBT), click it in the menu, then click the block at the bottom and type the new one: its
weight, drops, rules and the rest stay. Its weight is the anvil in the same menu.

The menu has three ways to add blocks. The first two keep their states and NBT, no typing needed:

- **From your inventory:** a head keeps its skin, a chest or shulker box its items, and a block copied in creative
  (Ctrl + pick block) all of its data.
- **Add the block you look at** (spyglass): build or place the block exactly as you want it (stairs facing north,
  a lit furnace, a chest you filled, a sign you wrote), click the button, look at the block and click **[Add]** in
  chat.
- **Add a block** (emerald): type its name, like `diamond_ore` or `redstone_ore[lit=true]`.

If the list already has a block of the same type, the new one gets `match-by: states` or `nbt`, so rules and drops
can tell them apart (see [below](#match-by)). Blocks with NBT need `catamines-admin.nbt` either way.

!!! tip "Which step?"
    `/cm set gold stone 50` changes the first block list of the mine's first variant. For others, name the variant
    and region: `/cm set gold:jackpot:center diamond_block 100`.

## Block entries

| Key | Default | |
|---|---|---|
| `block` | required | Any block, with states and NBT like in WorldEdit: `oak_stairs[facing=north]`, `player_head{profile:{name:"Notch"}}`, or a [block of another plugin](#custom-blocks-of-other-plugins) like `oraxen:ruby_ore`. |
| `weight` | required | How common it is compared to the other blocks of the list: `65` and `35` is 65% and 35%, and so is `13` and `7`. |
| `vein` | none | How many of them lie together, like an ore vein: `8` or `6-14`. See [below](#ore-veins). |
| `drops` | vanilla | Custom drops, see [Drops and items](drops.md). |
| `match-by` | `type` | Which broken blocks count as this one, see [below](#match-by). |
| `hardness` | `1` | How long one hit takes: `2` twice as long, `0.5` half. From `0.01` to `1000`. |
| `hits` | `1` | How many times it must be mined before it breaks. Up to `10000`. |
| `xp` | the mine's | The experience it drops, see [below](#experience). |
| `glow` | none | A glowing outline players see through walls, see [below](#glowing-blocks): `true` (white), a color like `aqua` or `#55ff55`. |
| `glow-range`, `glow-in-mine` | the mine's | Like the [settings](settings.md) of the same name, for this block only. |
| `on-...` | none | [Rules](rules/index.md) for this block, only where this step placed it. |

In the menus, left click a block for its drops menu, which also sets `vein`, `match-by`, `hardness`, `hits` and `xp`.

## Ore veins

Normally every block is picked on its own, so ores are scattered all over the mine. With `vein`, they lie together
in patches, like ores in the wild:

```yaml
blocks:
  - { block: stone, weight: 85 }
  - { block: andesite, weight: 8, vein: 20-40 }   # big patches
  - { block: coal_ore, weight: 5, vein: 6-14 }
  - { block: diamond_ore, weight: 2, vein: 2-6 }
```

- The number is how many blocks one vein has. Every vein has its own shape, and every reset puts them somewhere else.
- The weights still count: 5% coal stays about 5% of the mine, just in clumps. In a small mine it can be a bit more
  or less from reset to reset, since one vein may already be more than its share.
- Blocks without `vein` fill the rest. If every block has one, the most common block fills the rest.
- Mined blocks that [grow back](mines.md#blocks-that-grow-back) are picked one by one, so the veins mix up over time.
  Use `regenerate-block: same` to keep them.

In the menus, left click a block in the block list and use the **Vein size** button. To break a whole vein at once, see
[Vein mining](rules/examples.md#vein-mining).

## Blocks with NBT

Blocks can carry NBT, like a player head with a skin or a chest with items:

```yaml
- block: player_head{profile:{name:"Notch"}}
  weight: 1
- block: chest{Items:[{Slot:0b,id:"minecraft:diamond",count:5}]}
  weight: 1
```

`player_head|Notch` is a short form for a head with a player's skin.

!!! warning "Permission"
    NBT can contain commands (command blocks, signs with click events), so adding blocks with NBT needs the
    permission `catamines-admin.nbt`. See [Commands and permissions](commands.md).

## Tougher blocks

**Hardness** makes a block slower or faster to mine. The game shows it with the normal cracks; Efficiency, Haste
and the tool still count.

**Hits** make a block take several hits: with `hits: 5`, mining it four times only cracks it more, the fifth time it
breaks. Players hitting it see the hits left, counting down for everyone mining the same block. With `hit-range`,
everyone near the block sees it too (see `hit-display` and `hit-range` in the [settings](settings.md)). Every hit but
the last runs the block's `on-hit` rules; only the last one runs `on-break`, gives drops and counts as mined. The
damage stays until the block breaks or the mine resets. In creative mode blocks break right away.

```yaml
- block: player_head{profile:{name:"Ruby"}}
  match-by: nbt
  weight: 1
  hardness: 2      # five slow hits
  hits: 5
  on-hit:
    - sound{s=block.anvil.land, v=0.3} @trigger
```

## Glowing blocks

With `glow`, the blocks of an entry get a glowing outline, like the glow of a rare drop. Players see it through
walls, so in a big mine they can spot the rare blocks and dig their way to them. In the menus, the **Glow** button
in the block's drops menu sets it:

```yaml
blocks:
  - { block: stone, weight: 95 }
  - { block: diamond_ore, weight: 4, glow: aqua }
  - { block: emerald_ore, weight: 1, glow: "#55ff55" }
```

- `true` glows white. Colors are the chat colors (`gold`, `aqua`, `light_purple`, ...) or any `#rrggbb`.
- The outline comes after every reset and goes when the block is broken or changed.
- Each player sees the nearest glowing blocks, at most 500 of a mine (`glow-limit` below). In a big mine the glow follows
  them: farther blocks light up as they get closer.

Who sees it is up to the mine's [settings](settings.md):

```yaml
settings:
  glow-range: 16        # only within 16 blocks of a glowing block
  glow-in-mine: true    # only players inside the mine
  glow-limit: 200       # at most the 200 nearest ones
```

Lots of glowing blocks on the screen cost FPS. If players with weaker computers struggle, lower `glow-range` or
`glow-limit`. The "Entity Distance" video setting makes the range shorter or longer for a
player. Very long ranges can end earlier, at the server's view distance or its `entity-tracking-range` for
displays in `spigot.yml` (128 blocks by default).

A block can have its own, so a jackpot block shows from far away while the ores only show up close:

```yaml
settings:
  glow-range: 12
variants:
  main:
    steps:
      - fill: main
        blocks:
          - { block: stone, weight: 95 }
          - { block: diamond_ore, weight: 4, glow: aqua }
          - { block: gold_block, weight: 1, glow: gold, glow-range: 64, glow-in-mine: false }
```

### Glow from rules

The [`glow` action](rules/actions.md) makes blocks glow from a rule, for a while or until they're broken. With
[`@blocksNear`](rules/targeters.md) it finds blocks around the broken one. An ore scanner: breaking a lapis block shows
the player, and only them, the diamonds within 8 blocks for 10 seconds:

```yaml
- block: lapis_block
  weight: 1
  on-break:
    - glow{color=aqua, duration=10s, for=trigger} @blocksNear{b=diamond_ore, r=8}
    - actionbar{m="<aqua>The lapis reveals nearby diamonds..."} @trigger
```

## Experience

By default blocks drop the experience they drop in vanilla (ores do, stone doesn't). `xp` changes that, for one block
or, in the [settings](settings.md), for the whole mine:

```yaml
settings:
  xp: 0            # no experience from this mine
variants:
  normal:
    steps:
      - fill: main
        blocks:
          - { block: stone, weight: 90 }
          - { block: diamond_ore, weight: 10, xp: 5-10 }   # but 5 to 10 points from diamond ore
```

`xp` is `vanilla`, a number of points, a range like `2-6` (random each time) or `0` for none. A block's own `xp`
goes before the mine's. Silk Touch and Fortune don't change a set amount. With `drops-to: inventory` the experience
goes straight to the player, and Mending repairs with it like with picked up orbs.

To give experience from [rules](rules/index.md), for example only with some tool, use the `xp` action.

## match-by

When a player breaks a block, CataMines finds which entry it is, for its rules, drops and the blocks left.

| `match-by` | A broken block is this entry if |
|---|---|
| `type` | it's the same type. Lit redstone ore is still `redstone_ore`, a log is still the log whichever way it faces. |
| `states` | it's the same type and has the states written in `block`. Other states don't matter. |
| `nbt` | like `states`, and it has the NBT written in `block` (more may be there). For heads with skins. |

The most specific entry wins: `nbt` entries are checked first, then `states`, then `type`. So you can have a
special `player_head{...}` with `match-by: nbt` next to a plain `player_head`.

Two entries of the same type with `match-by: type` can't be told apart. If one of them has rules or drops, that's
reported as a problem.

## Blocks from patterns, schematics and rules

Drops, rules, hits, hardness, experience and glow are set on block entries, and only block lists have those. Blocks
that come from somewhere else get them from the mine's `block-settings:` instead:

- blocks of a [pattern](mines.md) step, like `50%stone,50%andesite` or a block tag,
- blocks of a schematic,
- blocks a rule puts in the mine, like `setblock{block=amethyst_block} @adjacent`.

Each entry has the same options as a block entry, only without `weight`:

```yaml
block-settings:
  - block: amethyst_block
    hits: 5
    glow: light_purple
    drops:
      - item: amethyst_shard
        amount: 2-4
    on-break:
      - "message{m=<light_purple>A crystal!} @trigger"
  - block: andesite
    xp: 2
```

If the block is in the block list of the step that placed it, that entry counts and its `block-settings` entry is
left alone. A block can only be listed once.

In the menus, **Block settings** in the mine's **Blocks** menu lists them: click a block in your inventory to add one, click an
entry for its drops, hits, glow and the rest, press the swap hands key for its rules. The menu of a pattern or
schematic step has a **Drops and rules of its blocks** button: it lists the blocks the step places, and a click sets
one up.

A crystal that sometimes grows next to the block a player mined, with its own drops:

```yaml
on-break:
  - if: [ "chance{c=5}" ]
    do:
      - setblock{block=amethyst_block} @adjacent{amount=1}
block-settings:
  - block: amethyst_block
    hits: 3
    glow: light_purple
    drops:
      - item: amethyst_shard
        amount: 2-4
```

## Custom blocks of other plugins

Blocks of ItemsAdder, Oraxen, Nexo and MMOItems can be written by their id:

| Plugin | Write |
|---|---|
| ItemsAdder | `itemsadder:namespace:id`, like `itemsadder:myblocks:ruby_ore` |
| Oraxen | `oraxen:id`, like `oraxen:ruby_ore` |
| Nexo | `nexo:id`, like `nexo:ruby_ore` |
| MMOItems | `mmoitems:N`, the number of the custom block, like `mmoitems:5` |

```yaml
- block: "oraxen:ruby_ore"
  weight: 5
  drops:
    items:
      - item: "oraxen:ruby"
        chance: 10
```

The mine places the block, the plugin gives it its texture, hardness and drops, and rules and drops of the entry work
like for any other block. Tab completion in `/cm set` lists these blocks, and in the block list menu you can click the
block's item in your inventory or look at a placed one to add it. Like their items, the mine waits until the plugin
has loaded its blocks.

These blocks are shown with vanilla block states (mostly note blocks, mushroom blocks or tripwire), so the same
works for any plugin that does this: write the state it uses (F3 shows it when you look at the block) and set
`match-by: states`, like `note_block[instrument=basedrum,note=5,powered=false]`. Plugin blocks that need more than a
block state (like ItemsAdder's spawner-based blocks) and furniture (entities) can't be placed in a mine. For their items in drops and rules, see
[ItemsAdder, Oraxen, Nexo and MMOItems](integrations.md#itemsadder-oraxen-nexo-and-mmoitems).
