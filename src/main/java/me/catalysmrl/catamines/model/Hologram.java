package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Floating text at a mine ({@code holograms:} in the mine file), with items and blocks between the lines.
 *
 * @param preset a preset of {@code holograms.yml} for what the hologram doesn't set itself
 * @param own    what the hologram sets itself
 * @param when   which variants it's shown for
 */
public record Hologram(String world, double x, double y, double z, @Nullable String preset, HologramTemplate own,
        When when) {

    public Hologram {
        Objects.requireNonNull(world);
        Objects.requireNonNull(own);
        Objects.requireNonNull(when);
    }

    public Hologram(String world, double x, double y, double z, @Nullable String preset, HologramTemplate own) {
        this(world, x, y, z, preset, own, When.ALWAYS);
    }

    /**
     * When a hologram is shown ({@code show:} and {@code hide:}), by the variants the mine has {@code now} (filled by
     * the last reset) and the ones the {@code next} reset fills. Within a list one variant is enough; {@code now} and
     * {@code next} together must both match. Shown when {@code show} matches (or has no lists) and {@code hide}
     * doesn't (or has no lists).
     */
    public record When(List<String> showNow, List<String> showNext, List<String> hideNow, List<String> hideNext) {

        public static final When ALWAYS = new When(List.of(), List.of(), List.of(), List.of());

        /** What a variant does in the menu: one of these per variant. */
        public enum Mode {
            /** Not named: doesn't matter for the hologram. */
            ANY,
            SHOW_NOW,
            SHOW_NEXT,
            HIDE_NOW,
            HIDE_NEXT
        }

        public When {
            showNow = List.copyOf(showNow);
            showNext = List.copyOf(showNext);
            hideNow = List.copyOf(hideNow);
            hideNext = List.copyOf(hideNext);
        }

        public boolean always() {
            return showNow.isEmpty() && showNext.isEmpty() && hideNow.isEmpty() && hideNext.isEmpty();
        }

        /** Whether it's shown while the mine has the variants {@code now} and the next reset fills {@code next}. */
        public boolean shown(Collection<String> now, Collection<String> next) {
            boolean show = (showNow.isEmpty() || any(showNow, now)) && (showNext.isEmpty() || any(showNext, next));
            boolean hide = (!hideNow.isEmpty() || !hideNext.isEmpty())
                    && (hideNow.isEmpty() || any(hideNow, now)) && (hideNext.isEmpty() || any(hideNext, next));
            return show && !hide;
        }

        private static boolean any(List<String> names, Collection<String> variants) {
            for (String name : names)
                if (variants.contains(name))
                    return true;
            return false;
        }

        /** What a variant does here, for the menu (the first list that names it). */
        public Mode mode(String variant) {
            if (showNow.contains(variant))
                return Mode.SHOW_NOW;
            if (showNext.contains(variant))
                return Mode.SHOW_NEXT;
            if (hideNow.contains(variant))
                return Mode.HIDE_NOW;
            if (hideNext.contains(variant))
                return Mode.HIDE_NEXT;
            return Mode.ANY;
        }

        /** The same with {@code variant} only in the list of {@code mode} (in none for {@link Mode#ANY}). */
        public When with(String variant, Mode mode) {
            return new When(set(showNow, variant, mode == Mode.SHOW_NOW),
                    set(showNext, variant, mode == Mode.SHOW_NEXT), set(hideNow, variant, mode == Mode.HIDE_NOW),
                    set(hideNext, variant, mode == Mode.HIDE_NEXT));
        }

        public When renamed(String from, String to) {
            return new When(rename(showNow, from, to), rename(showNext, from, to), rename(hideNow, from, to),
                    rename(hideNext, from, to));
        }

        public When without(String variant) {
            return with(variant, Mode.ANY);
        }

        private static List<String> set(List<String> names, String variant, boolean in) {
            List<String> copy = new ArrayList<>(names);
            boolean had = copy.contains(variant);
            if (in && !had)
                copy.add(variant);
            else if (!in && had)
                copy.remove(variant);
            else
                return names;
            return copy;
        }

        private static List<String> rename(List<String> names, String from, String to) {
            return names.stream().map(name -> name.equals(from) ? to : name).distinct().toList();
        }
    }

    /** A new hologram that shows its preset's look (or the default). */
    public static Hologram at(String world, double x, double y, double z, @Nullable String preset) {
        return new Hologram(world, x, y, z, preset, HologramTemplate.NONE, When.ALWAYS);
    }

    /** Text lines, one per string. */
    public static List<HologramLine> texts(List<String> lines) {
        return lines.stream().<HologramLine>map(HologramLine.Text::of).toList();
    }

    public Hologram withOwn(HologramTemplate own) {
        return new Hologram(world, x, y, z, preset, own, when);
    }

    public Hologram edit(UnaryOperator<HologramTemplate> change) {
        return withOwn(change.apply(own));
    }

    public Hologram withPreset(@Nullable String preset) {
        return new Hologram(world, x, y, z, preset, own, when);
    }

    public Hologram withWhen(When when) {
        return new Hologram(world, x, y, z, preset, own, when);
    }

    public Hologram moved(String world, double dx, double dy, double dz) {
        return new Hologram(world, x + dx, y + dy, z + dz, preset, own, when);
    }

    public Hologram movedTo(String world, double x, double y, double z) {
        return new Hologram(world, x, y, z, preset, own, when);
    }

    public double distanceSquared(double x, double y, double z) {
        return (this.x - x) * (this.x - x) + (this.y - y) * (this.y - y) + (this.z - z) * (this.z - z);
    }
}
