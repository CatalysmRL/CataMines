# Settings

Every mine has settings for its messages, what happens to players on a reset, and more. Change them in the mine's
**Settings** menu, or in the mine file:

```yaml
settings:
  reset-teleport: top
  reset-style: rising
  reset-time: 3s
  drops-to: inventory
  warnings: true
  warning-times: [60s, 20s, 5s]
  reset-message: true
  countdown: bossbar
  bossbar-color: purple
  messages-to: "@server"
  countdown-to: "@playersNearMine{d=10}"
  break-requires: [ "permission{p=mines.gold}" ]
  break-denied: "&cYou need rank Gold to mine here!"
```

All settings are optional. What a mine doesn't set comes from `mine-defaults` in `config.yml`.

## Messages

In the menus they're all in the mine's **Settings**, on two buttons: **Warnings** (with the reset message)
and **Countdown** (with its boss bar). Left click switches it, right click opens a window with
everything about it (only what you change there is saved), and `Q` puts all of it back to the defaults.

| Key | Default | |
|---|---|---|
| `warnings` | `false` | A chat message at each of `warning-times` before a timer reset. |
| `warning-times` | `[60s, 20s, 5s]` | When the warnings come. |
| `reset-message` | `false` | A chat message after each reset. |
| `countdown` | `none` | A countdown to the next reset for mines with a timer: `actionbar`, `bossbar` (a boss bar that empties) or `none`. The action bar countdown waits 2 seconds after other CataMines texts there (hits left, a full inventory, the `actionbar` action). Another plugin can show it: [`%catamines_countdown%`](integrations.md#placeholderapi). |
| `bossbar-color` | `green` | The color of the countdown's boss bar: `pink`, `blue`, `red`, `green`, `yellow`, `purple` or `white`. |
| `bossbar-style` | `progress` | The style of that boss bar: `progress` (solid), or with notches: `notched-6`, `notched-10`, `notched-12` or `notched-20`. |
| `messages-to` | `"@playersNearMine{d=5}"` | Who gets the warnings and the reset message. Any player [targeter](rules/targeters.md) works: `@playersInMine`, `@playersNearMine{d=10}` (in the mine or 10 blocks around it), `@playersInRegion{r=top}`, `@world` (the mine's world), `@server` (everyone online), ... |
| `countdown-to` | `"@playersNearMine{d=5}"` | Who sees the countdown, a targeter like `messages-to`. This also decides which mine is "near" a player for [placeholders without a mine name](integrations.md#the-mine-near-the-player). |
| `warning-text`, `reset-text`, `countdown-text` | language file | Your own text for this mine instead of the [language file's](messages.md). |

In the menu you pick who gets them from a list, with a slider for how near is near. **Type it instead** lets you enter
any other targeter. Mine files of older versions with `broadcast-distance: 10` still work: it means
`@playersNearMine{d=10}` for both.

Own texts can use `<mine>` (the display name), `<time>` (`7:45`), `<time-short>` (`7m45s`), `<time-long>`
(`7 minutes 45 seconds`) and the [placeholders](rules/placeholders.md) of rules:

```yaml
settings:
  warnings: true
  warning-text: "<gold><mine> <gray>resets in <yellow><time-long><gray>, hurry!"
```

For anything beyond a chat line (titles, sounds), use the `on-warning` and `on-reset` [rules](rules/index.md). They
run in addition to these messages.

## Players and drops

| Key | Default | |
|---|---|---|
| `reset-teleport` | `top` | Players inside a region that refills: `top` puts them on top of it (and of any layer the reset puts on it), `location` sends them to `reset-teleport-location`, `none` leaves them. |
| `reset-teleport-location` | none | `{ world: world, x: 110.5, y: 125, z: 110.5, yaw: 0, pitch: 0 }`. In the menu, switching to "location" uses where you stand. |
| `reset-style` | `instant` | How a reset fills the mine: `instant` (all at once), `rising` (a layer at a time from the bottom up), `falling` (from the top down), `from-north`, `from-east`, `from-south` or `from-west` (from that side across the mine), `outward` (from the middle of the mine out to its edges, like a growing ball), `inward` (from the edges in to the middle), or `random` (block by block in random order). Only while a player is near the mine (96 blocks); with nobody around it fills at once. With `rising`, players standing in the mine are lifted with each layer. Blocks mined while it fills don't count for the blocks left. The timer starts over when filling starts; the reset message and `on-reset` rules come once it's full. |
| `reset-time` | `3s` | How long filling takes with a `reset-style` other than `instant`, up to `10m`. In the menu: right click the reset button. |
| `regenerate` | `none` | Mined blocks: `none` stays gone until the reset, `instant` grows back right away, or a time like `5s` grows back after that. See [Blocks that grow back](mines.md#blocks-that-grow-back). Steps can have their own. |
| `regenerate-block` | `roll` | What grows back: `roll` (a new pick from the step's blocks) or `same` (the block that was mined). |
| `regenerate-placeholder` | `none` | A block like `bedrock` that stands in the spot while a block grows back. See [Blocks that grow back](mines.md#blocks-that-grow-back). |
| `drops-to` | `ground` | `inventory` puts the drops into the player's inventory (what doesn't fit drops). Works with Fortune, Silk Touch and other plugins' drops. The experience goes straight to them too. |
| `full-inventory` | `drop` | With `drops-to: inventory`, what happens to drops that don't fit: `drop` on the ground for anyone, `owned` on the ground but only that player can pick them up (so no one takes a rare drop), or `stop`: blocks can't be mined until there's a free slot. Each time, the player sees a warning in the action bar. |
| `full-inventory-text` | from the language file | Own text for that warning, `""` for none. |
| `glow-range` | `64` | How close players must be to a [glowing block](blocks.md#glowing-blocks) to see its glow, in blocks (1 to 256). A short range is also easier on the server and on the players' FPS. |
| `glow-in-mine` | `false` | `true`: only players inside the mine see its glowing blocks. |
| `glow-limit` | `500` | How many of the mine's glowing blocks each player sees at most (1 to 5000): the nearest ones, so the glow follows them through a big mine. High numbers cost FPS. |
| `xp` | `vanilla` | The experience mine blocks drop: `vanilla`, a number like `5`, a range like `2-6` (random) or `0` for none. Blocks can have [their own](blocks.md#experience). |
| `drop-multiplier` | `1` (boosters in a new `config.yml`) | Multiplies the items mine blocks drop, vanilla (after Fortune) and [custom drops](drops.md#custom-drops): `2` doubles them, `1.5` gives 1.5 times as many on average. Math with [placeholders](rules/placeholders.md) works, worked out for the player who mined, for [boosters](drops.md#boosters). |
| `default-drops` | `true` | Whether the mine gets the [drops for every mine](drops.md#drops-for-the-whole-mine) from `config.yml`. |
| `hit-display` | `text` | How players see the hits left of [blocks with hits](blocks.md#tougher-blocks): `text` (floating at the block, each player sees their own), `bossbar`, `actionbar` or `none` (only the cracks). The action bar stays while they dig the block and goes away as soon as they stop. |
| `hit-text` | language file | Own text for that: `<hp>` hits left, `<max-hp>` all hits, `<bar>` a bar of them. Without it, players see the bar (one square per hit), plus the count like `27/50` for blocks with more than 10 hits. |
| `hit-range` | none | Players this close to a block that was hit (in blocks, 1 to 64) see its hits left too, not only the players hitting it. Every hit updates it for all of them; near several such blocks, players see the closest one. Without it, only the players hitting a block see it. |

## Who can mine

| Key | |
|---|---|
| `break-requires` | [Conditions](rules/conditions.md) that must all hold to break blocks in the mine, like a permission, a pickaxe or a level. Checked after protection plugins like WorldGuard. |
| `break-denied` | The message when they don't. Without it, players get none. |
| `break-denied-display` | Where that message is shown: `chat` (the default), `actionbar` or `subtitle` (the smaller title line in the middle of the screen). |
| `break-denied-cooldown` | How long until the same player can get the message again, `3s` by default. `none` sends it on every try. |

```yaml
break-requires: [ "tool{type=pickaxe}", "enchant{e=efficiency, min=3}" ]
break-denied: "&cYou need a pickaxe with Efficiency III."
break-denied-display: actionbar
```

For sounds, titles, different messages per block and more, use the
[`on-break-denied`](rules/examples.md#when-players-cant-mine) trigger, with the message or instead of it.

Players with `catamines-admin.bypass` can always mine. Nobody has it by default, not even operators.
Both are also in the **Settings** menu.

For checks that depend on the block, or other messages, use the [`cancel` action](rules/examples.md#deny-breaks-with-your-own-checks)
in an `on-break` rule. Players with the bypass permission are stopped by those too.

## config.yml

When CataMines updates, new settings are added to your `config.yml` with their comments; your own values and
comments are kept, and the previous file is kept as `config.yml.old`. If you delete `config.yml`, a fresh one is
made on the next start or `/cm reload`.

```yaml
language: en                # or auto: each player's own language, when there's a file for it
reset-ms-per-tick: 10       # only without FastAsyncWorldEdit: how much of each tick resets may use
track-placed-blocks: true   # blocks players place give no rewards when broken again
update-check: true          # tells the console and players with catamines.updates about new versions

worldguard:                 # what /cm worldguard gives a mine's region, see Integrations
  priority: 10
  flags:
    block-break: allow
    # block-place: allow   # to let players place blocks too

mine-defaults:              # settings and rules for every mine
  settings:
    countdown: actionbar
    warnings: true
  on-reset:
    - message{m="<gold><mine.display-name> <gray>has been reset!"} @playersNearMine
```

**mine-defaults** apply to every mine that doesn't set them itself:

- Settings key by key: a mine with only `drops-to: inventory` still gets the default countdown.
- Rules per trigger: a mine with its own `on-reset` doesn't get the default one. `on-warning: []` in a mine turns
  the default warnings off for it.
  In the menu, a mine's **Rules** show the default ones too: `Q` turns them off for the mine or on again, and changing
  them gives the mine its own copy.
- Drops come on top of each mine's own. `default-drops: false` in a mine's settings turns them off for it.

The defaults are never copied into mine files, so changing them changes every mine. `/cm reload` reads them again.

**track-placed-blocks:** blocks players place inside a mine give nothing when broken again (no rules, no custom
drops, no blocks-left count), so nobody can farm rewards by placing and breaking a block. They're forgotten on the
next reset.
