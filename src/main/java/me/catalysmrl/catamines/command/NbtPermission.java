package me.catalysmrl.catamines.command;

import org.bukkit.permissions.Permissible;

/**
 * Blocks with NBT ({@code chest{Items:[...]}}, {@code command_block{Command:"..."}}, signs with click events) can hold
 * commands, so typing them needs {@code catamines.nbt} on top of the usual permission.
 */
public final class NbtPermission {

    public static final String PERMISSION = "catamines.nbt";

    private NbtPermission() {
    }

    /** Whether {@code who} may use this block or pattern input. */
    public static boolean allows(Permissible who, String input) {
        return input.indexOf('{') < 0 || who.hasPermission(PERMISSION);
    }
}
