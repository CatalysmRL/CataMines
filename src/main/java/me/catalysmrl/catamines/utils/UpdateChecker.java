package me.catalysmrl.catamines.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Asks Hangar and Modrinth for newer CataMines versions for this server's Minecraft version, on startup and twice a
 * day (the newest of both counts, so a version only on one of them is found too).
 * The console hears about one once (with both download pages), players with {@link #PERMISSION} when they join. Running a beta, newer betas
 * count too; running a release, only releases. Off with {@code update-check: false} in config.yml.
 */
public final class UpdateChecker implements Listener {

    public static final String PERMISSION = "catamines.updates";
    private static final String MODRINTH = "catamines";
    private static final String HANGAR = "CataMines";
    private static final String PAGES = "https://hangar.papermc.io/Catalysm/CataMines/versions or "
            + "https://modrinth.com/plugin/" + MODRINTH + "/versions";
    private static final long TWELVE_HOURS = 20L * 60 * 60 * 12;

    private final CataMines plugin;
    private final String current;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile @Nullable String newer;
    private String logged;

    public UpdateChecker(CataMines plugin) {
        this.plugin = plugin;
        this.current = plugin.getPluginMeta().getVersion();
    }

    /** The newer version found, or null. */
    public @Nullable String newer() {
        return newer;
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, this::check, 20L * 5, TWELVE_HOURS);
    }

    private void check() {
        if (!plugin.getConfig().getBoolean("update-check", true))
            return;
        String found = newest(fromHangar(), fromModrinth());
        if (found == null || Versions.compare(found, current) <= 0)
            return;
        newer = found;
        if (!found.equals(logged)) {
            logged = found;
            plugin.getLogger().info("CataMines " + found + " is out (you have " + current + "): " + PAGES);
        }
    }

    private static @Nullable String newest(@Nullable String a, @Nullable String b) {
        if (a == null)
            return b;
        return b == null || Versions.compare(a, b) >= 0 ? a : b;
    }

    /** The newest version on Hangar for Paper on this server's Minecraft version, of the kinds this version wants. */
    private @Nullable String fromHangar() {
        String query = "?limit=25&platform=PAPER&platformVersion=" + encode(plugin.getServer().getMinecraftVersion());
        JsonObject page = get("https://hangar.papermc.io/api/v1/projects/" + HANGAR + "/versions" + query)
                instanceof JsonObject object ? object : null;
        if (page == null || !(page.get("result") instanceof JsonArray versions))
            return null;
        String best = null;
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            String number = version.get("name").getAsString();
            String channel = version.has("channel") ? version.getAsJsonObject("channel").get("name").getAsString()
                    : "Release";
            boolean release = channel.equalsIgnoreCase("release");
            if (wanted(number, release) && (best == null || Versions.compare(number, best) > 0))
                best = number;
        }
        return best;
    }

    /** The newest version on Modrinth for Paper on this server's Minecraft version, of the kinds this version wants. */
    private @Nullable String fromModrinth() {
        String query = "?loaders=" + encode("[\"paper\"]")
                + "&game_versions=" + encode("[\"" + plugin.getServer().getMinecraftVersion() + "\"]");
        JsonElement answer = get("https://api.modrinth.com/v2/project/" + MODRINTH + "/version" + query);
        if (!(answer instanceof JsonArray versions))
            return null;
        String best = null;
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            String number = version.get("version_number").getAsString();
            String type = version.has("version_type") ? version.get("version_type").getAsString() : "release";
            if (wanted(number, type.equals("release")) && (best == null || Versions.compare(number, best) > 0))
                best = number;
        }
        return best;
    }

    /** Running a beta, every version counts; running a release, only releases. */
    private boolean wanted(String number, boolean release) {
        return (release && !Versions.isPreRelease(number)) || Versions.isPreRelease(current);
    }

    /** The JSON answer, or null if the site can't be reached, doesn't list CataMines (yet) or answers oddly. */
    private @Nullable JsonElement get(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "CatalysmRL/CataMines/" + current + " (github.com/CatalysmRL/CataMines)")
                    .timeout(Duration.ofSeconds(15))
                    .GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 ? JsonParser.parseString(response.body()) : null;
        } catch (Exception e) {
            if (e instanceof InterruptedException)
                Thread.currentThread().interrupt();
            return null; // offline or the site is down: try again next time
        }
    }


    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String version = newer;
        if (version == null || !player.hasPermission(PERMISSION))
            return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline())
                Message.UPDATE_AVAILABLE.send(player, version, current);
        }, 40L);
    }
}
