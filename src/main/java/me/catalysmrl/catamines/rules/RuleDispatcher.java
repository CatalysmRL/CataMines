package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.Vector3;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/** Fires triggers: collects the rules that apply, builds the context and runs them. Main thread only. */
public final class RuleDispatcher {

    public static final String BREAK = "break";
    public static final String BREAK_DENIED = "break-denied";
    public static final String RESET = "reset";
    public static final String WARNING = "warning";
    public static final String PLACE = "place";
    public static final String ENTER = "enter";
    public static final String LEAVE = "leave";
    public static final String REMAINING = "remaining";
    public static final String TIMER = "timer";
    public static final String HIT = "hit";
    public static final String INTERACT = "interact";
    public static final String KILL = "kill";
    public static final String DEATH = "death";
    /** The player who killed, for {@code @killer}. */
    static final String KILLER = "killer.uuid";

    private RuleDispatcher() {
    }

    /** Context for a block event caused by a player (also used for {@code break-requires}). */
    public static RuleContext blockContext(BlockBreakEvent event, Mine mine, CompiledMine compiled,
            @Nullable String variant) {
        Block block = event.getBlock();
        return new RuleContext(BREAK, mine, compiled, variant, event.getPlayer(), block.getLocation(),
                brokenType(event), event, Map.of());
    }

    /** Types of blocks being broken, from before another plugin removed them (Oraxen does so during the event). */
    private static final Map<BlockBreakEvent, String> BROKEN_TYPES = new WeakHashMap<>();

    /** Remembers the type of the block {@code event} breaks, before other plugins handle it. Main thread only. */
    public static void rememberBrokenType(BlockBreakEvent event, String type) {
        BROKEN_TYPES.put(event, type);
    }

    private static String brokenType(BlockBreakEvent event) {
        String type = BROKEN_TYPES.get(event);
        return type != null ? type : BukkitAdapter.asBlockType(event.getBlock().getType()).id();
    }

    /** Context for a player near a mine, without an event (action bar). */
    public static RuleContext playerContext(String trigger, Mine mine, CompiledMine compiled, Player player) {
        return new RuleContext(trigger, mine, compiled, null, player, player.getLocation(), null, null, Map.of());
    }

    /**
     * Runs the break rules: a player broke a block that {@code step} placed; {@code entry} is its block entry, if
     * it's one.
     *
     * @return false if a rule ran {@code canceldrops}: then the block's custom drops don't drop either
     */
    public static boolean fireBreak(BlockBreakEvent event, Mine mine, CompiledMine compiled, ResetPlan.StepRef step,
            @Nullable CompiledRules.Entry entry) {
        RuleContext ctx = blockContext(event, mine, compiled, step.variant());
        List<CompiledRule> rules = compiled.rules().forBlock(BREAK, step, entry);
        if (!rules.isEmpty())
            RuleEvaluator.run(rules, ctx);
        return !DROPS_CANCELLED.remove(event);
    }

    /** {@code on-break-denied}: the mine's {@code break-requires} stopped a break of a block that {@code step} placed. */
    public static void fireBreakDenied(BlockBreakEvent event, Mine mine, CompiledMine compiled,
            ResetPlan.StepRef step) {
        List<CompiledRule> rules = compiled.rules().forBlock(BREAK_DENIED, step, null);
        if (rules.isEmpty())
            return;
        RuleEvaluator.run(rules, new RuleContext(BREAK_DENIED, mine, compiled, step.variant(), event.getPlayer(),
                event.getBlock().getLocation(), brokenType(event), event, Map.of()));
    }

    /** Whether the player is breaking blocks with {@code breakblocks{drops=false}}: they vanish, nothing drops. */
    public static boolean vanishing(Player player) {
        return AreaBreaking.vanishing(player);
    }

    /** Breaks whose drops a rule cancelled, until {@link #fireBreak} returns. Main thread only. */
    private static final Set<BlockBreakEvent> DROPS_CANCELLED = Collections.newSetFromMap(
            new WeakHashMap<>());

    /** {@code canceldrops}: no vanilla drops, and no custom drops of the block. */
    static void cancelDrops(BlockBreakEvent event) {
        event.setDropItems(false);
        DROPS_CANCELLED.add(event);
    }

    /** A hit on a block with {@code hits:} that didn't break it yet: {@code hits} so far of {@code maxHits}. */
    public static void fireHit(BlockBreakEvent event, Mine mine, CompiledMine compiled, ResetPlan.StepRef step,
            CompiledRules.Entry entry, int hits, int maxHits) {
        List<CompiledRule> rules = compiled.rules().forBlock(HIT, step, entry);
        if (rules.isEmpty())
            return;
        Block block = event.getBlock();
        RuleEvaluator.run(rules, new RuleContext(HIT, mine, compiled, step.variant(), event.getPlayer(),
                block.getLocation(), BukkitAdapter.asBlockType(block.getType()).id(), event, Map.of(
                        "hit.number", String.valueOf(hits),
                        "hit.left", String.valueOf(maxHits - hits),
                        "hit.total", String.valueOf(maxHits))));
    }

    /**
     * {@code on-interact}: a player left or right clicked a block of the mine. A rule can {@code cancel} it: no
     * mining it (left), no doors opening or blocks placed against it (right).
     */
    public static void fireInteract(PlayerInteractEvent event, Block block, Mine mine,
            CompiledMine compiled, ResetPlan.StepRef step, @Nullable CompiledRules.Entry entry) {
        List<CompiledRule> rules = compiled.rules().forBlock(INTERACT, step, entry);
        if (rules.isEmpty())
            return;
        RuleEvaluator.run(rules, new RuleContext(INTERACT, mine, compiled, step.variant(), event.getPlayer(),
                block.getLocation(), BukkitAdapter.asBlockType(block.getType()).id(), event, Map.of(
                        "interact.click", event.getAction().isLeftClick() ? "left" : "right",
                        "interact.face", event.getBlockFace().name().toLowerCase(Locale.ROOT))));
    }

    /** A reset with this plan just finished. */
    public static void fireReset(Mine mine, CompiledMine compiled, ResetPlan plan, ResetCause cause) {
        List<CompiledRule> rules = compiled.rules().forPlan(RESET, plan);
        if (rules.isEmpty())
            return;
        RuleContext ctx = new RuleContext(RESET, mine, compiled, plan.variants().isEmpty() ? null
                : plan.variants().getFirst(), null, center(compiled, plan), null, null, Map.of(
                "reset.cause", cause.name().toLowerCase(Locale.ROOT)));
        RuleEvaluator.run(rules, ctx);
    }

    /**
     * The players a mine setting's targeter picks ({@code messages-to}, {@code countdown-to}), each once. Run like
     * an {@code on-warning} rule: no trigger player, from the middle of the mine.
     */
    public static List<Player> audience(Mine mine, CompiledMine compiled, CompiledRules.Audience audience) {
        RuleContext ctx = new RuleContext(WARNING, mine, compiled, null, null, center(compiled, ResetPlan.EMPTY), null,
                null, Map.of());
        LinkedHashSet<Player> players = new LinkedHashSet<>();
        for (RuleContext.Target target : audience.targets(ctx)) {
            if (target.player() != null && target.player().isOnline())
                players.add(target.player());
        }
        return List.copyOf(players);
    }

    /** The mine resets in {@code seconds}, filling {@code next}. */
    public static void fireWarning(Mine mine, CompiledMine compiled, ResetPlan next, long seconds) {
        List<CompiledRule> rules = compiled.rules().forWarning(seconds, next);
        if (rules.isEmpty())
            return;
        // The variant is the one the reset will fill, so <variant.name> and ?variant tell what comes
        RuleContext ctx = new RuleContext(WARNING, mine, compiled, firstVariant(next), null, center(compiled, ResetPlan.EMPTY),
                null, null, Map.of(
                        "warning.seconds", String.valueOf(seconds)));
        RuleEvaluator.run(rules, ctx);
    }

    /** A player placed a block inside the mine. */
    public static void firePlace(BlockPlaceEvent event, Mine mine, CompiledMine compiled) {
        ResetPlan plan = mine.currentPlan();
        List<CompiledRule> rules = compiled.rules().forPlan(PLACE, plan);
        if (rules.isEmpty())
            return;
        Block block = event.getBlockPlaced();
        RuleEvaluator.run(rules, new RuleContext(PLACE, mine, compiled, firstVariant(plan), event.getPlayer(),
                block.getLocation(), BukkitAdapter.asBlockType(block.getType()).id(), event, Map.of()));
    }

    /**
     * {@code on-enter} or {@code on-leave}: a player walked or teleported into or out of the mine, or of the area
     * {@code distance} blocks around it (0 = the mine itself); with {@code regions}, only those regions of it. Runs
     * the rules that watch exactly that.
     */
    public static void firePresence(String trigger, Mine mine, CompiledMine compiled, Player player, Location at,
            int distance, List<String> regions) {
        ResetPlan plan = mine.currentPlan();
        List<CompiledRule> rules = compiled.rules().forPlan(trigger, plan);
        // Each rule checks the area itself (CompiledRule.matches), also the ones a delay holds back
        if (!rules.isEmpty())
            RuleEvaluator.run(rules, new RuleContext(trigger, mine, compiled, firstVariant(plan), player,
                    at, null, null, Map.of(CompiledRule.AREA_DISTANCE, String.valueOf(distance),
                            CompiledRule.AREA_REGIONS, String.join(",", regions))));
    }

    /**
     * A break took the blocks left from {@code before} ({@code beforePercent}) to {@code after}: runs the
     * {@code on-remaining} rules with an amount it reached.
     */
    public static void fireRemaining(BlockBreakEvent event, Mine mine, CompiledMine compiled, long before,
            double beforePercent, long after, double afterPercent) {
        ResetPlan plan = mine.currentPlan();
        List<CompiledRule> rules = compiled.rules().forPlan(REMAINING, plan).stream()
                .filter(rule -> rule.atLeft().stream()
                        .anyMatch(amount -> amount.crossed(before, beforePercent, after, afterPercent)))
                .toList();
        if (rules.isEmpty())
            return;
        Block block = event.getBlock();
        RuleEvaluator.run(rules, new RuleContext(REMAINING, mine, compiled, firstVariant(plan), event.getPlayer(),
                block.getLocation(), null, null, Map.of()));
    }

    /** {@code second} seconds since the server started: runs the {@code on-timer} rules due now. */
    public static void fireTimer(Mine mine, CompiledMine compiled, long second) {
        ResetPlan plan = mine.currentPlan();
        List<CompiledRule> rules = compiled.rules().forPlan(TIMER, plan).stream()
                .filter(rule -> second % rule.everySeconds() == 0)
                .toList();
        if (!rules.isEmpty())
            RuleEvaluator.run(rules, new RuleContext(TIMER, mine, compiled, firstVariant(plan), null,
                    center(compiled, plan), null, null, Map.of()));
    }

    /** {@code <mob.type>} and the like for {@code mob}. */
    public static Map<String, String> mobPlaceholders(Entity mob) {
        return CataMines.getInstance().getMineMobs().placeholders(mob);
    }

    /**
     * {@code on-kill}: a player killed a mob in the mine (or as far around it as the rule says). Mobs summoned for
     * the mine count wherever they die, unless the rule is about certain regions.
     */
    public static void fireKill(Mine mine, CompiledMine compiled, Player killer, Entity mob, Map<String, String> about) {
        boolean own = mine.name().equals(CataMines.getInstance().getMineMobs().mine(mob));
        Map<String, String> extra = new HashMap<>(about);
        extra.put("killer.name", killer.getName());
        extra.put(KILLER, killer.getUniqueId().toString());
        fireAt(KILL, mine, compiled, killer, mob.getLocation(), own, extra);
    }

    /**
     * {@code on-death}: a player died in the mine (or as far around it as the rule says).
     *
     * @param killer the player who killed them, or null
     * @param cause  what dealt the last damage, or null
     */
    public static void fireDeath(Mine mine, CompiledMine compiled, Player player, @Nullable Player killer,
            @Nullable Entity cause) {
        Map<String, String> extra = new HashMap<>();
        extra.put("killer.name", "");
        if (killer != null) {
            extra.put("killer.name", killer.getName());
            extra.put(KILLER, killer.getUniqueId().toString());
        } else if (cause instanceof LivingEntity && !(cause instanceof Player)) {
            extra.putAll(mobPlaceholders(cause));
            extra.put("killer.name", extra.get("mob.name"));
        }
        fireAt(DEATH, mine, compiled, player, player.getLocation(), false, extra);
    }

    /** Runs the rules whose area ({@code distance}, {@code region}) {@code at} is in. */
    private static void fireAt(String trigger, Mine mine, CompiledMine compiled, Player player, Location at,
            boolean anywhere, Map<String, String> extra) {
        ResetPlan plan = mine.currentPlan();
        List<CompiledRule> rules = CompiledRule.filter(compiled.rules().forPlan(trigger, plan),
                rule -> anywhere && rule.regions().isEmpty()
                        || (rule.distance() == 0 ? compiled.contains(at, rule.regions())
                                : compiled.isNear(at, rule.distance(), rule.regions())));
        if (!rules.isEmpty())
            RuleEvaluator.run(rules, new RuleContext(trigger, mine, compiled, firstVariant(plan), player, at, null, null,
                    extra));
    }

    private static @Nullable String firstVariant(ResetPlan plan) {
        return plan.variants().isEmpty() ? null : plan.variants().getFirst();
    }

    /** Center of the first region the plan filled (or of the mine's first region). */
    static Location center(CompiledMine compiled, ResetPlan plan) {
        CompiledMine.CompiledRegion region = plan.steps().stream()
                .map(compiled::step)
                .flatMap(Optional::stream)
                .map(CompiledMine.CompiledStep::region)
                .findFirst()
                .orElseGet(() -> compiled.regions().values().iterator().next());
        Vector3 center = region.region().getCenter();
        return new Location(BukkitAdapter.adapt(region.world()), center.x(), center.y(), center.z());
    }
}
