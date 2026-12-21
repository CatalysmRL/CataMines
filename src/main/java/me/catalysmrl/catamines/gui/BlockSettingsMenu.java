package me.catalysmrl.catamines.gui;

import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import me.catalysmrl.catamines.worldedit.BlockStrings;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The mine's {@code block-settings:}: drops, rules, hits and the like for blocks that aren't in the block list of
 * the step that placed them (from a pattern, a schematic or a rule). Click one for the block menu
 * ({@link DropsMenu}), right click to change the block, Q to remove. Click a block in your inventory to add it.
 * <p>
 * Opened from a pattern or schematic step, it also shows the blocks that step places and have no settings yet: a
 * click sets one up. Needs {@code catamines.set} ({@code catamines.unset} to remove).
 */
public final class BlockSettingsMenu extends PagedMenu<String> {

    /** How many blocks of a schematic are looked at for its block types. */
    private static final int MAX_SCHEMATIC_BLOCKS = 500_000;
    private static final int MAX_SUGGESTED = 45;

    private final String mine;
    /** Block types a step places (from its pattern or schematic), shown when they have no settings yet. */
    private final List<String> suggested;

    public BlockSettingsMenu(CataMines plugin, Player player, Menu parent, String mine) {
        this(plugin, player, parent, mine, List.of());
    }

    public BlockSettingsMenu(CataMines plugin, Player player, Menu parent, String mine, List<String> suggested) {
        super(plugin, player, parent);
        this.mine = mine;
        this.suggested = List.copyOf(suggested);
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_BLOCK_SETTINGS.component(player, mine);
    }

    private Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    private List<BlockEntry> settings() {
        return definition().map(MineDefinition::blockSettings).orElse(List.of());
    }

    @Override
    protected List<String> entries() {
        List<String> entries = new ArrayList<>(settings().stream().map(BlockEntry::block).toList());
        Set<String> types = new HashSet<>();
        settings().forEach(e -> types.add(BlockStrings.typeOf(e.block())));
        for (String block : suggested) {
            if (!types.contains(BlockStrings.typeOf(block)))
                entries.add(block);
        }
        return entries;
    }

    @Override
    protected void draw() {
        if (definition().isEmpty()) {
            backLater();
            return;
        }
        super.draw();
        set(bar() + ADD, Icons.item(Material.SPYGLASS, Icons.BLOCKS_LOOK_AT, player), type -> {
            if (allowed("set", mine))
                lookAtBlock();
        });
        set(bar() + HELP, Icons.item(Material.BOOK, Icons.BLOCK_SETTINGS_HELP, player), null);
    }

    @Override
    protected ItemStack icon(String block) {
        int index = definition().map(d -> d.blockSettingIndex(block)).orElse(-1);
        String shown = block.length() > 48 ? block.substring(0, 45) + "..." : block;
        if (index < 0)
            return Icons.item(MineMenus.item(block), Icons.BLOCK_SETTINGS_SUGGESTED, player, shown);
        BlockEntry entry = settings().get(index);
        List<Component> extras = new ArrayList<>();
        if (!entry.triggers().isEmpty())
            extras.add(Message.GUI_BLOCK_HAS_RULES.component(player));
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
        return Icons.glow(Icons.item(MineMenus.item(block), Icons.BLOCK_SETTINGS_BLOCK, player, shown,
                dropsText.component(player), extra), entry.glow() != null);
    }

    @Override
    protected @Nullable Click click(String block) {
        return type -> {
            boolean set = definition().map(d -> d.blockSettingIndex(block) >= 0).orElse(false);
            if (!set) {
                addBlock(block);
                return;
            }
            switch (type) {
                case LEFT, SHIFT_LEFT -> openBlock(block);
                case RIGHT -> changeBlock(block);
                case SWAP_OFFHAND -> new TriggersMenu(plugin, player, this, mine, RuleScope.block(null, -1, block),
                        Component.text(block)).open();
                case DROP, CONTROL_DROP -> editMine(mine, "unset", "block-settings remove " + block, d -> {
                    List<BlockEntry> settings = new ArrayList<>(d.blockSettings());
                    settings.removeIf(e -> e.block().equalsIgnoreCase(block));
                    return d.withBlockSettings(settings);
                });
                default -> {
                }
            }
        };
    }

    private void openBlock(String block) {
        new DropsMenu(plugin, player, this, mine, null, -1, block).open();
    }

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
     * Adds a block without settings yet and opens its menu; opens it right away if it's already there. A block of a
     * type that is already there gets {@code match-by: states} or {@code nbt}, so they can be told apart.
     */
    private boolean addBlock(String block) {
        MineDefinition definition = definition().orElse(null);
        if (definition == null || !allowed("set", mine))
            return false;
        if (definition.blockSettingIndex(block) >= 0) {
            openBlock(block);
            return true;
        }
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
        String type = BlockStrings.typeOf(block);
        boolean sameType = definition.blockSettings().stream()
                .anyMatch(e -> BlockStrings.typeOf(e.block()).equals(type));
        BlockEntry.MatchBy matchBy = !sameType ? BlockEntry.MatchBy.TYPE
                : block.indexOf('{') >= 0 ? BlockEntry.MatchBy.NBT
                : block.indexOf('[') >= 0 ? BlockEntry.MatchBy.STATES : BlockEntry.MatchBy.TYPE;
        boolean added = editMine(mine, "set", "block-settings add " + block, d -> {
            if (d.blockSettingIndex(block) >= 0)
                return d;
            List<BlockEntry> settings = new ArrayList<>(d.blockSettings());
            settings.add(new BlockEntry(block, 1, Triggers.NONE).withMatchBy(matchBy));
            return d.withBlockSettings(settings);
        });
        if (added)
            openBlock(block);
        return added;
    }

    /** Asks for a new block (another state, NBT, ...) that keeps the drops, rules and the rest. */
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
            int existing = definition().map(d -> d.blockSettingIndex(changed)).orElse(-1);
            if (existing >= 0 && !settings().get(existing).block().equals(block)) {
                Message.GUI_BLOCK_EXISTS.send(player, changed);
                return;
            }
            editMineChecked(mine, "set", "block-settings " + block + " to " + changed,
                    d -> RuleScope.withEntry(d, null, -1, block, e -> e.withBlock(changed)));
        }, block);
        ChatInput.showCurrent(player, block);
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
            if (!addBlock(BlockSources.fromWorld(target)))
                open();
        }, options));
        Component back = Message.GUI_BUTTON_BACK.component(player).clickEvent(ClickEvent.callback(audience -> open(),
                options));
        Message.GUI_LOOK_AT_BLOCK.send(player, add, back);
    }

    // ---- What a step places ----

    /**
     * The block types a pattern or schematic step places, like {@code stone} and {@code diorite} for
     * {@code 50%stone,50%diorite}. Patterns WorldEdit builds from something else ({@code #clipboard}, {@code ##tag},
     * ...) give nothing.
     */
    static List<String> placedBy(CataMines plugin, Mine mine, String variant, int index, Step step) {
        Set<String> types = new LinkedHashSet<>();
        switch (step.content()) {
            case Step.Pattern pattern -> {
                for (String part : splitPattern(pattern.pattern())) {
                    String block = part.replaceFirst("^\\s*\\d+(\\.\\d+)?%", "").trim();
                    if (block.startsWith("##")) { // a block tag: ##logs, ##*logs (random states)
                        tagTypes(block.substring(2).replaceFirst("^\\*", ""), types);
                        continue;
                    }
                    if (block.startsWith("*")) // random states: *oak_log
                        block = block.substring(1);
                    if (block.isEmpty() || "#^=".indexOf(block.charAt(0)) >= 0)
                        continue;
                    try {
                        BaseBlockParser.parse(block);
                        types.add(BlockStrings.typeOf(block));
                    } catch (InputParseException | IllegalArgumentException | LinkageError e) {
                        // not a plain block
                    }
                }
            }
            case Step.Schematic ignored -> {
                try {
                    CompiledMine compiled = plugin.getResetter().compile(mine);
                    compiled.step(new ResetPlan.StepRef(variant, index)).map(s -> s.region().schematic())
                            .ifPresent(clipboard -> schematicTypes(clipboard, types));
                } catch (CompiledMine.CompileException e) {
                    // nothing to show while the mine has problems
                }
            }
            case Step.Blocks ignored -> {
            }
        }
        types.remove("air");
        return types.stream().limit(MAX_SUGGESTED).toList();
    }

    private static void tagTypes(String name, Set<String> types) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        Tag<Material> tag = key == null ? null
                : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
        if (tag == null)
            return;
        tag.getValues().stream().filter(Material::isBlock).map(m -> m.getKey().getKey()).sorted()
                .forEach(types::add);
    }

    private static void schematicTypes(Clipboard clipboard, Set<String> types) {
        int looked = 0;
        for (BlockVector3 point : clipboard.getRegion()) {
            if (++looked > MAX_SCHEMATIC_BLOCKS || types.size() > MAX_SUGGESTED)
                return;
            String id = clipboard.getBlock(point).getBlockType().id();
            if (!id.endsWith("air"))
                types.add(BlockStrings.typeOf(id));
        }
    }

    /** The parts of a pattern between its commas, not counting commas inside {@code [...]} or {@code {...}}. */
    private static List<String> splitPattern(String pattern) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '[' || c == '{')
                depth++;
            else if ((c == ']' || c == '}') && depth > 0)
                depth--;
            else if (c == ',' && depth == 0) {
                parts.add(pattern.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(pattern.substring(start));
        return parts;
    }
}
