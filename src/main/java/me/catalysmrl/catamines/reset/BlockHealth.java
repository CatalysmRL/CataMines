package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.LegacyColors;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineState;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.World;
import me.catalysmrl.catamines.utils.Attributes;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code hardness} and {@code hits} of block entries. Main thread only.
 * <ul>
 *   <li>Hardness: while a player digs such a block, their break speed is scaled for it (an attribute modifier, so
 *   the game itself shows the slower breaking).</li>
 *   <li>Hits: every hit but the last is a cancelled break. The block keeps cracks for everyone nearby and shows its
 *   hits left to the players hitting it ({@code hit-display}): each sees it in their own language (and a text on
 *   their own side), and it changes for all of them with every hit, whoever hits. Damage is kept until the block breaks or the mine
 *   resets; it isn't saved over restarts.</li>
 * </ul>
 */
public final class BlockHealth {

    /** How long the hits left stay shown after the last hit. */
    private static final long SHOW_TICKS = 60;
    /** Players this close see the cracks. */
    private static final double CRACK_DISTANCE = 48;
    private static final int BAR_LENGTH = 10;

    private final Plugin plugin;
    private final NamespacedKey hardnessKey;
    /** Damaged blocks per mine: the block type and the hits it took. */
    private final Map<String, Map<MineState.Pos, Damage>> damage = new HashMap<>();
    /** The block each player hit last and how they see its hits left, until it fades out. */
    private final Map<UUID, Watch> watching = new HashMap<>();

    /** A damaged block: its type, the hits it took and its mine's settings for showing them. */
    private record Damage(String type, int hits, int maxHits, Block block, MineSettings settings) {
        MineSettings.HitDisplay display() {
            return settings.hitDisplay() == null ? MineSettings.HitDisplay.TEXT : settings.hitDisplay();
        }

        /** Whether {@code player} is close enough to see the hits left without hitting it ({@code hit-range}). */
        boolean inRange(Player player) {
            Double range = settings.hitRange();
            if (range == null || player.getWorld() != block.getWorld())
                return false;
            return player.getLocation().distanceSquared(block.getLocation().add(0.5, 0.5, 0.5)) <= range * range;
        }
    }

    /** The hardness each player's break speed is scaled for right now (missing = normal). */
    private final Map<UUID, Double> hardness = new HashMap<>();

    /**
     * Hardness a rule gave a mine's blocks for one player ({@code hardness} action): it stays while they mine there,
     * so their speed doesn't jump back mid-dig (the server judges a dig by the speed at its end).
     *
     * @param at where they clicked, to forget it once they walk away
     */
    private record HardnessOverride(String mine, double value, org.bukkit.Location at) {
    }

    /** How far from the last click a rule's hardness still counts, for blocks outside the mine. */
    private static final double OVERRIDE_RANGE = 8;

    private final Map<UUID, HardnessOverride> overrides = new HashMap<>();
    /** The mine block each player is digging right now. */
    private final Map<UUID, Block> digging = new HashMap<>();

    /** Ticks the game waits after a break before digging on. */
    private static final int DIG_DELAY = 5;
    /** Far enough for any reach; only used to check the player still looks at the block. */
    private static final int DIG_RANGE = 16;
    /** Players digging on at a block after a hit that didn't break it. */
    private final Map<UUID, Digging> afterHit = new HashMap<>();

    private static final class Digging {
        final Block block;
        int swings;

        Digging(Block block) {
            this.block = block;
        }
    }

    /**
     * A player's view of a damaged block's hits left: their own floating text, boss bar or action bar. It stays while
     * they keep hitting the block (or shortly after) or while they are within its {@code hit-range}.
     */
    private static final class Watch {
        final Player viewer;
        final MineState.Pos pos;
        /** Until this tick they count as hitting the block. */
        long activeUntil;
        @Nullable TextDisplay text;
        @Nullable BossBar bar;
        /** The action bar text last sent, to clear it when the watch ends. */
        @Nullable Component actionBar;
        /** When to send the action bar again, before the game fades it out. */
        long resendAt;

        Watch(Player viewer, MineState.Pos pos) {
            this.viewer = viewer;
            this.pos = pos;
        }

        void remove() {
            if (text != null && text.isValid())
                text.remove();
            if (bar != null)
                viewer.hideBossBar(bar);
            if (actionBar != null)
                ActionBars.clear(viewer, actionBar);
        }
    }

    /** How long after their last hit or swing at the block the players hitting it still see the text or boss bar. */
    private static final long IDLE_TICKS = SHOW_TICKS;
    /** The same for the action bar: it goes away right after they stop digging. */
    private static final long ACTIONBAR_IDLE_TICKS = 10;
    /** The game fades an action bar out after 3 seconds: it is sent again this often. */
    private static final long ACTIONBAR_RESEND_TICKS = 20;
    /** How often players within {@code hit-range} are looked for, and floating texts follow their viewer. */
    private static final long SCAN_TICKS = 5;
    private long tick;

    public BlockHealth(Plugin plugin) {
        this.plugin = plugin;
        this.hardnessKey = new NamespacedKey(plugin, "hardness");
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    // ---- Hardness ----

    /**
     * Scales a player's break speed for the hardness of the block they look at or dig (1 = normal). Only changes the
     * attribute when the hardness changes.
     */
    public void setHardness(Player player, double value) {
        Double current = hardness.get(player.getUniqueId());
        if (current == null ? value == 1 : current == value)
            return;
        AttributeInstance speed = Attributes.BLOCK_BREAK_SPEED == null ? null
                : player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
        if (speed == null)
            return;
        speed.removeModifier(hardnessKey);
        if (value == 1) {
            hardness.remove(player.getUniqueId());
        } else {
            speed.addTransientModifier(new AttributeModifier(hardnessKey, 1 / value - 1,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            hardness.put(player.getUniqueId(), value);
        }
    }

    /** Makes the blocks of {@code mine} this hard for {@code player} until they click again or go elsewhere. */
    public void overrideHardness(Player player, String mine, Block block, double value) {
        overrides.put(player.getUniqueId(), new HardnessOverride(mine, value, block.getLocation()));
        setHardness(player, value);
    }

    /** The hardness a rule gave the blocks of {@code mine} for {@code player}, or null. */
    public @Nullable Double override(Player player, String mine) {
        HardnessOverride found = overrides.get(player.getUniqueId());
        return found != null && found.mine().equals(mine) ? found.value() : null;
    }

    /** The player's hardness from a rule while they are near where they got it, or null. */
    public @Nullable Double overrideNearby(Player player) {
        HardnessOverride found = overrides.get(player.getUniqueId());
        if (found == null)
            return null;
        org.bukkit.Location here = player.getLocation();
        if (here.getWorld() != found.at().getWorld() || here.distance(found.at()) > OVERRIDE_RANGE) {
            overrides.remove(player.getUniqueId());
            return null;
        }
        return found.value();
    }

    /** Forgets the player's override, without changing their break speed yet. */
    public void dropOverride(Player player) {
        overrides.remove(player.getUniqueId());
    }

    public boolean hasOverrides() {
        return !overrides.isEmpty();
    }

    /** Whether a rule gave {@code player} a hardness (until they click again or go elsewhere). */
    public boolean hasOverride(Player player) {
        return overrides.containsKey(player.getUniqueId());
    }

    /** Whether {@code player} is digging a block right now that is still there and they still look at. */
    public @Nullable Block digging(Player player) {
        Block block = digging.get(player.getUniqueId());
        if (block == null)
            return null;
        if (block.getType().isAir() || !block.equals(player.getTargetBlockExact(DIG_RANGE))) {
            digging.remove(player.getUniqueId());
            return null;
        }
        return block;
    }

    /** Normal break speed again (they left, or the server stopped while they were digging). */
    public void clearHardness(Player player) {
        overrides.remove(player.getUniqueId());
        digging.remove(player.getUniqueId());
        hardness.remove(player.getUniqueId());
        afterHit.remove(player.getUniqueId());
        AttributeInstance speed = Attributes.BLOCK_BREAK_SPEED == null ? null
                : player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
        if (speed != null)
            speed.removeModifier(hardnessKey);
    }

    // ---- Digging ----

    /**
     * A hit that didn't break the block. The game doesn't play the digging sound when the player keeps digging the
     * same block after it, so {@link #swung} plays it for them until they start over, stop or look away.
     */
    public void hitWithoutBreaking(Player player, Block block) {
        afterHit.put(player.getUniqueId(), new Digging(block));
    }

    /**
     * A player swung their arm (every tick while digging): the digging sound after a hit, like the game's, and their
     * hits left stay shown while they dig the block.
     */
    public void swung(Player player) {
        Digging digging = afterHit.get(player.getUniqueId());
        Watch watch = watching.get(player.getUniqueId());
        if (digging == null && watch == null)
            return;
        Block target = player.getTargetBlockExact(DIG_RANGE);
        if (watch != null) {
            Damage damage = damageAt(watch.pos);
            if (damage != null && damage.block().equals(target))
                watch.activeUntil = Math.max(watch.activeUntil, tick + idleTicks(damage));
            else if (damage != null && damage.display() == MineSettings.HitDisplay.ACTIONBAR)
                watch.activeUntil = tick; // looked away
        }
        if (digging == null)
            return;
        Block block = digging.block;
        if (damageAt(pos(block)) == null || !block.equals(target)) {
            afterHit.remove(player.getUniqueId());
            return;
        }
        digging.swings++;
        // The game waits a few ticks after a break before digging on, then plays the sound every 4 ticks
        if (digging.swings > DIG_DELAY && (digging.swings - DIG_DELAY - 1) % 4 == 0) {
            SoundGroup sounds = block.getBlockData().getSoundGroup();
            player.playSound(block.getLocation().add(0.5, 0.5, 0.5), sounds.getHitSound(), SoundCategory.BLOCKS,
                    (sounds.getVolume() + 1) / 8, sounds.getPitch() * 0.5f);
        }
    }

    /** A player started digging: they see their own cracks, not the hit cracks on top of them. */
    public void startedDigging(Player player, Block block) {
        afterHit.remove(player.getUniqueId());
        digging.put(player.getUniqueId(), block);
        if (damageAt(pos(block)) != null)
            player.sendBlockDamage(block.getLocation(), 0, source(pos(block)));
    }

    /** A player stopped digging without breaking: the hit cracks show again. */
    public void stoppedDigging(Player player, Block block) {
        afterHit.remove(player.getUniqueId());
        digging.remove(player.getUniqueId());
        Damage damage = damageAt(pos(block));
        if (damage == null)
            return;
        player.sendBlockDamage(block.getLocation(), damage.hits() / (float) damage.maxHits(), source(pos(block)));
        Watch watch = watching.get(player.getUniqueId());
        if (watch != null && watch.pos.equals(pos(block)) && damage.display() == MineSettings.HitDisplay.ACTIONBAR)
            watch.activeUntil = tick; // the action bar goes away right away, not after the game's fade
    }

    /** The player broke the block with its last hit (its hits left already went away for everyone). */
    public void broken(Player player) {
        afterHit.remove(player.getUniqueId());
    }

    private @Nullable Damage damageAt(MineState.Pos pos) {
        for (Map<MineState.Pos, Damage> blocks : damage.values()) {
            Damage found = blocks.get(pos);
            if (found != null)
                return found;
        }
        return null;
    }

    // ---- Hits ----

    /**
     * Counts a hit on a block of {@code mine} that needs {@code maxHits} hits.
     *
     * @param settings the mine's settings, for showing the hits left
     * @return the hits it took so far, this one included; {@code maxHits} means it breaks now
     */
    public int hit(Mine mine, Block block, String type, int maxHits, MineSettings settings) {
        Map<MineState.Pos, Damage> blocks = damage.computeIfAbsent(mine.name(), k -> new HashMap<>());
        MineState.Pos pos = pos(block);
        Damage before = blocks.get(pos);
        // Another block there now (it was replaced): start over
        int hits = (before != null && before.type().equals(type) ? before.hits() : 0) + 1;
        if (hits >= maxHits) {
            blocks.remove(pos);
            forget(pos, block);
            return maxHits;
        }
        blocks.put(pos, new Damage(type, hits, maxHits, block, settings));
        cracks(block, pos, hits / (float) maxHits);
        return hits;
    }

    /**
     * Shows the block's hits left to the player who hit it, and updates them for everyone else who sees them: players
     * who hit it shortly before, and players within the mine's {@code hit-range}.
     */
    public void show(Player player, Block block) {
        MineState.Pos pos = pos(block);
        Damage damage = damageAt(pos);
        if (damage == null || damage.display() == MineSettings.HitDisplay.NONE)
            return;
        Watch own = watch(player, pos);
        own.activeUntil = tick + idleTicks(damage);
        for (Watch watch : List.copyOf(watching.values()))
            if (watch.pos.equals(pos) && watch.viewer.isOnline())
                render(watch, damage);
    }

    /** The player's watch of the block at {@code pos}, replacing the one of another block. */
    private Watch watch(Player player, MineState.Pos pos) {
        Watch watch = watching.get(player.getUniqueId());
        if (watch == null || !watch.pos.equals(pos)) {
            if (watch != null)
                watch.remove();
            watch = new Watch(player, pos);
            watching.put(player.getUniqueId(), watch);
        }
        return watch;
    }

    private static long idleTicks(Damage damage) {
        return damage.display() == MineSettings.HitDisplay.ACTIONBAR ? ACTIONBAR_IDLE_TICKS : IDLE_TICKS;
    }

    /** Shows the hits left of {@code damage} to the watch's player, in their language. */
    private void render(Watch watch, Damage damage) {
        Player viewer = watch.viewer;
        int hitsLeft = damage.maxHits() - damage.hits();
        Component text = text(viewer, hitsLeft, damage.maxHits(), damage.settings().hitText());
        switch (damage.display()) {
            case ACTIONBAR -> {
                ActionBars.send(viewer, text);
                watch.actionBar = text;
                watch.resendAt = tick + ACTIONBAR_RESEND_TICKS;
            }
            case BOSSBAR -> {
                float progress = Math.clamp(hitsLeft / (float) damage.maxHits(), 0, 1);
                if (watch.bar == null) {
                    watch.bar = BossBar.bossBar(text, progress, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                    viewer.showBossBar(watch.bar);
                } else {
                    watch.bar.name(text);
                    watch.bar.progress(progress);
                }
            }
            case TEXT -> {
                Block block = damage.block();
                if (watch.text == null || !watch.text.isValid()) {
                    watch.text = block.getWorld().spawn(textLocation(block, viewer), TextDisplay.class, entity -> {
                        entity.setPersistent(false);
                        entity.setVisibleByDefault(false);
                        entity.setBillboard(Display.Billboard.CENTER);
                        entity.setTeleportDuration((int) SCAN_TICKS);
                        entity.text(text);
                    });
                    viewer.showEntity(plugin, watch.text);
                } else {
                    watch.text.teleport(textLocation(block, viewer));
                    watch.text.text(text);
                }
            }
            case NONE -> {
            }
        }
    }

    /**
     * Every tick: ends watches whose player stopped hitting and isn't within range, keeps action bars up, and every
     * few ticks gives players within a {@code hit-range} the nearest damaged block and moves texts to their side.
     */
    private void tick() {
        tick++;
        if (watching.isEmpty() && damage.isEmpty())
            return;
        for (Iterator<Watch> it = watching.values().iterator(); it.hasNext(); ) {
            Watch watch = it.next();
            Damage damage = damageAt(watch.pos);
            if (damage == null || !watch.viewer.isOnline()
                    || (tick >= watch.activeUntil && !damage.inRange(watch.viewer))) {
                watch.remove();
                it.remove();
            } else if (damage.display() == MineSettings.HitDisplay.ACTIONBAR && tick >= watch.resendAt) {
                render(watch, damage);
            }
        }
        if (tick % SCAN_TICKS != 0)
            return;
        for (Watch watch : watching.values()) {
            Damage damage = damageAt(watch.pos);
            if (damage != null && watch.text != null && watch.text.isValid())
                watch.text.teleport(textLocation(damage.block(), watch.viewer));
        }
        List<Damage> ranged = new ArrayList<>();
        for (Map<MineState.Pos, Damage> blocks : damage.values())
            for (Damage found : blocks.values())
                if (found.settings().hitRange() != null && found.display() != MineSettings.HitDisplay.NONE)
                    ranged.add(found);
        if (ranged.isEmpty())
            return;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            Watch current = watching.get(player.getUniqueId());
            if (current != null && tick < current.activeUntil)
                continue; // hitting a block: they see that one
            Damage nearest = null;
            double best = Double.MAX_VALUE;
            for (Damage found : ranged) {
                if (!found.inRange(player))
                    continue;
                double distance = player.getLocation().distanceSquared(found.block().getLocation());
                if (distance < best) {
                    best = distance;
                    nearest = found;
                }
            }
            if (nearest == null)
                continue;
            MineState.Pos pos = pos(nearest.block());
            if (current != null && current.pos.equals(pos))
                continue;
            render(watch(player, pos), nearest);
        }
    }

    /** The mine reset: its damage is gone, and with it the cracks and texts. */
    public void reset(Mine mine) {
        Map<MineState.Pos, Damage> blocks = damage.remove(mine.name());
        if (blocks == null)
            return;
        for (MineState.Pos pos : blocks.keySet()) {
            World world = plugin.getServer().getWorld(pos.world());
            if (world != null)
                forget(pos, world.getBlockAt(pos.x(), pos.y(), pos.z()));
        }
    }

    /** Removes everything shown (plugin disabled). */
    public void clear() {
        watching.values().forEach(Watch::remove);
        watching.clear();
        damage.clear();
        plugin.getServer().getOnlinePlayers().forEach(this::clearHardness);
    }

    private void forget(MineState.Pos pos, Block block) {
        cracks(block, pos, 0);
        watching.values().removeIf(watch -> {
            if (!watch.pos.equals(pos))
                return false;
            watch.remove();
            return true;
        });
    }

    private Component text(Player player, int hitsLeft, int maxHits, @Nullable String own) {
        TagResolver placeholders = TagResolver.resolver(
                Placeholder.unparsed("hp", String.valueOf(hitsLeft)),
                Placeholder.unparsed("max-hp", String.valueOf(maxHits)),
                Placeholder.component("bar", bar(hitsLeft, maxHits)));
        return own != null ? Lang.get().parseSettingText(LegacyColors.toMiniMessage(own), player, placeholders)
                : (maxHits > BAR_LENGTH ? Message.MINE_HIT_MANY : Message.MINE_HIT).component(player, placeholders);
    }

    /** {@code ■■■■■■□□□□}-style bar of the hits left, at most {@value BAR_LENGTH} long. */
    private static Component bar(int hitsLeft, int maxHits) {
        int length = Math.min(maxHits, BAR_LENGTH);
        int full = (int) Math.ceil(hitsLeft / (double) maxHits * length);
        return Component.text()
                .append(Component.text("■".repeat(full), NamedTextColor.GREEN))
                .append(Component.text("■".repeat(length - full), NamedTextColor.DARK_GRAY))
                .build();
    }

    /** Just outside the block, on the side the player is looking from. */
    private static Location textLocation(Block block, Player player) {
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        Vector toPlayer = player.getEyeLocation().toVector().subtract(center.toVector());
        if (toPlayer.lengthSquared() < 1e-6)
            return center.add(0, 0.8, 0);
        return center.add(toPlayer.normalize().multiply(0.8));
    }

    /** Shows the block's cracks (0 = none) to everyone near it. */
    private static void cracks(Block block, MineState.Pos pos, float progress) {
        Location location = block.getLocation();
        int source = source(pos);
        for (Iterator<Player> it = block.getWorld().getPlayers().iterator(); it.hasNext(); ) {
            Player player = it.next();
            if (player.getLocation().distanceSquared(location) <= CRACK_DISTANCE * CRACK_DISTANCE)
                player.sendBlockDamage(location, progress, source);
        }
    }

    /** A made-up digger per block, so several damaged blocks show their cracks at once. */
    private static int source(MineState.Pos pos) {
        return -1 - (pos.hashCode() & 0x3fffffff);
    }

    private static MineState.Pos pos(Block block) {
        return new MineState.Pos(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }
}
