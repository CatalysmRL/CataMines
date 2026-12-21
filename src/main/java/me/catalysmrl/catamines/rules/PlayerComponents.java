package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.model.yaml.Ticks;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.utils.Attributes;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * Actions and conditions about players: health, hunger, experience, items, boss bars, game mode, movement, ...
 */
final class PlayerComponents {

    private static final String[] AMOUNT = { "amount", "a" };
    private static final String[] TEXT = { "m", "msg", "message", "text" };
    /** Boss bars with {@code while}, shown right now: player, mine and text. */
    private static final Set<String> LIVE_BARS = ConcurrentHashMap.newKeySet();
    private static final String[] ITEM = { "item", "i" };

    private PlayerComponents() {
    }

    static void register(RuleRegistry registry) {
        registerActions(registry);
        registerConditions(registry);
    }

    // ---- Actions ----

    private static void registerActions(RuleRegistry registry) {
        registry.registerAction(playerAction((ctx, target, args, player) -> {
            double max = maxHealth(player);
            double amount = args.has(AMOUNT) ? args.number(ctx, target, 0, AMOUNT) : max;
            if (!player.isDead())
                player.setHealth(Math.clamp(player.getHealth() + amount, 0, max));
        }, args -> {
            args.allowOnly(Set.of(AMOUNT));
            args.requireNumber(0, 10000, AMOUNT);
        }), "heal");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            int food = (int) (args.has(AMOUNT) ? args.number(ctx, target, 0, AMOUNT) : 20);
            player.setFoodLevel(Math.clamp(player.getFoodLevel() + food, 0, 20));
            double saturation = args.number(ctx, target, 0, "saturation", "s");
            if (saturation > 0)
                player.setSaturation((float) Math.min(player.getFoodLevel(), player.getSaturation() + saturation));
        }, args -> {
            args.allowOnly(Set.of("amount", "a", "saturation", "s"));
            args.requireNumber(0, 20, AMOUNT);
            args.requireNumber(0, 20, "saturation", "s");
        }), "feed");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            double amount = args.number(ctx, target, 1, AMOUNT);
            if (amount <= 0 || player.isDead())
                return;
            if (isTrue(args.raw("ignorearmor"))) // straight off the health, like /damage with a magic cause
                player.setHealth(Math.max(0, player.getHealth() - amount));
            else
                player.damage(amount);
        }, args -> {
            args.allowOnly(Set.of("amount", "a", "ignorearmor"));
            args.requireNumber(0, 10000, AMOUNT);
            requireBoolean(args, "ignorearmor");
        }), "damage", "hurt");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            long ticks = args.has("duration", "d") ? Ticks.parse(args.text(ctx, target, "duration", "d")).orElse(60)
                    : 60;
            player.setFireTicks((int) Math.min(Integer.MAX_VALUE, ticks));
        }, args -> {
            args.allowOnly(Set.of("duration", "d"));
            requireTime(args, "duration", "d");
        }), "ignite", "burn");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            player.setFireTicks(0);
        }, PlayerComponents::noArgs), "extinguish");

        // Experience: points (amount) and levels. At a place it drops orbs
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                int points = (int) Math.round(rolled(ctx, target, args, AMOUNT));
                int levels = (int) args.number(ctx, target, 0, "levels", "l");
                Player player = target.player();
                if (player == null) {
                    if (points > 0) {
                        Location at = target.location();
                        at.getWorld().spawn(at, ExperienceOrb.class, orb -> orb.setExperience(points));
                    }
                    return;
                }
                if (points > 0) {
                    player.giveExp(points, !"false".equalsIgnoreCase(args.raw("mending")));
                } else if (points < 0) {
                    int total = player.calculateTotalExperiencePoints();
                    player.setExperienceLevelAndProgress(Math.max(0, total + points));
                }
                if (levels != 0)
                    player.giveExpLevels(Math.max(levels, -player.getLevel()));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("amount", "a", "levels", "l", "mending"));
                if (!args.has(AMOUNT) && !args.has("levels", "l"))
                    throw new IllegalArgumentException("needs 'amount' (points) or 'levels'");
                requireRange(args, AMOUNT);
                args.requireNumber(-10000, 10000, "levels", "l");
                requireBoolean(args, "mending");
            }
        }, "xp", "exp", "experience");

        // A boss bar for a while, or while the player stays in the mine (while=mine) or near it (while=<blocks>).
        // Its text and progress are worked out again every second (update=<time>, at least 2 ticks); drain=true
        // empties it over its time.
        registry.registerAction(playerAction((ctx, target, args, player) -> {
            String stay = args.raw("while");
            // One bar per player, mine and text: entering again doesn't stack them
            String key = player.getUniqueId() + "|" + ctx.mine().name() + "|" + args.raw(TEXT);
            if (stay != null && LIVE_BARS.contains(key))
                return;
            RuleContext later = ctx.later();
            float progress = (float) Math.clamp(args.number(later, target, 1, "progress"), 0, 1);
            BossBar bar = BossBar.bossBar(Lang.get().parseResolved(args.message(later, target, TEXT), player),
                    progress, color(args.raw("color")), overlay(args.raw("style")));
            long ticks = args.has("duration", "d") ? Ticks.parse(args.text(ctx, target, "duration", "d")).orElse(100)
                    : stay != null ? Long.MAX_VALUE : 100;
            boolean drain = isTrue(args.raw("drain"));
            double distance = stay == null || stay.equalsIgnoreCase("mine") ? 0 : Double.parseDouble(stay);
            player.showBossBar(bar);
            if (stay != null)
                LIVE_BARS.add(key);
            long update = args.has("update") ? Math.max(2, Ticks.parse(args.raw("update")).orElse(20)) : 20;
            long[] age = { 0 };
            long[] sinceUpdate = { 0 };
            BukkitTask[] task = new BukkitTask[1];
            task[0] = Bukkit.getScheduler().runTaskTimer(CataMines.getInstance(), () -> {
                age[0] += 2;
                sinceUpdate[0] += 2;
                boolean gone = !player.isOnline() || age[0] >= ticks;
                if (!gone && stay != null && age[0] % 10 == 0) {
                    Location at = player.getLocation();
                    gone = distance == 0 ? !ctx.compiled().contains(at) : !ctx.compiled().isNear(at, distance);
                }
                if (gone) {
                    player.hideBossBar(bar);
                    LIVE_BARS.remove(key);
                    task[0].cancel();
                    return;
                }
                if (sinceUpdate[0] >= update) {
                    sinceUpdate[0] = 0;
                    bar.name(Lang.get().parseResolved(args.message(later, target, TEXT), player));
                    if (!drain)
                        bar.progress((float) Math.clamp(args.number(later, target, 1, "progress"), 0, 1));
                }
                if (drain)
                    bar.progress(Math.clamp(progress * (ticks - age[0]) / (float) ticks, 0, 1));
            }, 2, 2);
        }, args -> {
            args.allowOnly(Set.of("m", "msg", "message", "text", "color", "style", "duration", "d", "progress",
                    "drain", "while", "update"));
            args.require(TEXT);
            args.requireNumber(0, 1, "progress");
            requireTime(args, "duration", "d");
            requireTime(args, "update");
            if (args.has("update") && Ticks.parse(args.raw("update")).orElse(20) < 2)
                throw new IllegalArgumentException("'update' must be at least 2t (10 times a second)");
            requireBoolean(args, "drain");
            String stay = args.raw("while");
            if (stay != null && !stay.equalsIgnoreCase("mine")) {
                try {
                    double d = Double.parseDouble(stay);
                    if (d < 1 || d > 100)
                        throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("'while' must be mine (while the player is in the mine) or "
                            + "1 to 100 (blocks around the mine)");
                }
            }
            if (stay != null && isTrue(args.raw("drain")) && !args.has("duration", "d"))
                throw new IllegalArgumentException("'drain' needs a 'duration' to empty over");
            String color = args.raw("color");
            if (color != null && Arrays.stream(BossBar.Color.values()).noneMatch(c -> c.name().equalsIgnoreCase(color)))
                throw new IllegalArgumentException("'color' must be pink, blue, red, green, yellow, purple or white");
            String style = args.raw("style");
            if (style != null && !Set.of("progress", "notched_6", "notched_10", "notched_12", "notched_20")
                    .contains(style.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("'style' must be progress, notched_6, notched_10, notched_12 or "
                        + "notched_20");
        }), "bossbar");

        // A message to everyone online (and the console), once per target: use it with @trigger
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String text = args.message(ctx, target, TEXT);
                for (Player player : Bukkit.getOnlinePlayers())
                    player.sendMessage(Lang.get().parseResolved(text, player));
                Bukkit.getConsoleSender().sendMessage(Lang.get().parseResolved(text, null));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(TEXT));
                args.require(TEXT);
            }
        }, "broadcast", "bc");

        // Takes items from the inventory, if they have that many (else nothing)
        registry.registerAction(playerAction((ctx, target, args, player) -> {
            Wanted wanted = wanted(ctx, target, args);
            int amount = (int) Math.max(1, args.number(ctx, target, 1, AMOUNT));
            if (wanted != null && count(player.getInventory(), wanted) >= amount)
                take(player.getInventory(), wanted, amount);
        }, args -> validateItem(args, 100000)), "take", "takeitem");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            int amount = (int) args.number(ctx, target, 1, AMOUNT);
            if (amount > 0 && !player.getInventory().getItemInMainHand().getType().isAir())
                player.damageItemStack(EquipmentSlot.HAND, amount);
        }, args -> {
            args.allowOnly(Set.of(AMOUNT));
            args.requireNumber(1, 10000, AMOUNT);
        }), "damagetool", "tooldamage");

        registry.registerAction(playerAction((ctx, target, args, player) -> {
            player.closeInventory();
        }, args -> args.allowOnly(Set.of())), "closeinventory");
    }

    // ---- Conditions ----

    private static void registerConditions(RuleRegistry registry) {
        registry.registerCondition(playerCondition((ctx, target, args, player) ->
                anyOf(args.text(ctx, target, "m", "mode"), mode -> mode.equalsIgnoreCase(player.getGameMode().name())),
                args -> {
                    args.allowOnly(Set.of("m", "mode"));
                    args.require("m", "mode");
                    eachOf(args.raw("m", "mode"), mode -> Arrays.stream(GameMode.values())
                            .anyMatch(g -> g.name().equalsIgnoreCase(mode)), "isn't a game mode (survival, "
                            + "adventure, creative, spectator)");
                }), "gamemode");

        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isSneaking(), PlayerComponents::noArgs),
                "sneaking");

        // Digging a block of this mine right now (also in on-timer, to hurt players while they mine)
        registry.registerCondition(playerCondition((ctx, target, args, player) -> {
            Block block = CataMines.getInstance().getBlockHealth()
                    .digging(player);
            return block != null && ctx.compiled().contains(block.getLocation());
        }, PlayerComponents::noArgs), "mining", "digging");

        // on-interact (left click): how hard the clicked block is for this player, while they mine it
        registry.registerAction(playerAction((ctx, target, args, player) -> {
            if (!(ctx.event() instanceof PlayerInteractEvent event)
                    || !event.getAction().isLeftClick() || event.getClickedBlock() == null
                    || !event.getPlayer().equals(player))
                return;
            double hardness = args.number(ctx, target, 1, "h", "hardness");
            if (hardness > 0)
                CataMines.getInstance().getBlockHealth()
                        .overrideHardness(player, ctx.mine().name(), event.getClickedBlock(), hardness);
        }, args -> {
            args.allowOnly(Set.of("h", "hardness"));
            args.require("h", "hardness");
            args.requireNumber(0.01, 1000, "h", "hardness");
        }), "hardness");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isSprinting(), PlayerComponents::noArgs),
                "sprinting");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isFlying(), PlayerComponents::noArgs),
                "flying");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isSwimming(), PlayerComponents::noArgs),
                "swimming");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isGliding(), PlayerComponents::noArgs),
                "gliding");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isInWater(), PlayerComponents::noArgs),
                "inwater");
        registry.registerCondition(playerCondition((ctx, target, args, player) -> player.isOnGround(), PlayerComponents::noArgs),
                "onground");

        registry.registerCondition(range((ctx, target, player) -> player.getHealth(), 0, 10000), "health");
        registry.registerCondition(range((ctx, target, player) -> player.getFoodLevel(), 0, 20), "food", "hunger");
        registry.registerCondition(range((ctx, target, player) -> player.getLevel(), 0, 100000), "level", "xplevel");

        registry.registerCondition(playerCondition((ctx, target, args, player) -> {
            PotionEffectType type = potion(args.text(ctx, target, "effect", "e", "type"));
            PotionEffect effect = type == null ? null : player.getPotionEffect(type);
            return effect != null && effect.getAmplifier() + 1 >= args.number(ctx, target, 1, "level", "l");
        }, args -> {
            args.allowOnly(Set.of("effect", "e", "type", "level", "l"));
            args.require("effect", "e", "type");
            args.requireNumber(1, 255, "level", "l");
            String name = args.raw("effect", "e", "type");
            if (!placeholder(name) && potion(name) == null)
                throw new IllegalArgumentException("'" + name + "' isn't a potion effect, like speed or haste");
        }), "haseffect", "effect");

        registry.registerCondition(playerCondition((ctx, target, args, player) -> {
            Wanted wanted = wanted(ctx, target, args);
            return wanted != null && count(player.getInventory(), wanted) >= args.number(ctx, target, 1, AMOUNT);
        }, args -> validateItem(args, 100000)), "hasitem", "inventory");

        registry.registerCondition(playerCondition((ctx, target, args, player) -> {
            if (!Bukkit.getPluginManager().isPluginEnabled("Vault"))
                return false;
            double balance = VaultHook.balance(player);
            return balance >= args.number(ctx, target, Double.NEGATIVE_INFINITY, "min")
                    && balance <= args.number(ctx, target, Double.POSITIVE_INFINITY, "max");
        }, args -> {
            args.allowOnly(Set.of("min", "max"));
            requireMinOrMax(args, -1e15, 1e15);
            if (!Bukkit.getPluginManager().isPluginEnabled("Vault"))
                throw new IllegalArgumentException("needs the Vault plugin and an economy plugin");
        }), "money", "balance");
    }

    // ---- Helpers ----

    @FunctionalInterface
    private interface PlayerRun {
        void run(RuleContext ctx, RuleContext.Target target, Args args, Player player);
    }

    @FunctionalInterface
    private interface PlayerTest {
        boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args, Player player);
    }

    @FunctionalInterface
    private interface Validator {
        void validate(Args args);
    }

    @FunctionalInterface
    private interface PlayerNumber {
        double get(RuleContext ctx, RuleContext.@Nullable Target target, Player player);
    }

    /** An action for players; places are skipped. */
    private static RuleComponents.Action playerAction(PlayerRun run, Validator validator) {
        return new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() != null)
                    run.run(ctx, target, args, target.player());
            }

            @Override
            public void validate(Args args) {
                validator.validate(args);
            }
        };
    }

    /** A condition about the target's player (else the trigger's); false without a player. */
    private static RuleComponents.Condition playerCondition(PlayerTest test, Validator validator) {
        return new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Player player = player(ctx, target);
                return player != null && test.test(ctx, target, args, player);
            }

            @Override
            public void validate(Args args) {
                validator.validate(args);
            }
        };
    }

    /** {@code name{min=, max=}}: a number of the player within the range (both ends included). */
    private static RuleComponents.Condition range(PlayerNumber number, double lowest, double highest) {
        return playerCondition((ctx, target, args, player) -> {
            double value = number.get(ctx, target, player);
            return value >= args.number(ctx, target, Double.NEGATIVE_INFINITY, "min")
                    && value <= args.number(ctx, target, Double.POSITIVE_INFINITY, "max");
        }, args -> {
            args.allowOnly(Set.of("min", "max"));
            requireMinOrMax(args, lowest, highest);
        });
    }

    static void requireMinOrMax(Args args, double lowest, double highest) {
        if (!args.has("min") && !args.has("max"))
            throw new IllegalArgumentException("needs 'min', 'max' or both");
        args.requireNumber(lowest, highest, "min");
        args.requireNumber(lowest, highest, "max");
    }

    static @Nullable Player player(RuleContext ctx, RuleContext.@Nullable Target target) {
        return target != null && target.player() != null ? target.player() : ctx.player();
    }

    private static void noArgs(Args args) {
        args.allowOnly(Set.of());
    }

    /** Whether any of the comma-separated values matches. */
    static boolean anyOf(@Nullable String values, Predicate<String> matches) {
        if (values == null)
            return false;
        for (String value : values.split(","))
            if (matches.test(value.trim()))
                return true;
        return false;
    }

    /** @throws IllegalArgumentException if a comma-separated value (without placeholders) isn't valid */
    static void eachOf(String values, Predicate<String> valid, String problem) {
        if (placeholder(values))
            return;
        for (String value : values.split(",")) {
            if (!valid.test(value.trim()))
                throw new IllegalArgumentException("'" + value.trim() + "' " + problem);
        }
    }

    private static double maxHealth(Player player) {
        AttributeInstance max = Attributes.MAX_HEALTH == null ? null : player.getAttribute(Attributes.MAX_HEALTH);
        return max == null ? 20 : max.getValue();
    }

    /** {@code 5}, a range {@code 5-20} (random within), or math. */
    private static double rolled(RuleContext ctx, RuleContext.Target target, Args args, String... names) {
        double[] range = Args.range(args.text(ctx, target, names));
        if (range == null)
            return args.number(ctx, target, 0, names);
        return range[0] == range[1] ? range[0] : ThreadLocalRandom.current().nextDouble(range[0], range[1]);
    }

    private static void requireRange(Args args, String... names) {
        String value = args.raw(names);
        if (value == null || placeholder(value) || Args.range(value) != null)
            return;
        args.requireNumber(-1e9, 1e9, names); // math like 60 * 5
    }

    private static BossBar.Color color(@Nullable String name) {
        if (name != null)
            for (BossBar.Color color : BossBar.Color.values())
                if (color.name().equalsIgnoreCase(name))
                    return color;
        return BossBar.Color.WHITE;
    }

    private static BossBar.Overlay overlay(@Nullable String name) {
        if (name == null)
            return BossBar.Overlay.PROGRESS;
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "notched_6" -> BossBar.Overlay.NOTCHED_6;
            case "notched_10" -> BossBar.Overlay.NOTCHED_10;
            case "notched_12" -> BossBar.Overlay.NOTCHED_12;
            case "notched_20" -> BossBar.Overlay.NOTCHED_20;
            default -> BossBar.Overlay.PROGRESS;
        };
    }

    private static @Nullable PotionEffectType potion(@Nullable String name) {
        NamespacedKey key = name == null ? null : NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        return key == null ? null : Registry.EFFECT.get(key);
    }

    static boolean placeholder(String value) {
        return value.contains("<") || value.contains("%");
    }

    static boolean isTrue(@Nullable String value) {
        return "true".equalsIgnoreCase(value);
    }

    static void requireBoolean(Args args, String name) {
        String value = args.raw(name);
        if (value != null && !value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
            throw new IllegalArgumentException("'" + name + "' must be true or false");
    }

    static void requireTime(Args args, String... names) {
        String value = args.raw(names);
        if (value != null && !placeholder(value) && Ticks.parse(value).orElse(0) <= 0)
            throw new IllegalArgumentException("'" + names[0] + "' must be a time, like 200 (ticks), 10s, 1m or 1h");
    }

    // ---- Items in the inventory ----

    /** An item to look for: without {@code [...]} only its type counts, with it (or from the library) all of it. */
    private record Wanted(ItemStack item, boolean exact, @Nullable String hooked) {
        boolean matches(@Nullable ItemStack stack) {
            if (hooked != null) // another plugin's item: by its id
                return ItemHooks.matches(stack, hooked);
            return stack != null && (exact ? stack.isSimilar(item) : stack.getType() == item.getType());
        }
    }

    private static @Nullable Wanted wanted(RuleContext ctx, RuleContext.Target target, Args args) {
        String input = args.text(ctx, target, ITEM);
        try {
            ItemStack item = CataMines.getInstance().getItemLibrary().create(input);
            String raw = args.raw(ITEM);
            return new Wanted(item, raw.contains("[") || raw.trim().startsWith(ItemLibrary.PREFIX),
                    ItemHooks.hookOf(input) != null ? input : null);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The main inventory and the off hand, not the armor. */
    private static int count(PlayerInventory inventory, Wanted wanted) {
        int count = 0;
        for (ItemStack stack : inventory.getStorageContents())
            if (wanted.matches(stack))
                count += stack.getAmount();
        if (wanted.matches(inventory.getItemInOffHand()))
            count += inventory.getItemInOffHand().getAmount();
        return count;
    }

    private static void take(PlayerInventory inventory, Wanted wanted, int amount) {
        ItemStack[] contents = inventory.getStorageContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack stack = contents[i];
            if (!wanted.matches(stack))
                continue;
            int taken = Math.min(amount, stack.getAmount());
            amount -= taken;
            stack.setAmount(stack.getAmount() - taken);
            inventory.setItem(i, stack.getAmount() == 0 ? null : stack);
        }
        ItemStack off = inventory.getItemInOffHand();
        if (amount > 0 && wanted.matches(off)) {
            off.setAmount(off.getAmount() - Math.min(amount, off.getAmount()));
            inventory.setItemInOffHand(off.getAmount() == 0 ? null : off);
        }
    }

    private static void validateItem(Args args, int maxAmount) {
        args.allowOnly(new HashSet<>(List.of("item", "i", "amount", "a")));
        args.require(ITEM);
        args.requireNumber(1, maxAmount, AMOUNT);
        String item = args.raw(ITEM);
        if (!placeholder(item))
            CataMines.getInstance().getItemLibrary().create(item); // throws IllegalArgumentException for bad items
    }
}
