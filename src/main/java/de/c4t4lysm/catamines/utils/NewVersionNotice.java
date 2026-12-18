package de.c4t4lysm.catamines.utils;

import de.c4t4lysm.catamines.CataMines;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.logging.Logger;

/**
 * Tells admins of Paper 1.21+ servers that CataMines 3 can run on their server. CataMines 3 needs Paper, so plain
 * Spigot servers and older versions don't get the notice.
 */
public final class NewVersionNotice {

    private static final String MODRINTH = "https://modrinth.com/plugin/catamines";
    private static final String HANGAR = "https://hangar.papermc.io/Catalysm/CataMines";

    private NewVersionNotice() {
    }

    /** Whether the server can run CataMines 3 and the notice isn't turned off in the config. */
    public static boolean applies() {
        return CataMines.getInstance().getConfig().getBoolean("announceCataMines3", true) && isPaper() && isAtLeast121();
    }

    public static void log(Logger logger) {
        logger.info("CataMines 3 is out for Paper servers like yours: a rewrite with lots of new features.");
        logger.info("Your mines are converted automatically when you install it (the old files are kept in mines/v2-backup).");
        logger.info("Back up your server first. Download: " + MODRINTH + " or " + HANGAR);
        logger.info("To hide this message, set announceCataMines3 to false in the config.");
    }

    public static void send(Player player) {
        player.sendMessage(CataMines.PREFIX + "§bCataMines §63 §7is out for Paper servers like this one.\n"
                + "§fYour mines are converted automatically.\n"
                + "§7Download it from:\n"
                + "§a" + MODRINTH + "\n"
                + "§a" + HANGAR);
    }

    private static boolean isPaper() {
        for (String name : new String[]{"io.papermc.paper.configuration.Configuration", "com.destroystokyo.paper.PaperConfig"}) {
            try {
                Class.forName(name);
                return true;
            } catch (ClassNotFoundException ignored) {
            }
        }
        return false;
    }

    /** {@code 1.21.4-R0.1-SNAPSHOT}, {@code 26.3-...}: 1.21 or newer. */
    private static boolean isAtLeast121() {
        String[] parts = Bukkit.getBukkitVersion().split("-")[0].split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major > 1 || minor >= 21;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
