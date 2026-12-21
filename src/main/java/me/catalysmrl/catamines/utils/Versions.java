package me.catalysmrl.catamines.utils;

import java.math.BigInteger;
import java.util.Locale;

/**
 * Compares plugin versions like {@code 3.0.0}, {@code 3.0.0-beta.1} and {@code 3.1}: numbers by value, and a version
 * with a pre-release part comes before the same version without one ({@code 3.0.0-beta.2 < 3.0.0-rc.1 < 3.0.0}).
 * No Bukkit, so it can be unit tested.
 */
public final class Versions {

    private Versions() {
    }

    /** Negative if {@code a} is older than {@code b}, 0 if they're the same version, positive if it's newer. */
    public static int compare(String a, String b) {
        String[] partsA = split(a);
        String[] partsB = split(b);
        int core = compareDotted(partsA[0], partsB[0], true);
        if (core != 0)
            return core;
        if (partsA[1] == null || partsB[1] == null)
            return partsA[1] == null ? (partsB[1] == null ? 0 : 1) : -1;
        return compareDotted(partsA[1], partsB[1], false);
    }

    /** Whether a version has a pre-release part ({@code 3.0.0-beta.1}). */
    public static boolean isPreRelease(String version) {
        return split(version)[1] != null;
    }

    /** The numbers and the pre-release part (null without one); a leading {@code v} and build info are left out. */
    private static String[] split(String version) {
        String v = version.strip().toLowerCase(Locale.ROOT);
        if (v.startsWith("v"))
            v = v.substring(1);
        int plus = v.indexOf('+');
        if (plus >= 0)
            v = v.substring(0, plus);
        int dash = v.indexOf('-');
        return dash < 0 ? new String[]{v, null} : new String[]{v.substring(0, dash), v.substring(dash + 1)};
    }

    /** @param missingIsZero numbers: {@code 3.1} is {@code 3.1.0}; pre-release: fewer parts come first */
    private static int compareDotted(String a, String b, boolean missingIsZero) {
        String[] x = a.split("[.\\-]");
        String[] y = b.split("[.\\-]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            if (i >= x.length || i >= y.length) {
                if (missingIsZero) {
                    String rest = i >= x.length ? y[i] : x[i];
                    int cmp = compareParts("0", rest);
                    if (cmp != 0)
                        return i >= x.length ? cmp : -cmp;
                    continue;
                }
                return i >= x.length ? -1 : 1;
            }
            int cmp = compareParts(x[i], y[i]);
            if (cmp != 0)
                return cmp;
        }
        return 0;
    }

    /** Numbers by value and before words ({@code 2 < 10 < beta}), words alphabetically ({@code alpha < beta < rc}). */
    private static int compareParts(String a, String b) {
        boolean numA = !a.isEmpty() && a.chars().allMatch(Character::isDigit);
        boolean numB = !b.isEmpty() && b.chars().allMatch(Character::isDigit);
        if (numA && numB)
            return new BigInteger(a).compareTo(new BigInteger(b));
        if (numA != numB)
            return numA ? -1 : 1;
        return a.compareTo(b);
    }
}
