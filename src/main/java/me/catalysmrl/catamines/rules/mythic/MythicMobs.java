package me.catalysmrl.catamines.rules.mythic;

import me.catalysmrl.catamines.CataMines;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * MythicMobs mobs ({@code mythic:SkeletonKing} in {@code summon}) and skills ({@code mythicskill}). Safe to call
 * without MythicMobs: {@link MythicHook} is only loaded while it's enabled. Main thread only.
 */
public final class MythicMobs {

    private static final String PLUGIN = "MythicMobs";
    private static boolean warned;

    private MythicMobs() {
    }

    public static boolean enabled() {
        return Bukkit.getPluginManager().isPluginEnabled(PLUGIN);
    }

    /** The MythicMobs mob name of {@code mythic:Name} (or {@code mythicmobs:Name}), or null for vanilla mobs. */
    public static @Nullable String mobName(@Nullable String mob) {
        if (mob == null)
            return null;
        String trimmed = mob.trim();
        int colon = trimmed.indexOf(':');
        if (colon <= 0)
            return null;
        String prefix = trimmed.substring(0, colon).toLowerCase(Locale.ROOT);
        return prefix.equals("mythic") || prefix.equals("mythicmobs") ? trimmed.substring(colon + 1).trim() : null;
    }

    /** @throws IllegalArgumentException if MythicMobs isn't there or has no such mob */
    public static void requireMob(String name) {
        requireEnabled();
        if (!call(() -> MythicHook.hasMob(name), true))
            throw new IllegalArgumentException("no MythicMobs mob '" + name + "'");
    }

    /** @throws IllegalArgumentException if MythicMobs isn't there or has no such skill */
    public static void requireSkill(String name) {
        requireEnabled();
        if (!call(() -> MythicHook.hasSkill(name), true))
            throw new IllegalArgumentException("no MythicMobs skill '" + name + "'");
    }

    public static void requireEnabled() {
        if (!enabled())
            throw new IllegalArgumentException(PLUGIN + " isn't installed");
    }

    /** Spawns a MythicMobs mob; null if MythicMobs isn't there or doesn't have it. */
    public static @Nullable Entity spawn(String name, Location at, int level) {
        if (!enabled())
            return null;
        return call(() -> MythicHook.spawn(name, at, level), null);
    }

    /** The MythicMobs name of a mob, or null if it isn't one of its mobs. */
    public static @Nullable String nameOf(Entity entity) {
        return enabled() ? call(() -> MythicHook.nameOf(entity), null) : null;
    }

    /** Casts a MythicMobs skill; false if it couldn't. */
    public static boolean cast(Entity caster, String skill, @Nullable Entity trigger, Location origin,
            Collection<Entity> entities, Collection<Location> locations, float power) {
        if (!enabled())
            return false;
        return call(() -> MythicHook.cast(caster, skill, trigger, origin, entities, locations, power), false);
    }

    private static <T> T call(Supplier<T> call, T fallback) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                CataMines.getInstance().getLogger().log(Level.WARNING,
                        "Could not use MythicMobs (this version may not be supported yet)", e);
            }
            return fallback;
        }
    }
}
