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
import java.util.concurrent.CompletableFuture;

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
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::check, 20L * 5, TWELVE_HOURS);
    }

    /**
     * Main thread. The answers come in on the HTTP client's own threads, not the server's scheduler, so a slow site
     * never holds up a server stop.
     */
    private void check() {
        if (!plugin.getConfig().getBoolean("update-check", true))
            return;
        String minecraft = plugin.getServer().getMinecraftVersion();
        get(hangarUrl(minecraft)).thenCombine(get(modrinthUrl(minecraft)),
                        (hangar, modrinth) -> newest(fromHangar(hangar), fromModrinth(modrinth)))
                .thenAccept(this::found)
                .exceptionally(e -> null); // odd answers: try again next time
    }

    private synchronized void found(@Nullable String found) {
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

    private static String hangarUrl(String minecraft) {
        return "https://hangar.papermc.io/api/v1/projects/" + HANGAR + "/versions?limit=25&platform=PAPER&platformVersion="
                + encode(minecraft);
    }

    private static String modrinthUrl(String minecraft) {
        return "https://api.modrinth.com/v2/project/" + MODRINTH + "/version?loaders=" + encode("[\"paper\"]")
                + "&game_versions=" + encode("[\"" + minecraft + "\"]");
    }

    /** The newest version in Hangar's answer (Paper, this Minecraft version), of the kinds this version wants. */
    private @Nullable String fromHangar(@Nullable JsonElement answer) {
        JsonObject page = answer instanceof JsonObject object ? object : null;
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

    /** The newest version in Modrinth's answer (Paper, this Minecraft version), of the kinds this version wants. */
    private @Nullable String fromModrinth(@Nullable JsonElement answer) {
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
    private CompletableFuture<@Nullable JsonElement> get(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "CatalysmRL/CataMines/" + current + " (github.com/CatalysmRL/CataMines)")
                .timeout(Duration.ofSeconds(15))
                .GET().build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).handle((response, error) -> {
            if (error != null || response.statusCode() != 200)
                return null; // offline or the site is down: try again next time
            try {
                return JsonParser.parseString(response.body());
            } catch (RuntimeException e) {
                return null;
            }
        });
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
