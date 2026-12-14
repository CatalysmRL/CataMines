package me.catalysmrl.catamines.utils.placeholders;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.lang.Lang;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * {@code %catamines_<value>_<mine>%}: {@code name}, {@code displayname}, {@code remaining}, {@code total},
 * {@code mined}, {@code remainingpercent}, {@code players}, {@code nextreset} (and {@code short}, {@code long},
 * {@code seconds}), and the names CataMines 2 used. Mine names may contain underscores; everything after the first
 * {@code _} is the mine.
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

    /**
     * {@code var_global.x}, {@code var_player.x}, and for mine scopes the mine first: {@code var_gold:mine.x},
     * {@code var_gold:mine.player.x}. 0 if not set.
     */
    private @Nullable String variable(@Nullable OfflinePlayer player, String written) {
        int colon = written.indexOf(':');
        String mine = colon < 0 ? null : written.substring(0, colon);
        me.catalysmrl.catamines.runtime.Variables.Ref ref;
        try {
            ref = me.catalysmrl.catamines.runtime.Variables.parse(written.substring(colon + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (ref.scope().perMine() && (mine == null || plugin.getMineRegistry().get(mine).isEmpty()))
            return null;
        String value = plugin.getVariables().get(ref, mine, player == null ? null : player.getUniqueId());
        return value == null ? "0" : value;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String identifier) {
        if (identifier.equals("prefix"))
            return Lang.legacy(Lang.get().text("prefix", player == null ? null : player.getPlayer()));
        if (identifier.startsWith("var_"))
            return variable(player, identifier.substring(4));
        int split = identifier.indexOf('_');
        if (split <= 0)
            return null;
        Optional<Mine> found = plugin.getMineRegistry().get(identifier.substring(split + 1));
        if (found.isEmpty())
            return null;
        Mine mine = found.get();

        org.bukkit.entity.Player viewer = player == null ? null : player.getPlayer();
        // The second name of each pair is the one CataMines 2 used, so scoreboards keep working after an update
        return switch (identifier.substring(0, split).toLowerCase(java.util.Locale.ROOT)) {
            case "name" -> mine.name();
            case "displayname" -> Lang.legacy(Lang.get().parseName(mine.definition().displayName(), viewer));
            case "remaining", "remainingblocks" -> String.valueOf(mine.state().remainingBlocks());
            case "total", "totalblocks" -> String.valueOf(mine.state().totalBlocks());
            case "mined", "minedblocks" ->
                    String.valueOf(mine.state().totalBlocks() - mine.state().remainingBlocks());
            case "remainingpercent", "remainingblockspercentage", "remainingblocksper" ->
                    String.valueOf(Math.round(mine.state().remainingPercent()));
            case "players" -> String.valueOf(players(mine));
            case "nextreset", "countdown", "time" -> nextReset(mine, "clock", viewer);
            case "nextresetshort" -> nextReset(mine, "short", viewer);
            case "nextresetlong", "timestring" -> nextReset(mine, "long", viewer);
            case "nextresetseconds", "remainingseconds" -> nextReset(mine, "seconds", viewer);
            case "resetpercentage" -> resetPercentage(mine);
            default -> null;
        };
    }

    /** The time until the timer reset in a style of {@link Lang#time}, or in seconds; {@code -} without a timer. */
    private String nextReset(Mine mine, String style, org.bukkit.entity.@Nullable Player viewer) {
        OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, System.currentTimeMillis());
        if (seconds.isEmpty())
            return "-";
        return style.equals("seconds") ? String.valueOf(seconds.getAsLong())
                : Lang.get().time(seconds.getAsLong(), style, viewer);
    }

    private long players(Mine mine) {
        try {
            me.catalysmrl.catamines.worldedit.CompiledMine compiled = plugin.getResetter().compile(mine);
            return plugin.getServer().getOnlinePlayers().stream()
                    .filter(p -> compiled.contains(p.getLocation())).count();
        } catch (me.catalysmrl.catamines.worldedit.CompiledMine.CompileException e) {
            return 0;
        }
    }

    /** The percent of blocks left that resets the mine (worked out for a number of blocks); 0 without one. */
    private String resetPercentage(Mine mine) {
        me.catalysmrl.catamines.model.BlocksLeft at = mine.definition().reset().remaining();
        if (at == null)
            return "0";
        if (at.percent())
            return String.valueOf(Math.round(at.amount()));
        long total = mine.state().totalBlocks();
        return String.valueOf(total <= 0 ? 0 : Math.round(at.amount() * 100 / total));
    }
}
