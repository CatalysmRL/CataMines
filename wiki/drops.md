# Drops and items

## Custom drops

Every block in a block list can have its own drops. In the menus, left click the block in its block list, then click
items in your inventory to add them. In the file:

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
| `item` | required | Like in `/give`: `diamond`, `diamond_sword[enchantments={sharpness:5}]`, or a [library item](#item-library) `@name`. |
| `amount` | `1` | A number, or a random amount in a range: `1-3`. |
| `chance` | `100` | The percent chance it drops. |
| `fortune` | `false` | Fortune multiplies the amount like on vanilla ores. |
| `if` | none | [Conditions](rules/conditions.md) that must all hold, like `enchant{e=silk_touch}` or `permission{p=vip}`. |
| `on-drop` | none | [Rules](rules/index.md) that run when it drops. `<drop.item>` and `<drop.amount>` say what dropped. |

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
one of them (or `weighted{count=N}` for N), with the chances as weights. A beacon that drops itself 90% of the time
and an enchanted one otherwise:

```yaml
drops:
  roll: weighted
  items:
    - { item: beacon, chance: 90 }
    - { item: "@enchanted_beacon", chance: 10 }
```

### Good to know

- Drops go where the mine's `drops-to` setting says: on the ground, or into the inventory.
- Nothing drops in creative mode.
- Drops don't depend on the tool unless you say so with `if:` or the mine's `break-requires`.
- Vanilla XP still drops, unless the block or mine sets its own [experience](blocks.md#experience).
- Blocks that players placed in the mine drop only their vanilla drops.

### Drops for patterns

Custom drops belong to the blocks of a block list. A step with a [pattern](mines.md#steps) that can't be a block
list, like `*oak_log` (logs turned every way), has none, but [rules](rules/index.md) can do the same with `match:`:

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
