package me.catalysmrl.catamines.worldedit;

import org.enginehub.linbus.tree.LinByteArrayTag;
import org.enginehub.linbus.tree.LinByteTag;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinDoubleTag;
import org.enginehub.linbus.tree.LinFloatTag;
import org.enginehub.linbus.tree.LinIntArrayTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinLongArrayTag;
import org.enginehub.linbus.tree.LinLongTag;
import org.enginehub.linbus.tree.LinShortTag;
import org.enginehub.linbus.tree.LinStringTag;
import org.enginehub.linbus.tree.LinTag;

import java.math.BigDecimal;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Writes NBT as SNBT that reads back. lin-bus' own writer leaves strings unquoted when it can, but writes an empty
 * string as nothing ({@code text:}), which no reader accepts (item names often have an empty {@code text}). Here
 * every string is quoted.
 */
public final class Snbt {

    private static final Pattern PLAIN_KEY = Pattern.compile("[A-Za-z0-9._+-]+");

    private Snbt() {
    }

    public static String write(LinTag<?> tag) {
        StringBuilder sb = new StringBuilder();
        write(sb, tag);
        return sb.toString();
    }

    private static void write(StringBuilder sb, LinTag<?> tag) {
        switch (tag) {
            case LinCompoundTag compound -> {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<String, LinTag<?>> entry : compound.value().entrySet()) {
                    if (!first)
                        sb.append(',');
                    first = false;
                    String key = entry.getKey();
                    if (PLAIN_KEY.matcher(key).matches())
                        sb.append(key);
                    else
                        quote(sb, key);
                    sb.append(':');
                    write(sb, entry.getValue());
                }
                sb.append('}');
            }
            case LinListTag<?> list -> {
                sb.append('[');
                for (int i = 0; i < list.value().size(); i++) {
                    if (i > 0)
                        sb.append(',');
                    write(sb, list.value().get(i));
                }
                sb.append(']');
            }
            case LinStringTag string -> quote(sb, string.value());
            case LinByteTag b -> sb.append(b.valueAsByte()).append('b');
            case LinShortTag s -> sb.append(s.valueAsShort()).append('s');
            case LinLongTag l -> sb.append(l.valueAsLong()).append('L');
            case LinFloatTag f -> sb.append(decimal(f.valueAsFloat(), Float.toString(f.valueAsFloat()))).append('f');
            case LinDoubleTag d -> sb.append(decimal(d.valueAsDouble(), Double.toString(d.valueAsDouble()))).append('d');
            case LinByteArrayTag array -> {
                sb.append("[B;");
                byte[] values = array.value();
                for (int i = 0; i < values.length; i++)
                    sb.append(i > 0 ? "," : "").append(values[i]).append('b');
                sb.append(']');
            }
            case LinIntArrayTag array -> {
                sb.append("[I;");
                int[] values = array.value();
                for (int i = 0; i < values.length; i++)
                    sb.append(i > 0 ? "," : "").append(values[i]);
                sb.append(']');
            }
            case LinLongArrayTag array -> {
                sb.append("[L;");
                long[] values = array.value();
                for (int i = 0; i < values.length; i++)
                    sb.append(i > 0 ? "," : "").append(values[i]).append('L');
                sb.append(']');
            }
            default -> sb.append(tag.value()); // int
        }
    }

    /** Without exponents ({@code 1.0E10}), which not every reader takes. */
    private static String decimal(double value, String text) {
        if (!Double.isFinite(value))
            return "0";
        return text.contains("E") ? new BigDecimal(text).toPlainString() : text;
    }

    private static void quote(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c == '\\')
                sb.append('\\');
            sb.append(c);
        }
        sb.append('"');
    }
}
