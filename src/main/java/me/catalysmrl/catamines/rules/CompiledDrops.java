package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.DropRoller;
import me.catalysmrl.catamines.engine.Roller;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.RollMode;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** A block entry's {@code drops:}, with items parsed and conditions and {@code on-drop} rules compiled. */
public record CompiledDrops(boolean replace, RollMode roll, List<Item> items) {

    public record Item(Drops.Item source, ItemStack item, List<CompiledRule.Condition> conditions,
            List<CompiledRule> rules) {
    }

    /**
     * An item that dropped.
     *
     * @param stacks the amount split into stacks the item allows
     */
    public record Rolled(Item item, int amount, List<ItemStack> stacks) {
    }

    /**
     * Picks the items that drop and their amounts (with Fortune). Items whose conditions don't hold are left out
     * first; then {@code each} rolls every item's chance, {@code weighted} picks items with the chances as weights.
     * Main thread only.
     */
    public List<Rolled> roll(RuleContext ctx, int fortuneLevel, RandomGenerator random) {
        List<Item> possible = items.stream()
                .filter(item -> item.conditions().stream().allMatch(c -> c.test(ctx, ctx.triggerTarget())))
                .toList();
        List<Item> picked = roll.kind() == RollMode.Kind.WEIGHTED
                ? Roller.roll(roll, possible, item -> item.source().chance(), 0, random).indices().stream()
                        .map(possible::get).toList()
                : possible.stream().filter(item -> DropRoller.rollsChance(item.source(), random)).toList();
        List<Rolled> result = new ArrayList<>();
        for (Item item : picked) {
            int amount = DropRoller.amount(item.source(), fortuneLevel, random);
            // Split into stacks the item allows, so big amounts don't make oversized stacks
            int max = Math.max(1, item.item().getMaxStackSize());
            List<ItemStack> stacks = new ArrayList<>();
            for (int left = amount; left > 0; ) {
                ItemStack stack = item.item().clone();
                stack.setAmount(Math.min(left, max));
                left -= stack.getAmount();
                stacks.add(stack);
            }
            result.add(new Rolled(item, amount, stacks));
        }
        return result;
    }
}
