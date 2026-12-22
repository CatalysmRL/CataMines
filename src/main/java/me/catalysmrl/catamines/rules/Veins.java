package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.Vein;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** The vein a block belongs to: connected blocks of the mine of the same type ({@code shape=vein}, {@code @vein}). */
final class Veins {

    static final int DEFAULT_MAX = 64;
    /** Other plugins make their blocks out of these, told apart by the states: they must match too. */
    private static final Set<Material> CUSTOM_BLOCKS = Set.of(Material.NOTE_BLOCK, Material.BROWN_MUSHROOM_BLOCK,
            Material.RED_MUSHROOM_BLOCK, Material.MUSHROOM_STEM, Material.CHORUS_PLANT, Material.TRIPWIRE);

    private Veins() {
    }

    /**
     * The vein around {@code origin}, nearest first, without {@code origin} itself.
     *
     * @param types    block types that form veins, each on its own: a vein has the blocks of every type that fits
     *                 the block at the origin (a tag for an ore and its deepslate form). Null: only the same block
     * @param extra    more a block must meet to be part of the vein
     */
    static List<Block> find(RuleContext ctx, Block origin, @Nullable List<Predicate<Material>> types, boolean corners,
            int max, Predicate<Block> extra) {
        World world = origin.getWorld();
        boolean gone = origin.isEmpty(); // after a delay: go by what was broken
        Material type = !gone ? origin.getType()
                : ctx.blockType() == null ? null : Material.matchMaterial(ctx.blockType());
        if (type == null || type.isAir())
            return List.of();
        Predicate<Block> same;
        if (types == null) {
            same = CUSTOM_BLOCKS.contains(type) && !gone
                    ? block -> block.getType() == type && block.getBlockData().equals(origin.getBlockData())
                    : block -> block.getType() == type;
        } else {
            List<Predicate<Material>> fitting = types.stream().filter(t -> t.test(type)).toList();
            if (fitting.isEmpty())
                return List.of();
            same = block -> fitting.stream().anyMatch(t -> t.test(block.getType()));
        }
        List<Block> blocks = new ArrayList<>();
        Vein.connected(new Vein.Pos(origin.getX(), origin.getY(), origin.getZ()), pos -> {
            if (!world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4))
                return false;
            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            return same.test(block) && ctx.compiled().contains(block.getLocation()) && extra.test(block);
        }, corners, max).forEach(pos -> blocks.add(world.getBlockAt(pos.x(), pos.y(), pos.z())));
        return blocks;
    }

    /** {@code corners}: true unless it's set to false. */
    static boolean corners(Args args) {
        return !"false".equalsIgnoreCase(args.raw("corners"));
    }
}
