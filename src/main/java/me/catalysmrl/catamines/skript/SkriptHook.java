package me.catalysmrl.catamines.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.util.Timespan;
import me.catalysmrl.catamines.api.event.CataMineBlockBreakEvent;
import me.catalysmrl.catamines.api.event.CataMineResetCompleteEvent;
import me.catalysmrl.catamines.api.event.CataMineResetEvent;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.skriptlang.skript.addon.SkriptAddon;
import org.skriptlang.skript.bukkit.lang.eventvalue.EventValue;
import org.skriptlang.skript.bukkit.lang.eventvalue.EventValueRegistry;
import org.skriptlang.skript.bukkit.registration.BukkitSyntaxInfos;
import org.skriptlang.skript.registration.DefaultSyntaxInfos;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

import java.util.logging.Level;

/**
 * Registers CataMines' Skript syntax. Only loaded when Skript is installed; {@link #enable} catches errors from Skript
 * versions it doesn't support, so the rest of the plugin keeps working.
 */
public final class SkriptHook {

    private SkriptHook() {
    }

    /** @return whether the syntax was registered; logs why not otherwise */
    public static boolean enable(JavaPlugin plugin) {
        try {
            if (!Skript.isAcceptRegistrations()) {
                plugin.getLogger().warning("Skript support is off: Skript isn't accepting new syntax anymore");
                return false;
            }
            register(plugin);
            plugin.getLogger().info("Skript support is on");
            return true;
        } catch (LinkageError e) { // an older or changed Skript API
            plugin.getLogger().warning("Skript support is off: this Skript version isn't supported (needs 2.15 or "
                    + "newer): " + e);
            return false;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Skript support is off: registering the "
                    + "syntax failed", e);
            return false;
        }
    }

    private static void register(JavaPlugin plugin) {
        org.skriptlang.skript.Skript skript = Skript.instance();
        SkriptAddon addon = skript.registerAddon(plugin.getClass(), plugin.getName());
        SyntaxRegistry syntax = addon.syntaxRegistry();

        // ---- Events ----
        syntax.register(BukkitSyntaxInfos.Event.KEY, BukkitSyntaxInfos.Event
                .builder(EvtMine.Reset.class, "Mine Reset")
                .supplier(EvtMine.Reset::new)
                .addEvent(CataMineResetEvent.class)
                .addPatterns("[cata[mines]] mine reset[ting] [of %-strings%]")
                .addDescription("Before a mine resets. Cancel the event to skip the reset.")
                .addExamples("on mine reset of \"diamonds\":", "\tbroadcast \"%event-string% resets!\"")
                .build());
        syntax.register(BukkitSyntaxInfos.Event.KEY, BukkitSyntaxInfos.Event
                .builder(EvtMine.ResetComplete.class, "Mine Reset Complete")
                .supplier(EvtMine.ResetComplete::new)
                .addEvent(CataMineResetCompleteEvent.class)
                .addPatterns("[cata[mines]] mine reset (complete|done|finish[ed]) [of %-strings%]")
                .addDescription("After a mine has been reset and filled.")
                .build());
        syntax.register(BukkitSyntaxInfos.Event.KEY, BukkitSyntaxInfos.Event
                .builder(EvtMine.BlockBreak.class, "Mine Block Break")
                .supplier(EvtMine.BlockBreak::new)
                .addEvent(CataMineBlockBreakEvent.class)
                .addPatterns("[cata[mines]] mine [block] break [(of|in) %-strings%]")
                .addDescription("A player breaks a block of a mine, before the mine's rules and custom drops. "
                        + "Cancelling skips those (the block still breaks).")
                .build());

        // ---- Event values: event-string is the mine's name ----
        EventValueRegistry values = addon.registry(EventValueRegistry.class); // the addon's view can register
        values.register(EventValue.simple(CataMineResetEvent.class, String.class, CataMineResetEvent::getMineName));
        values.register(EventValue.simple(CataMineResetCompleteEvent.class, String.class,
                CataMineResetCompleteEvent::getMineName));
        values.register(EventValue.simple(CataMineBlockBreakEvent.class, String.class,
                CataMineBlockBreakEvent::getMineName));
        values.register(EventValue.simple(CataMineBlockBreakEvent.class, Block.class,
                CataMineBlockBreakEvent::getBlock));

        // ---- Effects, expressions, conditions ----
        syntax.register(SyntaxRegistry.EFFECT, SyntaxInfo.builder(EffResetMine.class)
                .supplier(EffResetMine::new)
                .addPatterns("reset [the] [cata[mines]] mine[s] %strings%")
                .build());
        syntax.register(SyntaxRegistry.EXPRESSION, DefaultSyntaxInfos.Expression
                .builder(ExprResetCause.class, String.class)
                .supplier(ExprResetCause::new)
                .addPatterns("[the] [mine] reset cause")
                .build());
        syntax.register(SyntaxRegistry.EXPRESSION, DefaultSyntaxInfos.Expression
                .builder(ExprMineNumber.class, Number.class)
                .supplier(ExprMineNumber::new)
                .addPatterns(ExprMineNumber.PATTERNS)
                .build());
        syntax.register(SyntaxRegistry.EXPRESSION, DefaultSyntaxInfos.Expression
                .builder(ExprTimeUntilReset.class, Timespan.class)
                .supplier(ExprTimeUntilReset::new)
                .addPatterns("[the] time (until|before) [the] [next] reset of [the] mine %string%")
                .build());
        syntax.register(SyntaxRegistry.EXPRESSION, DefaultSyntaxInfos.Expression
                .builder(ExprAllMines.class, String.class)
                .supplier(ExprAllMines::new)
                .addPatterns("[the] [names of [all]] [the] [cata[mines]] mines", "all [[of] the] [cata[mines]] mines")
                .build());
        syntax.register(SyntaxRegistry.CONDITION, SyntaxInfo.builder(CondInMine.class)
                .supplier(CondInMine::new)
                .addPatterns("%locations% (is|are) (in|inside) [the] mine %string%",
                        "%locations% (isn't|is not|aren't|are not) (in|inside) [the] mine %string%")
                .build());
    }
}
