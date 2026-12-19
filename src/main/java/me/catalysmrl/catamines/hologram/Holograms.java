package me.catalysmrl.catamines.hologram;

import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Shows the {@code holograms:} of mines as text displays and updates their text every second (time to the next
 * reset, blocks left, ...). The displays aren't saved with the world: they're made again when their chunk is loaded,
 * and removed when the hologram, its mine or the plugin goes away.
 */
public final class Holograms {

    /** The language file's lines for holograms without their own. */
    public static final String DEFAULT_LINES = "mine.hologram";

    private record Shown(Hologram hologram, TextDisplay display, String text) {
    }

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    /** Per mine, what's shown now (in the order of its {@code holograms:}). */
    private final Map<String, List<Shown>> shown = new HashMap<>();
    private @Nullable BukkitTask task;

    public Holograms(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> update(), 20, 20);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
        shown.values().forEach(list -> list.forEach(s -> s.display().remove()));
        shown.clear();
    }

    /** Brings the displays in line with the mines and refreshes their text. */
    public void update() {
        // Mines that were deleted or renamed
        for (Iterator<Map.Entry<String, List<Shown>>> it = shown.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, List<Shown>> entry = it.next();
            if (registry.get(entry.getKey()).isEmpty()) {
                entry.getValue().forEach(s -> s.display().remove());
                it.remove();
            }
        }
        for (Mine mine : registry.all())
            update(mine);
    }

    /** Refreshes the displays of these mines right away (their countdown just changed). */
    public void update(List<Mine> mines) {
        mines.forEach(this::update);
    }

    private void update(Mine mine) {
        List<Hologram> wanted = mine.definition().holograms();
        List<Shown> current = shown.getOrDefault(mine.name(), List.of());
        if (wanted.isEmpty() && current.isEmpty())
            return;
        CompiledMine compiled;
        try {
            compiled = resetter.compile(mine);
        } catch (CompiledMine.CompileException e) {
            compiled = null; // shown without placeholders until the mine is fixed
        }

        List<Shown> next = new ArrayList<>();
        for (int i = 0; i < wanted.size(); i++) {
            Hologram hologram = wanted.get(i);
            Shown old = i < current.size() ? current.get(i) : null;
            if (old != null && (!old.hologram().equals(hologram) || !old.display().isValid())) {
                old.display().remove();
                old = null;
            }
            World world = Bukkit.getWorld(hologram.world());
            if (world == null || !world.isChunkLoaded((int) Math.floor(hologram.x()) >> 4,
                    (int) Math.floor(hologram.z()) >> 4)) {
                if (old != null)
                    old.display().remove();
                continue;
            }
            Location at = new Location(world, hologram.x(), hologram.y(), hologram.z());
            Component text = text(mine, compiled, hologram, at);
            String key = net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(text);
            if (old == null) {
                TextDisplay display = world.spawn(at, TextDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setAlignment(TextDisplay.TextAlignment.CENTER);
                    d.setShadowed(true);
                    d.text(text);
                });
                next.add(new Shown(hologram, display, key));
            } else {
                if (!old.text().equals(key))
                    old.display().text(text);
                next.add(new Shown(hologram, old.display(), key));
            }
        }
        for (int i = wanted.size(); i < current.size(); i++)
            current.get(i).display().remove();
        if (next.isEmpty())
            shown.remove(mine.name());
        else
            shown.put(mine.name(), next);
    }

    private static Component text(Mine mine, @Nullable CompiledMine compiled, Hologram hologram, Location at) {
        Lang lang = Lang.get();
        List<String> lines = hologram.lines().isEmpty()
                ? lang.translations().lines(lang.language(null), DEFAULT_LINES) : hologram.lines();
        RuleContext ctx = compiled == null ? null
                : new RuleContext("hologram", mine, compiled, null, null, at, null, null, Map.of());
        List<Component> parsed = new ArrayList<>();
        for (String line : lines)
            parsed.add(ctx == null ? lang.parseSettingText(line, null)
                    : lang.parseSettingText(ctx.resolveText(line, null), null));
        return Component.join(JoinConfiguration.newlines(), parsed);
    }
}
