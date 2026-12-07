package me.catalysmrl.catamines.command;

import org.bukkit.permissions.Permissible;

/**
 * Permissions for what can run console commands: editing rules, and blocks with NBT ({@code command_block{...}},
 * signs with click events). They are outside {@code catamines.*} on purpose, also for permission plugins that grant
 * everything starting with {@code catamines.} for {@code catamines.*}: a helper given {@code catamines.*} to manage
 * mines must not get console access with it.
 */
public final class AdminPermission {

    /** Editing rules in the GUI; {@code catamines-admin.rules.<mine>} for one mine. */
    public static final String RULES = "catamines-admin.rules";
    /** Blocks and patterns with NBT in {@code /cm set}, {@code /cm pattern} and the GUI. */
    public static final String NBT = "catamines-admin.nbt";

    private AdminPermission() {
    }

    /** Whether {@code who} may use this block or pattern input. */
    public static boolean allowsBlock(Permissible who, String input) {
        return input.indexOf('{') < 0 || who.hasPermission(NBT);
    }
}
