package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * The built-in mine messages switched on in {@code settings}: warnings, reset message, action bar. Sent to players
 * inside the mine or within {@code broadcast-distance}. The text is the mine's or {@code mine-defaults}' own
 * ({@code warning-text}, ...) if set, else the language file's in each player's language. Main thread only.
 */
final class Broadcasts {

    private Broadcasts() {
    }

    static void warning(Mine mine, CompiledMine compiled, long seconds) {
        MineSettings settings = compiled.definition().settings();
        String time = Durations.format(Duration.ofSeconds(seconds));
        forPlayersNear(compiled, player -> player.sendMessage(
                text(settings.warningText(), Message.MINE_WARNING, mine, compiled, player, "warning", time)));
    }

    static void reset(Mine mine, CompiledMine compiled) {
        MineSettings settings = compiled.definition().settings();
        forPlayersNear(compiled, player -> player.sendMessage(
                text(settings.resetText(), Message.MINE_RESET, mine, compiled, player, "reset", "")));
    }

    static void actionbar(Mine mine, CompiledMine compiled, @Nullable Long secondsLeft) {
        MineSettings settings = compiled.definition().settings();
        String time = secondsLeft == null ? "-" : Durations.format(Duration.ofSeconds(secondsLeft));
        forPlayersNear(compiled, player -> player.sendActionBar(
                text(settings.actionbarText(), Message.MINE_ACTIONBAR, mine, compiled, player, "actionbar", time)));
    }

    private static void forPlayersNear(CompiledMine compiled, Consumer<Player> action) {
        Double distance = compiled.definition().settings().broadcastDistance();
        double d = distance == null ? 0 : distance;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (compiled.isNear(player.getLocation(), d))
                action.accept(player);
        }
    }

    /** {@code <mine>} (display name) and {@code <time>} work in both; own texts also take rule placeholders. */
    private static Component text(@Nullable String own, Message fallback, Mine mine, CompiledMine compiled,
            Player player, String trigger, String time) {
        Component displayName = Lang.get().parse(compiled.definition().displayName(), player);
        if (own == null) {
            return fallback.placeholders().size() == 1 ? fallback.component(player, displayName)
                    : fallback.component(player, displayName, time);
        }
        RuleContext ctx = RuleDispatcher.playerContext(trigger, mine, compiled, player);
        return Lang.get().parse(ctx.resolve(own, ctx.triggerTarget()), player,
                Placeholder.component("mine", displayName), Placeholder.unparsed("time", time));
    }
}
