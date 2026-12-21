package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** One line of a hologram: text, or a floating item or block. */
public sealed interface HologramLine permits HologramLine.Text, HologramLine.Item {

    /** How long each frame of a text line shows, unless it says (in ticks). */
    int DEFAULT_FRAME_TICKS = 60;

    /**
     * Text (MiniMessage with rule placeholders). Several frames take turns.
     *
     * @param frames     the text, or the texts that take turns (at least one)
     * @param frameTicks how long each frame shows, null for {@link #DEFAULT_FRAME_TICKS}
     * @param style      its own look, over the hologram's
     */
    record Text(List<String> frames, @Nullable Integer frameTicks, HologramStyle style) implements HologramLine {

        public Text {
            frames = List.copyOf(frames);
            if (frames.isEmpty())
                throw new IllegalArgumentException("a text line needs a text");
            Objects.requireNonNull(style);
        }

        public static Text of(String text) {
            return new Text(List.of(text), null, HologramStyle.NONE);
        }

        /** Written as a plain string: one frame, no style. */
        public boolean plain() {
            return frames.size() == 1 && frameTicks == null && style.isNone();
        }

        public int frameTicksOrDefault() {
            return frameTicks == null ? DEFAULT_FRAME_TICKS : frameTicks;
        }

        /** The frame showing at this tick. */
        public String frame(long tick) {
            return frames.size() == 1 ? frames.getFirst()
                    : frames.get((int) ((tick / frameTicksOrDefault()) % frames.size()));
        }

        public Text withFrames(List<String> frames) {
            return new Text(frames, frameTicks, style);
        }

        public Text withStyle(HologramStyle style) {
            return new Text(frames, frameTicks, style);
        }
    }

    /**
     * A floating item ({@code item:}, anything an item string can be) or block ({@code block:}, with states).
     *
     * @param id         the item or block
     * @param block      whether it's a block
     * @param size       how big, 1 = a block (0.1 to 10)
     * @param spinTicks  how long one turn takes (in ticks), null for none
     * @param glow       a glowing outline: a chat color name or {@code #rrggbb}, null for none
     * @param brightness the light level it's drawn with (0 to 15), null for the light where it is
     */
    record Item(String id, boolean block, double size, @Nullable Integer spinTicks, @Nullable String glow,
            @Nullable Integer brightness) implements HologramLine {

        public Item {
            Objects.requireNonNull(id);
        }

        /** {@code item: icon}: the mine's icon, as in the menus (most often its main block). */
        public static final String ICON = "icon";
        /** {@code item: variant}: the icon of the variant the mine has now. */
        public static final String VARIANT = "variant";
        /** {@code item: next-variant}: the icon of the variant the next reset fills. */
        public static final String NEXT_VARIANT = "next-variant";
        public static final Set<String> ICONS = Set.of(ICON, VARIANT, NEXT_VARIANT);

        /** Whether it shows one of the mine's icons ({@link #ICONS}) instead of a fixed item. */
        public boolean isIcon() {
            return iconKind() != null;
        }

        /** Which of {@link #ICONS} it shows (lowercase), null for a fixed item or block. */
        public @Nullable String iconKind() {
            String kind = id.toLowerCase(Locale.ROOT);
            return !block && ICONS.contains(kind) ? kind : null;
        }

        public static Item of(String id, boolean block) {
            return new Item(id, block, 1, null, null, null);
        }

        public Item withSize(double size) {
            return new Item(id, block, size, spinTicks, glow, brightness);
        }

        public Item withSpin(@Nullable Integer spinTicks) {
            return new Item(id, block, size, spinTicks, glow, brightness);
        }

        public Item withGlow(@Nullable String glow) {
            return new Item(id, block, size, spinTicks, glow, brightness);
        }
    }
}
