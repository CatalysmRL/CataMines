package me.catalysmrl.catamines.api.mine;

import java.util.List;
import java.util.Objects;

import org.bukkit.Location;

public class Flag<T> {

    public static final Flag<Boolean> STOPPED = new Flag<>("stopped", Boolean.class);
    public static final Flag<Location> TELEPORT_LOCATION = new Flag<>("teleport-location", Location.class);
    public static final Flag<Location> RESET_TELEPORT_LOCATION = new Flag<>("reset-teleport-location", Location.class);
    public static final Flag<Boolean> WARN = new Flag<>("warn", Boolean.class);
    public static final Flag<Boolean> WARN_HOTBAR = new Flag<>("warn-hotbar", Boolean.class);
    public static final Flag<Boolean> WARN_GLOBAL = new Flag<>("warn-global", Boolean.class);
    public static final Flag<Integer> WARN_SECONDS = new Flag<>("warn-seconds", Integer.class);
    public static final Flag<Integer> WARN_DISTANCE = new Flag<>("warn-distance", Integer.class);
    public static final Flag<Boolean> TELEPORT_PLAYERS = new Flag<>("teleport-players", Boolean.class);

    private final String name;
    private final Class<T> type;

    public Flag(String name, Class<T> type) {
        this.name = name;
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public Class<T> getType() {
        return type;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        Flag<?> flag = (Flag<?>) o;
        return Objects.equals(name, flag.name);
    }

    public static final List<Flag<?>> VALUES = List.of(STOPPED, TELEPORT_LOCATION, RESET_TELEPORT_LOCATION, WARN,
            WARN_HOTBAR, WARN_GLOBAL, WARN_SECONDS, WARN_DISTANCE, TELEPORT_PLAYERS);

    public static Flag<?> getByName(String name) {
        for (Flag<?> flag : VALUES) {
            if (flag.name.equalsIgnoreCase(name))
                return flag;
        }
        return null;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }
}
