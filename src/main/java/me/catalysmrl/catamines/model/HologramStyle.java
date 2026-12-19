package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * How a hologram's text looks. Every value may be null: a line's style falls back to its hologram's, the hologram's to
 * the defaults (the look holograms had before they had a style).
 *
 * @param size         how big the text is, 1 = normal (0.1 to 10)
 * @param shadow       the text's drop shadow
 * @param outline      a color name or {@code #rrggbb} drawn around the letters, {@code none} for none
 * @param outlineWidth how thick the outline is, in the font's pixels (1 to 3)
 * @param background   {@code default} (Minecraft's see-through black), {@code none}, {@code #rrggbb} or
 *                     {@code #aarrggbb} (with its opacity)
 * @param opacity      how solid the text is, in percent (10 to 100)
 * @param brightness   the light level it's drawn with (0 to 15), none for the light where it is
 * @param seeThrough   shown through blocks
 * @param align        {@code left}, {@code center} or {@code right}: lines of one text block to each other
 * @param lineWidth    how wide (in the font's pixels) a line gets before it wraps (10 to 1000)
 */
public record HologramStyle(@Nullable Double size, @Nullable Boolean shadow, @Nullable String outline,
        @Nullable Integer outlineWidth, @Nullable String background, @Nullable Integer opacity,
        @Nullable Integer brightness, @Nullable Boolean seeThrough, @Nullable String align,
        @Nullable Integer lineWidth) {

    public static final HologramStyle NONE = new HologramStyle(null, null, null, null, null, null, null, null, null,
            null);

    /** The keys in a mine file, in the order they're written. */
    public static final List<String> KEYS = List.of("size", "shadow", "outline", "outline-width", "background",
            "opacity", "brightness", "see-through", "align", "line-width");

    public static final List<String> ALIGNS = List.of("left", "center", "right");

    public static final double MIN_SIZE = 0.1, MAX_SIZE = 10;

    public boolean isNone() {
        return equals(NONE);
    }

    /** This style with what it doesn't set taken from {@code base}. */
    public HologramStyle over(HologramStyle base) {
        return new HologramStyle(size != null ? size : base.size, shadow != null ? shadow : base.shadow,
                outline != null ? outline : base.outline, outlineWidth != null ? outlineWidth : base.outlineWidth,
                background != null ? background : base.background, opacity != null ? opacity : base.opacity,
                brightness != null ? brightness : base.brightness, seeThrough != null ? seeThrough : base.seeThrough,
                align != null ? align : base.align, lineWidth != null ? lineWidth : base.lineWidth);
    }

    // ---- With the defaults ----

    public double sizeOrDefault() {
        return size == null ? 1 : size;
    }

    public boolean shadowOrDefault() {
        return shadow == null || shadow;
    }

    /** The outline color, or null for none. */
    public @Nullable String outlineColor() {
        return outline == null || outline.equalsIgnoreCase("none") ? null : outline;
    }

    public int outlineWidthOrDefault() {
        return outlineWidth == null ? 1 : outlineWidth;
    }

    public String backgroundOrDefault() {
        return background == null ? "default" : background;
    }

    public int opacityOrDefault() {
        return opacity == null ? 100 : opacity;
    }

    public boolean seeThroughOrDefault() {
        return seeThrough != null && seeThrough;
    }

    public String alignOrDefault() {
        return align == null ? "center" : align;
    }

    public int lineWidthOrDefault() {
        return lineWidth == null ? 200 : lineWidth;
    }

    // ---- Checks (null: fine) ----

    /** A color for an outline or a glow: a chat color name or {@code #rrggbb}. */
    public static boolean isColor(String value) {
        return Drops.Effects.COLORS.contains(value.toLowerCase(Locale.ROOT)) || value.matches("#[0-9a-fA-F]{6}");
    }

    public static boolean isBackground(String value) {
        return value.equalsIgnoreCase("default") || value.equalsIgnoreCase("none")
                || value.matches("#[0-9a-fA-F]{6}") || value.matches("#[0-9a-fA-F]{8}");
    }

    /**
     * The background as ARGB, or null for Minecraft's default. {@code #rrggbb} is drawn like the default background
     * (a quarter solid), {@code #aarrggbb} as given.
     */
    public static @Nullable Integer argb(String background) {
        if (background.equalsIgnoreCase("default"))
            return null;
        if (background.equalsIgnoreCase("none"))
            return 0;
        long value = Long.parseLong(background.substring(1), 16);
        return background.length() == 7 ? (int) (0x40000000L | value) : (int) value;
    }

    // ---- Copies ----

    public HologramStyle withSize(@Nullable Double size) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withShadow(@Nullable Boolean shadow) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withOutline(@Nullable String outline, @Nullable Integer outlineWidth) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withBackground(@Nullable String background) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withOpacity(@Nullable Integer opacity) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withBrightness(@Nullable Integer brightness) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withSeeThrough(@Nullable Boolean seeThrough) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withAlign(@Nullable String align) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    public HologramStyle withLineWidth(@Nullable Integer lineWidth) {
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }
}
