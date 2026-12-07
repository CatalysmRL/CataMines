package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The built-in mine messages switched on in {@code settings}: warnings, reset message, countdown. Sent to players
 * inside the mine or within {@code broadcast-distance}. The text is the mine's or {@code mine-defaults}' own
 * ({@code warning-text}, ...) if set, else the language file's in each player's language. Main thread only.
 */
final class Broadcasts {

    private Broadcasts() {
    }

    static void warning(Mine mine, CompiledMine compiled, long seconds) {
        String own = compiled.definition().settings().warningText();
        forPlayersNear(compiled, player -> player.sendMessage(
                text(own, Message.MINE_WARNING, mine, compiled, player, "warning", seconds)));
    }

    static void reset(Mine mine, CompiledMine compiled) {
        String own = compiled.definition().settings().resetText();
        forPlayersNear(compiled, player -> player.sendMessage(
                text(own, Message.MINE_RESET, mine, compiled, player, "reset", 0)));
    }

    /** The countdown text (action bar or boss bar) for one player. */
    static Component countdown(Mine mine, CompiledMine compiled, Player player, long secondsLeft) {
        return text(compiled.definition().settings().countdownText(), Message.MINE_COUNTDOWN, mine, compiled, player,
                "countdown", secondsLeft);
    }

    static void forPlayersNear(CompiledMine compiled, Consumer<Player> action) {
        Double distance = compiled.definition().settings().broadcastDistance();
        double d = distance == null ? 0 : distance;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (compiled.isNear(player.getLocation(), d))
                action.accept(player);
        }
    }

    /** {@code <mine>} (display name) and the times work in both; own texts also take rule placeholders. */
    private static Component text(@Nullable String own, Message fallback, Mine mine, CompiledMine compiled,
            Player player, String trigger, long seconds) {
        TagResolver name = Placeholder.component("mine",
                Lang.get().parseName(compiled.definition().displayName(), player));
        TagResolver time = Lang.get().time(seconds, player);
        if (own == null)
            return fallback.component(player, name, time);
        RuleContext ctx = RuleDispatcher.playerContext(trigger, mine, compiled, player);
        return Lang.get().parseSettingText(ctx.resolveText(own, ctx.triggerTarget()), player, name, time);
    }
}
