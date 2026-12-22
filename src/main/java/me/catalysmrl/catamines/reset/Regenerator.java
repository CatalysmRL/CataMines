package me.catalysmrl.catamines.reset;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BaseBlock;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.event.CataMineBlockRegrowEvent;
import me.catalysmrl.catamines.apiimpl.MineView;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Regenerate;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/**
 * {@code regenerate}: puts a new block where a mine block was broken, right away or after a while, instead of leaving
 * it empty until the next reset. Main thread only.
 */
public final class Regenerator implements Listener {

    /** How long to wait before trying again while something stands in the spot. */
    private static final long BLOCKED_RETRY = 10;

    private final Plugin plugin;
    private final MineRegistry registry;
    private final Map<Block, Pending> pending = new HashMap<>();

    /**
     * A block waiting to grow back. {@code same} is the broken block, for {@code regenerate-block: same};
     * {@code placeholder} stands in its place meanwhile. An {@code instant} block doesn't wait for who sank into the
     * spot: they're lifted onto it.
     */
    private record Pending(Mine mine, CompiledMine.CompiledStep step, long lastReset, @Nullable BaseBlock same,
            @Nullable BlockData placeholder, boolean instant, BukkitTask[] task) {
    }

    /** Placeholder blocks by their text; empty if WorldEdit can't read it (logged once). */
    private final Map<String, Optional<BlockData>> placeholders = new HashMap<>();

    public Regenerator(Plugin plugin, MineRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    /**
     * A mine block was broken (the break went through). If its step or mine regenerates, a new block is placed once
     * it's gone: on the next tick, or after the set time.
     *
     * @return whether it grows back: then it doesn't count for the blocks left
     */
    public boolean broken(Mine mine, CompiledMine compiled, ResetPlan.StepRef ref, Block block) {
        Step step = ref.resolve(compiled.definition()).orElse(null);
        CompiledMine.CompiledStep compiledStep = compiled.step(ref).orElse(null);
        if (step == null || compiledStep == null || !compiledStep.places())
            return false;
        MineSettings settings = compiled.definition().settings();
        Regenerate regenerate = step.regenerate() != null ? step.regenerate() : settings.regenerate();
        if (regenerate == null || !regenerate.on())
            return false;
        Regenerate.Block which = step.regenerateBlock() != null ? step.regenerateBlock() : settings.regenerateBlock();
        // A pasted schematic has no blocks to pick from: its own block comes back
        BaseBlock same = which == Regenerate.Block.SAME || compiledStep.pattern() == null
                ? BukkitAdapter.adapt(block.getWorld()).getFullBlock(position(block)) : null;
        cancel(block);
        BukkitTask[] task = new BukkitTask[1];
        boolean instant = regenerate.ticks() == 0;
        BlockData placeholder = instant ? null : placeholder(mine, step.regeneratePlaceholder() != null
                ? step.regeneratePlaceholder() : settings.regeneratePlaceholder());
        Pending entry = new Pending(mine, compiledStep, mine.state().lastReset(), same, placeholder, instant, task);
        pending.put(block, entry);
        if (placeholder != null) // once the block is gone
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (pending.get(block) == entry && block.getType().isAir() && !occupied(block))
                    block.setBlockData(placeholder, false);
            });
        task[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> grow(block, entry),
                Math.max(1, regenerate.ticks())); // the block is only gone after the break event
        return true;
    }

    private void grow(Block block, Pending entry) {
        if (pending.get(block) != entry)
            return;
        Mine mine = entry.mine();
        boolean standIn = isPlaceholder(block, entry);
        // The mine was deleted or edited into another one, or it was reset or something else was put there since:
        // nothing to do. A placeholder still there after a reset (refill: air keeps it) is replaced all the same.
        if (registry.get(mine.name()).orElse(null) != mine || !standIn && (mine.isResetting()
                || mine.state().lastReset() != entry.lastReset() || !block.getType().isAir())) {
            pending.remove(block);
            return;
        }
        List<LivingEntity> inside = standIn ? List.of() : inside(block);
        if (standIn ? mine.isResetting()
                : !inside.isEmpty() && !(entry.instant() && canLift(block, inside))) {
            entry.task()[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> grow(block, entry), BLOCKED_RETRY);
            return;
        }
        pending.remove(block);
        place(block, entry);
        lift(block, inside);
        new CataMineBlockRegrowEvent(
                MineView.of(mine), block).callEvent();
    }

    private void place(Block block, Pending entry) {
        BlockVector3 position = position(block);
        BaseBlock next = entry.same() != null ? entry.same() : entry.step().pattern().applyBlock(position);
        if (next == null || next.getBlockType().getMaterial().isAir())
            return;
        try {
            if (next.getNbt() == null) {
                block.setBlockData(BukkitAdapter.adapt(next), false); // like a reset: no physics
            } else {
                try (EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
                        .world(BukkitAdapter.adapt(block.getWorld())).maxBlocks(-1).build()) {
                    session.setBlock(position, next);
                }
            }
        } catch (WorldEditException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not regenerate a block of mine " + entry.mine().name(), e);
            return;
        }
        GlowingBlocks glowing = CataMines.getInstance().getGlowingBlocks();
        if (glowing != null)
            glowing.placed(entry.mine().name(), block);
    }

    /**
     * Whether the block is still the entry's placeholder. After a reset only with {@code refill: air} (which keeps
     * it): else the reset filled over it, and the same kind of block is one the reset placed.
     */
    private static boolean isPlaceholder(Block block, Pending entry) {
        return entry.placeholder() != null && block.getBlockData().equals(entry.placeholder())
                && (entry.mine().state().lastReset() == entry.lastReset()
                        || entry.step().refill() == Step.Refill.AIR);
    }

    /** The placeholder block a mine or step sets, or null for none. */
    private @Nullable BlockData placeholder(Mine mine, @Nullable String value) {
        String text = Regenerate.placeholder(value);
        if (text == null)
            return null;
        return placeholders.computeIfAbsent(text, t -> {
            try {
                BaseBlock parsed = BaseBlockParser.parse(t);
                if (!parsed.getBlockType().getMaterial().isAir())
                    return Optional.of(BukkitAdapter.adapt(parsed));
            } catch (Exception ignored) {
                // logged below
            }
            plugin.getLogger().warning("Mine " + mine.name() + ": regenerate-placeholder '" + t
                    + "' isn't a block WorldEdit knows, blocks grow back without it");
            return Optional.empty();
        }).orElse(null);
    }

    /**
     * Players can't mine a placeholder: the block behind it is still growing back. Players in creative can.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Pending entry = pending.get(event.getBlock());
        if (entry != null && isPlaceholder(event.getBlock(), entry)
                && event.getPlayer().getGameMode() != GameMode.CREATIVE)
            event.setCancelled(true);
    }

    /** A player or mob stands in the spot: the block would trap them. */
    private static boolean occupied(Block block) {
        return !inside(block).isEmpty();
    }

    private static List<LivingEntity> inside(Block block) {
        List<LivingEntity> inside = new ArrayList<>();
        block.getWorld().getNearbyEntities(BoundingBox.of(block), entity -> entity instanceof LivingEntity)
                .forEach(entity -> inside.add((LivingEntity) entity));
        return inside;
    }

    /**
     * Whether everyone in the spot stands in it (they broke the block under their feet and started to fall) and has
     * room to stand on top of it.
     */
    private static boolean canLift(Block block, List<LivingEntity> inside) {
        for (LivingEntity entity : inside) {
            if (entity.getLocation().getY() < block.getY() || entity.isInsideVehicle())
                return false;
            for (int up = 1; up <= Math.ceil(entity.getHeight()); up++) {
                if (!block.getRelative(BlockFace.UP, up).isPassable())
                    return false;
            }
        }
        return true;
    }

    /** Puts them on top of the block that grew back. */
    private static void lift(Block block, List<LivingEntity> inside) {
        double top = block.getCollisionShape().getBoundingBoxes().stream().mapToDouble(BoundingBox::getMaxY).max()
                .orElse(0);
        for (LivingEntity entity : inside) {
            Location at = entity.getLocation();
            if (at.getY() >= block.getY() + top)
                continue;
            at.setY(block.getY() + top);
            entity.setFallDistance(0);
            entity.teleport(at);
        }
    }

    private void cancel(Block block) {
        Pending old = pending.remove(block);
        if (old != null && old.task()[0] != null)
            old.task()[0].cancel();
    }

    /** The server stops: the blocks still waiting come back now, so mines aren't left with holes. */
    public void growAll() {
        for (Map.Entry<Block, Pending> entry : new ArrayList<>(pending.entrySet())) {
            Pending waiting = entry.getValue();
            Mine mine = waiting.mine();
            if (registry.get(mine.name()).orElse(null) == mine && !mine.isResetting()
                    && mine.state().lastReset() == waiting.lastReset() && entry.getKey().getType().isAir()
                    || registry.get(mine.name()).orElse(null) == mine && isPlaceholder(entry.getKey(), waiting))
                place(entry.getKey(), waiting);
        }
        pending.clear();
    }

    private static BlockVector3 position(Block block) {
        return BlockVector3.at(block.getX(), block.getY(), block.getZ());
    }

}
