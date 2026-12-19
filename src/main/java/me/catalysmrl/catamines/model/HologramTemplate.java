package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * What a hologram shows and how, without where: a hologram's own, a preset ({@code presets} in
 * {@code holograms.yml}) or the default ({@code defaults} there). Everything may be unset (null, empty lines):
 * then it comes from the next one, a hologram's own over its preset over the default over the built-in values.
 *
 * @param lines       top to bottom; empty for the next one's (in the end the language file's)
 * @param style       how its text looks (lines can change it for themselves)
 * @param facing      how it turns to the players looking at it
 * @param yaw         with {@link Facing#FIXED}: where it faces (degrees, 0 = south)
 * @param pitch       with {@link Facing#FIXED}: tilted forward (positive) or back
 * @param viewRange   how far away it's seen (blocks, 1 to 512)
 * @param spacing     extra room between lines (blocks, -1 to 2)
 * @param floatHeight how far it floats up and down (blocks, 0 = still, up to 5)
 * @param floatTicks  how long floating up and down once takes (ticks)
 * @param spinTicks   how long one turn of the whole hologram takes (ticks), 0 for none
 */
public record HologramTemplate(List<HologramLine> lines, HologramStyle style, @Nullable Facing facing,
        @Nullable Float yaw, @Nullable Float pitch, @Nullable Double viewRange, @Nullable Double spacing,
        @Nullable Double floatHeight, @Nullable Integer floatTicks, @Nullable Integer spinTicks) {

    public static final HologramTemplate NONE = new HologramTemplate(List.of(), HologramStyle.NONE, null, null, null,
            null, null, null, null, null);

    public static final int DEFAULT_FLOAT_TICKS = 60;

    /** How it turns to players (Minecraft's billboard). */
    public enum Facing {
        /** Always faces the player. */
        PLAYER,
        /** Turns left and right to the player, stays upright. */
        VERTICAL,
        /** Tilts up and down to the player, doesn't turn. */
        HORIZONTAL,
        /** Doesn't move: {@code yaw} and {@code pitch}. */
        FIXED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static @Nullable Facing parse(String text) {
            for (Facing facing : values()) {
                if (facing.key().equalsIgnoreCase(text.trim()))
                    return facing;
            }
            return null;
        }
    }

    public HologramTemplate {
        lines = List.copyOf(lines);
        Objects.requireNonNull(style);
    }

    public boolean isNone() {
        return equals(NONE);
    }

    /** This with what it doesn't set taken from {@code base} (lines as a whole, everything else key by key). */
    public HologramTemplate over(HologramTemplate base) {
        return new HologramTemplate(lines.isEmpty() ? base.lines : lines, style.over(base.style),
                facing != null ? facing : base.facing, yaw != null ? yaw : base.yaw, pitch != null ? pitch : base.pitch,
                viewRange != null ? viewRange : base.viewRange, spacing != null ? spacing : base.spacing,
                floatHeight != null ? floatHeight : base.floatHeight, floatTicks != null ? floatTicks : base.floatTicks,
                spinTicks != null ? spinTicks : base.spinTicks);
    }

    // ---- With the built-in defaults ----

    public Facing facingOrDefault() {
        return facing == null ? Facing.PLAYER : facing;
    }

    public float yawOrDefault() {
        return yaw == null ? 0 : yaw;
    }

    public float pitchOrDefault() {
        return pitch == null ? 0 : pitch;
    }

    public double spacingOrDefault() {
        return spacing == null ? 0 : spacing;
    }

    public double floatOrDefault() {
        return floatHeight == null ? 0 : floatHeight;
    }

    public int floatTicksOrDefault() {
        return floatTicks == null ? DEFAULT_FLOAT_TICKS : floatTicks;
    }

    /** How long one turn takes, or null if it doesn't spin. */
    public @Nullable Integer spin() {
        return spinTicks == null || spinTicks == 0 ? null : spinTicks;
    }

    /** Whether something of it moves (worked out on the effective template). */
    public boolean animated() {
        return floatOrDefault() != 0 || spin() != null
                || lines.stream().anyMatch(l -> l instanceof HologramLine.Item item && item.spinTicks() != null);
    }

    // ---- Copies ----

    public HologramTemplate withLines(List<HologramLine> lines) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withStyle(HologramStyle style) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withFacing(@Nullable Facing facing, @Nullable Float yaw, @Nullable Float pitch) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withViewRange(@Nullable Double viewRange) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withSpacing(@Nullable Double spacing) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withFloat(@Nullable Double floatHeight, @Nullable Integer floatTicks) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }

    public HologramTemplate withSpin(@Nullable Integer spinTicks) {
        return new HologramTemplate(lines, style, facing, yaw, pitch, viewRange, spacing, floatHeight, floatTicks,
                spinTicks);
    }
}
