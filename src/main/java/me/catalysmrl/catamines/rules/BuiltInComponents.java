package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.utils.message.Messages;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** The components CataMines ships with. See the table in {@code docs/mine-format.md}. */
public final class BuiltInComponents {

    private static final String[] TEXT = { "m", "msg", "message", "text" };
    private static final String[] COMMAND = { "c", "cmd", "command" };
    private static final String[] ITEM = { "item", "i" };
    private static final String[] AMOUNT = { "amount", "a" };

    private BuiltInComponents() {
    }

    public static void register(RuleRegistry registry) {
        // ---- Actions ----
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (target.player() != null)
                    target.player().sendMessage(Messages.colorize(args.text(ctx, target, TEXT)));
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
                    target.player().sendActionBar(LegacyComponentSerializer.legacySection()
                            .deserialize(Messages.colorize(args.text(ctx, target, TEXT))));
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
                ItemStack item = item(ctx, target, args);
                player.getInventory().addItem(item).values()
                        .forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
            }

            @Override
            public void validate(Args args) {
                validateItem(args);
            }
        }, "give");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                // Drops where the event happened (the broken block), not at the target
                Location at = ctx.location().clone().add(0.5, 0.5, 0.5);
                at.getWorld().dropItemNaturally(at, item(ctx, target, args));
            }

            @Override
            public void validate(Args args) {
                validateItem(args);
            }
        }, "drop");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                if (ctx.breakEvent() != null)
                    ctx.breakEvent().setDropItems(false);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "canceldrops");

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
    }

    private static ItemStack item(RuleContext ctx, RuleContext.Target target, Args args) {
        ItemStack item = Bukkit.getItemFactory().createItemStack(args.text(ctx, target, ITEM));
        item.setAmount((int) Math.max(1, args.number(ctx, target, 1, AMOUNT)));
        return item;
    }

    private static void validateItem(Args args) {
        args.allowOnly(Set.of("item", "i", "amount", "a"));
        args.require(ITEM);
        args.requireNumber(1, 6400, AMOUNT);
        String item = args.raw(ITEM);
        if (!item.contains("<") && !item.contains("%"))
            Bukkit.getItemFactory().createItemStack(item); // throws IllegalArgumentException for bad items
    }
}
