package me.catalysmrl.catamines.rules;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Vault's economy. Only loaded when Vault is installed (it references Vault classes). */
final class VaultHook {

    private VaultHook() {
    }

    /**
     * Pays (positive) or takes (negative) money.
     *
     * @return false if there's no economy plugin or it refused (e.g. not enough money to take)
     */
    static boolean pay(OfflinePlayer player, double amount) {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (provider == null)
            return false;
        Economy economy = provider.getProvider();
        EconomyResponse response = amount >= 0 ? economy.depositPlayer(player, amount)
                : economy.withdrawPlayer(player, -amount);
        return response.transactionSuccess();
    }

    /** The player's money; 0 without an economy plugin. */
    static double balance(OfflinePlayer player) {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        return provider == null ? 0 : provider.getProvider().getBalance(player);
    }

    static boolean hasEconomy() {
        return Bukkit.getServicesManager().getRegistration(Economy.class) != null;
    }
}
