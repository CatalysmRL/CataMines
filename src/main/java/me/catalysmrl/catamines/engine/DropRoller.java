package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.Drops;

import java.util.random.RandomGenerator;

/** The random parts of custom drops: whether an item drops and how many. */
public final class DropRoller {

    private DropRoller() {
    }

    public static boolean rollsChance(Drops.Item item, RandomGenerator random) {
        return item.chance() >= 100 || random.nextDouble() * 100 < item.chance();
    }

    /**
     * A random amount between {@code min} and {@code max}. With {@code fortune}, it's multiplied like vanilla ores:
     * by 1 to (level + 1), where 1 is more likely (Fortune III averages 2.2x).
     */
    public static int amount(Drops.Item item, int fortuneLevel, RandomGenerator random) {
        int amount = item.min() + random.nextInt(item.max() - item.min() + 1);
        if (item.fortune() && fortuneLevel > 0)
            amount *= Math.max(0, random.nextInt(fortuneLevel + 2) - 1) + 1;
        return amount;
    }
}
