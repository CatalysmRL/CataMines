package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.yaml.Ticks;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * {@code popup}: a text that floats up and fades. Players see their own at the origin (or over their head), at places
 * everyone sees it. Main thread only.
 */
public final class Popups {

    private static final String[] TEXT = { "m", "msg", "message", "text" };
    private static final String[] DURATION = { "duration", "d" };
    private static final String[] RISE = { "rise" };
    private static final String[] SIZE = { "size", "s" };
    /** More at once are skipped, e.g. for an area break with hundreds of blocks. */
    private static final int MAX_SHOWN = 300;
    /** Clients need to know the entity before it can move smoothly. */
    private static final int START_DELAY = 2;
    /** Nearly invisible. Clients draw even lower values as fully visible. */
    private static final byte FADED = 26;

    private static final Set<TextDisplay> SHOWN = new HashSet<>();

    private Popups() {
    }

    static void register(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player viewer = target.player();
                int duration = (int) Math.clamp(args.has(DURATION)
                        ? Ticks.parse(args.text(ctx, target, DURATION)).orElse(20) : 20, 5, 1200);
                float rise = (float) Math.clamp(args.number(ctx, target, 1, RISE), -10, 10);
                float size = (float) Math.clamp(args.number(ctx, target, 1, SIZE), 0.1, 10);
                show(where(ctx, target, args), viewer,
                        Lang.get().parseResolved(args.message(ctx, target, TEXT), viewer), duration, rise, size);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("m", "msg", "message", "text", "duration", "d", "rise", "size", "s", "at"));
                args.require(TEXT);
                PlayerComponents.requireTime(args, DURATION);
                args.requireNumber(-10, 10, RISE);
                args.requireNumber(0.1, 10, SIZE);
                WorldComponents.requireAt(args);
            }
        }, "popup");
    }

    private static Location where(RuleContext ctx, RuleContext.Target target, Args args) {
        Location at = WorldComponents.where(ctx, target, args).clone();
        Player viewer = target.player();
        if (viewer == null)
            return at;
        if ("player".equalsIgnoreCase(args.raw("at")))
            return at.add(0, viewer.getHeight() + 0.3, 0);
        // In front of the block, not inside the hole, so the blocks around it don't hide the text
        Vector toViewer = viewer.getEyeLocation().toVector().subtract(at.toVector());
        double distance = toViewer.length();
        if (viewer.getWorld() == at.getWorld() && distance > 0.1)
            at.add(toViewer.multiply(Math.min(0.8, distance / 2) / distance));
        return at;
    }

    /** @param viewer who sees it, null for everyone */
    private static void show(Location at, Player viewer, Component text, int duration, float rise, float size) {
        if (SHOWN.size() >= MAX_SHOWN || !at.isChunkLoaded())
            return;
        CataMines plugin = CataMines.getInstance();
        TextDisplay display = at.getWorld().spawn(at, TextDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setVisibleByDefault(viewer == null);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            entity.setShadowed(true);
            entity.setTransformation(raised(0, size));
            entity.text(text);
        });
        SHOWN.add(display);
        if (viewer != null)
            viewer.showEntity(plugin, display);
        // Fades in the last part, going up at the same speed all the way
        int solid = Math.max(1, duration * 3 / 5);
        int fade = Math.max(1, duration - solid);
        Bukkit.getScheduler().runTaskLater(plugin,
                () -> move(display, raised(rise * solid / (solid + fade), size), solid), START_DELAY);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (display.isValid())
                display.setTextOpacity(FADED);
            move(display, raised(rise, size), fade);
        }, START_DELAY + solid);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            SHOWN.remove(display);
            display.remove();
        }, START_DELAY + solid + fade);
    }

    private static void move(TextDisplay display, Transformation to, int ticks) {
        if (!display.isValid())
            return;
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(to);
    }

    private static Transformation raised(float height, float size) {
        return new Transformation(new Vector3f(0, height, 0), new Quaternionf(), new Vector3f(size), new Quaternionf());
    }

    /** Removes the texts still shown. Called when the plugin stops. */
    public static void stop() {
        SHOWN.forEach(TextDisplay::remove);
        SHOWN.clear();
    }
}
