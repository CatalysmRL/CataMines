package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.function.Function;
import ch.njol.skript.lang.function.Functions;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.common.function.Parameter;

import java.util.ArrayList;
import java.util.List;

/**
 * Calls Skript functions for the {@code skript} rule action. Only loaded when Skript is installed.
 * <p>
 * The function gets, in order: the player, the mine's name, then the action's {@code args}. Each value is converted
 * to the parameter's type: a player, text, or a number; a text parameter gets the player's name.
 */
public final class SkriptFunctions {

    private SkriptFunctions() {
    }

    /** @return false if there's no global function with that name (scripts may not be loaded yet) */
    public static boolean call(String name, @Nullable Player player, String mine, List<String> args) {
        Function<?> function = Functions.getGlobalFunction(name);
        if (function == null)
            return false;
        List<Object> values = new ArrayList<>();
        values.add(player);
        values.add(mine);
        values.addAll(args);
        Parameter<?>[] parameters = function.signature().parameters().all();
        Object[][] arguments = new Object[parameters.length][];
        for (int i = 0; i < parameters.length; i++) {
            Object value = i < values.size() ? convert(values.get(i), elementType(parameters[i].type())) : null;
            arguments[i] = value == null ? new Object[0] : new Object[] { value };
        }
        execute(function, arguments);
        return true;
    }

    /** The long-standing way to call a function; its replacement needs Skript internals. */
    @SuppressWarnings("deprecation")
    private static void execute(Function<?> function, Object[][] arguments) {
        function.execute(arguments);
    }

    /** A plural parameter ({@code p: players}) may report an array type. */
    private static Class<?> elementType(Class<?> type) {
        return type.isArray() ? type.getComponentType() : type;
    }

    private static @Nullable Object convert(@Nullable Object value, Class<?> type) {
        if (value == null || type.isInstance(value))
            return value;
        String text = value instanceof Player p ? p.getName() : String.valueOf(value);
        if (type.isAssignableFrom(String.class))
            return text;
        if (Number.class.isAssignableFrom(type) || type == Number.class) {
            try {
                double number = Double.parseDouble(text.trim());
                return type == Long.class || type == Integer.class ? (Object) Math.round(number) : number;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
