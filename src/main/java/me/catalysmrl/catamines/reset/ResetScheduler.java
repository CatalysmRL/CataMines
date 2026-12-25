package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.api.event.CataMineResetWarningEvent;
import me.catalysmrl.catamines.apiimpl.MineView;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SortedSet;
import java.util.UUID;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Time-based work on the main thread, checked every tick: timer resets, {@code on-warning} rules and the
 * {@code settings.countdown} (action bar or boss bar). Warnings and the countdown update on the same tick, the moment
 * the seconds left change, so all countdowns stay in step.
 */
public final class ResetScheduler {

    /**
     * How often the countdown is resent while the seconds left don't change (the action bar fades after a few
     * seconds; the boss bar also picks up players who came close or left).
     */
    private static final long COUNTDOWN_REFRESH_TICKS = 20L;
    /** How often a boss bar countdown moves in between, so it empties smoothly. */
    private static final long BOSSBAR_MOVE_TICKS = 2L;

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    /** For mines never reset: when the plugin first saw them, so their timer starts then. */
    private final Map<String, Long> firstSeen = new ConcurrentHashMap<>();
    /** Seconds left at the previous tick, per mine, to notice when a warning time is passed. */
    private final Map<String, Long> lastSecondsLeft = new ConcurrentHashMap<>();
    /** The tick each mine's countdown was last sent. */
    private final Map<String, Long> lastCountdown = new ConcurrentHashMap<>();
    /** Boss bar countdowns per mine, by the player who sees them. */
    private final Map<String, Map<UUID, BossBar>> bossBars = new HashMap<>();
    /** Who each mine's countdown-to picked last, for placeholders asked many times a second. */
    private final Map<String, Audience> countdownAudience = new ConcurrentHashMap<>();
    /** Told once per tick about the mines whose seconds left changed (holograms and menus redraw then). */
    private final List<Consumer<List<Mine>>> secondListeners = new ArrayList<>();
    private BukkitTask task;
    private volatile long ticks;

    private record Audience(long tick, CompiledMine compiled, Set<UUID> ids, List<Player> players) {
    }

    public ResetScheduler(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    /** Runs {@code listener} on every tick in which the seconds left of some mines changed, with those mines. */
    public void onSecondsChanged(Consumer<List<Mine>> listener) {
        secondListeners.add(listener);
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
        for (String mine : List.copyOf(bossBars.keySet()))
            hideBossBars(mine);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        ticks++;
        List<Mine> secondChanged = new ArrayList<>();
        for (Mine mine : registry.all()) {
            boolean changed = false;
            if (!mine.isResetting()) {
                OptionalLong next = nextReset(mine, now);
                if (next.isPresent() && now >= next.getAsLong() && compiled(mine) != null) {
                    lastSecondsLeft.remove(mine.name());
                    resetter.reset(mine, ResetCause.TIMER).exceptionally(e -> null); // problems are logged by the resetter
                    changed = true; // show "resetting" right away
                } else {
                    changed = warn(mine, now);
                }
            }
            if (ticks % 20 == 0)
                timer(mine, ticks / 20);
            if (changed)
                secondChanged.add(mine);
            Long lastBar = lastCountdown.get(mine.name());
            if (changed || lastBar == null || ticks - lastBar >= COUNTDOWN_REFRESH_TICKS) {
                lastCountdown.put(mine.name(), ticks);
                showCountdown(mine);
            } else if (ticks % BOSSBAR_MOVE_TICKS == 0) {
                moveBossBars(mine, now);
            }
        }
        if (!secondChanged.isEmpty())
            secondListeners.forEach(listener -> listener.accept(secondChanged));
        // Deleted or renamed mines
        if (ticks % 20 == 0) {
            countdownAudience.keySet().removeIf(name -> registry.get(name).isEmpty());
            for (String name : List.copyOf(bossBars.keySet())) {
                if (registry.get(name).isEmpty())
                    hideBossBars(name);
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
        if (previous == null)
            return true; // first look (after a start or reload): no warning time passed that we know of
        if (previous == 0 && left.getAsLong() > 0) {
            // A new countdown after a reset: warning times from the full timer down to now are due, so a warning at
            // 9:59 of a 10:00 timer still runs
            previous = mine.definition().reset().timer().toSeconds();
            if (previous <= left.getAsLong())
                return true;
        } else if (previous < left.getAsLong()) {
            return true; // the timer was made longer
        }
        // Just reset (e.g. /cm reset mid-countdown): the countdown shows 0 for a second, but no warning time passed
        if (now - mine.state().lastReset() < 1000)
            return true;
        CompiledMine compiled = compiled(mine);
        if (compiled != null) {
            // Every warning time in [left, previous), so a lag spike that skips seconds doesn't skip warnings
            SortedSet<Long> warned = new TreeSet<>();
            if (compiled.rules().hasWarnings()) {
                ResetPlan next = resetter.nextPlan(mine);
                SortedSet<Long> ruleTimes = compiled.rules().warningSeconds(next);
                warned.addAll(ruleTimes.subSet(left.getAsLong(), previous));
                for (long seconds : ruleTimes.subSet(left.getAsLong(), previous).reversed())
                    RuleDispatcher.fireWarning(mine, compiled, next, seconds);
            }
            MineSettings settings = compiled.definition().settings();
            if (MineSettings.on(settings.warnings()) && settings.warningTimes() != null) {
                SortedSet<Long> times = new TreeSet<>();
                settings.warningTimes().forEach(time -> times.add(time.toSeconds()));
                warned.addAll(times.subSet(left.getAsLong(), previous));
                for (long seconds : times.subSet(left.getAsLong(), previous).reversed())
                    Broadcasts.warning(mine, compiled, seconds);
            }
            for (long seconds : warned.reversed())
                new CataMineResetWarningEvent(
                        MineView.of(mine), seconds).callEvent();
        }
        return true;
    }

    /** {@code on-timer} rules, once a second. */
    private void timer(Mine mine, long second) {
        CompiledMine compiled = compiled(mine);
        if (compiled != null && compiled.rules().has(RuleDispatcher.TIMER))
            RuleDispatcher.fireTimer(mine, compiled, second);
    }

    private void showCountdown(Mine mine) {
        CompiledMine compiled = compiled(mine);
        long now = System.currentTimeMillis();
        OptionalLong left = secondsUntilReset(mine, now);
        // A reset countdown, so only for mines with a timer
        MineSettings.Countdown mode = compiled == null || left.isEmpty() ? null
                : compiled.definition().settings().countdown();
        if (mode != MineSettings.Countdown.BOSSBAR)
            hideBossBars(mine.name());
        Map<String, Component> texts = new HashMap<>();
        if (mode == MineSettings.Countdown.ACTIONBAR) {
            countdownPlayers(mine, compiled).forEach(player -> {
                if (!ActionBars.held(player))
                    player.sendActionBar(countdownText(mine, compiled, player, left.getAsLong(), texts));
            });
        } else if (mode == MineSettings.Countdown.BOSSBAR) {
            float progress = progress(mine, now, left.getAsLong());
            MineSettings settings = compiled.definition().settings();
            BossBar.Color color = settings.bossbarColor() == null ? BossBar.Color.GREEN
                    : BossBar.Color.valueOf(settings.bossbarColor().name());
            BossBar.Overlay style = settings.bossbarStyle() == null ? BossBar.Overlay.PROGRESS
                    : BossBar.Overlay.valueOf(settings.bossbarStyle().name());
            Map<UUID, BossBar> bars = bossBars.computeIfAbsent(mine.name(), k -> new HashMap<>());
            Set<UUID> near = new HashSet<>();
            countdownPlayers(mine, compiled).forEach(player -> {
                near.add(player.getUniqueId());
                Component text = countdownText(mine, compiled, player, left.getAsLong(), texts);
                BossBar bar = bars.computeIfAbsent(player.getUniqueId(),
                        k -> BossBar.bossBar(text, progress, color, style));
                bar.name(text);
                bar.progress(progress);
                bar.color(color);
                bar.overlay(style);
                player.showBossBar(bar); // nothing happens if they see it already; shows it again after a rejoin
            });
            for (Iterator<Map.Entry<UUID, BossBar>> it = bars.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, BossBar> entry = it.next();
                if (!near.contains(entry.getKey())) {
                    hide(entry.getKey(), entry.getValue());
                    it.remove();
                }
            }
        }
    }

    /**
     * The countdown for a player. The language file's text is the same for everyone with the same language, so it's
     * only made once per language ({@code made}); a mine's own text can have placeholders about the player.
     */
    private static Component countdownText(Mine mine, CompiledMine compiled, Player player, long secondsLeft,
            Map<String, Component> made) {
        if (compiled.definition().settings().countdownText() != null)
            return Broadcasts.countdown(mine, compiled, player, secondsLeft);
        return made.computeIfAbsent(Lang.get().language(player),
                language -> Broadcasts.countdown(mine, compiled, player, secondsLeft));
    }

    /** Moves a mine's boss bars between two full updates. */
    private void moveBossBars(Mine mine, long now) {
        Map<UUID, BossBar> bars = bossBars.get(mine.name());
        if (bars == null || bars.isEmpty())
            return;
        OptionalLong left = secondsUntilReset(mine, now);
        if (left.isEmpty())
            return;
        float progress = progress(mine, now, left.getAsLong());
        bars.values().forEach(bar -> {
            if (pixels(bar.progress()) != pixels(progress))
                bar.progress(progress);
        });
    }

    /** How many pixels of a boss bar are full. The client only draws whole ones, so smaller moves aren't sent. */
    private static int pixels(float progress) {
        return (int) (progress * 181);
    }

    /** How full the boss bar is: 1 right after a reset, 0 when the next one is due. */
    private float progress(Mine mine, long now, long secondsLeft) {
        Duration timer = mine.definition().reset().timer();
        OptionalLong next = nextReset(mine, now);
        if (secondsLeft == 0 || timer == null || timer.isZero() || next.isEmpty())
            return 0;
        return Math.clamp((next.getAsLong() - now) / (float) timer.toMillis(), 0f, 1f);
    }

    private void hideBossBars(String mine) {
        Map<UUID, BossBar> bars = bossBars.remove(mine);
        if (bars != null)
            bars.forEach(ResetScheduler::hide);
    }

    private static void hide(UUID viewer, BossBar bar) {
        Player player = Bukkit.getPlayer(viewer);
        if (player != null)
            player.hideBossBar(bar);
    }

    private CompiledMine compiled(Mine mine) {
        try {
            return resetter.compile(mine);
        } catch (CompiledMine.CompileException e) {
            return null;
        }
    }

    /**
     * The mine whose countdown reaches the player: of the mines whose {@code countdown-to} picks them, the one they're
     * in, else the closest. {@code timed}: only mines with a timer.
     */
    public Optional<Mine> nearMine(Player player, boolean timed) {
        Location location = player.getLocation();
        long now = System.currentTimeMillis();
        Mine best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        boolean bestInside = false;
        for (Mine mine : registry.all()) {
            if (timed && secondsUntilReset(mine, now).isEmpty())
                continue;
            CompiledMine compiled = compiled(mine);
            if (compiled == null || !countdownAudience(mine, compiled, false).ids().contains(player.getUniqueId()))
                continue;
            double distance = compiled.distance(location);
            boolean inside = compiled.contains(location);
            if (best == null || (inside && !bestInside) || (inside == bestInside && distance < bestDistance)) {
                best = mine;
                bestDistance = distance;
                bestInside = inside;
            }
        }
        return Optional.ofNullable(best);
    }

    private List<Player> countdownPlayers(Mine mine, CompiledMine compiled) {
        return countdownAudience(mine, compiled, true).players();
    }

    /**
     * The players {@code countdown-to} picks. Asked again when {@code fresh}, else kept for a second, so placeholders
     * read many times a second don't run the targeter each time. Off the main thread (some plugins read placeholders
     * there) only the last answer is used, as targeters need the server.
     */
    private Audience countdownAudience(Mine mine, CompiledMine compiled, boolean fresh) {
        Audience last = countdownAudience.get(mine.name());
        boolean current = last != null && last.compiled() == compiled;
        if (!Bukkit.isPrimaryThread())
            return current ? last : new Audience(0, compiled, Set.of(), List.of());
        if (current && !fresh && ticks - last.tick() < COUNTDOWN_REFRESH_TICKS)
            return last;
        List<Player> players = RuleDispatcher.audience(mine, compiled, compiled.countdownTo());
        Set<UUID> ids = new HashSet<>();
        players.forEach(player -> ids.add(player.getUniqueId()));
        Audience audience = new Audience(ticks, compiled, Set.copyOf(ids), players);
        countdownAudience.put(mine.name(), audience);
        return audience;
    }

    /** The countdown text the player would see (of {@link #nearMine}), whatever the mine's {@code countdown} is. */
    public Optional<Component> countdown(Player player) {
        return nearMine(player, true).flatMap(mine -> {
            CompiledMine compiled = compiled(mine);
            OptionalLong left = secondsUntilReset(mine, System.currentTimeMillis());
            return compiled == null || left.isEmpty() ? Optional.empty()
                    : Optional.of(Broadcasts.countdown(mine, compiled, player, left.getAsLong()));
        });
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
