package me.catalysmrl.catamines.utils;

import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Drops items around a point like broken blocks do. {@code World#dropItemNaturally} isn't used because its offset
 * changed between versions: older ones treat the location as the block's corner, newer ones as its middle.
 */
public final class ItemDrops {

    private ItemDrops() {
    }

    /**
     * Drops the item within a quarter block of {@code at}: the middle of a block, or half a block above a player's
     * feet.
     */
    public static Item drop(Location at, ItemStack item) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location spot = at.clone().add(random.nextDouble(-0.25, 0.25), random.nextDouble(-0.25, 0.25) - 0.125,
                random.nextDouble(-0.25, 0.25));
        return at.getWorld().dropItem(spot, item);
    }
}
