package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Time-based work on the main thread, checked every tick: timer resets, {@code on-warning} rules and the
 * {@code settings.actionbar} timer. Warnings and the action bar update on the same tick, the moment the seconds left
 * change, so all countdowns stay in step.
 */
public final class ResetScheduler {

    /** How often the action bar is resent while the seconds left don't change (it fades after a few seconds). */
    private static final long ACTIONBAR_REFRESH_TICKS = 20L;

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    /** For mines never reset: when the plugin first saw them, so their timer starts then. */
    private final Map<String, Long> firstSeen = new ConcurrentHashMap<>();
    /** Seconds left at the previous tick, per mine, to notice when a warning time is passed. */
    private final Map<String, Long> lastSecondsLeft = new ConcurrentHashMap<>();
    /** The tick each mine's action bar was last sent. */
    private final Map<String, Long> lastActionbar = new ConcurrentHashMap<>();
    private BukkitTask task;
    private long ticks;

    public ResetScheduler(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        ticks++;
        for (Mine mine : registry.all()) {
            boolean changed = false;
            if (!mine.isResetting()) {
                OptionalLong next = nextReset(mine, now);
                if (next.isPresent() && now >= next.getAsLong()) {
                    lastSecondsLeft.remove(mine.name());
                    resetter.reset(mine, ResetCause.TIMER).exceptionally(e -> null); // problems are logged by the resetter
                    changed = true; // show "resetting" right away
                } else {
                    changed = warn(mine, now);
                }
            }
            if (ticks % 20 == 0)
                timer(mine, ticks / 20);
            Long lastBar = lastActionbar.get(mine.name());
            if (changed || lastBar == null || ticks - lastBar >= ACTIONBAR_REFRESH_TICKS) {
                lastActionbar.put(mine.name(), ticks);
                showActionbar(mine);
            }
        }
    }

    /**
     * Fires {@code on-warning} rules whose time was passed since the last tick (each once per countdown).
     *
     * @return whether the seconds left changed since the last tick
     */
    private boolean warn(Mine mine, long now) {
        OptionalLong left = secondsUntilReset(mine, now);
        if (left.isEmpty())
            return lastSecondsLeft.remove(mine.name()) != null;
        Long previous = lastSecondsLeft.get(mine.name());
        if (previous != null && previous == left.getAsLong())
            return false; // same second as last tick
        lastSecondsLeft.put(mine.name(), left.getAsLong());
        if (previous == null || previous <= left.getAsLong())
            return previous == null || previous != left.getAsLong(); // first look, or the countdown restarted
        // Just reset (e.g. /cm reset mid-countdown): the countdown shows 0 for a second, but no warning time passed
        if (now - mine.state().lastReset() < 1000)
            return true;
        CompiledMine compiled = compiled(mine);
        if (compiled != null) {
            // Every warning time in [left, previous), so a lag spike that skips seconds doesn't skip warnings
            SortedSet<Long> ruleTimes = compiled.rules().warningSeconds();
            for (long seconds : ruleTimes.subSet(left.getAsLong(), previous).reversed())
                RuleDispatcher.fireWarning(mine, compiled, seconds);
            MineSettings settings = compiled.definition().settings();
            if (MineSettings.on(settings.warnings()) && settings.warningTimes() != null) {
                SortedSet<Long> times = new TreeSet<>();
                settings.warningTimes().forEach(time -> times.add(time.toSeconds()));
                for (long seconds : times.subSet(left.getAsLong(), previous).reversed())
                    Broadcasts.warning(mine, compiled, seconds);
            }
        }
        return true;
    }

    /** {@code on-timer} rules, once a second. */
    private void timer(Mine mine, long second) {
        CompiledMine compiled = compiled(mine);
        if (compiled != null && compiled.rules().has(RuleDispatcher.TIMER))
            RuleDispatcher.fireTimer(mine, compiled, second);
    }

    private void showActionbar(Mine mine) {
        CompiledMine compiled = compiled(mine);
        if (compiled == null)
            return;
        // A reset countdown, so only for mines with a timer
        if (!MineSettings.on(compiled.definition().settings().actionbar())
                || compiled.definition().reset().timer() == null)
            return;
        OptionalLong left = secondsUntilReset(mine, System.currentTimeMillis());
        if (left.isPresent())
            Broadcasts.actionbar(mine, compiled, left.getAsLong());
    }

    private CompiledMine compiled(Mine mine) {
        try {
            return resetter.compile(mine);
        } catch (CompiledMine.CompileException e) {
            return null;
        }
    }

    /**
     * Whole seconds until the timer resets the mine, rounded up (so "0" only shows once it's due), or empty if it
     * has no timer. Stays at 0 while the mine resets and for the first second after, so countdowns show 0 for a whole
     * second and then continue at the timer minus one second.
     */
    public OptionalLong secondsUntilReset(Mine mine, long now) {
        OptionalLong next = nextReset(mine, now);
        if (next.isEmpty())
            return next;
        if (now - mine.state().lastReset() < 1000)
            return OptionalLong.of(0);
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
