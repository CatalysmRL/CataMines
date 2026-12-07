# Integrations

## PlaceholderAPI

With [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) installed, its placeholders work in rules, and
CataMines adds its own for scoreboards, holograms and other plugins. Replace `<mine>` with the mine's name:

| Placeholder | |
|---|---|
| `%catamines_name_<mine>%` | The mine's name |
| `%catamines_displayname_<mine>%` | Its display name |
| `%catamines_remaining_<mine>%` | Blocks left |
| `%catamines_total_<mine>%` | Blocks after a reset |
| `%catamines_mined_<mine>%` | Blocks mined since the reset |
| `%catamines_remainingpercent_<mine>%` | Blocks left in percent |
| `%catamines_nextreset_<mine>%` | Time until the timer reset (`4:10`), `-` without a timer |
| `%catamines_nextresetseconds_<mine>%` | The same in seconds |
| `%catamines_prefix%` | The prefix |
| `%catamines_var_...%` | [Variables](rules/variables.md#placeholderapi) |

## Vault

With [Vault](https://www.spigotmc.org/resources/34315) and an economy plugin (like EssentialsX), the `money` action
gives and takes money:

```yaml
on-break:
  - money{amount=5-20} @trigger
```

## Skript

With Skript 2.15 or newer, CataMines adds this syntax:

| Kind | Syntax |
|---|---|
| Event | `on mine reset [of %strings%]` (cancellable), `on mine reset complete [of %strings%]`, `on mine block break [in %strings%]` (cancellable: skips the rules and drops). `event-string` is the mine's name; the break event also has `event-player` and `event-block` |
| Effect | `reset mine %strings%` |
| Expression | `reset cause`, `blocks left in mine %string%`, `total blocks in mine %string%`, `percent left in mine %string%`, `time until reset of mine %string%`, `all mines` |
| Condition | `%locations% is in mine %string%`, `%locations% is not in mine %string%` |

From a rule, `skript{function=reward, args="5"}` calls a Skript function like
`function reward(p: player, mine: text, n: number)`:

```
function reward(p: player, mine: text, n: number):
    send "You got %{_n}% points in %{_mine}%!" to {_p}
```

## WorldGuard and other protection

CataMines respects protection plugins: a block that WorldGuard doesn't let a player break runs no rules and gives
nothing. The mine's `break-requires` are checked after them.

## For developers

Events in `me.catalysmrl.catamines.api.event`, all on the main thread. Every one has `getMine()` and `getMineName()`.

| Event | When | Cancelling |
|---|---|---|
| `CataMineResetEvent` | Before a reset. `getCause()` | Skips the reset (a timer reset waits a full timer) |
| `CataMineResetCompleteEvent` | After the reset and its `on-reset` rules. `getCause()`, `getVariants()`, `getBlocks()` | - |
| `CataMineBlockBreakEvent` | A player breaks a mine block, before its rules and drops. `getBlock()`, `getVariant()`, `getBreakEvent()` | Skips the rules and drops (the block still breaks) |

Find a mine with `CataMines.getInstance().getMineRegistry().get(name)` (an `Optional`) and reset it on the main
thread with `getResetter().reset(mine, ResetCause.PLUGIN)`. It returns a `CompletableFuture` that completes on the
main thread once the mine is filled. Add your own actions, targeters and conditions through
`CataMines#getRuleRegistry()` in `onEnable`.
