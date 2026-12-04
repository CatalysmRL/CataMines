package me.catalysmrl.catamines.utils.placeholders;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.TimeFormat;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * {@code %catamines_<value>_<mine>%}: {@code name}, {@code displayname}, {@code remaining}, {@code total},
 * {@code mined}, {@code remainingpercent}, {@code nextreset} (formatted), {@code nextresetseconds}.
 * Mine names may contain underscores; everything after the first {@code _} is the mine.
 */
public class CataMinePlaceHolders extends PlaceholderExpansion {

    private final CataMines plugin;

    public CataMinePlaceHolders(CataMines plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "catamines";
    }

    @Override
    public @NotNull String getAuthor() {
        return String.join(", ", plugin.getPluginMeta().getAuthors());
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String identifier) {
        if (identifier.equals("prefix"))
            return Lang.legacy(Lang.get().text("prefix", player == null ? null : player.getPlayer()));
        int split = identifier.indexOf('_');
        if (split <= 0)
            return null;
        Optional<Mine> found = plugin.getMineRegistry().get(identifier.substring(split + 1));
        if (found.isEmpty())
            return null;
        Mine mine = found.get();

        long now = System.currentTimeMillis();
        return switch (identifier.substring(0, split)) {
            case "name" -> mine.name();
            case "displayname" -> Lang.legacy(Lang.get().parse(mine.definition().displayName(), player == null ? null : player.getPlayer()));
            case "remaining" -> String.valueOf(mine.state().remainingBlocks());
            case "total" -> String.valueOf(mine.state().totalBlocks());
            case "mined" -> String.valueOf(mine.state().totalBlocks() - mine.state().remainingBlocks());
            case "remainingpercent" -> String.valueOf(Math.round(mine.state().remainingPercent()));
            case "nextreset", "nextresetseconds" -> {
                OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, now);
                if (seconds.isEmpty())
                    yield "-";
                yield identifier.startsWith("nextresetseconds") ? String.valueOf(seconds.getAsLong())
                        : TimeFormat.clock(seconds.getAsLong());
            }
            default -> null;
        };
    }
}
