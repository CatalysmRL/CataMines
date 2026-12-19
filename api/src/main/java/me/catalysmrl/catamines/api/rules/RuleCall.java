package me.catalysmrl.catamines.api.rules;

import me.catalysmrl.catamines.api.CataMine;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/**
 * A rule line running: what happened, the target and the arguments, placeholders worked out for the target.
 * Main thread.
 */
public interface RuleCall extends RuleArguments {

    /** The mine whose rule runs. */
    CataMine mine();

    /** The trigger, like {@code break}, {@code reset}, {@code enter} or {@code warning}. */
    String trigger();

    /** The player who caused it ({@code @trigger}); null for e.g. {@code on-reset}. */
    @Nullable Player triggerPlayer();

    /** Where it happened: the broken block, or the mine's first region for resets. */
    Location location();

    /** The block it's about (broken, placed or clicked), null without one. */
    @Nullable Block block();

    /** The variant the rule belongs to, null for rules of the whole mine. */
    @Nullable String variant();

    /** The Bukkit event behind it (break, place, interact), null for others like resets. */
    @Nullable Event event();

    /**
     * Who or where the action applies to (once per target). For conditions in {@code if:} and for targeters: the
     * trigger, null if there is none.
     */
    @Nullable RuleTarget target();

    /** The argument with placeholders worked out (for the target), null if not given. */
    @Nullable String text(String... names);

    /** The argument as a message for players: placeholders worked out (safely) and MiniMessage parsed. */
    @Nullable Component message(String... names);

    /** The argument as a number, placeholders and math worked out; {@code fallback} if missing or not a number. */
    double number(double fallback, String... names);

    /** Any text with placeholders worked out for the target (for commands and the like, not for messages). */
    String resolve(String text);
}
