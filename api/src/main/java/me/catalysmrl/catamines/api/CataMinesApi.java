package me.catalysmrl.catamines.api;

import me.catalysmrl.catamines.api.rules.RuleAction;
import me.catalysmrl.catamines.api.rules.RuleCondition;
import me.catalysmrl.catamines.api.rules.RulePlaceholder;
import me.catalysmrl.catamines.api.rules.RuleTargeter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * What other plugins can do with CataMines. Get it with {@link #get()} once CataMines is enabled (add
 * {@code depend: [CataMines]} or {@code softdepend: [CataMines]} to your plugin.yml).
 * <p>
 * Call it from the main server thread. Events are in {@link me.catalysmrl.catamines.api.event}.
 */
public interface CataMinesApi {

    /**
     * The API.
     *
     * @throws IllegalStateException if CataMines isn't enabled
     */
    static CataMinesApi get() {
        RegisteredServiceProvider<CataMinesApi> provider = Bukkit.getServicesManager()
                .getRegistration(CataMinesApi.class);
        if (provider == null)
            throw new IllegalStateException("CataMines isn't enabled");
        return provider.getProvider();
    }

    /** The CataMines version, like {@code 3.2.0}. */
    String version();

    /** Every mine that's loaded. */
    Collection<CataMine> mines();

    /** The mine with this name. */
    Optional<CataMine> mine(String name);

    /** The mine whose regions contain this location (the first one if mines overlap). */
    Optional<CataMine> mineAt(Location location);

    /**
     * A variable, the same ones rules use ({@code <var.global.booster>}).
     *
     * @param name   with its scope: {@code global.x}, {@code mine.x}, {@code player.x} or {@code mine.player.x}
     * @param mine   the mine, for {@code mine.} variables (else ignored)
     * @param player the player, for {@code player.} variables (else ignored)
     * @return its value, empty if it isn't set
     * @throws IllegalArgumentException if the name is invalid, or the mine or player its scope needs is missing
     */
    Optional<String> variable(String name, @Nullable String mine, @Nullable UUID player);

    /**
     * Sets a variable (see {@link #variable}), like {@code /cm var set}.
     *
     * @param value   the new value, null to remove it
     * @param lasting how long the value lasts (it's removed after), null for always
     * @throws IllegalArgumentException if the name is invalid, or the mine or player its scope needs is missing
     */
    void setVariable(String name, @Nullable String mine, @Nullable UUID player, @Nullable String value,
            @Nullable Duration lasting);

    /**
     * Adds an action to rules ({@code - name{...} @target}). Removed again when {@code plugin} is disabled. Mines
     * using it are loaded again, so register it in your {@code onEnable}.
     *
     * @param name    a lowercase letter, then lowercase letters, digits, {@code _} and {@code -}
     * @param aliases other names for it
     * @throws IllegalArgumentException if a name is invalid or already taken (by CataMines or another plugin)
     */
    void registerAction(Plugin plugin, String name, RuleAction action, String... aliases);

    /** A condition for rules ({@code if:} and {@code ?name{...}}), like {@link #registerAction}. */
    void registerCondition(Plugin plugin, String name, RuleCondition condition, String... aliases);

    /** A targeter for rules ({@code @name{...}}), like {@link #registerAction}. */
    void registerTargeter(Plugin plugin, String name, RuleTargeter targeter, String... aliases);

    /**
     * Placeholders {@code <prefix.anything>} for every CataMines text that has placeholders. Removed again when
     * {@code plugin} is disabled.
     *
     * @param prefix a lowercase letter, then lowercase letters, digits, {@code _} and {@code -}; not one of CataMines' own ({@code mine},
     *               {@code var}, ...)
     * @throws IllegalArgumentException if the prefix is invalid or taken
     */
    void registerPlaceholder(Plugin plugin, String prefix, RulePlaceholder placeholder);
}
