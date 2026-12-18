package me.catalysmrl.catamines.utils.placeholders;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.lang.Lang;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * {@code %catamines_<value>_<mine>%}: {@code name}, {@code displayname}, {@code remaining}, {@code total},
 * {@code mined}, {@code remainingpercent}, {@code players}, {@code nextreset} (and {@code short}, {@code long},
 * {@code seconds}), stats (see {@link #stats}), and the names CataMines 2 used. Without a mine: the one near the
 * player ({@link me.catalysmrl.catamines.reset.ResetScheduler#nearMine}); {@code countdown}: its countdown text. Mine names may contain underscores; everything after the first
 * {@code _} is the mine.
 */
public class CataMinePlaceHolders extends PlaceholderExpansion {

    /** The values that take a mine; without one, the mine near the player. */
    private static final java.util.Set<String> VALUES = java.util.Set.of("name", "displayname", "remaining",
            "remainingblocks", "total", "totalblocks", "mined", "minedblocks", "remainingpercent",
            "remainingblockspercentage", "remainingblocksper", "players", "variant", "nextvariant", "nextreset", "time",
            "nextresetshort", "nextresetlong", "timestring", "nextresetseconds", "remainingseconds", "resetpercentage");
    /** The ones about the timer: without a mine, only mines with a timer count. */
    private static final java.util.Set<String> TIMED = java.util.Set.of("nextreset", "time", "nextresetshort",
            "nextresetlong", "timestring", "nextresetseconds", "remainingseconds");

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
        org.bukkit.entity.Player online = player == null ? null : player.getPlayer();
        if (identifier.equals("countdown"))
            return online == null ? "" : plugin.getResetScheduler().countdown(online).map(Lang::legacy).orElse("");
        String stats = stats(player, identifier);
        if (stats != null)
            return stats;
        int split = identifier.indexOf('_');
        if (split == 0)
            return null;
        String value = (split < 0 ? identifier : identifier.substring(0, split)).toLowerCase(java.util.Locale.ROOT);
        Optional<Mine> found;
        if (split < 0) {
            // No mine: the one whose messages reach the player (with a timer for the countdowns); nothing if none
            if (!VALUES.contains(value))
                return null;
            found = online == null ? Optional.empty() : plugin.getResetScheduler().nearMine(online, TIMED.contains(value));
            if (found.isEmpty())
                return "";
        } else {
            found = plugin.getMineRegistry().get(identifier.substring(split + 1));
            if (found.isEmpty())
                return null;
        }
        Mine mine = found.get();

        org.bukkit.entity.Player viewer = online;
        // The second name of each pair is the one CataMines 2 used, so scoreboards keep working after an update
        return switch (value) {
            case "name" -> mine.name();
            case "displayname" -> Lang.legacy(Lang.get().parseName(mine.definition().displayName(), viewer));
            case "remaining", "remainingblocks" -> String.valueOf(mine.state().remainingBlocks());
            case "total", "totalblocks" -> String.valueOf(mine.state().totalBlocks());
            case "mined", "minedblocks" ->
                    String.valueOf(mine.state().totalBlocks() - mine.state().remainingBlocks());
            case "remainingpercent", "remainingblockspercentage", "remainingblocksper" ->
                    String.valueOf(Math.round(mine.state().remainingPercent()));
            case "players" -> String.valueOf(players(mine));
            case "variant" -> String.join(", ", mine.currentPlan().variants());
            case "nextvariant" -> nextVariant(mine);
            case "nextreset", "countdown", "time" -> nextReset(mine, "clock", viewer);
            case "nextresetshort" -> nextReset(mine, "short", viewer);
            case "nextresetlong", "timestring" -> nextReset(mine, "long", viewer);
            case "nextresetseconds", "remainingseconds" -> nextReset(mine, "seconds", viewer);
            case "resetpercentage" -> resetPercentage(mine);
            default -> null;
        };
    }

    /**
     * Blocks mined: {@code blocks} and {@code blocks_<mine>} (the player's), {@code allblocks} and
     * {@code allblocks_<mine>} (everyone's), {@code top_<place>_name} and {@code top_<place>_blocks} (and
     * {@code _<mine>} after them for one mine).
     */
    private @Nullable String stats(@Nullable OfflinePlayer player, String identifier) {
        me.catalysmrl.catamines.runtime.MiningStats stats = plugin.getStats();
        if (identifier.equals("blocks") || identifier.startsWith("blocks_")) {
            String mine = identifier.equals("blocks") ? null : mineName(identifier.substring(7));
            if (player == null || (mine == null && !identifier.equals("blocks")))
                return identifier.equals("blocks") ? "0" : null;
            return String.valueOf(stats.blocks(player.getUniqueId(), mine));
        }
        if (identifier.equals("allblocks"))
            return String.valueOf(stats.total(null));
        if (identifier.startsWith("allblocks_")) {
            String mine = mineName(identifier.substring(10));
            return mine == null ? null : String.valueOf(stats.total(mine));
        }
        if (!identifier.startsWith("top_"))
            return null;
        // top_<place>_<name|blocks>[_<mine>]
        String[] parts = identifier.split("_", 4);
        if (parts.length < 3)
            return null;
        int place;
        try {
            place = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        String mine = parts.length == 4 ? mineName(parts[3]) : null;
        if (place < 1 || place > 100 || (parts.length == 4 && mine == null))
            return null;
        List<me.catalysmrl.catamines.runtime.MiningStats.Entry> top =
                stats.top(mine, place, System.currentTimeMillis());
        boolean name = parts[2].equals("name");
        if (!name && !parts[2].equals("blocks"))
            return null;
        if (top.size() < place)
            return name ? "-" : "0";
        return name ? top.get(place - 1).name() : String.valueOf(top.get(place - 1).blocks());
    }

    private @Nullable String mineName(String written) {
        return plugin.getMineRegistry().get(written).map(Mine::name).orElse(null);
    }

    /** The time until the timer reset in a style of {@link Lang#time}, or in seconds; {@code -} without a timer. */
    private String nextReset(Mine mine, String style, org.bukkit.entity.@Nullable Player viewer) {
        OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, System.currentTimeMillis());
        if (seconds.isEmpty())
            return "-";
        return style.equals("seconds") ? String.valueOf(seconds.getAsLong())
                : Lang.get().time(seconds.getAsLong(), style, viewer);
    }

    /** The variant the next reset fills. Rolled on the main thread only, PlaceholderAPI may ask from others. */
    private String nextVariant(Mine mine) {
        me.catalysmrl.catamines.engine.ResetPlan next = org.bukkit.Bukkit.isPrimaryThread()
                ? CataMines.getInstance().getResetter().nextPlan(mine) : mine.state().peekNextPlan();
        return next == null ? "" : String.join(", ", next.variants());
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
