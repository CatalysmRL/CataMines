package me.catalysmrl.catamines.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable copies that keep insertion order (file order matters for regions, variants and steps). */
final class Collections2 {

    private Collections2() {
    }

    static <K, V> Map<K, V> orderedCopy(Map<K, V> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    static <T> List<T> copy(List<T> list) {
        return List.copyOf(list);
    }

    /** With the entry at {@code index} swapped with the one {@code by} places on; the same list if there is none. */
    static <T> List<T> moved(List<T> list, int index, int by) {
        int to = index + by;
        if (index < 0 || to < 0 || index >= list.size() || to >= list.size())
            return list;
        List<T> copy = new ArrayList<>(list);
        Collections.swap(copy, index, to);
        return copy;
    }
}
