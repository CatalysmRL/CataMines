package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.model.Drops;

import java.util.random.RandomGenerator;

/** The random parts of custom drops: whether an item drops and how many. */
public final class DropRoller {

    /** Most items one drop entry can give at once (also the cap for amounts from math). */
    public static final int MAX_AMOUNT = 6400;

    private DropRoller() {
    }

    public static boolean rollsChance(Drops.Item item, RandomGenerator random) {
        return rollsChance(item.chance(), random);
    }

    /** {@code chance} in percent; 100 or more always, 0 or less never. */
    public static boolean rollsChance(double chance, RandomGenerator random) {
        return chance >= 100 || chance > 0 && random.nextDouble() * 100 < chance;
    }

    /**
     * A random amount between {@code min} and {@code max}. With {@code fortune}, it's multiplied like vanilla ores:
     * by 1 to (level + 1), where 1 is more likely (Fortune III averages 2.2x).
     */
    public static int amount(Drops.Item item, int fortuneLevel, RandomGenerator random) {
        return withFortune(item.min() + random.nextInt(item.max() - item.min() + 1), item.fortune(), fortuneLevel,
                random);
    }

    /**
     * An amount worked out by math: a fraction is a chance for one more (1.5 is 1 or 2), then Fortune like
     * {@link #amount}. Between 0 and {@link #MAX_AMOUNT}.
     */
    public static int amount(double exact, boolean fortune, int fortuneLevel, RandomGenerator random) {
        if (!(exact > 0))
            return 0; // also NaN
        double capped = Math.min(exact, MAX_AMOUNT);
        int amount = (int) Math.floor(capped);
        if (random.nextDouble() < capped - amount)
            amount++;
        return Math.min(MAX_AMOUNT, withFortune(amount, fortune, fortuneLevel, random));
    }

    private static int withFortune(int amount, boolean fortune, int fortuneLevel, RandomGenerator random) {
        if (fortune && fortuneLevel > 0)
            amount *= Math.max(0, random.nextInt(fortuneLevel + 2) - 1) + 1;
        return amount;
    }
}
