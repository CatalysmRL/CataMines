package me.catalysmrl.catamines.utils;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.jetbrains.annotations.Nullable;

/**
 * Attributes looked up by their id, which works on every supported version. The {@code Attribute} constants were
 * renamed in 1.21.3 ({@code PLAYER_BLOCK_BREAK_SPEED} became {@code BLOCK_BREAK_SPEED}), so using them directly
 * fails on older servers.
 */
public final class Attributes {

    public static final @Nullable Attribute MAX_HEALTH = find("max_health", "generic.max_health");
    public static final @Nullable Attribute BLOCK_BREAK_SPEED = find("block_break_speed", "player.block_break_speed");
    public static final @Nullable Attribute BLOCK_INTERACTION_RANGE = find("block_interaction_range",
            "player.block_interaction_range");

    private Attributes() {
    }

    /** The attribute with the id it has since 1.21.3, or the one it had before. */
    private static @Nullable Attribute find(String id, String oldId) {
        Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(id));
        return attribute != null ? attribute : Registry.ATTRIBUTE.get(NamespacedKey.minecraft(oldId));
    }
}
