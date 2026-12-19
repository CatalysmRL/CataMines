# Developer API

Other plugins can read mines, reset them, use [variables](rules/variables.md), listen to mine events and add rule
components and placeholders. The API is a small separate jar: compile against it, CataMines provides it on the
server.

## Adding it to your plugin

The API is published through [JitPack](https://jitpack.io/#CatalysmRL/CataMines). Use the release tag of the
CataMines version you need, like `v3.2.0`.

Gradle (Kotlin):

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.CatalysmRL.CataMines:catamines-api:v3.2.0")
}
```

Maven:

```xml
<repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
</repository>

<dependency>
    <groupId>com.github.CatalysmRL.CataMines</groupId>
    <artifactId>catamines-api</artifactId>
    <version>v3.2.0</version>
    <scope>provided</scope>
</dependency>
```

Never shade it into your plugin. Add CataMines to your `plugin.yml`:

```yaml
depend: [CataMines]      # or softdepend, if your plugin works without it
```

## Using it

Everything starts at `CataMinesApi.get()`, once CataMines is enabled. Call it from the main server thread.

```java
CataMinesApi api = CataMinesApi.get();

// A mine by name, or the mine a player stands in
api.mine("gold").ifPresent(mine -> {
    getLogger().info(mine.name() + ": " + mine.percentLeft() + "% left");
});
api.mineAt(player.getLocation()).ifPresent(mine -> player.sendMessage(mine.displayName(player)));

// Reset a mine; the future completes on the main thread once it's filled
api.mine("gold").ifPresent(mine -> mine.reset().thenAccept(result -> {
    if (result == ResetResult.RESET)
        Bukkit.broadcast(Component.text("Gold mine was reset!"));
}));

// Variables, the same ones rules use: a 50% drop booster for a player, for 30 minutes
api.setVariable("player.booster", null, player.getUniqueId(), "0.5", Duration.ofMinutes(30));
```

`CataMinesApi`:

| Method | What it does |
|---|---|
| `version()` | The CataMines version. |
| `mines()` | Every loaded mine. |
| `mine(name)` | A mine by name (an `Optional`). |
| `mineAt(location)` | The mine whose regions contain the location. |
| `variable(name, mine, player)` | A variable's value. The name has its scope: `global.x`, `mine.x`, `player.x` or `mine.player.x`; give the mine and/or player its scope needs (else `null`). |
| `setVariable(name, mine, player, value, lasting)` | Sets a variable, like `/cm var set`. `value` `null` removes it, `lasting` `null` keeps it forever. |

A `CataMine` is a live view of a mine: every call reads the mine as it is now, also after edits and `/cm reload`.
If the mine is deleted or renamed, its methods throw `IllegalStateException` (check `exists()`).

| Method | What it does |
|---|---|
| `name()`, `displayName()`, `displayName(viewer)` | The name, the display name as written, and as text in the viewer's language. |
| `regions()`, `contains(location)`, `players()` | Its regions, whether a location is inside, and the players inside now. |
| `blocksTotal()`, `blocksLeft()`, `percentLeft()` | Blocks of the last reset, how many are left, and that in percent. |
| `secondsUntilReset()` | Seconds until the timer resets it (empty without a timer). |
| `lastReset()` | When it was last reset. |
| `variants()`, `currentVariants()` | All its variants, and the ones the last reset picked. |
| `isResetting()` | Whether it's filling right now. |
| `reset()`, `reset(variant)` | Resets it (cause `PLUGIN`), with a rolled or the given variant. Returns `RESET`, `ALREADY_RESETTING` or `CANCELLED`. |

## Events

In `me.catalysmrl.catamines.api.event`, all on the main thread. Every one about a mine has `getMine()` (a
`CataMine`) and `getMineName()`.

| Event | When | Cancelling |
|---|---|---|
| `CataMineResetEvent` | Before a reset. `getCause()` | Skips the reset (a timer reset waits a full timer) |
| `CataMineResetCompleteEvent` | After the reset and its `on-reset` rules. `getCause()`, `getVariants()`, `getBlocks()` | - |
| `CataMineResetWarningEvent` | A warning time of the timer passed (`warning-times` or an `on-warning` rule). `getSecondsLeft()` | - |
| `CataMineBlockBreakEvent` | A player breaks a mine block, before its rules and drops. `getBlock()`, `getVariant()`, `getBreakEvent()` | Skips the rules and drops (the block still breaks) |
| `CataMineDropEvent` | Items of a broken mine block are about to drop. See [below](#drops). | Nothing drops |
| `CataMineBlocksLeftChangeEvent` | A mined block lowered the blocks left. `getBefore()`, `getAfter()` | - |
| `CataMineBlockRegrowEvent` | A mined block grew back ([regenerate](mines.md#blocks-that-grow-back)). `getBlock()` | - |
| `CataMinePlayerEnterEvent`, `CataMinePlayerLeaveEvent` | A player came into or left the mine's regions. `getPlayer()`, `getLocation()` | - |
| `CataMineCreateEvent`, `CataMineChangeEvent` | A mine was created, or changed and saved (by a command, the menu or undo). | - |
| `CataMineRenameEvent` | A mine was renamed. `getOldName()` | - |
| `CataMineDeleteEvent` | A mine was deleted. Only `getMineName()` | - |

`getCause()` is a `ResetCause`: `TIMER`, `REMAINING`, `COMMAND`, `PLUGIN` or `RULE`.

```java
@EventHandler
public void onReset(CataMineResetCompleteEvent event) {
    getLogger().info(event.getMineName() + " was reset (" + event.getCause() + ")");
}
```

### Drops

`CataMineDropEvent` is for autopickup, sell-on-mine and backpack plugins. It comes once for the block's own drops
(`Kind.BLOCK`: with Fortune, Silk Touch and the mine's `drop-multiplier`) and, the tick after, once for its
[custom drops](drops.md) (`Kind.CUSTOM`). `getItems()` is the list that drops: take items out, change them or add
more. `setToInventory(true)` puts them into the player's inventory (what doesn't fit drops); it starts as the mine's
`drops-to: inventory`.

```java
@EventHandler
public void onDrop(CataMineDropEvent event) {
    // Autopickup: everything into the inventory
    event.setToInventory(true);
}

@EventHandler
public void sell(CataMineDropEvent event) {
    // Sell on mine: take the items out and pay for them
    double total = 0;
    for (Iterator<ItemStack> it = event.getItems().iterator(); it.hasNext(); ) {
        ItemStack item = it.next();
        total += price(item) * item.getAmount();
        it.remove();
    }
    economy.depositPlayer(event.getPlayer(), total);
}
```

Use this event rather than Bukkit's `BlockDropItemEvent` for mine blocks: custom drops and `drops-to: inventory`
don't go through it.

## Rule actions, conditions and targeters

Your plugin can add its own [rule](rules/index.md) components, used in mine files like the built-in ones. Register
them in `onEnable`; they're removed when your plugin is disabled, and mines are loaded again to pick them up.

```java
CataMinesApi api = CataMinesApi.get();

// - addxp{amount=5} @trigger
api.registerAction(this, "addxp", call -> {
    RuleTarget target = call.target();
    if (target != null && target.player() != null)
        skills.addXp(target.player(), (int) call.number(1, "amount", "a"));
}, "skillxp");

// if: [ skilllevel{min=10} ]  or inline: - give{item=diamond} @trigger ?skilllevel{min=10}
api.registerCondition(this, "skilllevel", new RuleCondition() {
    @Override
    public boolean test(RuleCall call) {
        RuleTarget target = call.target();
        return target != null && target.player() != null
                && skills.level(target.player()) >= call.number(0, "min");
    }

    @Override
    public void validate(RuleArguments args) { // when the mine loads: mistakes show up front
        args.require("min");
        args.requireNumber(0, 1000, "min");
    }
});

// - message{m=Your team mined it!} @team
api.registerTargeter(this, "team", call -> teams.membersOf(call.triggerPlayer()).stream()
        .map(RuleTarget::of).toList());
```

Names start with a lowercase letter, then lowercase letters, digits, `_` and `-`. A name that's taken (by CataMines
or another plugin) throws `IllegalArgumentException`.

A `RuleCall` is the line running: `mine()`, `trigger()` (`break`, `reset`, ...), `triggerPlayer()`, `location()`,
`block()`, `variant()`, `event()` and `target()`. Read arguments with `text(names...)` (placeholders worked out),
`message(names...)` (a `Component` for players, placeholders inserted safely), `number(fallback, names...)` (math
works too) or `raw(names...)` (as written). Several names are aliases, tried in order.

## Placeholders

`registerPlaceholder` adds `<prefix.anything>` placeholders to every CataMines text that has placeholders (rule
messages and commands, holograms, broadcasts, drop amounts):

```java
// <skills.level>, <skills.xp>
api.registerPlaceholder(this, "skills", (call, key) -> {
    RuleTarget target = call.target();
    Player player = target != null && target.player() != null ? target.player() : call.triggerPlayer();
    if (player == null)
        return null;
    return switch (key) {
        case "level" -> String.valueOf(skills.level(player));
        case "xp" -> String.valueOf(skills.xp(player));
        default -> null; // not a placeholder: stays as written
    };
});
```

Values go in as plain text: in messages they can't add formatting, in commands quotes, brackets, backslashes and line
breaks are left out. CataMines' own prefixes (`mine`, `var`, `block`, ...) can't be used.
