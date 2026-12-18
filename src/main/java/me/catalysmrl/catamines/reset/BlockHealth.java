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
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * {@code hardness} and {@code hits} of block entries. Main thread only.
 * <ul>
 *   <li>Hardness: while a player digs such a block, their break speed is scaled for it (an attribute modifier, so
 *   the game itself shows the slower breaking).</li>
 *   <li>Hits: every hit but the last is a cancelled break. The block keeps cracks for everyone nearby and shows its
 *   hits left to the player hitting it ({@code hit-display}). Damage is kept until the block breaks or the mine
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
    private final Map<MineState.Pos, Shown> texts = new HashMap<>();
    private final Map<UUID, Shown> bars = new HashMap<>();

    private record Damage(String type, int hits, int maxHits) {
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

    /** A floating text or boss bar and the task that hides it. */
    private static final class Shown {
        @Nullable TextDisplay text;
        @Nullable BossBar bar;
        @Nullable Player barViewer;
        @Nullable BukkitTask hide;

        void remove() {
            if (hide != null)
                hide.cancel();
            if (text != null && text.isValid())
                text.remove();
            if (bar != null && barViewer != null)
                barViewer.hideBossBar(bar);
        }
    }

    public BlockHealth(Plugin plugin) {
        this.plugin = plugin;
        this.hardnessKey = new NamespacedKey(plugin, "hardness");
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

    /** A player swung their arm (every tick while digging): the digging sound after a hit, like the game's. */
    public void swung(Player player) {
        Digging digging = afterHit.get(player.getUniqueId());
        if (digging == null)
            return;
        Block block = digging.block;
        if (damageAt(pos(block)) == null || !block.equals(player.getTargetBlockExact(DIG_RANGE))) {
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
        if (damage != null)
            player.sendBlockDamage(block.getLocation(), damage.hits() / (float) damage.maxHits(), source(pos(block)));
    }

    /** The block was broken by its last hit: the boss bar goes away right away. */
    public void broken(Player player) {
        afterHit.remove(player.getUniqueId());
        Shown shown = bars.remove(player.getUniqueId());
        if (shown != null)
            shown.remove();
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
     * @return the hits it took so far, this one included; {@code maxHits} means it breaks now
     */
    public int hit(Mine mine, Block block, String type, int maxHits) {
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
        blocks.put(pos, new Damage(type, hits, maxHits));
        cracks(block, pos, hits / (float) maxHits);
        return hits;
    }

    /** Shows the hits left to the player who hit the block. */
    public void show(Player player, Block block, int hitsLeft, int maxHits, MineSettings settings) {
        MineSettings.HitDisplay display = settings.hitDisplay() == null ? MineSettings.HitDisplay.TEXT
                : settings.hitDisplay();
        if (display == MineSettings.HitDisplay.NONE)
            return;
        Component text = text(player, hitsLeft, maxHits, settings.hitText());
        if (display == MineSettings.HitDisplay.ACTIONBAR) {
            ActionBars.send(player, text);
            return;
        }
        if (display == MineSettings.HitDisplay.BOSSBAR) {
            Shown shown = bars.computeIfAbsent(player.getUniqueId(), k -> new Shown());
            float progress = Math.clamp(hitsLeft / (float) maxHits, 0, 1);
            if (shown.bar == null) {
                shown.bar = BossBar.bossBar(text, progress, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                shown.barViewer = player;
                player.showBossBar(shown.bar);
            } else {
                shown.bar.name(text);
                shown.bar.progress(progress);
            }
            hideLater(shown, () -> bars.remove(player.getUniqueId(), shown));
            return;
        }
        MineState.Pos pos = pos(block);
        Shown shown = texts.computeIfAbsent(pos, k -> new Shown());
        Location at = textLocation(block, player);
        if (shown.text == null || !shown.text.isValid()) {
            shown.text = block.getWorld().spawn(at, TextDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setVisibleByDefault(false);
                entity.setBillboard(Display.Billboard.CENTER);
                entity.text(text);
            });
        } else {
            shown.text.teleport(at);
            shown.text.text(text);
        }
        player.showEntity(plugin, shown.text);
        hideLater(shown, () -> texts.remove(pos, shown));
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
        texts.values().forEach(Shown::remove);
        texts.clear();
        bars.values().forEach(Shown::remove);
        bars.clear();
        damage.clear();
        plugin.getServer().getOnlinePlayers().forEach(this::clearHardness);
    }

    private void forget(MineState.Pos pos, Block block) {
        cracks(block, pos, 0);
        Shown shown = texts.remove(pos);
        if (shown != null)
            shown.remove();
    }

    private void hideLater(Shown shown, Runnable forget) {
        if (shown.hide != null)
            shown.hide.cancel();
        shown.hide = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            shown.hide = null;
            shown.remove();
            forget.run();
        }, SHOW_TICKS);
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
