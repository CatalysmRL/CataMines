package me.catalysmrl.catamines.utils.helper;

import org.bukkit.Bukkit;

public final class CompatibilityProvider {

    private CompatibilityProvider() {
        //no instance
    }

    private static boolean faweEnabled;
    private static boolean papiEnabled;
    private static boolean skriptEnabled;

    public static void checkCompatibility() {
        faweEnabled = Bukkit.getPluginManager().isPluginEnabled("FastAsyncWorldEdit");
        papiEnabled = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
        skriptEnabled = Bukkit.getPluginManager().isPluginEnabled("Skript");
    }

    public static boolean isFaweEnabled() {
        return faweEnabled;
    }

    public static boolean isPapiEnabled() {
        return papiEnabled;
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
