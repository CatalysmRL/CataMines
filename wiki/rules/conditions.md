# Conditions

Conditions decide whether a rule runs. They work in a rule's `if:`, after `?` in an action line, in the
`break-requires` setting and in the `if:` of drops.

```yaml
- if: [ "permission{p=mines.vip}", "chance{c=10}" ]   # all must hold
  do:
    - money{amount=50} @trigger
```

A `!` in front means "not": `"!enchant{e=silk_touch}"`.

## Who is checked

Conditions about a player can check the player who caused the rule (who broke the block, entered the mine, ...) or
each player an action is for:

| Where | Who is checked |
|---|---|
| `if:` | The player who caused it, once for the whole rule |
| `?condition` on an action line | Each target of that line. Only those that pass get the action |
| `?~condition` on an action line | The player who caused it, once for that line |

A `!` for "not" comes last: `?!condition`, `?~!condition`.

```yaml
on-break:
  - money{amount=5} @playersNearMine ?permission{p=mines.vip}                # only nearby VIPs get it
  - message{m="A VIP is mining!"} @playersNearMine ?~permission{p=mines.vip} # everyone nearby, if a VIP broke it
```

`on-reset`, `on-warning` and `on-timer` have no player who caused them, so conditions about a player are always false
in `if:` and after `?~` there (and always true with a `!`). Use `?` with a [targeter](targeters.md) like
`@playersNearMine`.

`chance` is rolled once in `if:` and after `?~`, and for each target after `?`.

## Combining

Within one entry, join conditions with `&&` (and) and `||` (or), and group them with parentheses. `&&` goes before
`||`:

```yaml
if: [ "permission{p=vip} || <var.player.level> >= 10" ]
if: [ "tool{t=pickaxe} && !(chance{c=50} || permission{p=x})" ]
```

## Comparisons

An entry that doesn't start with a condition name is a comparison of [placeholders](placeholders.md) and numbers:

```yaml
if: [ "<var.mine.player.blocks> % 100 == 0" ]    # every 100th block
if: [ "<mine.players> > 0" ]                     # someone is in the mine
if: [ "<mine.players-near> > 0" ]                # someone is in or near the mine
if: [ "<block.type> == diamond_ore" ]
```

Math: `+ - * / %` and parentheses. Comparisons: `== != < <= > >=`. Text is compared with `==` and `!=`, ignoring
case.

## Built-in conditions

Conditions about a player are false without one, see [Who is checked](#who-is-checked).

### The tool and items

| Condition | Arguments |
|---|---|
| `tool` | `type` (`t`): `pickaxe`, `axe`, `shovel`, `hoe`, `sword`, `hand` (empty hand), an item (`shears`) or an item tag (`#minecraft:pickaxes`); several in quotes: `type="pickaxe,shears"`. `tier`: at least this good: `wood`, `gold` (mines like wood), `stone`, `copper`, `iron`, `diamond` or `netherite` |
| `correcttool` (`propertool`) | The tool in the main hand makes the broken block drop, like in vanilla (no stone pickaxe for diamond ore). For `on-break`, `on-hit` and `break-requires` |
| `click` | `c` (`click`): `left` (starting to mine) or `right`. Only in `on-interact` |
| `enchant` (`enchantment`) | `e` (`enchant`, `enchantment`): the enchantment (`silk_touch`, `fortune`, `ns:id` for datapacks); `min` (default 1) and `max` (1 to 255): the tool in the main hand has it at that level |
| `holding` | `item` (`i`): without `[...]` only the type counts, with `[...]` the item must be exactly that; `hand=main` (default), `off` or `any`. `@name` for library items |
| `hasitem` (`inventory`) | `item` (`i`), `amount` (`a`): they have at least that many in their inventory (default 1). Same matching as `holding` |

```yaml
break-requires: [ "tool{type=pickaxe, tier=iron}", "enchant{e=efficiency, min=3}" ]
```

### Players

| Condition | Arguments |
|---|---|
| `permission` (`perm`) | `p` (`perm`, `permission`): the permission |
| `gamemode` | `m` (`mode`): `survival`, `adventure`, `creative` or `spectator`, several in quotes |
| `sneaking`, `sprinting`, `flying`, `swimming`, `gliding`, `inwater`, `onground` | none |
| `mining` (`digging`) | none. They are mining a block of this mine right now. With `on-timer`, `@playersMining` already targets only them |
| `mob` | In `on-kill` the killed mob, in `on-death` the mob that killed the player. `type` (`t`): like `zombie` or `mythic:SkeletonKing`, several in quotes; `id`: the `id` it was [summoned](actions.md) with; `summoned=true`: only mobs a rule summoned. Without anything: any mob |
| `pvp` | none. In `on-death`: another player killed them |
| `health` | `min`, `max`: health points (20 is full, 2 is one heart) |
| `food` (`hunger`) | `min`, `max`: 0 to 20 |
| `level` (`xplevel`) | `min`, `max`: their experience level |
| `haseffect` (`effect`) | `effect` (`e`): like `speed`; `level` (`l`): at least this level, default 1 |
| `frozen` (`freezing`) | `min` (`m`): they are at least this frozen, in percent (default 100: fully frozen) |
| `money` (`balance`) | `min`, `max`. Needs Vault and an economy plugin |

`min` and `max` include the number itself; give one or both: `health{max=6}` is three hearts or less.

### Where and when

These check where the target is: a player's feet, or a [place](targeters.md#places).

| Condition | Arguments |
|---|---|
| `world` | `w` (`world`): world names, several in quotes |
| `y` (`height`) | `min`, `max`: the height |
| `biome` | `b` (`biome`): like `plains` or `minecraft:desert`, datapack biomes as `ns:id` |
| `daytime` | `t` (`time`): `day` or `night` |
| `weather` | `w` (`weather`): `clear`, `rain` (also true in a thunderstorm) or `thunder` |
| `nearblock` (`nearblocks`) | `b` (`block`): block types or block tags, several in quotes (`b="magma_block, #minecraft:campfires"`). True if the mine has at least `amount` (`a`, default 1) of them within `r` (`radius`) blocks, default 3, at most 16 |

### The mine and the block

| Condition | Arguments |
|---|---|
| `blocksleft` (`remaining`) | `min`, `max`: blocks left in the mine, a number (`100`) or a percent (`50%`) |
| `variant` | `v` (`variant`): the broken block's variant; in `on-warning` the one the coming reset fills; else any variant of the last reset. Several in quotes |
| `nextvariant` | `v` (`variant`): the variant the next reset will fill. It's picked right after a reset, so it's known the whole time (moving, adding or removing steps picks it again). Several in quotes |
| `inregion` | `r` (`region`): the broken or placed block is in these regions of the mine (else the target) |
| `blocktype` (`block`) | `b` (`block`): the broken block is one of these: `diamond_ore`, or a block tag like `#minecraft:diamond_ores` |
| `resetcause` (`cause`) | `c` (`cause`): `timer`, `remaining`, `command`, `plugin` or `rule`, several in quotes. Only in `on-reset` |

### Others

| Condition | Arguments |
|---|---|
| `chance` | `c` (`chance`): the percent chance, 0 to 100 |
| `compare` (`check`) | `v` (`value`): a comparison like `"<var.player.level> >= 5"`; in `if:` you can write it without `compare{...}` |

```yaml
on-break:
  - if: [ "blocksleft{max=10%}", "chance{c=5}" ]
    do:
      - message{m="<gold>Almost empty, and lucky!"} @trigger
```
