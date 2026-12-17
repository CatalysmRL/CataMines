package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.Ticks;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code freeze}: the frost of powder snow (the frozen screen, shivering, freeze damage when fully frozen), from a
 * rule. While rules keep freezing a player the frost stays; {@link #HOLD_TICKS} after the last time it thaws like
 * vanilla frost. {@code slow} makes them slower the more frozen they are (100: they can't move when fully frozen),
 * {@code damage} hurts them each time once they are fully frozen ("froze to death"), {@code ramp} more each time they
 * stay fully frozen. Both can be a percent of their max health.
 * <p>
 * {@code frozen}: how frozen a player is, in percent. Main thread only.
 */
public final class Freezing {

    /** How long the frost stays after the last {@code freeze} before it starts to thaw. */
    private static final int HOLD_TICKS = 40;
    private static final @Nullable Attribute SPEED = find("movement_speed", "generic.movement_speed");
    private static final @Nullable Attribute JUMP = find("jump_strength", "generic.jump_strength");

    /** A player some rule froze: when it last did, how much slower full frost makes them (0 to 1), and how often they
     * were hurt since they are fully frozen. */
    private record Frost(int lastTick, double slow, int hits) {
    }

    private static final Map<UUID, Frost> FROZEN = new HashMap<>();
    private static @Nullable NamespacedKey key;
    private static @Nullable BukkitTask task;

    private Freezing() {
    }

    static void register(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target.player();
                if (player == null || player.isDead())
                    return;
                int amount = amount(ctx, target, args);
                double slow = Math.clamp(args.number(ctx, target, 0, "slow"), 0, 100) / 100;
                start();
                int max = player.getMaxFreezeTicks();
                player.lockFreezeTicks(true);
                player.setFreezeTicks(Math.clamp(player.getFreezeTicks() + amount, 0, max));
                boolean full = player.getFreezeTicks() >= max;
                Frost before = FROZEN.get(player.getUniqueId());
                int hits = !full ? 0 : before == null ? 0 : before.hits();
                double damage = full ? health(ctx, target, args, player, "damage") : 0;
                if (damage > 0) {
                    damage += hits * health(ctx, target, args, player, "ramp");
                    hits++;
                }
                FROZEN.put(player.getUniqueId(), new Frost(Bukkit.getCurrentTick(), slow, hits));
                slowDown(player, slow);
                if (damage > 0)
                    player.damage(damage, DamageSource.builder(DamageType.FREEZE).build());
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("amount", "a", "slow", "damage", "ramp"));
                String amount = args.raw("amount", "a");
                if (amount != null && !amount.contains("<") && !amount.contains("%")
                        && !amount.trim().matches("-?\\d+(\\.\\d+)?") && Ticks.parse(amount).orElse(0) <= 0)
                    throw new IllegalArgumentException("'amount' must be a time like 1s, or ticks like 20 (negative "
                            + "to thaw)");
                args.requireNumber(0, 100, "slow");
                requireHealth(args, "damage");
                requireHealth(args, "ramp");
            }
        }, "freeze", "frost");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Player player = target != null && target.player() != null ? target.player() : ctx.player();
                if (player == null)
                    return false;
                double percent = 100.0 * player.getFreezeTicks() / Math.max(1, player.getMaxFreezeTicks());
                return percent >= args.number(ctx, target, 100, "min", "m");
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("min", "m"));
                args.requireNumber(0, 100, "min", "m");
            }
        }, "frozen", "freezing");
    }

    /** {@code damage} or {@code ramp}: hearts times two like {@code 4}, or {@code 10%} of their max health. */
    private static double health(RuleContext ctx, RuleContext.Target target, Args args, Player player, String name) {
        String text = args.text(ctx, target, name);
        if (text == null)
            return 0;
        text = text.trim();
        if (!text.endsWith("%"))
            return Math.max(0, args.number(ctx, target, 0, name));
        try {
            double percent = Double.parseDouble(text.substring(0, text.length() - 1).trim());
            AttributeInstance max = me.catalysmrl.catamines.utils.Attributes.MAX_HEALTH == null ? null
                    : player.getAttribute(me.catalysmrl.catamines.utils.Attributes.MAX_HEALTH);
            return Math.max(0, percent / 100 * (max == null ? 20 : max.getValue()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void requireHealth(Args args, String name) {
        String value = args.raw(name);
        if (value == null || value.contains("<"))
            return;
        if (!value.trim().matches("\\d+(\\.\\d+)?%?"))
            throw new IllegalArgumentException("'" + name + "' must be damage like 4, or a percent of their max "
                    + "health like 10%");
    }

    /** {@code amount}: ticks (20 = a second), or a time like {@code 1s}; negative thaws. Default a second. */
    private static int amount(RuleContext ctx, RuleContext.Target target, Args args) {
        String text = args.text(ctx, target, "amount", "a");
        if (text == null)
            return 20;
        text = text.trim();
        boolean thaw = text.startsWith("-");
        long ticks = Ticks.parse(thaw ? text.substring(1) : text).orElse(-1);
        if (ticks < 0)
            return (int) Math.round(args.number(ctx, target, 20, "amount", "a"));
        return (int) (thaw ? -ticks : ticks);
    }

    /** Slower the more frozen they are: {@code slow} of their speed (and jump) gone when fully frozen. */
    private static void slowDown(Player player, double slow) {
        double frozen = (double) player.getFreezeTicks() / Math.max(1, player.getMaxFreezeTicks());
        modify(player, SPEED, -slow * frozen);
        modify(player, JUMP, -slow * frozen);
    }

    private static void modify(Player player, @Nullable Attribute attribute, double amount) {
        AttributeInstance instance = attribute == null ? null : player.getAttribute(attribute);
        if (instance == null)
            return;
        instance.removeModifier(key());
        if (amount < 0)
            instance.addTransientModifier(new AttributeModifier(key(), amount,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private static NamespacedKey key() {
        if (key == null)
            key = new NamespacedKey(CataMines.getInstance(), "freeze");
        return key;
    }

    /** Lets the frost go: no more lock, the speed back to normal. Vanilla thaws what is left. */
    private static void release(Player player, boolean thawNow) {
        FROZEN.remove(player.getUniqueId());
        player.lockFreezeTicks(false);
        if (thawNow)
            player.setFreezeTicks(0);
        modify(player, SPEED, 0);
        modify(player, JUMP, 0);
    }

    /** Thaws everyone a rule froze. Called when the plugin stops. */
    public static void stop() {
        for (UUID id : java.util.List.copyOf(FROZEN.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null)
                release(player, true);
        }
        FROZEN.clear();
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Starts thawing players no rule froze for a while, and keeps their speed in step with their frost. */
    private static void start() {
        if (task != null)
            return;
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onDeath(PlayerDeathEvent event) {
                if (FROZEN.containsKey(event.getPlayer().getUniqueId()))
                    release(event.getPlayer(), true);
            }

            @EventHandler
            public void onQuit(PlayerQuitEvent event) {
                if (FROZEN.containsKey(event.getPlayer().getUniqueId()))
                    release(event.getPlayer(), true);
            }
        }, CataMines.getInstance());
        task = Bukkit.getScheduler().runTaskTimer(CataMines.getInstance(), () -> {
            int now = Bukkit.getCurrentTick();
            for (Iterator<Map.Entry<UUID, Frost>> it = FROZEN.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Frost> entry = it.next();
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player == null) {
                    it.remove();
                    continue;
                }
                if (now - entry.getValue().lastTick() < HOLD_TICKS)
                    continue;
                // Thawing like vanilla frost: the lock goes, the slowness follows the frost that is left
                player.lockFreezeTicks(false);
                if (player.getFreezeTicks() <= 0) {
                    it.remove();
                    modify(player, SPEED, 0);
                    modify(player, JUMP, 0);
                } else {
                    slowDown(player, entry.getValue().slow());
                }
            }
        }, 5, 5);
    }

    private static @Nullable Attribute find(String id, String oldId) {
        Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(id));
        return attribute != null ? attribute : Registry.ATTRIBUTE.get(NamespacedKey.minecraft(oldId));
    }
}
