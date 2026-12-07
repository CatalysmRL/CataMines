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
`plugins/CataMines/variables.yml` and survive restarts.

## Changing them

| Action | |
|---|---|
| `setvar{var=..., value=...}` | Sets it. Math is worked out (`value="<var.mine.x> * 2"`, in quotes because of the spaces), anything else is stored as text (`value=<trigger.name>`). |
| `addvar{var=..., amount=...}` | Adds (default 1, negative to subtract). Text counts as 0. |
| `delvar{var=...}` | Removes it. `all=true` removes a player variable for every player. |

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
