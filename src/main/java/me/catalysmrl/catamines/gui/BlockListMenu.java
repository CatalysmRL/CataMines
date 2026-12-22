package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import com.sk89q.worldedit.extension.input.InputParseException;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import me.catalysmrl.catamines.worldedit.BlockStrings;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The blocks of one step with their weights, like v2's composition menu. Click a block in your own inventory to add
 * it (with a head's skin, a chest's items, ...), or add the block you look at; click a block for its custom drops, shift click +1/-1, a number key to type the weight, Q to remove. Blocks with NBT need
 * {@code catamines-admin.nbt}. Needs {@code catamines.set} ({@code catamines.unset} to remove).
 */
public final class BlockListMenu extends PagedMenu<String> {

    private final String mine;
    private final String variant;
    private final int stepIndex;

    public BlockListMenu(CataMines plugin, Player player, Menu parent, String mine, String variant, int stepIndex) {
        super(plugin, player, parent);
        this.mine = mine;
        this.variant = variant;
        this.stepIndex = stepIndex;
    }

    @Override
    protected Component title() {
        String region = step().map(Step::region).orElse("?");
        return Message.GUI_TITLE_BLOCKS.component(player, mine, variant, region);
    }

    private Optional<Step> step() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition)
                .map(d -> d.variants().get(variant))
                .filter(v -> stepIndex < v.steps().size())
                .map(v -> v.steps().get(stepIndex))
                .filter(s -> s.content() instanceof Step.Blocks);
    }

    private Optional<Step.Blocks> blocks() {
        return step().map(s -> (Step.Blocks) s.content());
    }

    @Override
    protected List<String> entries() {
        return blocks().map(b -> b.entries().stream().map(BlockEntry::block).toList()).orElse(List.of());
    }

    @Override
    protected void draw() {
        if (blocks().isEmpty()) {
            backLater();
            return;
        }
        super.draw();
        // This step's own number, read by the variant's steps-roll
        Variant v = plugin.getMineRegistry().get(mine).map(Mine::definition).map(d -> d.variants().get(variant))
                .orElseThrow();
        Step step = step().orElseThrow();
        MineMenus.Odds odds = MineMenus.Odds.of(v.stepsRoll(), MineMenus.Group.STEPS);
        double total = v.steps().stream().mapToDouble(Step::chance).sum();
        set(bar() + ODDS, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_STEP, odds, step.chance(), total),
                type -> MineMenus.oddsButtonClick(this, player, mine, odds, step.chance(), type, 10, 100,
                        chance -> editMine(mine, "set", "variant " + variant + " step " + (stepIndex + 1) + " chance "
                                + MineMenus.number(chance), d -> RuleScope.withStep(d, variant, stepIndex,
                                s -> s.withChance(chance)))));
        StepEdits edits = edits();
        set(bar() - 3, Icons.item(Material.MAP, Icons.STEP_REGION, player, step.region()), type -> {
            if (allowed("set", mine))
                edits.pickRegion(this);
        });
        set(bar() - 2, Icons.item(Material.STONE, Icons.STEP_FILL, player, StepEdits.content(step, player)),
                type -> {
                    if (allowed("set", mine))
                        edits.switchContent(this);
                });
        RegenerateButton.forStep(this, plugin, player, bar() - 4, mine, step, edits);
        set(bar() + ADD, Icons.item(Material.SPYGLASS, Icons.BLOCKS_LOOK_AT, player), type -> {
            if (allowed("set", mine))
                lookAtBlock();
        });
        set(bar() + HELP, Icons.item(Material.BOOK, Icons.BLOCKS_HELP, player,
                MineMenus.number(blocks().orElseThrow().totalWeight())), null);
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.STEP_RULES, player,
                MineMenus.ruleCount(step.triggers())), type -> new TriggersMenu(plugin, player, this, mine,
                RuleScope.step(variant, stepIndex), Message.GUI_RULES_OF_STEP.component(player, variant,
                stepIndex + 1)).open());
    }

    @Override
    protected ItemStack icon(String block) {
        Step.Blocks blocks = blocks().orElseThrow();
        BlockEntry entry = blocks.entries().get(blocks.indexOf(block));
        double total = blocks.totalWeight();
        List<Component> extras = new ArrayList<>();
        if (!entry.triggers().isEmpty())
            extras.add(Message.GUI_BLOCK_HAS_RULES.component(player));
        if (entry.vein() != null)
            extras.add(Message.GUI_BLOCK_VEIN.component(player, entry.vein().toString()));
        if (entry.hits() != BlockEntry.DEFAULT_HITS)
            extras.add(Message.GUI_BLOCK_HITS.component(player, String.valueOf(entry.hits())));
        if (entry.hardness() != BlockEntry.DEFAULT_HARDNESS)
            extras.add(Message.GUI_BLOCK_HARDNESS.component(player, MineMenus.number(entry.hardness())));
        if (entry.xp() != null)
            extras.add(Message.GUI_BLOCK_XP.component(player, entry.xp().toString()));
        if (entry.matchBy() != BlockEntry.MatchBy.TYPE)
            extras.add(Message.GUI_BLOCK_MATCHED_BY.component(player,
                    entry.matchBy().name().toLowerCase(Locale.ROOT)));
        Component extra = extras.isEmpty() ? Component.empty()
                : Component.join(JoinConfiguration.separator(Component.text(", ")), extras);
        Drops drops = entry.drops();
        Message dropsText = drops.items().isEmpty()
                ? (drops.replace() ? Message.GUI_BLOCK_DROPS_NONE : Message.GUI_BLOCK_DROPS_VANILLA)
                : drops.replace() ? Message.GUI_BLOCK_DROPS_CUSTOM : Message.GUI_BLOCK_DROPS_BOTH;
        String shown = block.length() > 48 ? block.substring(0, 45) + "..." : block;
        return Icons.item(MineMenus.item(block), Icons.BLOCK, player, shown, MineMenus.number(entry.weight()),
                MineMenus.number(total <= 0 ? 0 : Math.round(entry.weight() / total * 1000) / 10.0),
                dropsText.component(player), extra);
    }

    @Override
    protected @Nullable Click click(String block) {
        return type -> {
            BlockEntry entry = blocks().map(b -> b.indexOf(block) < 0 ? null : b.entries().get(b.indexOf(block)))
                    .orElse(null);
            if (entry == null)
                return;
            double weight = entry.weight();
            switch (type) {
                case LEFT -> new DropsMenu(plugin, player, this, mine, variant, stepIndex, block).open();
                case RIGHT -> changeBlock(block);
                case SHIFT_LEFT -> setWeight(block, weight + 1);
                case SHIFT_RIGHT -> setWeight(block, Math.max(1, weight - 1));
                case NUMBER_KEY -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_BLOCK_WEIGHT, answer -> {
                            Double typed = MineMenus.parsePositive(answer);
                            if (typed == null)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                setWeight(block, typed);
                        }, block);
                }
                case SWAP_OFFHAND -> new TriggersMenu(plugin, player, this, mine,
                        RuleScope.block(variant, stepIndex, block), Component.text(block)).open();
                case DROP, CONTROL_DROP -> editBlocks("unset", "remove " + block, b -> b.without(block));
                default -> {
                }
            }
        };
    }

    /**
     * Adds a block from the player's inventory, as common as the blocks already there (their average weight, rounded),
     * or raises its weight by 1 if it's already in the list.
     */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        String pluginBlock = ItemHooks.blockIdOf(item);
        if (pluginBlock != null)
            return addBlock(pluginBlock);
        Material material = item.getType();
        if (!material.isBlock() || material.isAir()) {
            Message.GUI_NOT_A_BLOCK.send(player);
            return false;
        }
        return addBlock(BlockSources.fromItem(item));
    }

    /**
     * Adds a block as common as the blocks already there (their average weight, rounded), or raises its weight by 1
     * if it's already in the list. A block of a type the list already has gets {@code match-by: states} or
     * {@code nbt}, so rules and drops can tell them apart.
     */
    private boolean addBlock(String block) {
        Step.Blocks blocks = blocks().orElse(null);
        if (blocks == null || !allowed("set", mine))
            return false;
        if (!AdminPermission.allowsBlock(player, block)) {
            Message.NO_NBT_PERMISSION.send(player);
            return false;
        }
        try {
            BaseBlockParser.parse(block); // never save a block that can't be read back
        } catch (InputParseException | IllegalArgumentException e) {
            Message.SET_INVALID_BLOCKSTATE.send(player, block);
            return false;
        }
        int index = blocks.indexOf(block);
        if (index >= 0) {
            setWeight(block, blocks.entries().get(index).weight() + 1);
            return true;
        }
        double weight = blocks.entries().isEmpty() ? Step.DEFAULT_CHANCE
                : Math.max(1, Math.round(blocks.totalWeight() / blocks.entries().size()));
        String type = BlockStrings.typeOf(block);
        boolean sameType = blocks.entries().stream().anyMatch(e -> BlockStrings.typeOf(e.block()).equals(type));
        BlockEntry.MatchBy matchBy = !sameType ? BlockEntry.MatchBy.TYPE
                : block.indexOf('{') >= 0 ? BlockEntry.MatchBy.NBT
                : block.indexOf('[') >= 0 ? BlockEntry.MatchBy.STATES : BlockEntry.MatchBy.TYPE;
        editBlocks("set", block + " " + MineMenus.number(weight), b -> {
            List<BlockEntry> entries = new ArrayList<>(b.entries());
            entries.add(new BlockEntry(block, weight, Triggers.NONE).withMatchBy(matchBy));
            return new Step.Blocks(entries);
        });
        return true;
    }

    /**
     * Closes the menu and asks the player to look at a block; [Add] in chat adds it exactly as it is (states and
     * NBT), [Back] reopens the menu.
     */
    private void lookAtBlock() {
        player.closeInventory();
        ClickCallback.Options options = ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES)
                .lifetime(Duration.ofMinutes(10)).build();
        Component add = Message.GUI_BUTTON_ADD.component(player).clickEvent(ClickEvent.callback(audience -> {
            Block target = player.getTargetBlockExact(8);
            if (target == null || target.getType().isAir()) {
                Message.GUI_LOOK_NO_BLOCK.send(player);
                return;
            }
            addBlock(BlockSources.fromWorld(target));
            open();
        }, options));
        Component back = Message.GUI_BUTTON_BACK.component(player).clickEvent(ClickEvent.callback(audience -> open(),
                options));
        Message.GUI_LOOK_AT_BLOCK.send(player, add, back);
    }

    private StepEdits edits() {
        return new StepEdits(plugin, player, parent, mine, variant, stepIndex);
    }

    /** Asks for a new block (another state, NBT, ...) that keeps the entry's weight, drops, rules and the rest. */
    private void changeBlock(String block) {
        if (!allowed("set", mine))
            return;
        ask(Message.GUI_PROMPT_BLOCK, answer -> {
            String changed = answer.trim();
            if (changed.isEmpty() || changed.equals(block))
                return;
            if (!AdminPermission.allowsBlock(player, changed)) {
                Message.NO_NBT_PERMISSION.send(player);
                return;
            }
            try {
                BaseBlockParser.parse(changed);
            } catch (InputParseException | IllegalArgumentException e) {
                Message.SET_INVALID_BLOCKSTATE.send(player, changed);
                return;
            }
            int existing = blocks().map(b -> b.indexOf(changed)).orElse(-1);
            if (existing >= 0 && !blocks().orElseThrow().entries().get(existing).block().equals(block)) {
                Message.GUI_BLOCK_EXISTS.send(player, changed);
                return;
            }
            editMineChecked(mine, "set", "variant " + variant + " step " + (stepIndex + 1) + " " + block + " to "
                    + changed, d -> RuleScope.withStep(d, variant, stepIndex, s -> s.content() instanceof Step.Blocks b
                    ? s.withContent(b.withBlockChanged(block, changed)) : s));
        }, block);
        ChatInput.showCurrent(player, block);
    }

    private void setWeight(String block, double weight) {
        editBlocks("set", block + " " + MineMenus.number(weight), b -> b.withWeight(block, weight));
    }

    private void editBlocks(String permission, String what, UnaryOperator<Step.Blocks> change) {
        editMine(mine, permission, "variant " + variant + " step " + (stepIndex + 1) + " " + what, d -> {
            Variant v = d.variants().get(variant);
            if (v == null || stepIndex >= v.steps().size() || !(v.steps().get(stepIndex).content()
                    instanceof Step.Blocks blocks))
                return d;
            return d.withVariant(variant, v.withStep(stepIndex, v.steps().get(stepIndex)
                    .withContent(change.apply(blocks))));
        });
    }
}
