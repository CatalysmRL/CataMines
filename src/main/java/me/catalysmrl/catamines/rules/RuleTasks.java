package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;

/**
 * Rule lines waiting for a {@code delay} or the next {@code repeat}. They're dropped when the mine is deleted, the
 * trigger player leaves or {@code /cm reload} runs (so a rule that keeps calling itself can be stopped).
 */
public final class RuleTasks {

    /** Far more than any sane setup needs; stops a rule that calls itself in a loop from piling up tasks. */
    private static final int MAX_WAITING = 10_000;

    private final CataMines plugin;
    private final Set<BukkitTask> waiting = new HashSet<>();
    private boolean warnedFull;

    public RuleTasks(CataMines plugin) {
        this.plugin = plugin;
    }

    /** Runs {@code then} in {@code ticks} ticks, if the context is still valid then. Main thread only. */
    public void later(RuleContext ctx, long ticks, Runnable then) {
        if (waiting.size() >= MAX_WAITING) {
            if (!warnedFull) {
                warnedFull = true;
                plugin.getLogger().warning("More than " + MAX_WAITING + " rule delays are waiting (a rule calling "
                        + "itself with a delay?): new ones are skipped until /cm reload");
            }
            return;
        }
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            waiting.remove(task[0]);
            if (stillValid(ctx))
                then.run();
        }, Math.max(1, ticks));
        waiting.add(task[0]);
    }

    private boolean stillValid(RuleContext ctx) {
        if (ctx.player() != null && !ctx.player().isOnline())
            return false;
        return plugin.getMineRegistry().get(ctx.mine().name()).orElse(null) == ctx.mine();
    }

    /** Drops everything waiting. */
    public void cancelAll() {
        waiting.forEach(BukkitTask::cancel);
        waiting.clear();
        warnedFull = false;
    }
}
