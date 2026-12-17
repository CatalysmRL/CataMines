package me.catalysmrl.catamines.reset;

import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.BlockMatcher;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Glowing blocks: a glowing outline seen through walls, so players can chase them. For block entries with
 * {@code glow} (looked for after every reset and when their chunks load, a few milliseconds per tick) and for the
 * {@code glow} action of rules (for a while, maybe for one player only).
 * <p>
 * Each block gets a display entity of itself, a little smaller and inside it: the real block hides it, only its
 * outline shows, and the cracks of mining stay visible. The outline goes when the block is broken or changes, and
 * with the next reset. The mine's {@code glow-range} limits how far away it shows, {@code glow-in-mine} shows it
 * only to players inside the mine. At most {@link #MAX_PER_MINE} per mine. Main thread only.
 */
public final class GlowingBlocks implements Listener {

    public static final int MAX_PER_MINE = 500;
    /** Time per tick for looking through chunks. */
    private static final long BUDGET_NANOS = 3_000_000;
    /** Blocks a display entity shows at with view range 1. */
    private static final float VIEW_RANGE_BLOCKS = 64;

    private record Target(BlockMatcher matcher, Material material, Color color, @Nullable Double range,
            @Nullable Boolean inMine) {
    }

    /** A step whose blocks can glow: where it fills and which of its entries glow. */
    private record Area(CompiledMine.CompiledStep step, World world, BlockVector3 min, BlockVector3 max,
            List<Target> targets) {

        boolean covers(BlockVector3 position) {
            Set<BlockVector3> shape = step.region().shape();
            return !step.paste() && shape != null ? shape.contains(position)
                    : step.region().region().contains(position);
        }

        boolean touches(World world, int chunkX, int chunkZ) {
            return this.world.equals(world) && min.x() >> 4 <= chunkX && chunkX <= max.x() >> 4
                    && min.z() >> 4 <= chunkZ && chunkZ <= max.z() >> 4;
        }
    }

    private record Pos(World world, int x, int y, int z) {
    }

    /**
     * A glowing block.
     *
     * @param only    the one player who sees it; null for everyone it shows to
     * @param inMine  only players inside the mine see it
     * @param expires the tick it goes out; {@link Long#MAX_VALUE} for never
     */
    private record Shown(BlockDisplay display, @Nullable UUID only, boolean inMine, long expires) {
    }

    /** A mine's glowing blocks. */
    private static final class Glow {
        final String mine;
        final CompiledMine compiled;
        final List<Area> areas;
        final @Nullable Double range;
        final boolean inMine;
        final Map<Pos, Shown> shown = new HashMap<>();
        /** The players inside the mine, who see its glow that is only for them. */
        final Set<UUID> viewers = new HashSet<>();

        Glow(String mine, CompiledMine compiled, List<Area> areas) {
            this.mine = mine;
            this.compiled = compiled;
            this.areas = areas;
            MineSettings settings = compiled.definition().settings().orElse(MineSettings.BUILT_IN);
            this.range = settings.glowRange();
            this.inMine = Boolean.TRUE.equals(settings.glowInMine());
        }
    }

    private record Job(Glow glow, World world, int chunkX, int chunkZ) {
    }

    private final Plugin plugin;
    private final Map<String, Glow> glows = new HashMap<>();
    private final Map<Pos, Glow> byPosition = new HashMap<>();
    private final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private final BukkitTask task;
    private long tick;

    public GlowingBlocks(Plugin plugin) {
        this.plugin = plugin;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    /** Looks for the mine's glowing blocks again, after a reset or a change. Glow from rules goes out. */
    public void refresh(Mine mine, CompiledMine compiled) {
        remove(mine.name());
        List<Area> areas = areas(compiled, mine.currentPlan());
        if (areas.isEmpty())
            return;
        Glow glow = new Glow(mine.name(), compiled, areas);
        glows.put(mine.name(), glow);
        for (Area area : areas) {
            for (int cx = area.min().x() >> 4; cx <= area.max().x() >> 4; cx++) {
                for (int cz = area.min().z() >> 4; cz <= area.max().z() >> 4; cz++) {
                    if (area.world().isChunkLoaded(cx, cz))
                        jobs.add(new Job(glow, area.world(), cx, cz));
                }
            }
        }
    }

    /**
     * The {@code glow} action: makes a block glow, until it's broken or the mine resets.
     *
     * @param ticks  how long; {@link Long#MAX_VALUE} for as long as the block is there
     * @param only   the one player who sees it; null for everyone the mine shows its glow to
     * @param range  how close players must be to see it; null for the mine's {@code glow-range}
     * @param inMine only players inside the mine see it; null for the mine's {@code glow-in-mine}
     * @return false if it can't (air, already glowing, or the mine has {@link #MAX_PER_MINE} glowing blocks)
     */
    public boolean glow(Mine mine, CompiledMine compiled, Block block, Color color, long ticks, @Nullable Player only,
            @Nullable Double range, @Nullable Boolean inMine) {
        if (block.getType().isAir())
            return false;
        Pos pos = new Pos(block.getWorld(), block.getX(), block.getY(), block.getZ());
        Glow glow = glows.get(mine.name());
        if (glow == null) {
            glow = new Glow(mine.name(), compiled, List.of());
            glows.put(mine.name(), glow);
        }
        if (byPosition.containsKey(pos) || glow.shown.size() >= MAX_PER_MINE)
            return false;
        show(glow, pos, block, color, only == null ? null : only.getUniqueId(),
                ticks == Long.MAX_VALUE ? Long.MAX_VALUE : tick + ticks, range, inMine);
        return true;
    }

    /**
     * A block a rule put into the mine ({@code setblock}): it glows if its entry or block-settings say so, like the
     * blocks of a reset. A glow left from the block that was there goes.
     */
    public void placed(String mine, Block block) {
        Pos pos = new Pos(block.getWorld(), block.getX(), block.getY(), block.getZ());
        Glow old = byPosition.get(pos);
        if (old != null) {
            Shown shown = old.shown.get(pos);
            if (shown == null || shown.display().getBlock().getMaterial() == block.getType())
                return;
            unglow(pos);
        }
        Glow glow = glows.get(mine);
        if (glow == null || glow.shown.size() >= MAX_PER_MINE || block.getType().isAir())
            return;
        BlockVector3 at = BlockVector3.at(block.getX(), block.getY(), block.getZ());
        for (Area area : glow.areas) {
            if (!area.world().equals(block.getWorld()) || !area.covers(at))
                continue;
            for (Target target : area.targets()) {
                if (target.material() != block.getType() || (target.matcher().mode() != BlockEntry.MatchBy.TYPE
                        && !target.matcher().matches(BlockMatcher.Seen.of(block))))
                    continue;
                show(glow, pos, block, target.color(), null, Long.MAX_VALUE, target.range(), target.inMine());
                return;
            }
        }
    }

    /** Takes the glow off the mine's blocks. */
    public void remove(String mine) {
        Glow glow = glows.remove(mine);
        if (glow == null)
            return;
        glow.shown.forEach((pos, shown) -> {
            shown.display().remove();
            byPosition.remove(pos);
        });
        jobs.removeIf(job -> job.glow() == glow);
    }

    /** Takes the glow off every mine. */
    public void clear() {
        for (String mine : List.copyOf(glows.keySet()))
            remove(mine);
    }

    public void stop() {
        task.cancel();
        clear();
    }

    private static List<Area> areas(CompiledMine compiled, ResetPlan plan) {
        MineDefinition definition = compiled.definition();
        List<Target> settings = targets(definition.blockSettings());
        List<Area> areas = new ArrayList<>();
        for (ResetPlan.StepRef ref : plan.steps()) {
            Variant variant = definition.variants().get(ref.variant());
            if (variant == null || ref.index() >= variant.steps().size())
                continue;
            List<Target> targets = new ArrayList<>();
            Set<Material> own = new HashSet<>();
            if (variant.steps().get(ref.index()).content() instanceof Step.Blocks blocks) {
                targets.addAll(targets(blocks.entries()));
                for (BlockEntry entry : blocks.entries()) {
                    Material type = material(entry);
                    if (type != null)
                        own.add(type);
                }
            }
            // block-settings, for the blocks that aren't entries of this step (those use their own glow)
            settings.stream().filter(t -> !own.contains(t.material())).forEach(targets::add);
            if (targets.isEmpty())
                continue;
            compiled.step(ref).ifPresent(step -> {
                World world = Bukkit.getWorld(step.region().world().getName());
                if (world != null)
                    areas.add(new Area(step, world, step.region().region().getMinimumPoint(),
                            step.region().region().getMaximumPoint(), List.copyOf(targets)));
            });
        }
        return areas;
    }

    /** The entries that glow, as scan targets. */
    private static List<Target> targets(List<BlockEntry> entries) {
        List<Target> targets = new ArrayList<>();
        for (BlockEntry entry : entries) {
            if (entry.glow() == null)
                continue;
            try {
                BlockMatcher matcher = BlockMatcher.of(entry);
                Material material = Material.matchMaterial(matcher.type());
                if (material != null && material.isBlock()) {
                    Color color = color(entry.glow().color());
                    targets.add(new Target(matcher, material, color != null ? color : Color.WHITE,
                            entry.glow().range(), entry.glow().inMine()));
                }
            } catch (InputParseException | IllegalArgumentException e) {
                // the invalid block itself is reported when the mine compiles
            }
        }
        return targets;
    }

    private static @Nullable Material material(BlockEntry entry) {
        try {
            Material material = Material.matchMaterial(BlockMatcher.of(entry).type());
            return material != null && material.isBlock() ? material : null;
        } catch (InputParseException | IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code true}: white; a chat color name; or {@code #rrggbb}. Null if it's none of them. */
    public static @Nullable Color color(String value) {
        if (value.equals(Drops.Effects.AUTO))
            return Color.WHITE;
        if (value.startsWith("#")) {
            TextColor hex = TextColor.fromHexString(value);
            return hex == null ? null : Color.fromRGB(hex.value());
        }
        NamedTextColor named = NamedTextColor.NAMES.value(value.toLowerCase(Locale.ROOT));
        return named == null ? null : Color.fromRGB(named.value());
    }

    // ---- Every tick ----

    private void tick() {
        tick++;
        long until = System.nanoTime() + BUDGET_NANOS;
        while (!jobs.isEmpty() && System.nanoTime() < until)
            scan(jobs.poll());
        if (tick % 10 == 0) {
            updateViewers();
            expire();
        }
        // Every 2 seconds: blocks that changed without being broken by a player (explosions, rules, commands)
        if (tick % 40 == 0)
            check();
    }

    private void scan(Job job) {
        Glow glow = job.glow();
        if (glows.get(glow.mine) != glow || !job.world().isChunkLoaded(job.chunkX(), job.chunkZ()))
            return;
        World world = job.world();
        int fromX = job.chunkX() << 4;
        int fromZ = job.chunkZ() << 4;
        for (Area area : glow.areas) {
            if (!area.touches(world, job.chunkX(), job.chunkZ()))
                continue;
            int minX = Math.max(fromX, area.min().x());
            int maxX = Math.min(fromX + 15, area.max().x());
            int minZ = Math.max(fromZ, area.min().z());
            int maxZ = Math.min(fromZ + 15, area.max().z());
            for (int y = area.min().y(); y <= area.max().y(); y++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        if (glow.shown.size() >= MAX_PER_MINE)
                            return;
                        Material type = world.getType(x, y, z);
                        Target target = null;
                        for (Target t : area.targets()) {
                            if (t.material() == type) {
                                target = t;
                                break;
                            }
                        }
                        if (target == null)
                            continue;
                        Pos pos = new Pos(world, x, y, z);
                        if (byPosition.containsKey(pos) || !area.covers(BlockVector3.at(x, y, z)))
                            continue;
                        Block block = world.getBlockAt(x, y, z);
                        if (target.matcher().mode() != BlockEntry.MatchBy.TYPE
                                && !target.matcher().matches(BlockMatcher.Seen.of(block)))
                            continue;
                        show(glow, pos, block, target.color(), null, Long.MAX_VALUE, target.range(), target.inMine());
                    }
                }
            }
        }
    }

    private void show(Glow glow, Pos pos, Block block, Color color, @Nullable UUID only, long expires,
            @Nullable Double range, @Nullable Boolean inMine) {
        Double blocks = range != null ? range : glow.range;
        boolean onlyInMine = only == null && (inMine != null ? inMine : glow.inMine);
        boolean hidden = only != null || onlyInMine;
        BlockDisplay display = block.getWorld().spawn(block.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(block.getBlockData());
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(color);
            if (blocks != null)
                d.setViewRange((float) (blocks / VIEW_RANGE_BLOCKS));
            if (hidden)
                d.setVisibleByDefault(false);
            // A little smaller and inside the block: hidden by it, only the outline shows
            d.setTransformation(new Transformation(new Vector3f(0.002f, 0.002f, 0.002f), new AxisAngle4f(),
                    new Vector3f(0.996f, 0.996f, 0.996f), new AxisAngle4f()));
        });
        if (only != null) {
            Player player = Bukkit.getPlayer(only);
            if (player != null)
                player.showEntity(plugin, display);
        } else if (onlyInMine) {
            for (UUID viewer : glow.viewers) {
                Player player = Bukkit.getPlayer(viewer);
                if (player != null)
                    player.showEntity(plugin, display);
            }
        }
        glow.shown.put(pos, new Shown(display, only, onlyInMine, expires));
        byPosition.put(pos, glow);
    }

    private void unglow(Pos pos) {
        Glow glow = byPosition.remove(pos);
        if (glow == null)
            return;
        Shown shown = glow.shown.remove(pos);
        if (shown != null)
            shown.display().remove();
    }

    /** {@code glow-in-mine}: shows that glow to players who came into the mine, hides it from those who left. */
    private void updateViewers() {
        for (Glow glow : glows.values()) {
            if (glow.shown.values().stream().noneMatch(Shown::inMine) && glow.viewers.isEmpty())
                continue;
            Set<UUID> inside = new HashSet<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (glow.compiled.contains(player.getLocation()))
                    inside.add(player.getUniqueId());
            }
            for (UUID id : inside) {
                if (glow.viewers.contains(id))
                    continue;
                Player player = Bukkit.getPlayer(id);
                if (player != null)
                    glow.shown.values().stream().filter(Shown::inMine)
                            .forEach(shown -> player.showEntity(plugin, shown.display()));
            }
            for (UUID id : glow.viewers) {
                if (inside.contains(id))
                    continue;
                Player player = Bukkit.getPlayer(id);
                if (player != null)
                    glow.shown.values().stream().filter(Shown::inMine)
                            .forEach(shown -> player.hideEntity(plugin, shown.display()));
            }
            glow.viewers.clear();
            glow.viewers.addAll(inside);
        }
    }

    /** Glow of rules that ran out. */
    private void expire() {
        for (Glow glow : glows.values()) {
            Iterator<Map.Entry<Pos, Shown>> it = glow.shown.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Pos, Shown> entry = it.next();
                if (entry.getValue().expires() > tick)
                    continue;
                entry.getValue().display().remove();
                it.remove();
                byPosition.remove(entry.getKey());
            }
        }
    }

    private void check() {
        for (Glow glow : glows.values()) {
            Iterator<Map.Entry<Pos, Shown>> it = glow.shown.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Pos, Shown> entry = it.next();
                Pos pos = entry.getKey();
                BlockDisplay display = entry.getValue().display();
                if (!pos.world().isChunkLoaded(pos.x() >> 4, pos.z() >> 4))
                    continue;
                if (display.isValid() && pos.world().getType(pos.x(), pos.y(), pos.z())
                        == display.getBlock().getMaterial())
                    continue;
                display.remove();
                it.remove();
                byPosition.remove(pos);
            }
        }
    }

    // ---- Events ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        unglow(new Pos(block.getWorld(), block.getX(), block.getY(), block.getZ()));
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        for (Glow glow : glows.values()) {
            for (Area area : glow.areas) {
                if (area.touches(chunk.getWorld(), chunk.getX(), chunk.getZ())) {
                    jobs.add(new Job(glow, chunk.getWorld(), chunk.getX(), chunk.getZ()));
                    break;
                }
            }
        }
    }

    /** The displays don't stay with the chunk: block entries glow again when it loads, glow of rules is gone. */
    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        for (Glow glow : glows.values()) {
            Iterator<Map.Entry<Pos, Shown>> it = glow.shown.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Pos, Shown> entry = it.next();
                Pos pos = entry.getKey();
                if (pos.world().equals(chunk.getWorld()) && pos.x() >> 4 == chunk.getX()
                        && pos.z() >> 4 == chunk.getZ()) {
                    entry.getValue().display().remove();
                    it.remove();
                    byPosition.remove(pos);
                }
            }
        }
    }
}
