# Conditions

Conditions decide whether a rule runs. They work in a rule's `if:`, after `?` in an action line, in the
`break-requires` setting and in the `if:` of drops.

```yaml
- if: [ "permission{p=mines.vip}", "chance{c=10}" ]   # all must hold
  do:
    - money{amount=50} @trigger
```

A `!` in front means "not": `"!enchant{e=silk_touch}"`.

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
if: [ "<block.type> == diamond_ore" ]
```

Math: `+ - * / %` and parentheses. Comparisons: `== != < <= > >=`. Text is compared with `==` and `!=`, ignoring
case.

## Built-in conditions

| Condition | Arguments |
|---|---|
| `permission` (`perm`) | `p` (`perm`, `permission`): the permission |
| `chance` | `c` (`chance`): the percent chance, 0 to 100 |
| `tool` | `type` (`t`): `pickaxe`, `axe`, `shovel`, `hoe`, `sword`, `hand` (empty hand), an item (`shears`) or an item tag (`#minecraft:pickaxes`); several in quotes: `type="pickaxe,shears"` |
| `enchant` (`enchantment`) | `e` (`enchant`, `enchantment`): the enchantment (`silk_touch`, `fortune`, `ns:id` for datapacks); `min` (default 1) and `max` (1 to 255): the tool in the main hand has it at that level |
| `holding` | `item` (`i`): without `[...]` only the type counts, with `[...]` the item must be exactly that; `hand=main` (default), `off` or `any`. `@name` for library items |
| `compare` (`check`) | `v` (`value`): a comparison like `"<var.player.level> >= 5"`; in `if:` you can write it without `compare{...}` |
| `resetcause` (`cause`) | `c` (`cause`): `timer`, `remaining`, `command` or `plugin`, several in quotes. Only in `on-reset` |

```yaml
break-requires: [ "tool{type=pickaxe}", "enchant{e=efficiency, min=3}" ]
```
