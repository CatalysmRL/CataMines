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
| `%catamines_players_<mine>%` | Players inside the mine |
| `%catamines_nextreset_<mine>%` | Time until the timer reset (`4:10`), `-` without a timer |
| `%catamines_nextresetshort_<mine>%`, `%catamines_nextresetlong_<mine>%` | The same as `4m10s` and `4 minutes 10 seconds` |
| `%catamines_nextresetseconds_<mine>%` | The same in seconds |
| `%catamines_variant_<mine>%` | The variant of the last reset |
| `%catamines_nextvariant_<mine>%` | The variant the next reset will fill (picked right after a reset) |
| `%catamines_resetpercentage_<mine>%` | The percent of blocks left at which it resets (`0` if it doesn't) |
| `%catamines_blocks%`, `%catamines_blocks_<mine>%` | Blocks the player mined, everywhere or in the mine |
| `%catamines_allblocks%`, `%catamines_allblocks_<mine>%` | Blocks everyone mined, everywhere or in the mine |
| `%catamines_top_<place>_name%`, `%catamines_top_<place>_blocks%` | The player on that [top list](mines.md#mining-stats) place (1 to 100) and their blocks, like `%catamines_top_1_name%`. `-` and `0` if nobody is there yet |
| `%catamines_top_<place>_name_<mine>%`, `%catamines_top_<place>_blocks_<mine>%` | The same for one mine |
| `%catamines_prefix%` | The prefix |
| `%catamines_var_...%` | [Variables](rules/variables.md#placeholderapi) |
| `%catamines_countdown%` | The countdown text the player would see in the action bar, from the mine they're in or near (see below), whatever the mine's `countdown` setting is. Empty when there's none. |

### The mine near the player

Without `_<mine>`, the placeholders above are about the mine whose countdown reaches the player (its
[`countdown-to`](settings.md#messages), by default players in the mine or 5 blocks around it): the one they're in,
else the closest. For example `%catamines_nextreset%`, `%catamines_remaining%`, `%catamines_displayname%`. The `nextreset`
ones only look at mines with a reset timer. Empty when there's no such mine, so you can show them always. Only the
mining stats are different: `%catamines_blocks%` and `%catamines_allblocks%` count every mine.

To show the countdown with another plugin that uses the action bar (like TAB), set the mines' `countdown` to `none` or
`bossbar` and put `%catamines_countdown%` (or your own text with the placeholders without a mine) in that plugin's action bar.

The placeholders of CataMines 2 still work, so scoreboards and holograms keep working after an update. See
[Migrating from CataMines 2](migrating-from-v2.md#placeholders-and-permissions).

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

If WorldGuard protects your world, players can't mine a new mine until a region allows it. You don't have to make
that region yourself: once the mine is ready, run

```
/cm worldguard <mine>
```

It creates a WorldGuard region in the shape of the mine, named `catamines_<mine>_<region>` (one per mine region),
with the flags from `config.yml`:

```yaml
worldguard:
  priority: 10             # higher than your spawn or world region
  flags:                   # any WorldGuard flags
    block-break: allow
    # block-place: allow   # to let players place blocks too
```

It's a normal WorldGuard region: change it afterwards with `/rg flag`, add members, and so on. Nothing happens on
its own, so a mine you're still building stays protected until you run the command.

Once a mine has its region, the region follows the mine: it changes shape when you redefine or add a region, is
renamed with the mine and removed when the mine is deleted. Its flags stay as you set them.
`/cm worldguard <mine> remove` removes it. `/cm worldguard *` does every mine at once.

!!! note "Round mines"
    WorldGuard regions are boxes or flat polygons. A cylinder, sphere or schematic mine gets the box around it, so
    players can also break the few blocks in the corners of that box.

## ItemsAdder, Oraxen, Nexo and MMOItems

Items of these plugins can be used by their own id anywhere CataMines takes an item: drops, `give`, `drop`,
`holding`, `hasitem` and mine icons.

| Plugin | Write |
|---|---|
| ItemsAdder | `itemsadder:namespace:id`, like `itemsadder:myitems:ruby` |
| Oraxen | `oraxen:id`, like `oraxen:ruby` |
| Nexo | `nexo:id`, like `nexo:ruby` |
| MMOItems | `mmoitems:TYPE:ID`, like `mmoitems:SWORD:CUTLASS` |

```yaml
drops:
  - item: "nexo:ruby"
    chance: 2
```

The item always comes fresh from its plugin, so when you change it there, the drops change too. In the drops menu,
clicking such an item in your inventory adds it by its id. `holding{item=nexo:ruby_pickaxe}` checks for that item
whatever its damage or name.

These plugins load their items a little after the server starts. Until then, mines that use them wait, and they start
by themselves once the items are there.

Their blocks can be put in mines by id too, like `- block: "oraxen:ruby_ore"`, see
[Custom blocks of other plugins](blocks.md#custom-blocks-of-other-plugins).

## MythicMobs

With [MythicMobs](https://mythiccraft.io/index.php?pages/official-mythicmobs/) installed, rules can spawn its mobs and
cast its skills.

`summon` takes MythicMobs mobs with `mythic:` in front of their name, and their level:

```yaml
on-break:
  - if: [ "chance{c=0.1}" ]
    do:
      - summon{mob=mythic:SkeletonKing, level=3}
      - message{m="<red>The Skeleton King rises!"} @playersNearMine
```

`level` can be math, like `level="1 + <stats.mine-blocks> / 10000"` for a boss that gets stronger the more a player
mined there. Mobs keep their own MythicMobs drops and skills.

`mythicskill` casts one of your MythicMobs skills, so all its effects can be used in mines. The player is the caster,
and the broken block is where it happens:

```yaml
on-break:
  - if: [ "chance{c=1}" ]
    do:
      - mythicskill{skill=MeteorStrike}
```

A skill always needs a player to cast it: it works in `on-break` and with player targeters like `@playersInMine`,
and is skipped in `on-reset` lines that only target places. In the skill, `@origin` and `@targetlocation` are the broken
block (or with `at=player`, the player), and `@trigger` is the player.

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
