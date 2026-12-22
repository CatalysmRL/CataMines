package me.catalysmrl.catamines.rules.mythic;

import io.lumine.mythic.api.exceptions.InvalidMobTypeException;
import io.lumine.mythic.bukkit.BukkitAPIHelper;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/** Calls to the MythicMobs API. Only touch this class while MythicMobs is enabled ({@link MythicMobs}). */
final class MythicHook {

    private MythicHook() {
    }

    private static BukkitAPIHelper api() {
        return MythicBukkit.inst().getAPIHelper();
    }

    static boolean hasMob(String name) {
        return api().getMythicMob(name) != null;
    }

    static boolean hasSkill(String name) {
        return MythicBukkit.inst().getSkillManager().getSkill(name).isPresent();
    }

    static @Nullable Entity spawn(String name, Location at, int level) {
        try {
            return api().spawnMythicMob(name, at, level);
        } catch (InvalidMobTypeException e) {
            return null;
        }
    }

    static @Nullable String nameOf(Entity entity) {
        return MythicBukkit.inst().getMobManager().getActiveMob(entity.getUniqueId())
                .map(mob -> mob.getType().getInternalName()).orElse(null);
    }

    static boolean cast(Entity caster, String skill, @Nullable Entity trigger, Location origin,
            Collection<Entity> entities, Collection<Location> locations, float power) {
        return api().castSkill(caster, skill, trigger, origin, entities, locations, power);
    }
}
