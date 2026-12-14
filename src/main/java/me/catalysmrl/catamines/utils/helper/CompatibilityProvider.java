package me.catalysmrl.catamines.utils.helper;

import org.bukkit.Bukkit;

public final class CompatibilityProvider {

    private CompatibilityProvider() {
        //no instance
    }

    private static boolean faweEnabled;
    private static boolean papiEnabled;
    private static boolean skriptEnabled;
    private static boolean worldGuardEnabled;

    public static void checkCompatibility() {
        faweEnabled = Bukkit.getPluginManager().isPluginEnabled("FastAsyncWorldEdit");
        papiEnabled = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
        skriptEnabled = Bukkit.getPluginManager().isPluginEnabled("Skript");
        worldGuardEnabled = Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
    }

    public static boolean isFaweEnabled() {
        return faweEnabled;
    }

    public static boolean isPapiEnabled() {
        return papiEnabled;
    }

    public static boolean isWorldGuardEnabled() {
        return worldGuardEnabled;
    }

    /** Whether Skript is installed and CataMines' Skript syntax could be registered. */
    public static boolean isSkriptEnabled() {
        return skriptEnabled;
    }

    /** Skript is installed, but its version isn't supported. */
    public static void skriptFailed() {
        skriptEnabled = false;
    }
}
