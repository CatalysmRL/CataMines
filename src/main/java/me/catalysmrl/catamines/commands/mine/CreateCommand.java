package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sk89q.worldedit.IncompleteRegionException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import me.catalysmrl.catamines.worldedit.Regions;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * {@code /cm create <mine> [schematic]}: a new mine with one region ({@code main}, from the player's WorldEdit
 * selection or a schematic pasted at their position) and one variant filling it with an empty block list.
 */
public class CreateCommand extends SubCommand {

    static final String MAIN = "main";

    public CreateCommand(CataMines plugin) {
        super(plugin, "create", Message.CREATE_USAGE, Message.CREATE_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(argument("name", StringArgumentType.word())
                .executes(ctx -> create(ctx, null))
                .then(argument("schematic", StringArgumentType.string())
                        .suggests((ctx, builder) -> {
                            String partial = builder.getRemainingLowerCase();
                            schematicFiles().stream()
                                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(partial))
                                    .map(name -> name.chars().allMatch(c -> StringReader.isAllowedInUnquotedString((char) c))
                                            ? name : '"' + name + '"')
                                    .forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> create(ctx, StringArgumentType.getString(ctx, "schematic")))));
    }

    private File schematicsDir() {
        return new File(plugin.getDataFolder(), "schematics");
    }

    private List<String> schematicFiles() {
        File[] files = schematicsDir().listFiles(File::isFile);
        return files == null ? List.of() : Arrays.stream(files).map(File::getName).sorted().toList();
    }

    private int create(CommandContext<CommandSourceStack> ctx, @Nullable String schematic) throws CommandSyntaxException {
        Player player = player(ctx);
        String name = StringArgumentType.getString(ctx, "name");
        if (!MineReader.NAME.matcher(name).matches())
            throw fail(player, Message.CREATE_INVALID_NAME);
        if (registry().contains(name))
            throw fail(player, Message.CREATE_MINE_EXISTS, name);
        if (!canUse(player, name))
            throw fail(player, Message.NO_PERMISSION);

        RegionDefinition region;
        Step.Content content;
        if (schematic == null) {
            try {
                region = Regions.fromWorldEdit(Regions.selection(player))
                        .orElseThrow(() -> fail(player, Message.CREATE_UNSUPPORTED_SELECTION));
            } catch (IncompleteRegionException e) {
                throw fail(player, Message.CREATE_INCOMPLETE_REGION);
            }
            content = new Step.Blocks(List.of());
        } else {
            if (!new File(schematicsDir(), schematic).isFile())
                throw fail(player, Message.CREATE_INVALID_SCHEMATIC, schematic);
            Location at = player.getLocation();
            region = new RegionDefinition.Schematic(at.getWorld().getName(), schematic,
                    new RegionDefinition.Vec3(at.getBlockX(), at.getBlockY(), at.getBlockZ()), 0);
            content = new Step.Schematic();
        }

        Variant variant = new Variant(Variant.DEFAULT_WEIGHT,
                List.of(new Step(MAIN, content, Step.DEFAULT_CHANCE, Triggers.NONE)), RollMode.ALL, Triggers.NONE);
        MineDefinition mine = new MineDefinition(name, name, Map.of(MAIN, region), Map.of(MAIN, variant),
                RollMode.WEIGHTED, ResetConditions.NONE, Triggers.NONE, MineSettings.DEFAULT);
        try {
            registry().create(mine);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save mine " + name, e);
            throw fail(player, Message.MINE_SAVE_EXCEPTION, name);
        }
        UndoManager.record(player, Collections.singletonMap(name, null), "/" + ctx.getInput());
        Message.CREATE_SUCCESS.send(player, name);
        return Command.SINGLE_SUCCESS;
    }
}
