# Drops and items

## Custom drops

Every block in a block list can have its own drops. In the menus, left click the block in its block list, then click
items in your inventory to add them. Click a drop for its menu: the item itself (switch it and everything else
stays), amount, chance, Fortune, conditions, rules, who can pick it up and how it shows on the ground. **Add a drop**
in the corner lets you type an item instead. In the file:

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
```

| Key | Default | |
|---|---|---|
| `item` | required | Like in `/give`: `diamond`, `diamond_sword[enchantments={sharpness:5}]`, or a [library item](#item-library) `@name`, or an item of [ItemsAdder, Oraxen, Nexo or MMOItems](integrations.md#itemsadder-oraxen-nexo-and-mmoitems) like `nexo:ruby`. |
| `table` | | Instead of `item`: a [drop table](#drop-tables). `amount` is how often it rolls. |
| `amount` | `1` | A number, a random amount in a range (`1-3`), or [math](#chances-and-amounts-as-math). |
| `chance` | `100` | The percent chance it drops (`5` or `5%`), or [math](#chances-and-amounts-as-math). |
| `fortune` | `false` | Fortune multiplies the amount like on vanilla ores. |
| `owner` | none | `true` or a time like `30s`: only the player who mined it can pick it up. See [Owned drops](#owned-drops). |
| `pity` | none | Drops at the latest on this try, like `pity: 1000`. See [Bad luck protection](#bad-luck-protection). |
| `glow`, `beam`, `show-name` | none | Make it easy to spot on the ground, see [Rare drop effects](#rare-drop-effects). |
| `if` | none | [Conditions](rules/conditions.md) that must all hold, like `enchant{e=silk_touch}` or `permission{p=vip}`. |
| `on-drop` | none | [Rules](rules/index.md) that run when it drops. `<drop.item>` and `<drop.amount>` say what dropped, `<drop.tries>` after how many tries (with `pity`). |

### Keeping the vanilla drops

A list replaces what the block normally drops. To keep the vanilla drops and add yours, use the longer form:

```yaml
- block: stone
  weight: 65
  drops:
    replace: false            # keep vanilla drops
    roll: each
    items:
      - { item: coal, chance: 10 }
```

In the menus, the **Vanilla drops** button of the block's drops menu switches this.

### Exactly one item

`roll: each` (the default) rolls every item on its own, so several or none can drop. `roll: weighted` drops exactly
one of them (or `weighted{count=3}` for three, `weighted{count=2-4}` for 2 to 4), with the chances as weights. A beacon
that drops itself 90% of the time and an enchanted one otherwise:

```yaml
drops:
  roll: weighted
  items:
    - { item: beacon, chance: 90 }
    - { item: "@enchanted_beacon", chance: 10 }
```

A random number of different items from a list: `weighted{count=1-3}` gives 1 to 3 of them, `weighted{count=0-2}` up to
two, maybe none. Each number in the range is as likely.

`chance` on the whole list makes it roll only that often. One gem, but only on 5% of breaks:

```yaml
drops:
  roll: weighted
  chance: 5
  items:
    - { item: emerald, chance: 70 }
    - { item: diamond, chance: 25 }
    - { item: "@ruby", chance: 5 }
```

This works for a mine's drops and [drop tables](#drop-tables) too, so a table can carry its own chance wherever it's used.

### Good to know

- Drops go where the mine's `drops-to` setting says: on the ground, or into the inventory.
- Nothing drops in creative mode.
- Drops don't depend on the tool unless you say so with `if:` or the mine's `break-requires`.
- Vanilla XP still drops, unless the block or mine sets its own [experience](blocks.md#experience).
- Blocks that players placed in the mine drop only their vanilla drops.

### Drops for patterns

Custom drops belong to the blocks of a block list. A step with a [pattern](mines.md#steps) that can't be a block
list, like `*oak_log` (logs turned every way), has none. Give its blocks drops in the mine's
[block settings](blocks.md#blocks-from-patterns-schematics-and-rules):

```yaml
block-settings:
  - block: oak_log
    drops:
      - item: @enchanted_log
```

Or with [rules](rules/index.md) and `match:`, for many kinds of blocks at once:

```yaml
- fill: forest
  pattern: "*oak_log"
  on-break:
    - match: "##logs"
      do:
        - canceldrops
        - drop{item=@enchanted_log}
```

`match:` takes anything `//replace` does, here every kind of log. Without `canceldrops`, the vanilla drop stays too.

## Drops for the whole mine

Drops that every block of a mine should have, like a key with a small chance, don't need to be added to each block.
Put them at the top of the mine file (in the menus: **Drops of every block** in the mine's settings):

```yaml
drops:
  - { item: "@mine_key", chance: 0.5 }
```

For every mine at once, put them in `config.yml` under `mine-defaults`:

```yaml
mine-defaults:
  drops:
    - { item: "@vote_key", chance: 1 }
```

A mine that shouldn't have those turns them off with `default-drops: false` in its [settings](settings.md#players-and-drops),
or with the bookshelf in the same menu. To give them only to some mines, set `default-drops: false` under
`mine-defaults` → `settings` and turn them on in those mines.

These come on top of the block's own drops, from every block of the mine, also from [patterns](mines.md#steps) and
schematics. They never replace the vanilla drops, and `roll: weighted` works like for a block. `canceldrops` in a
rule stops them too, and conditions in `if:` work like everywhere else (`permission{p=keys}`, `world{w=mines}`).

## Drop tables

A drop table is a list of drops with a name, that any drops can use. Write them in `plugins/CataMines/drop-tables.yml`,
like a block's drops:

```yaml
keys:
  - { item: "@vote_key", chance: 1, owner: 30s }
  - { item: "@rare_key", chance: 0.1, owner: true }

gems:
  roll: weighted
  items:
    - { item: emerald, chance: 70 }
    - { item: diamond, chance: 25 }
    - { item: "@ruby", chance: 5 }
```

Use one with `table:` wherever drops go, also next to other items:

```yaml
drops:
  - item: diamond
    fortune: true
  - table: gems
    chance: 10        # one gem from the table, 10% of the time
  - table: keys
```

`amount: 3` rolls a table three times, and `if:` works on a table too. Tables can use other tables. A change to the
file needs `/cm reload`. The keys from the example go into every mine with:

```yaml
mine-defaults:
  drops:
    - table: keys
```

Rules can roll a table too, with the `drop` and `give` [actions](rules/actions.md): `drop{table=gems, glow=aqua} @trigger`.

## Chances and amounts as math

`chance` and `amount` can be math with [variables](rules/variables.md) and PlaceholderAPI, worked out for the player
on every block they break:

```yaml
- item: "@rare_key"
  chance: "0.5 * (1 + <var.player.luck>)"     # 0.5% plus 0.5% for each point of luck
- item: emerald
  amount: "1 + <var.player.prestige>"         # one more for each prestige
```

A chance of 100 or more always drops and 0 or less never does. A fraction in the amount is a chance for one more:
1.5 is 1 or 2 items. Quotes are needed around math.

## Owned drops

With `owner`, only the player who mined an item can pick it up, so nobody else in the mine grabs their rare drop. In the drops menu, click the drop to set this, `pity` and the effects below:

```yaml
- { item: "@rare_key", chance: 0.1, owner: true }     # theirs until it's picked up or despawns
- { item: diamond, chance: 5, owner: 30s }            # theirs for 30 seconds, then anyone's
```

Mobs and hoppers can still pick it up. With `drops-to: inventory` items go straight into the inventory anyway; only
what doesn't fit lands on the ground, then with the owner.

## Bad luck protection

With a chance of 0.01%, players get the item after 10,000 blocks on average, but about 1 in 20 is still waiting after
30,000. `pity` sets the most tries it can take:

```yaml
- item: "@legendary_key"
  chance: 0.01
  pity: 15000              # at the latest on the 15,000th try
  on-drop:
    - message{m="<gold>Legendary key after <yellow><drop.tries> <gold>blocks!"} @trigger
```

Every block a player breaks where this drop could come counts as a try (if its `if:` conditions hold). When it
drops, by luck or by pity, their count starts over. Counts are per player and per item, so the same item counts
together in every mine, and they're kept through restarts in `data/pity.yml`. A pity a bit above the usual number of tries
keeps the drop just as rare for most players and only helps the unlucky ones.

Pity works on `table:` lines too, and only in lists that roll `each` (a `weighted` list always drops something).

## Rare drop effects

A rare drop in a busy mine is easy to miss. These make it stand out while it lies on the ground:

```yaml
- item: "@legendary_key"
  chance: 0.01
  glow: gold                              # a glowing outline, seen through blocks
  beam: gold                              # a column of particles above it
  beam-style: pillar                      # or a tall pillar like a beacon beam
  show-name: true                         # its name floats above it
  owner: 30s
```

| Key | |
|---|---|
| `glow` | `true` glows in the color of the item's name (white for plain items), or a color: `gold`, `aqua`, `light_purple`, ... (the 16 chat colors; `#ff8800` glows in the nearest one). |
| `beam` | `true` or a color, like `glow`, and any `#rrggbb` works. Shows while the item lies there, up to 100 beams at once. |
| `beam-style` | `particles` (the default) or `pillar`: a tall, glowing pillar like a beacon beam that follows the item and is seen from far away. A pillar comes in the 16 glass colors, a `#rrggbb` uses the nearest. |
| `show-name` | `true` shows the item's name, or your own text: `show-name: "<gold>Lucky <trigger.name>!"`. |

The `drop` action takes the same as `glow=gold`, `beam=gold`, `beam-style=pillar`, `name=true` and `owner=30s`. Players whose scoreboard
is replaced by another plugin see the glow in white.

## Boosters

The [setting](settings.md#players-and-drops) `drop-multiplier` multiplies everything mine blocks drop: their vanilla
drops (after Fortune) and their custom drops. Items from rule actions like `drop` and `give` aren't multiplied.

```yaml
settings:
  drop-multiplier: 2
```

Under `mine-defaults` in `config.yml` it's for every mine. It can be math with [variables](rules/variables.md) or
PlaceholderAPI, worked out for the player who mined. A new `config.yml` comes with boosters ready:

```yaml
mine-defaults:
  settings:
    drop-multiplier: "(1 + <var.global.booster>) * (1 + <var.player.booster>)"
```

Variables that aren't set count as 0, so the boosters hold the extra: `1` is double drops, `0.5` is 50% more, and
without any it's 1. Start one from the console, a store or another plugin:

```
cm var set global.booster 1 for 1h               # double drops for everyone, for an hour
cm var set player.booster 0.5 for 30m Steve      # 50% more for Steve, for 30 minutes
```

The time keeps running through restarts. `/cm var get global.booster` shows how long is left, and
`<var.global.booster>` works in messages, so a rule or a scoreboard can show it. Other plugins' boosters work through
their PlaceholderAPI placeholders, like `drop-multiplier: "%myboosters_multiplier%"`.

The multiplier can be anything from 0 to 100. Fractions are a chance for one more: 1.5 times 1 item is 1 or 2 items.

## Item library

Items with names, lore, enchantments or custom data don't need to be written out. Hold the item and run
`/cm item save <name>`. It's saved in `plugins/CataMines/items.yml` and keeps working after Minecraft updates. Use
it anywhere an item goes as `@name`:

```yaml
drops:
  - { item: "@rare_pickaxe", chance: 1 }     # quotes are needed: YAML can't start a value with @
on-break:
  - give{item=@vip_key}
```

| Command | |
|---|---|
| `/cm item save <name>` | Saves the item in your hand (or replaces a saved one). |
| `/cm item give <name> [player] [amount]` | Gives a saved item. |
| `/cm item list` | Lists the saved items. |
| `/cm item delete <name>` | Deletes a saved item. |

Items with a name, lore or enchantments that you add to drops in the menus are saved to the library automatically.
After editing `items.yml` by hand, run `/cm reload`.
