package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.rules.mythic.MythicMobs;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mobs {@code summon} made: which mine they belong to, their {@code id} and when they go ({@code despawn}). Kept on
 * the mob itself, so it survives restarts and unloaded chunks. Main thread only.
 */
public final class MineMobs implements Listener {

    /** {@code despawn}: with the mine's next reset, or at a time. */
    private static final String AT_RESET = "reset";

    private final CataMines plugin;
    private final MineRegistry registry;
    private final NamespacedKey mineKey;
    private final NamespacedKey idKey;
    private final NamespacedKey despawnKey;
    private final NamespacedKey summonedKey;
    /** Per mine: the mobs that go with its next reset, as far as they were loaded since the start. */
    private final Map<String, Set<UUID>> untilReset = new HashMap<>();

    public MineMobs(CataMines plugin, MineRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.mineKey = new NamespacedKey(plugin, "mob-mine");
        this.idKey = new NamespacedKey(plugin, "mob-id");
        this.despawnKey = new NamespacedKey(plugin, "mob-despawn");
        this.summonedKey = new NamespacedKey(plugin, "mob-summoned");
    }

    /** Mobs that were loaded before the plugin started. */
    public void start() {
        for (World world : Bukkit.getWorlds())
            loaded(world.getEntities());
    }

    /**
     * Makes {@code entity} belong to {@code mine}.
     *
     * @param id      the name rules know it by, or null
     * @param despawn {@code reset}, or ticks after which it goes; null: like any mob
     */
    void summoned(Entity entity, Mine mine, @Nullable String id, @Nullable String despawn, long ticks) {
        long now = System.currentTimeMillis();
        PersistentDataContainer data = entity.getPersistentDataContainer();
        data.set(mineKey, PersistentDataType.STRING, mine.name());
        data.set(summonedKey, PersistentDataType.LONG, now);
        if (id != null)
            data.set(idKey, PersistentDataType.STRING, id);
        if (despawn == null)
            return;
        data.set(despawnKey, PersistentDataType.STRING, isReset(despawn) ? AT_RESET : String.valueOf(now + ticks * 50));
        if (entity instanceof LivingEntity living)
            living.setRemoveWhenFarAway(false); // it stays until then
        track(entity);
    }

    static boolean isReset(String despawn) {
        return despawn.trim().equalsIgnoreCase(AT_RESET);
    }

    /** The mine {@code entity} was summoned for, or null. */
    @Nullable String mine(Entity entity) {
        return entity.getPersistentDataContainer().get(mineKey, PersistentDataType.STRING);
    }

    /** The mine was reset: its mobs with {@code despawn=reset} go. Before the {@code on-reset} rules summon new ones. */
    public void reset(Mine mine) {
        Set<UUID> mobs = untilReset.remove(mine.name());
        if (mobs == null)
            return;
        for (UUID mob : mobs) {
            Entity entity = Bukkit.getEntity(mob);
            if (entity != null)
                entity.remove(); // the ones in unloaded chunks go when they load
        }
    }

    /** What rules can say about a mob: {@code <mob.type>}, {@code <mob.name>} and {@code <mob.id>}. */
    Map<String, String> placeholders(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String mythic = MythicMobs.nameOf(entity);
        return Map.of("mob.type", entity.getType().getKey().getKey(),
                "mob.mythic", mythic == null ? "" : mythic,
                "mob.name", name(entity),
                "mob.id", data.getOrDefault(idKey, PersistentDataType.STRING, ""),
                "mob.summoned", String.valueOf(data.has(mineKey)));
    }

    /** The name over its head, else its type like {@code cave spider}. */
    static String name(Entity entity) {
        Component name = entity.customName();
        return name != null ? PlainTextComponentSerializer.plainText().serialize(name)
                : entity.getType().getKey().getKey().replace('_', ' ');
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        loaded(event.getEntities());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        String mine = mine(event.getEntity());
        Set<UUID> mobs = mine == null ? null : untilReset.get(mine);
        if (mobs != null)
            mobs.remove(event.getEntity().getUniqueId());
    }

    private void loaded(List<Entity> entities) {
        for (Entity entity : entities)
            if (entity.getPersistentDataContainer().has(despawnKey))
                track(entity);
    }

    /** Removes the mob if its time is over, else sees to it that it goes then. */
    private void track(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String despawn = data.getOrDefault(despawnKey, PersistentDataType.STRING, "");
        if (despawn.equals(AT_RESET)) {
            String name = data.getOrDefault(mineKey, PersistentDataType.STRING, "");
            Mine mine = registry.get(name).orElse(null);
            long summoned = data.getOrDefault(summonedKey, PersistentDataType.LONG, 0L);
            if (mine == null || mine.state().lastReset() > summoned)
                entity.remove(); // the mine is gone, or was reset while the mob wasn't loaded
            else
                untilReset.computeIfAbsent(name, k -> new HashSet<>()).add(entity.getUniqueId());
            return;
        }
        long left;
        try {
            left = Long.parseLong(despawn) - System.currentTimeMillis();
        } catch (NumberFormatException e) {
            return;
        }
        if (left <= 0) {
            entity.remove();
            return;
        }
        UUID id = entity.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Entity now = Bukkit.getEntity(id);
            if (now != null)
                now.remove();
        }, Math.max(1, left / 50));
    }
}
