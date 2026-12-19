package me.catalysmrl.catamines.apiimpl;

import me.catalysmrl.catamines.api.event.CataMineChangeEvent;
import me.catalysmrl.catamines.api.event.CataMineCreateEvent;
import me.catalysmrl.catamines.api.event.CataMineDeleteEvent;
import me.catalysmrl.catamines.api.event.CataMineRenameEvent;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

/** Tells other plugins about created, changed, renamed and deleted mines (on the main thread). */
public final class ApiEvents implements MineRegistry.ChangeListener {

    private final Plugin plugin;

    public ApiEvents(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void created(Mine mine) {
        call(new CataMineCreateEvent(MineView.of(mine)));
    }

    @Override
    public void changed(Mine mine, MineDefinition before) {
        call(new CataMineChangeEvent(MineView.of(mine)));
    }

    @Override
    public void renamed(Mine mine, MineDefinition before) {
        call(new CataMineRenameEvent(MineView.of(mine), before.name()));
    }

    @Override
    public void deleted(MineDefinition definition) {
        call(new CataMineDeleteEvent(definition.name()));
    }

    private void call(Event event) {
        if (Bukkit.isPrimaryThread())
            event.callEvent();
        else if (plugin.isEnabled())
            Bukkit.getScheduler().runTask(plugin, event::callEvent);
    }
}
