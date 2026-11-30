package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

/** Resets mines whose {@code reset.timer} has run out. Checks every 5 ticks on the main thread. */
public final class ResetScheduler {

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    /** For mines never reset: when the plugin first saw them, so their timer starts then. */
    private final Map<String, Long> firstSeen = new ConcurrentHashMap<>();
    private BukkitTask task;

    public ResetScheduler(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Mine mine : registry.all()) {
            OptionalLong next = nextReset(mine, now);
            if (next.isPresent() && now >= next.getAsLong() && !mine.isResetting())
                resetter.reset(mine).exceptionally(e -> null); // problems are logged by the resetter
        }
    }

    /**
     * Whole seconds until the timer resets the mine, rounded up (so "0" only shows once it's due), or empty if it
     * has no timer.
     */
    public OptionalLong secondsUntilReset(Mine mine, long now) {
        OptionalLong next = nextReset(mine, now);
        if (next.isEmpty())
            return next;
        long millis = Math.max(0, next.getAsLong() - now);
        return OptionalLong.of((millis + 999) / 1000);
    }

    /** When the timer will reset the mine (epoch millis), or empty if it has no timer. */
    public OptionalLong nextReset(Mine mine, long now) {
        Duration timer = mine.definition().reset().timer();
        if (timer == null)
            return OptionalLong.empty();
        long last = mine.state().lastReset();
        if (last == 0)
            last = firstSeen.computeIfAbsent(mine.name(), name -> now);
        return OptionalLong.of(last + timer.toMillis());
    }
}
