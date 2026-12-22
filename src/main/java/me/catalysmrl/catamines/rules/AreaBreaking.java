package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * {@code breakblocks}: the trigger player breaks more blocks of the mine around the broken one, each as if they mined
 * it (drops, rules, blocks left, protection plugins). Blocks broken this way don't start more area breaks.
 */
final class AreaBreaking {

    private static final String[] RADIUS = { "radius", "r" };
    private static final String[] LENGTH = { "length", "l" };
    private static final int MAX_BLOCKS = 5000;

    /** Players breaking an area right now, and whether their tool wears down. Main thread only. */
    private static final Map<UUID, Boolean> BREAKING = new HashMap<>();
    /** Players breaking an area with {@code drops=false} right now: the blocks vanish. */
    private static final Set<UUID> VANISHING = new HashSet<>();
    private static boolean listening;

    private enum Shape { CUBE, SPHERE, LAYER, LINE, MINE, VEIN }

    private AreaBreaking() {
    }

    static void register(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = ctx.player();
                if (player == null || BREAKING.containsKey(player.getUniqueId()))
                    return;
                Shape shape = shape(args.raw("shape", "s"));
                double chance = args.number(ctx, target, 100, "chance", "c");
                int max = (int) Math.clamp(Math.round(args.number(ctx, target, shape == Shape.VEIN ? Veins.DEFAULT_MAX : 1000, "max")), 1, MAX_BLOCKS);
                Block origin = ctx.location().getBlock();
                List<String> regions = regions(args.text(ctx, target, "region"));
                Predicate<Material> only = types(args.text(ctx, target, "only"));
                Predicate<Material> except = types(args.text(ctx, target, "except"));
                List<Block> blocks = new ArrayList<>();
                Iterable<Block> found = shape == Shape.VEIN
                        ? vein(ctx, target, args, origin, regions, except, chance < 100 ? MAX_BLOCKS : max)
                        : blocks(ctx, target, args, shape, player, origin, regions);
                for (Block block : found) {
                    if (blocks.size() >= max)
                        break;
                    if (block.equals(origin) || block.isEmpty() || block.isLiquid()
                            || block.getType().getHardness() < 0 || !ctx.compiled().contains(block.getLocation()))
                        continue;
                    if (!regions.isEmpty() && !ctx.compiled().contains(block.getLocation(), regions))
                        continue;
                    if (only != null && !only.test(block.getType()) || except != null && except.test(block.getType()))
                        continue;
                    if (chance < 100 && ThreadLocalRandom.current().nextDouble() * 100 >= chance)
                        continue;
                    blocks.add(block);
                }
                if (blocks.isEmpty())
                    return;
                listen();
                BREAKING.put(player.getUniqueId(), PlayerComponents.isTrue(args.raw("damage-tool")));
                boolean vanish = "false".equalsIgnoreCase(args.raw("drops"));
                if (vanish)
                    VANISHING.add(player.getUniqueId());
                try {
                    for (Block block : blocks) {
                        if (!player.isOnline())
                            break;
                        player.breakBlock(block);
                    }
                } finally {
                    BREAKING.remove(player.getUniqueId());
                    VANISHING.remove(player.getUniqueId());
                }
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("shape", "s", "radius", "r", "length", "l", "chance", "c", "max",
                        "damage-tool", "region", "only", "except", "drops", "corners"));
                if (args.has("corners") && shape(args.raw("shape", "s")) != Shape.VEIN)
                    throw new IllegalArgumentException("'corners' is only for shape=vein");
                PlayerComponents.requireBoolean(args, "corners");
                shape(args.raw("shape", "s"));
                args.requireNumber(0, 10, RADIUS);
                args.requireNumber(1, 100, LENGTH);
                args.requireNumber(0, 100, "chance", "c");
                args.requireNumber(1, MAX_BLOCKS, "max");
                PlayerComponents.requireBoolean(args, "damage-tool");
                PlayerComponents.requireBoolean(args, "drops");
                for (String key : List.of("only", "except")) {
                    String value = args.raw(key);
                    if (value != null && !value.contains("<"))
                        PlayerComponents.eachOf(value, name -> WorldComponents.blockMatcher(name) != null,
                                "isn't a block like stone or a block tag like #minecraft:base_stone_overworld");
                }
            }
        }, "breakblocks", "breakarea");
    }

    private static Shape shape(String raw) {
        if (raw == null)
            return Shape.CUBE;
        try {
            return Shape.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'shape' must be cube, sphere, layer, line, mine or vein, not '" + raw + "'");
        }
    }

    /** The vein of the broken block. Blocks that may not break end it: nothing behind them is reached. */
    private static List<Block> vein(RuleContext ctx, RuleContext.Target target, Args args, Block origin,
            List<String> regions, @Nullable Predicate<Material> except, int max) {
        String only = args.text(ctx, target, "only");
        return Veins.find(ctx, origin, only == null || only.isBlank() ? null : WorldComponents.blockTypes(only),
                Veins.corners(args), max, block -> (except == null || !except.test(block.getType()))
                        && (regions.isEmpty() || ctx.compiled().contains(block.getLocation(), regions)));
    }

    /** The blocks of the shape, nearest first for cubes and spheres. */
    private static Iterable<Block> blocks(RuleContext ctx, RuleContext.Target target, Args args, Shape shape,
            Player player, Block origin, List<String> regions) {
        World world = origin.getWorld();
        Set<Block> blocks = new LinkedHashSet<>();
        switch (shape) {
            case CUBE, SPHERE -> {
                int radius = (int) Math.clamp(Math.round(args.number(ctx, target, 1, RADIUS)), 0, 10);
                double limit = (radius + 0.5) * (radius + 0.5);
                for (int r = 1; r <= radius; r++) {
                    for (int x = -r; x <= r; x++) {
                        for (int y = -r; y <= r; y++) {
                            for (int z = -r; z <= r; z++) {
                                if (Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) != r)
                                    continue; // only this shell, so nearer blocks come first
                                if (shape == Shape.SPHERE && x * x + y * y + z * z > limit)
                                    continue;
                                blocks.add(origin.getRelative(x, y, z));
                            }
                        }
                    }
                }
            }
            case LAYER -> {
                int y = origin.getY();
                for (CompiledMine.CompiledRegion compiled : ctx.compiled().regions().values()) {
                    if (!compiled.world().getName().equals(world.getName()))
                        continue;
                    Region region = compiled.region();
                    BlockVector3 min = region.getMinimumPoint();
                    BlockVector3 max = region.getMaximumPoint();
                    if (y < min.y() || y > max.y())
                        continue;
                    for (int x = min.x(); x <= max.x(); x++) {
                        for (int z = min.z(); z <= max.z(); z++) {
                            if (region.contains(BlockVector3.at(x, y, z)))
                                blocks.add(world.getBlockAt(x, y, z));
                        }
                    }
                }
            }
            case MINE -> {
                List<Block> all = new ArrayList<>();
                for (CompiledMine.CompiledRegion compiled : ctx.compiled().regions().values()) {
                    if (!compiled.world().getName().equals(world.getName())
                            || !regions.isEmpty() && !regions.contains(compiled.name()))
                        continue;
                    for (BlockVector3 position : compiled.region())
                        all.add(world.getBlockAt(position.x(), position.y(), position.z()));
                }
                // Nearest first, like an explosion from where it happened
                all.sort(Comparator.comparingDouble(block -> block.getLocation().distanceSquared(
                        origin.getLocation())));
                blocks.addAll(all);
            }
            case VEIN -> throw new IllegalStateException(); // see vein()
            case LINE -> {
                int length = (int) Math.clamp(Math.round(args.number(ctx, target, 5, LENGTH)), 1, 100);
                BlockFace face = facing(player);
                for (int i = 1; i < length; i++)
                    blocks.add(origin.getRelative(face, i));
            }
        }
        return blocks;
    }

    /** {@code region}: region names, comma separated; empty for all. */
    private static List<String> regions(@Nullable String value) {
        if (value == null || value.isBlank())
            return List.of();
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /** {@code only} or {@code except}: blocks or block tags, null if not given. */
    private static @Nullable Predicate<Material> types(
            @Nullable String value) {
        if (value == null || value.isBlank())
            return null;
        List<Predicate<Material>> matchers = new ArrayList<>();
        PlayerComponents.anyOf(value, name -> {
            Predicate<Material> matcher = WorldComponents.blockMatcher(name);
            if (matcher != null)
                matchers.add(matcher);
            return false;
        });
        return type -> matchers.stream().anyMatch(m -> m.test(type));
    }

    /** Whether {@code player} is breaking blocks with {@code breakblocks{drops=false}} right now: they vanish. */
    static boolean vanishing(Player player) {
        return VANISHING.contains(player.getUniqueId());
    }

    /** Where the player looks: up, down or one of the four sides. */
    private static BlockFace facing(Player player) {
        float pitch = player.getLocation().getPitch();
        if (pitch > 45)
            return BlockFace.DOWN;
        if (pitch < -45)
            return BlockFace.UP;
        return player.getFacing();
    }

    /** Area breaks don't wear the tool down, unless {@code damage-tool=true}. */
    private static void listen() {
        if (listening)
            return;
        listening = true;
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler(ignoreCancelled = true)
            public void onDamage(PlayerItemDamageEvent event) {
                Boolean damage = BREAKING.get(event.getPlayer().getUniqueId());
                if (damage != null && !damage)
                    event.setCancelled(true);
            }
        }, CataMines.getInstance());
    }
}
