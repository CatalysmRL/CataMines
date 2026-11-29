package me.catalysmrl.catamines.managers.blockmanagers;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Processes resets off the main thread. Only used when FAWE is installed: FAWE handles edits from async
 * threads, plain WorldEdit does not (see {@link BukkitBlockApplicationManager}).
 */
public class FastAsyncBlockApplicationManager extends BlockApplicator {

    private BukkitTask task;

    public FastAsyncBlockApplicationManager(JavaPlugin plugin) {
        super(plugin);
    }

    @Override
    public void start() {
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::handleQueue, 0L, 1L);
    }

    @Override
    public void cancel() {
        if (task != null)
            task.cancel();
    }
}
