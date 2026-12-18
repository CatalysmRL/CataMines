# Variables

Variables remember numbers and text: how many blocks a player mined, a jackpot that grows, a player's level. Their
name starts with where they belong:

| Scope | One value per | Example |
|---|---|---|
| `global.` | server | `global.diamonds-found` |
| `mine.` | mine | `mine.jackpot` |
| `player.` | player, the same in every mine | `player.level` |
| `mine.player.` | player in each mine | `mine.player.blocks` |

Player variables belong to the action's target (in `if:`, the player who caused it). Variables are saved in
`plugins/CataMines/data/variables.yml` and survive restarts.

## Changing them

| Action | |
|---|---|
| `setvar{var=..., value=...}` | Sets it. Math is worked out (`value="<var.mine.x> * 2"`, in quotes because of the spaces), anything else is stored as text (`value=<trigger.name>`). |
| `addvar{var=..., amount=...}` | Adds (default 1, negative to subtract). Text counts as 0. |
| `delvar{var=...}` | Removes it. `all=true` removes a player variable for every player. |

### From commands

`/cm var` changes variables from the console, so other plugins, a store or a scheduled command can too. After the
variable come the mine and/or player it belongs to:

| Command | |
|---|---|
| `/cm var set <variable> <value> [for <time>] [mine] [player]` | Sets it, for a while if you add `for 30m` (`1h`, `1d12h`, ...). After that it's gone, as if it was never set. Without `for`, it stays. |
| `/cm var add <variable> <amount> [mine] [player]` | Adds to it (negative to subtract). |
| `/cm var delete <variable> [mine] [player]` | Removes it. |
| `/cm var get <variable> [mine] [player]` | Shows it, and how long it has left. |
| `/cm var clear <variable> [mine]` | Removes it everywhere: for every mine and every player, or for every player of one mine. Good to start a new season. |

```
cm var set global.booster 1 for 1h
cm var set player.booster 0.5 for 30m Steve
cm var add mine.player.tokens 5 gold Steve
cm var set mine.jackpot 1000 gold
```

Values set with the command are one word (a number or a name). Rules that change a value with a time keep its
time. Needs the permission `catamines.var`.

## Reading them

`<var.mine.jackpot>` anywhere placeholders work, and in [comparisons](conditions.md#comparisons):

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

## PlaceholderAPI

For scoreboards and holograms:

| Placeholder | |
|---|---|
| `%catamines_var_global.x%` | A global variable |
| `%catamines_var_player.x%` | A player variable |
| `%catamines_var_gold:mine.jackpot%` | A mine variable of the mine `gold` |
| `%catamines_var_gold:mine.player.blocks%` | A player's variable in the mine `gold` |
