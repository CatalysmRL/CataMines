package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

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
    private static boolean listening;

    private enum Shape { CUBE, SPHERE, LAYER, LINE }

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
                int max = (int) Math.clamp(Math.round(args.number(ctx, target, 1000, "max")), 1, MAX_BLOCKS);
                Block origin = ctx.location().getBlock();
                List<Block> blocks = new ArrayList<>();
                for (Block block : blocks(ctx, target, args, shape, player, origin)) {
                    if (blocks.size() >= max)
                        break;
                    if (block.equals(origin) || block.isEmpty() || block.isLiquid()
                            || block.getType().getHardness() < 0 || !ctx.compiled().contains(block.getLocation()))
                        continue;
                    if (chance < 100 && ThreadLocalRandom.current().nextDouble() * 100 >= chance)
                        continue;
                    blocks.add(block);
                }
                if (blocks.isEmpty())
                    return;
                listen();
                BREAKING.put(player.getUniqueId(), PlayerComponents.isTrue(args.raw("damage-tool")));
                try {
                    for (Block block : blocks) {
                        if (!player.isOnline())
                            break;
                        player.breakBlock(block);
                    }
                } finally {
                    BREAKING.remove(player.getUniqueId());
                }
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("shape", "s", "radius", "r", "length", "l", "chance", "c", "max",
                        "damage-tool"));
                shape(args.raw("shape", "s"));
                args.requireNumber(0, 10, RADIUS);
                args.requireNumber(1, 100, LENGTH);
                args.requireNumber(0, 100, "chance", "c");
                args.requireNumber(1, MAX_BLOCKS, "max");
                PlayerComponents.requireBoolean(args, "damage-tool");
            }
        }, "breakblocks", "breakarea");
    }

    private static Shape shape(String raw) {
        if (raw == null)
            return Shape.CUBE;
        try {
            return Shape.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'shape' must be cube, sphere, layer or line, not '" + raw + "'");
        }
    }

    /** The blocks of the shape, nearest first for cubes and spheres. */
    private static Iterable<Block> blocks(RuleContext ctx, RuleContext.Target target, Args args, Shape shape,
            Player player, Block origin) {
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
            case LINE -> {
                int length = (int) Math.clamp(Math.round(args.number(ctx, target, 5, LENGTH)), 1, 100);
                BlockFace face = facing(player);
                for (int i = 1; i < length; i++)
                    blocks.add(origin.getRelative(face, i));
            }
        }
        return blocks;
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
