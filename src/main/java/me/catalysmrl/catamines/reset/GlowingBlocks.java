package me.catalysmrl.catamines.reset;

import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.engine.GlowSpots;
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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
 * The mine only remembers where they are ({@link GlowSpots}). Each player sees the nearest ones: within
 * {@code glow-range}, at most {@code glow-limit}, and with {@code glow-in-mine} only while they're in the mine. This is
 * worked out again four times a second for players who moved or when the glowing blocks changed.
 * <p>
 * Blocks are loaded a bit before they're in range ({@link GlowSpots#loadRange}), and the player's game shows them once
 * they are (the display's view range). So they show up right away, not when the server gets to it.
 * <p>
 * A loaded block gets a display entity of itself, which all players it's loaded for share. It's a little smaller
 * than the block and inside it: the real block hides it, only its outline shows, and the cracks of mining stay
 * visible. The glow goes when the block is broken or changes, and with the next reset. Main thread only.
 */
public final class GlowingBlocks implements Listener {

    /** Time per tick for making display entities and looking through chunks. */
    private static final long BUDGET_NANOS = 3_000_000;
    /** How often what a player sees is worked out again. */
    private static final int LOOK_TICKS = 5;
    /** Blocks a player can move without a new look. */
    private static final double MOVED = 0.5;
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
     * How a block glows, and for whom.
     *
     * @param range  how close players must be to see it
     * @param inMine only players inside the mine see it
     * @param only   the one player who sees it; null for everyone
     */
    private record Kind(Material material, Color color, double range, boolean inMine, @Nullable UUID only) {
    }

    /** A display entity and the players who see it. */
    private record Shown(BlockDisplay display, Set<UUID> viewers) {
    }

    /** What a player sees of a mine's glow. */
    private static final class Viewer {
        /** Where they were at the last look; null: look again. */
        @Nullable Location at;
        boolean inside;
        /** {@link Glow#version} at the last look. */
        long version;
        final Set<Pos> seen = new HashSet<>();
        /** What they should see too, near to far: made as the time per tick allows. */
        final ArrayDeque<Pos> waiting = new ArrayDeque<>();
    }

    /** A mine's glowing blocks. */
    private static final class Glow {
        final CompiledMine compiled;
        final List<Area> areas;
        final double range;
        final boolean inMine;
        final int limit;
        final Map<World, GlowSpots> spots = new HashMap<>();
        /** The kinds of the {@link #spots}, by number. */
        final List<Kind> kinds = new ArrayList<>();
        final Map<Kind, Integer> kindNumbers = new HashMap<>();
        double farthest;
        /** Glow of rules that ends: when. */
        final Map<Pos, Long> expires = new HashMap<>();
        final Map<Pos, Shown> shown = new HashMap<>();
        final Map<UUID, Viewer> viewers = new HashMap<>();
        /** Goes up when the glowing blocks change. */
        long version;

        Glow(CompiledMine compiled, List<Area> areas) {
            this.compiled = compiled;
            this.areas = areas;
            MineSettings settings = compiled.definition().settings().orElse(MineSettings.BUILT_IN);
            this.range = settings.glowRange();
            this.inMine = MineSettings.on(settings.glowInMine());
            this.limit = settings.glowLimit();
        }

        /** @return false if it glows already */
        boolean add(Pos pos, Kind kind) {
            Integer number = kindNumbers.get(kind);
            if (number == null) {
                if (kinds.size() > Short.MAX_VALUE)
                    return false;
                number = kinds.size();
                kinds.add(kind);
                kindNumbers.put(kind, number);
                farthest = Math.max(farthest, kind.range());
            }
            if (!spots.computeIfAbsent(pos.world(), w -> new GlowSpots()).add(pos.x(), pos.y(), pos.z(), number))
                return false;
            version++;
            return true;
        }

        /** How the block there glows, or null if it doesn't. */
        @Nullable Kind kind(Pos pos) {
            GlowSpots there = spots.get(pos.world());
            int number = there == null ? -1 : there.kind(pos.x(), pos.y(), pos.z());
            return number < 0 ? null : kinds.get(number);
        }

        /** The block doesn't glow anymore. */
        void remove(Pos pos) {
            GlowSpots there = spots.get(pos.world());
            if (there == null || !there.remove(pos.x(), pos.y(), pos.z()))
                return;
            version++;
            expires.remove(pos);
        }
    }

    private record Job(Glow glow, World world, int chunkX, int chunkZ) {
    }

    private final Plugin plugin;
    private final Map<String, Glow> glows = new HashMap<>();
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
        Glow glow = new Glow(compiled, areas);
        glows.put(mine.name(), glow);
        Set<Job> chunks = new HashSet<>();
        for (Area area : areas) {
            for (int cx = area.min().x() >> 4; cx <= area.max().x() >> 4; cx++) {
                for (int cz = area.min().z() >> 4; cz <= area.max().z() >> 4; cz++) {
                    if (area.world().isChunkLoaded(cx, cz))
                        chunks.add(new Job(glow, area.world(), cx, cz));
                }
            }
        }
        // The chunks near players first
        Map<Job, Double> distances = new HashMap<>();
        chunks.forEach(job -> distances.put(job, playerDistance(job)));
        chunks.stream().sorted(Comparator.comparingDouble(distances::get)).forEach(jobs::add);
    }

    /** The squared distance (sideways) from the middle of the chunk to the nearest player. */
    private static double playerDistance(Job job) {
        double best = Double.POSITIVE_INFINITY;
        for (Player player : job.world().getPlayers()) {
            Location at = player.getLocation();
            double dx = at.getX() - (job.chunkX() * 16 + 8);
            double dz = at.getZ() - (job.chunkZ() * 16 + 8);
            best = Math.min(best, dx * dx + dz * dz);
        }
        return best;
    }

    /**
     * The {@code glow} action: makes a block glow, until it's broken or the mine resets.
     *
     * @param ticks  how long; {@link Long#MAX_VALUE} for as long as the block is there
     * @param only   the one player who sees it; null for everyone the mine shows its glow to
     * @param range  how close players must be to see it; null for the mine's {@code glow-range}
     * @param inMine only players inside the mine see it; null for the mine's {@code glow-in-mine}
     * @return false if it can't (air or already glowing)
     */
    public boolean glow(Mine mine, CompiledMine compiled, Block block, Color color, long ticks, @Nullable Player only,
            @Nullable Double range, @Nullable Boolean inMine) {
        if (block.getType().isAir())
            return false;
        Glow glow = glows.computeIfAbsent(mine.name(), name -> new Glow(compiled, List.of()));
        Pos pos = pos(block);
        if (!glow.add(pos, kind(glow, block.getType(), color, range, inMine, only)))
            return false;
        if (ticks != Long.MAX_VALUE)
            glow.expires.put(pos, tick + ticks);
        return true;
    }

    /**
     * A block a rule put into the mine ({@code setblock}): it glows if its entry or block-settings say so, like the
     * blocks of a reset. A glow left from the block that was there goes.
     */
    public void placed(String mine, Block block) {
        Glow glow = glows.get(mine);
        if (glow == null)
            return;
        Pos pos = pos(block);
        Kind old = glow.kind(pos);
        if (old != null) {
            if (old.material() == block.getType())
                return;
            unglow(glow, pos);
        }
        if (block.getType().isAir())
            return;
        BlockVector3 at = BlockVector3.at(block.getX(), block.getY(), block.getZ());
        for (Area area : glow.areas) {
            if (!area.world().equals(block.getWorld()) || !area.covers(at))
                continue;
            for (Target target : area.targets()) {
                if (target.material() != block.getType() || (target.matcher().mode() != BlockEntry.MatchBy.TYPE
                        && !target.matcher().matches(BlockMatcher.Seen.of(block))))
                    continue;
                glow.add(pos, kind(glow, target));
                return;
            }
        }
    }

    private static Pos pos(Block block) {
        return new Pos(block.getWorld(), block.getX(), block.getY(), block.getZ());
    }

    private static Kind kind(Glow glow, Target target) {
        return kind(glow, target.material(), target.color(), target.range(), target.inMine(), null);
    }

    private static Kind kind(Glow glow, Material material, Color color, @Nullable Double range,
            @Nullable Boolean inMine, @Nullable Player only) {
        return new Kind(material, color, range != null ? range : glow.range,
                only == null && (inMine != null ? inMine : glow.inMine), only == null ? null : only.getUniqueId());
    }

    /** Takes the glow off the mine's blocks. */
    public void remove(String mine) {
        Glow glow = glows.remove(mine);
        if (glow == null)
            return;
        List.copyOf(glow.shown.keySet()).forEach(pos -> takeAway(glow, pos));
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
        if (tick % 10 == 0)
            expire();
        if (!glows.isEmpty()) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                // Not everyone in the same tick
                if ((tick + player.getEntityId()) % LOOK_TICKS == 0)
                    glows.values().forEach(glow -> look(glow, player));
            }
        }
        long until = System.nanoTime() + BUDGET_NANOS;
        for (Glow glow : glows.values())
            showWaiting(glow, until);
        while (!jobs.isEmpty() && System.nanoTime() < until)
            scan(jobs.poll());
        // Every 2 seconds: blocks that changed without being broken by a player (explosions, rules, commands)
        if (tick % 40 == 0)
            check();
    }

    private void scan(Job job) {
        Glow glow = job.glow();
        if (!job.world().isChunkLoaded(job.chunkX(), job.chunkZ()))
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
                        if (!area.covers(BlockVector3.at(x, y, z)))
                            continue;
                        Block block = world.getBlockAt(x, y, z);
                        if (target.matcher().mode() != BlockEntry.MatchBy.TYPE
                                && !target.matcher().matches(BlockMatcher.Seen.of(block)))
                            continue;
                        glow.add(new Pos(world, x, y, z), kind(glow, target));
                    }
                }
            }
        }
    }

    /** Works out which of the mine's glowing blocks the player sees now, if they moved or the blocks changed. */
    private void look(Glow glow, Player player) {
        Location at = player.getLocation();
        Viewer viewer = glow.viewers.get(player.getUniqueId());
        GlowSpots spots = glow.spots.get(player.getWorld());
        if (spots == null || !spots.isNear(at.getX(), at.getY(), at.getZ(), GlowSpots.loadRange(glow.farthest) + 3)) {
            if (viewer != null)
                forget(glow, player.getUniqueId());
            return;
        }
        boolean inside = glow.compiled.contains(at);
        if (viewer == null) {
            viewer = new Viewer();
            glow.viewers.put(player.getUniqueId(), viewer);
        } else if (viewer.at != null && viewer.version == glow.version && viewer.inside == inside
                && viewer.at.getWorld().equals(at.getWorld()) && viewer.at.distanceSquared(at) < MOVED * MOVED) {
            return;
        }
        viewer.at = at;
        viewer.inside = inside;
        viewer.version = glow.version;

        double[] ranges = new double[glow.kinds.size()];
        for (int i = 0; i < ranges.length; i++) {
            Kind kind = glow.kinds.get(i);
            boolean theirs = kind.only() == null ? inside || !kind.inMine()
                    : kind.only().equals(player.getUniqueId());
            ranges[i] = theirs ? kind.range() : -1;
        }
        World world = player.getWorld();
        Set<Pos> seen = viewer.seen;
        Set<Pos> now = new LinkedHashSet<>();
        for (GlowSpots.Spot spot : spots.visible(at.getX(), at.getY() + player.getEyeHeight(), at.getZ(), ranges,
                glow.limit, spot -> seen.contains(new Pos(world, spot.x(), spot.y(), spot.z()))))
            now.add(new Pos(world, spot.x(), spot.y(), spot.z()));
        for (Pos pos : List.copyOf(seen)) {
            if (!now.contains(pos))
                hide(glow, pos, player.getUniqueId());
        }
        viewer.waiting.clear();
        for (Pos pos : now) {
            if (!seen.contains(pos))
                viewer.waiting.add(pos);
        }
    }

    /** Shows players what they're waiting for, as long as there's time. */
    private void showWaiting(Glow glow, long until) {
        for (Map.Entry<UUID, Viewer> entry : glow.viewers.entrySet()) {
            Viewer viewer = entry.getValue();
            Player player = viewer.waiting.isEmpty() ? null : Bukkit.getPlayer(entry.getKey());
            if (player == null)
                continue;
            while (!viewer.waiting.isEmpty()) {
                if (System.nanoTime() >= until)
                    return;
                show(glow, viewer.waiting.poll(), player, viewer);
            }
        }
    }

    private void show(Glow glow, Pos pos, Player player, Viewer viewer) {
        Kind kind = glow.kind(pos);
        if (kind == null || !pos.world().isChunkLoaded(pos.x() >> 4, pos.z() >> 4))
            return; // broken since the look
        Shown shown = glow.shown.get(pos);
        if (shown == null) {
            Block block = pos.world().getBlockAt(pos.x(), pos.y(), pos.z());
            if (block.getType() != kind.material()) {
                glow.remove(pos); // changed without being broken by a player
                return;
            }
            shown = new Shown(display(block, kind), new HashSet<>());
            glow.shown.put(pos, shown);
        }
        player.showEntity(plugin, shown.display());
        shown.viewers().add(player.getUniqueId());
        viewer.seen.add(pos);
    }

    private static BlockDisplay display(Block block, Kind kind) {
        return block.getWorld().spawn(block.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(block.getBlockData());
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setGlowing(true);
            d.setGlowColorOverride(kind.color());
            d.setViewRange((float) (kind.range() / VIEW_RANGE_BLOCKS));
            // A little smaller and inside the block: hidden by it, only the outline shows
            d.setTransformation(new Transformation(new Vector3f(0.002f, 0.002f, 0.002f), new AxisAngle4f(),
                    new Vector3f(0.996f, 0.996f, 0.996f), new AxisAngle4f()));
        });
    }

    /** The player doesn't see it anymore; without anyone who does, the display goes. */
    private void hide(Glow glow, Pos pos, UUID id) {
        Viewer viewer = glow.viewers.get(id);
        if (viewer != null)
            viewer.seen.remove(pos);
        Shown shown = glow.shown.get(pos);
        if (shown == null || !shown.viewers().remove(id))
            return;
        Player player = Bukkit.getPlayer(id);
        if (player != null)
            player.hideEntity(plugin, shown.display());
        if (shown.viewers().isEmpty()) {
            shown.display().remove();
            glow.shown.remove(pos);
        }
    }

    /** Nobody sees it anymore. */
    private void takeAway(Glow glow, Pos pos) {
        Shown shown = glow.shown.remove(pos);
        if (shown == null)
            return;
        for (UUID id : shown.viewers()) {
            Viewer viewer = glow.viewers.get(id);
            if (viewer != null)
                viewer.seen.remove(pos);
            // Players in its world forget the display when it goes, others don't
            Player player = Bukkit.getPlayer(id);
            if (player != null && !player.getWorld().equals(pos.world()))
                player.hideEntity(plugin, shown.display());
        }
        shown.display().remove();
    }

    /** The player doesn't see any of the mine's glow anymore. */
    private void forget(Glow glow, UUID id) {
        Viewer viewer = glow.viewers.get(id);
        if (viewer == null)
            return;
        List.copyOf(viewer.seen).forEach(pos -> hide(glow, pos, id));
        glow.viewers.remove(id);
    }

    /** The block doesn't glow anymore. */
    private void unglow(Glow glow, Pos pos) {
        glow.remove(pos);
        takeAway(glow, pos);
    }

    /** Glow of rules that ran out. */
    private void expire() {
        for (Glow glow : glows.values()) {
            if (glow.expires.isEmpty())
                continue;
            List<Pos> over = new ArrayList<>();
            glow.expires.forEach((pos, end) -> {
                if (end <= tick)
                    over.add(pos);
            });
            over.forEach(pos -> unglow(glow, pos));
        }
    }

    private void check() {
        for (Glow glow : glows.values()) {
            for (Map.Entry<Pos, Shown> entry : List.copyOf(glow.shown.entrySet())) {
                Pos pos = entry.getKey();
                if (!pos.world().isChunkLoaded(pos.x() >> 4, pos.z() >> 4))
                    continue;
                Kind kind = glow.kind(pos);
                if (kind == null || pos.world().getType(pos.x(), pos.y(), pos.z()) != kind.material()) {
                    unglow(glow, pos);
                } else if (!entry.getValue().display().isValid()) {
                    takeAway(glow, pos); // removed by something else, like /kill: comes back with the next look
                    glow.version++;
                }
            }
        }
    }

    // ---- Events ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Pos pos = pos(event.getBlock());
        glows.values().forEach(glow -> unglow(glow, pos));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        glows.values().forEach(glow -> forget(glow, event.getPlayer().getUniqueId()));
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

    /** Block entries glow again when the chunk loads (its blocks can change until then), glow of rules is gone. */
    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        for (Glow glow : glows.values()) {
            GlowSpots spots = glow.spots.get(chunk.getWorld());
            if (spots == null)
                continue;
            for (Pos pos : List.copyOf(glow.shown.keySet())) {
                if (in(chunk, pos))
                    takeAway(glow, pos);
            }
            spots.removeChunk(chunk.getX(), chunk.getZ());
            glow.expires.keySet().removeIf(pos -> in(chunk, pos));
            glow.version++;
        }
    }

    private static boolean in(Chunk chunk, Pos pos) {
        return pos.world().equals(chunk.getWorld()) && pos.x() >> 4 == chunk.getX() && pos.z() >> 4 == chunk.getZ();
    }
}
