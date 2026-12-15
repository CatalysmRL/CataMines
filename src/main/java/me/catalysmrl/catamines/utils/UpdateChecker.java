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
 * Asks Modrinth for newer CataMines versions for this server's Minecraft version, on startup and twice a day.
 * The console hears about one once, players with {@link #PERMISSION} when they join. Running a beta, newer betas
 * count too; running a release, only releases. Off with {@code update-check: false} in config.yml.
 */
public final class UpdateChecker implements Listener {

    public static final String PERMISSION = "catamines.updates";
    private static final String PROJECT = "catamines";
    private static final String PAGE = "https://modrinth.com/plugin/" + PROJECT + "/versions";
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
        String found;
        try {
            found = latest();
        } catch (Exception e) {
            return; // offline, Modrinth down or not listed yet: try again next time
        }
        if (found == null || Versions.compare(found, current) <= 0)
            return;
        newer = found;
        if (!found.equals(logged)) {
            logged = found;
            plugin.getLogger().info("CataMines " + found + " is out (you have " + current + "): " + PAGE);
        }
    }

    /** The newest version for this server's Minecraft version and loader, of the kinds this version wants. */
    private @Nullable String latest() throws Exception {
        String query = "?loaders=" + encode("[\"paper\"]")
                + "&game_versions=" + encode("[\"" + plugin.getServer().getMinecraftVersion() + "\"]");
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        "https://api.modrinth.com/v2/project/" + PROJECT + "/version" + query))
                .header("User-Agent", "CatalysmRL/CataMines/" + current + " (github.com/CatalysmRL/CataMines)")
                .timeout(Duration.ofSeconds(15))
                .GET().build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200)
            return null;
        boolean preReleases = Versions.isPreRelease(current);
        String best = null;
        JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            String number = version.get("version_number").getAsString();
            String type = version.has("version_type") ? version.get("version_type").getAsString() : "release";
            if (!type.equals("release") && !preReleases)
                continue;
            if (best == null || Versions.compare(number, best) > 0)
                best = number;
        }
        return best;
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
