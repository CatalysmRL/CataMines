package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** {@code on-kill} (a player killed a mob) and {@code on-death} (a player died) in and around mines. */
public final class DeathListener implements Listener {

    private final MineRegistry registry;
    private final MineResetter resetter;
    /** What the mob dying right now is, from before other plugins forget about it. */
    private @Nullable LivingEntity dying;
    private Map<String, String> dyingMob = Map.of();

    public DeathListener(MineRegistry registry, MineResetter resetter) {
        this.registry = registry;
        this.resetter = resetter;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void remember(EntityDeathEvent event) {
        if (!isMob(event.getEntity()) || event.getEntity().getKiller() == null)
            return;
        dying = event.getEntity();
        dyingMob = RuleDispatcher.mobPlaceholders(dying);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        Player killer = mob.getKiller();
        if (killer == null || !isMob(mob))
            return;
        Map<String, String> about = mob.equals(dying) ? dyingMob : RuleDispatcher.mobPlaceholders(mob);
        dying = null;
        for (Mine mine : registry.all()) {
            CompiledMine compiled = compiled(mine, RuleDispatcher.KILL);
            if (compiled != null)
                RuleDispatcher.fireKill(mine, compiled, killer, mob, about);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (player.hasMetadata("NPC"))
            return;
        Player killer = player.getKiller();
        Entity cause = event.getDamageSource().getCausingEntity();
        for (Mine mine : registry.all()) {
            CompiledMine compiled = compiled(mine, RuleDispatcher.DEATH);
            if (compiled != null)
                RuleDispatcher.fireDeath(mine, compiled, player, player.equals(killer) ? null : killer, cause);
        }
    }

    private static boolean isMob(LivingEntity entity) {
        return !(entity instanceof Player) && !(entity instanceof ArmorStand);
    }

    /** The mine if it works and has rules for {@code trigger}, else null. */
    private @Nullable CompiledMine compiled(Mine mine, String trigger) {
        try {
            CompiledMine compiled = resetter.compile(mine);
            return compiled.rules().has(trigger) ? compiled : null;
        } catch (CompiledMine.CompileException e) {
            return null;
        }
    }
}
