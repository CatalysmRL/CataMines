package me.catalysmrl.catamines.rules;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.items.DropEffects;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.reset.ActionBars;
import me.catalysmrl.catamines.reset.BlockHealth;
import me.catalysmrl.catamines.skript.SkriptFunctions;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.utils.ItemDrops;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** The components CataMines ships with. See the table in {@code docs/mine-format.md}. */
public final class BuiltInComponents {

    private static final String[] TEXT = { "m", "msg", "message", "text" };
    private static final String[] COMMAND = { "c", "cmd", "command" };
    private static final String[] ITEM = { "item", "i" };
    private static final String[] AMOUNT = { "amount", "a" };
    /** {@code drop} and {@code give}: a table of drop-tables.yml instead of an item, rolled {@code amount} times. */
    private static final String TABLE = "table";
    /** How deep {@code on-drop} rules of table items may drop from tables again. */
    private static final int MAX_TABLE_DEPTH = 4;
    private static final ThreadLocal<int[]> TABLE_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private BuiltInComponents() {
    }

    public static void register(RuleRegistry registry) {
        // ---- Actions ----
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() != null)
                    target.player().sendMessage(Lang.get().parseResolved(args.message(ctx, target, TEXT),
                            target.player()));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(TEXT));
                args.require(TEXT);
            }
        }, "message", "msg");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() != null)
                    ActionBars.send(target.player(), Lang.get().parseResolved(args.message(ctx, target, TEXT),
                            target.player()));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(TEXT));
                args.require(TEXT);
            }
        }, "actionbar");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() == null)
                    return;
                String title = args.message(ctx, target, "t", "title");
                String subtitle = args.message(ctx, target, "s", "subtitle");
                Title.Times times = Title.Times.times(
                        ticks(args.number(ctx, target, 10, "in", "fadein")),
                        ticks(args.number(ctx, target, 40, "stay")),
                        ticks(args.number(ctx, target, 10, "out", "fadeout")));
                target.player().showTitle(Title.title(
                        Lang.get().parseResolved(title == null ? "" : title, target.player()),
                        Lang.get().parseResolved(subtitle == null ? "" : subtitle, target.player()), times));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("t", "title", "s", "subtitle", "in", "fadein", "stay", "out", "fadeout"));
                if (!args.has("t", "title") && !args.has("s", "subtitle"))
                    throw new IllegalArgumentException("needs 't' (title) or 's' (subtitle)");
                args.requireNumber(0, 72000, "in", "fadein");
                args.requireNumber(0, 72000, "stay");
                args.requireNumber(0, 72000, "out", "fadeout");
            }
        }, "title");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                // String sound ids also work for resource pack sounds, unlike the Sound enum
                String sound = args.text(ctx, target, "s", "sound");
                float volume = (float) args.number(ctx, target, 1, "v", "volume");
                float pitch = (float) args.number(ctx, target, 1, "p", "pitch");
                if (target.player() != null)
                    target.player().playSound(target.player().getLocation(), sound, volume, pitch);
                else // a place (@origin, @ring, ...): everyone near it hears it
                    target.location().getWorld().playSound(target.location(), sound, volume, pitch);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("s", "sound", "v", "volume", "p", "pitch"));
                args.require("s", "sound");
                args.requireNumber(0, 100, "v", "volume");
                args.requireNumber(0.5, 2, "p", "pitch");
                String sound = args.raw("s", "sound");
                if (!sound.contains("<") && !sound.contains("%") && !sound.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+"))
                    throw new IllegalArgumentException("'" + sound + "' isn't a sound id like block.note_block.pling");
            }
        }, "sound");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String command = args.text(ctx, target, COMMAND);
                if (command.startsWith("/"))
                    command = command.substring(1);
                boolean asPlayer = "player".equalsIgnoreCase(args.raw("as"));
                CommandSender sender = asPlayer ? target.player() : Bukkit.getConsoleSender();
                if (sender != null)
                    Bukkit.dispatchCommand(sender, command);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("c", "cmd", "command", "as"));
                args.require(COMMAND);
                String as = args.raw("as");
                if (as != null && !as.equalsIgnoreCase("console") && !as.equalsIgnoreCase("player"))
                    throw new IllegalArgumentException("'as' must be console or player");
            }
        }, "command", "cmd");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target.player();
                if (player == null)
                    return;
                if (args.has(TABLE)) {
                    List<CompiledDrops.Rolled> rolled = rollTable(ctx, target, args);
                    for (CompiledDrops.Rolled drop : rolled)
                        drop.stacks().forEach(stack -> giveItem(player, stack.clone()));
                    onDrop(ctx, rolled);
                    return;
                }
                ItemStack item = item(ctx, target, args);
                if (item != null)
                    giveItem(player, item);
            }

            @Override
            public void validate(Args args) {
                validateItem(args);
            }
        }, "give");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                // For players: where the event happened (the broken block), or with at=player at their feet. For
                // places (@randomInMine, @ring, ...): there.
                Location at = target.player() == null ? target.location()
                        : "player".equalsIgnoreCase(args.raw("at")) ? target.player().getLocation().add(0, 0.5, 0)
                        : EffectComponents.origin(ctx);
                DropEffects effects = CataMines.getInstance().getDropEffects();
                Drops.Effects own = new Drops.Effects(effect(args.raw("glow")), effect(args.raw("beam")),
                        effect(args.raw("name")), "pillar".equalsIgnoreCase(args.raw("beam-style")));
                Duration ownerTime = ownerTime(args.raw("owner"));
                Player owner = target.player() != null ? target.player() : ctx.player();
                if (args.has(TABLE)) {
                    // Each item keeps what the table gives it; the action's effects and owner fill in the rest
                    List<CompiledDrops.Rolled> rolled = rollTable(ctx, target, args);
                    for (CompiledDrops.Rolled drop : rolled) {
                        Drops.Item source = drop.item().source();
                        Drops.Effects item = source.effects() == null ? Drops.Effects.NONE : source.effects();
                        Drops.Effects merged = new Drops.Effects(item.glow() != null ? item.glow() : own.glow(),
                                item.beam() != null ? item.beam() : own.beam(),
                                item.name() != null ? item.name() : own.name(),
                                item.beam() != null ? item.pillar() : own.pillar());
                        Duration time = source.owner() != null ? source.owner() : ownerTime;
                        for (ItemStack stack : drop.stacks()) {
                            Item dropped = ItemDrops.drop(at, stack.clone());
                            effects.apply(dropped, merged, text -> ctx.resolveText(text, target));
                            if (owner != null)
                                effects.own(dropped, owner.getUniqueId(), time);
                        }
                    }
                    onDrop(ctx, rolled);
                    return;
                }
                ItemStack item = item(ctx, target, args);
                if (item == null)
                    return;
                Item dropped = ItemDrops.drop(at, item);
                effects.apply(dropped, own, text -> ctx.resolveText(text, target));
                if (owner != null)
                    effects.own(dropped, owner.getUniqueId(), ownerTime);
            }

            @Override
            public void validate(Args args) {
                validateItem(args, "at", "glow", "beam", "beam-style", "name", "owner");
                String style = args.raw("beam-style");
                if (style != null && !style.equalsIgnoreCase("pillar") && !style.equalsIgnoreCase("particles"))
                    throw new IllegalArgumentException("beam-style must be particles or pillar, not '" + style + "'");
                for (String color : List.of("glow", "beam")) {
                    String value = args.raw(color);
                    if (value != null && !value.equalsIgnoreCase("false") && !Drops.Effects.isColor(value))
                        throw new IllegalArgumentException(color
                                + " must be true, false, a color like gold or #rrggbb, not '" + value + "'");
                }
                String owner = args.raw("owner");
                if (owner != null && !owner.equalsIgnoreCase("false") && ownerTime(owner) == null)
                    throw new IllegalArgumentException("owner must be true, false or a time like 30s, not '" + owner + "'");
                String at = args.raw("at");
                if (at != null && !at.equalsIgnoreCase("origin") && !at.equalsIgnoreCase("player"))
                    throw new IllegalArgumentException("at must be origin or player, not '" + at + "'");
            }
        }, "drop");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (ctx.event() instanceof BlockBreakEvent breakEvent)
                    RuleDispatcher.cancelDrops(breakEvent);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "canceldrops");

        // on-break, on-place and on-interact: the block isn't broken, placed or used. Rules run after protection
        // plugins decided
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (ctx.event() instanceof Cancellable cancellable)
                    cancellable.setCancelled(true);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "cancel", "cancelevent");

        registry.registerAction(new RuleComponents.Action() {
            private boolean warned;

            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() == null || !vault())
                    return;
                double[] range = Args.range(args.text(ctx, target, AMOUNT));
                if (range == null) { // math, like <var.mine.jackpot> * 0.1
                    Double math = Args.math(args.raw(AMOUNT), ctx, target);
                    if (math == null)
                        return;
                    range = new double[] { math, math };
                }
                double amount = range[0] + ThreadLocalRandom.current().nextDouble() * (range[1] - range[0]);
                amount = Math.round(amount * 100) / 100.0;
                if (amount != 0 && !VaultHook.pay(target.player(), amount) && !VaultHook.hasEconomy() && !warned) {
                    warned = true;
                    CataMines.getInstance().getLogger().warning("money: Vault has no economy plugin (like "
                            + "EssentialsX) to pay with");
                }
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(AMOUNT));
                args.require(AMOUNT);
                if (!vault())
                    throw new IllegalArgumentException("needs the Vault plugin and an economy plugin");
                String amount = args.raw(AMOUNT);
                if (Args.range(amount) == null && !isMath(amount))
                    throw new IllegalArgumentException("'amount' must be a number like 10 or 2.5, a range like "
                            + "5-20, math like <var.mine.jackpot> * 0.1, or negative to take money, got '" + amount + "'");
            }
        }, "money");

        registry.registerAction(new RuleComponents.Action() {
            private final Set<String> warned = new HashSet<>();

            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (!CompatibilityProvider.isSkriptEnabled())
                    return;
                String function = args.text(ctx, target, "f", "function");
                String extra = args.text(ctx, target, "args");
                List<String> values = extra == null || extra.isBlank() ? List.of()
                        : Arrays.stream(extra.split(",")).map(String::trim).toList();
                if (!SkriptFunctions.call(function, target.player(),
                        ctx.mine().name(), values) && warned.add(function))
                    CataMines.getInstance().getLogger().warning("skript: there's no Skript function '" + function
                            + "' (used by mine " + ctx.mine().name() + ")");
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("f", "function", "args"));
                args.require("f", "function");
                if (!CompatibilityProvider.isSkriptEnabled())
                    throw new IllegalArgumentException("needs the Skript plugin (2.15 or newer)");
                String function = args.raw("f", "function");
                if (!function.contains("<") && !function.matches("[\\p{L}\\p{N}_]+"))
                    throw new IllegalArgumentException("'" + function + "' isn't a function name");
            }
        }, "skript");

        VariableComponents.register(registry);
        RuleCallAction calls = new RuleCallAction();
        registry.registerAction(calls, "rule", "call");
        registry.registerAction(new RandomRuleAction(calls), "random");
        registry.registerAction(new DelayAction(), LineParser.DELAY, "wait");
        EffectComponents.register(registry);
        PlayerComponents.register(registry);
        WorldComponents.register(registry);
        Freezing.register(registry);
        Popups.register(registry);

        // ---- Targeters ----
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                return List.of(ctx.triggerTarget());
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "trigger");

        // on-kill and on-death: the player who killed
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                String id = ctx.extra().get(RuleDispatcher.KILLER);
                Player killer = id == null ? null : Bukkit.getPlayer(UUID.fromString(id));
                return killer == null ? List.of() : List.of(new RuleContext.Target(killer, killer.getLocation()));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "killer");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<RuleContext.Target> targets = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (ctx.compiled().contains(player.getLocation()))
                        targets.add(new RuleContext.Target(player, player.getLocation()));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "playersinmine");

        // Players mining a block of this mine right now, wherever they stand
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<RuleContext.Target> targets = new ArrayList<>();
                BlockHealth health = CataMines.getInstance()
                        .getBlockHealth();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    Block block = health.digging(player);
                    if (block != null && ctx.compiled().contains(block.getLocation()))
                        targets.add(new RuleContext.Target(player, player.getLocation()));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "playersmining", "miners");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                double distance = args.number(ctx, null, 10, "d", "distance");
                List<RuleContext.Target> targets = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (ctx.compiled().isNear(player.getLocation(), distance))
                        targets.add(new RuleContext.Target(player, player.getLocation()));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("d", "distance"));
                args.requireNumber(0, 1000, "d", "distance");
            }
        }, "playersnearmine", "pnm");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                double radius = args.number(ctx, null, 10, "r", "radius");
                List<RuleContext.Target> targets = new ArrayList<>();
                for (Player player : ctx.location().getWorld().getPlayers()) {
                    if (player.getLocation().distanceSquared(ctx.location()) <= radius * radius)
                        targets.add(new RuleContext.Target(player, player.getLocation()));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("r", "radius"));
                args.requireNumber(0, 1000, "r", "radius");
            }
        }, "playersinradius", "pir");

        // ---- Conditions ----
        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target != null && target.player() != null ? target.player() : ctx.player();
                return player != null && player.hasPermission(args.text(ctx, target, "p", "perm", "permission"));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("p", "perm", "permission"));
                args.require("p", "perm", "permission");
            }
        }, "permission", "perm");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                return ThreadLocalRandom.current().nextDouble() * 100 < args.number(ctx, target, 0, "c", "chance");
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("c", "chance"));
                args.require("c", "chance");
                args.requireNumber(0, 100, "c", "chance");
            }
        }, "chance");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                String cause = ctx.extra().get("reset.cause");
                if (cause == null)
                    return false;
                for (String wanted : args.text(ctx, target, "c", "cause").split(","))
                    if (wanted.trim().equalsIgnoreCase(cause))
                        return true;
                return false;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("c", "cause"));
                args.require("c", "cause");
                for (String cause : args.raw("c", "cause").split(",")) {
                    String name = cause.trim().toUpperCase(Locale.ROOT);
                    if (Arrays.stream(ResetCause.values())
                            .noneMatch(c -> c.name().equals(name)))
                        throw new IllegalArgumentException("'" + cause.trim() + "' isn't a reset cause (timer, "
                                + "remaining, command, plugin, rule)");
                }
            }
        }, "resetcause", "cause");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = player(ctx, target);
                Enchantment enchantment = enchantment(args.text(ctx, target, "e", "enchant", "enchantment"));
                if (player == null || enchantment == null)
                    return false;
                int level = player.getInventory().getItemInMainHand().getEnchantmentLevel(enchantment);
                return level > 0 && level >= args.number(ctx, target, 1, "min")
                        && level <= args.number(ctx, target, Integer.MAX_VALUE, "max");
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("e", "enchant", "enchantment", "min", "max"));
                args.require("e", "enchant", "enchantment");
                args.requireNumber(1, 255, "min");
                args.requireNumber(1, 255, "max");
                String name = args.raw("e", "enchant", "enchantment");
                if (!hasPlaceholder(name) && enchantment(name) == null)
                    throw new IllegalArgumentException("unknown enchantment '" + name + "'");
            }
        }, "enchant", "enchantment");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = player(ctx, target);
                if (player == null)
                    return false;
                Material held = player.getInventory().getItemInMainHand().getType();
                String tier = args.text(ctx, target, "tier");
                if (tier != null && tierOf(held) < TIERS.getOrDefault(tier.trim().toLowerCase(Locale.ROOT), 0))
                    return false;
                String types = args.text(ctx, target, "t", "type");
                if (types == null)
                    return true;
                for (String type : types.split(",")) {
                    Predicate<Material> matcher = toolMatcher(type.trim());
                    if (matcher != null && matcher.test(held))
                        return true;
                }
                return false;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("t", "type", "tier"));
                if (!args.has("t", "type") && !args.has("tier"))
                    throw new IllegalArgumentException("needs 'type', 'tier' or both");
                String tier = args.raw("tier");
                if (tier != null && !hasPlaceholder(tier) && !TIERS.containsKey(tier.trim().toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("'tier' must be " + String.join(", ", TIERS.keySet()));
                String types = args.raw("t", "type");
                if (types == null || hasPlaceholder(types))
                    return;
                for (String type : types.split(",")) {
                    if (toolMatcher(type.trim()) == null)
                        throw new IllegalArgumentException("'" + type.trim() + "' isn't a tool type (" + String.join(", ",
                                TOOL_TAGS.keySet()) + ", hand), an item id like shears or an item tag like #minecraft:pickaxes");
                }
            }
        }, "tool");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = player(ctx, target);
                if (player == null)
                    return false;
                String input = args.text(ctx, target, ITEM);
                if (ItemHooks.hookOf(input) != null) {
                    // Another plugin's item: by its id, whatever its damage or name
                    PlayerInventory inventory = player.getInventory();
                    String hand = args.raw("hand");
                    boolean main = !"off".equalsIgnoreCase(hand)
                            && ItemHooks.matches(inventory.getItemInMainHand(), input);
                    boolean off = ("off".equalsIgnoreCase(hand) || "any".equalsIgnoreCase(hand))
                            && ItemHooks.matches(inventory.getItemInOffHand(), input);
                    return main || off;
                }
                // Library items are cached by the library itself and may change with /cm item save
                ItemStack wanted = input.trim().startsWith(ItemLibrary.PREFIX) ? parseItem(input)
                        : itemCache.computeIfAbsent(input, BuiltInComponents::parseItem);
                if (wanted == null)
                    return false;
                // "diamond_pickaxe" matches any diamond pickaxe; with components or from the library it must match
                // exactly
                boolean exact = args.raw(ITEM).contains("[") || args.raw(ITEM).trim().startsWith(ItemLibrary.PREFIX);
                String hand = args.raw("hand");
                PlayerInventory inventory = player.getInventory();
                boolean main = !"off".equalsIgnoreCase(hand) && matches(inventory.getItemInMainHand(), wanted, exact);
                boolean off = ("off".equalsIgnoreCase(hand) || "any".equalsIgnoreCase(hand))
                        && matches(inventory.getItemInOffHand(), wanted, exact);
                return main || off;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("item", "i", "hand"));
                args.require(ITEM);
                String hand = args.raw("hand");
                if (hand != null && !Set.of("main", "off", "any").contains(hand.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("'hand' must be main, off or any");
                String item = args.raw(ITEM);
                if (!hasPlaceholder(item))
                    CataMines.getInstance().getItemLibrary().create(item); // throws IllegalArgumentException for bad items
            }
        }, "holding");
    }

    /** {@code tool{type=...}} shorthands. */
    private static final Map<String, Tag<Material>> TOOL_TAGS = new LinkedHashMap<>();

    static {
        TOOL_TAGS.put("pickaxe", Tag.ITEMS_PICKAXES);
        TOOL_TAGS.put("axe", Tag.ITEMS_AXES);
        TOOL_TAGS.put("shovel", Tag.ITEMS_SHOVELS);
        TOOL_TAGS.put("hoe", Tag.ITEMS_HOES);
        TOOL_TAGS.put("sword", Tag.ITEMS_SWORDS);
    }

    /** {@code tool{tier=...}}: how good a tool's material is. Gold mines like wood. */
    private static final Map<String, Integer> TIERS = new LinkedHashMap<>();

    static {
        TIERS.put("wood", 1);
        TIERS.put("gold", 1);
        TIERS.put("stone", 2);
        TIERS.put("copper", 3);
        TIERS.put("iron", 4);
        TIERS.put("diamond", 5);
        TIERS.put("netherite", 6);
    }

    /** The tier of a tool by its name (diamond_pickaxe), 0 for anything else (no tool, the hand). */
    private static int tierOf(Material material) {
        String name = material.name();
        int split = name.indexOf('_');
        if (split < 0 || !List.of("PICKAXE", "AXE", "SHOVEL", "HOE", "SWORD").contains(name.substring(split + 1)))
            return 0; // not a tool, like iron_ingot
        String prefix = name.substring(0, split).toLowerCase(Locale.ROOT);
        return TIERS.getOrDefault(switch (prefix) {
            case "wooden" -> "wood";
            case "golden" -> "gold";
            default -> prefix;
        }, 0);
    }

    /** Parsed {@code holding{item=...}} items. Main thread only. */
    private static final Map<String, @Nullable ItemStack> itemCache = new HashMap<>();

    private static @Nullable Player player(RuleContext ctx, RuleContext.@Nullable Target target) {
        return target != null && target.player() != null ? target.player() : ctx.player();
    }

    private static boolean hasPlaceholder(String value) {
        return value.contains("<") || value.contains("%");
    }

    private static @Nullable Enchantment enchantment(@Nullable String name) {
        if (name == null)
            return null;
        NamespacedKey key = NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        return key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(key);
    }

    /** {@code pickaxe}, {@code hand}, an item id ({@code shears}) or an item tag ({@code #minecraft:pickaxes}). */
    private static @Nullable Predicate<Material> toolMatcher(String type) {
        String lower = type.toLowerCase(Locale.ROOT);
        Tag<Material> shorthand = TOOL_TAGS.get(lower);
        if (shorthand != null)
            return shorthand::isTagged;
        if (lower.equals("hand"))
            return Material::isAir;
        if (lower.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(lower.substring(1));
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
            return tag == null ? null : tag::isTagged;
        }
        Material material = Material.matchMaterial(lower);
        return material == null || !material.isItem() ? null : material::equals;
    }

    private static @Nullable ItemStack parseItem(String item) {
        try {
            return CataMines.getInstance().getItemLibrary().create(item);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean matches(ItemStack held, ItemStack wanted, boolean exact) {
        return exact ? held.isSimilar(wanted) : held.getType() == wanted.getType();
    }

    private static boolean vault() {
        return Bukkit.getPluginManager().isPluginEnabled("Vault");
    }

    private static Duration ticks(double ticks) {
        return Duration.ofMillis((long) (ticks * 50));
    }

    /** Whether {@code value} is math (or a placeholder), not a comparison. */
    private static boolean isMath(String value) {
        try {
            return !Expression.parse(value).isCondition();
        } catch (Expression.ExpressionException e) {
            return false;
        }
    }

    /** A {@code glow}, {@code beam} or {@code name} argument: null for none or false, else as written. */
    private static @Nullable String effect(@Nullable String value) {
        return value == null || value.equalsIgnoreCase("false") ? null
                : value.equalsIgnoreCase("true") ? Drops.Effects.AUTO : value;
    }

    /** {@code owner=true} (until it's gone) or a time; null for none or something else. */
    private static @Nullable Duration ownerTime(@Nullable String value) {
        if (value == null || value.equalsIgnoreCase("false"))
            return null;
        if (value.equalsIgnoreCase("true"))
            return Drops.Item.OWNER_FOREVER;
        return Durations.parse(value).filter(d -> !d.isNegative() && !d.isZero())
                .orElse(null);
    }

    /** Into the inventory; what doesn't fit drops at their feet. */
    private static void giveItem(Player player, ItemStack item) {
        if (player.isDead()) { // on-death: their inventory is emptied after this
            ItemDrops.drop(player.getLocation().add(0, 0.5, 0), item);
            return;
        }
        player.getInventory().addItem(item).values()
                .forEach(leftover -> ItemDrops.drop(player.getLocation().add(0, 0.5, 0), leftover));
    }

    /**
     * Rolls the action's table {@code amount} times, like block drops roll it (Fortune of the player's tool,
     * conditions, pity). Nothing if the table is gone since (after a reload).
     */
    private static List<CompiledDrops.Rolled> rollTable(RuleContext ctx, RuleContext.Target target, Args args) {
        CompiledDrops table;
        try {
            table = RuleTables.get(args.text(ctx, target, TABLE).trim());
        } catch (IllegalArgumentException e) {
            CataMines.getInstance().getLogger().warning("Mine " + ctx.mine().name() + ": " + e.getMessage());
            return List.of();
        }
        Player player = target.player() != null ? target.player() : ctx.player();
        int fortune = player == null ? 0
                : player.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.FORTUNE);
        int times = args.amount(ctx, target, ThreadLocalRandom.current(), AMOUNT);
        List<CompiledDrops.Rolled> rolled = new ArrayList<>();
        for (int i = 0; i < times; i++)
            rolled.addAll(table.roll(ctx, fortune, ThreadLocalRandom.current()));
        return rolled;
    }

    /** The {@code on-drop} rules of table items that dropped, like for block drops. */
    private static void onDrop(RuleContext ctx, List<CompiledDrops.Rolled> rolled) {
        // An on-drop rule that drops from a table again (maybe the same one) stops after a few rounds
        if (TABLE_DEPTH.get()[0] >= MAX_TABLE_DEPTH)
            return;
        TABLE_DEPTH.get()[0]++;
        try {
            for (CompiledDrops.Rolled drop : rolled) {
                if (!drop.item().rules().isEmpty())
                    RuleEvaluator.run(drop.item().rules(), ctx.withExtra(Map.of(
                            "drop.item", drop.item().source().item(),
                            "drop.amount", String.valueOf(drop.amount()),
                            "drop.tries", String.valueOf(Math.max(1, drop.tries())))));
            }
        } finally {
            TABLE_DEPTH.get()[0]--;
        }
    }

    /** The action's item with its amount, or null if a range like {@code 0-2} rolled 0. */
    private static @Nullable ItemStack item(RuleContext ctx, RuleContext.Target target, Args args) {
        int amount = args.amount(ctx, target, ThreadLocalRandom.current(), AMOUNT);
        if (amount == 0)
            return null;
        ItemStack item = CataMines.getInstance().getItemLibrary().create(args.text(ctx, target, ITEM));
        item.setAmount(amount);
        return item;
    }

    private static void validateItem(Args args, String... extra) {
        Set<String> allowed = new HashSet<>(Set.of("item", "i", "amount", "a", TABLE));
        allowed.addAll(List.of(extra));
        args.allowOnly(allowed);
        if (args.has(TABLE) == args.has(ITEM))
            throw new IllegalArgumentException("needs 'item' or 'table' (one of them)");
        args.requireAmount(6400, AMOUNT);
        if (args.has(TABLE)) {
            String table = args.raw(TABLE);
            if (!table.contains("<") && !table.contains("%"))
                RuleTables.get(table.trim()); // throws IllegalArgumentException for missing or broken tables
            return;
        }
        String item = args.raw(ITEM);
        if (!item.contains("<") && !item.contains("%"))
            CataMines.getInstance().getItemLibrary().create(item); // throws IllegalArgumentException for bad items
    }
}
