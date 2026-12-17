package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import org.bukkit.command.CommandSender;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * {@code /cm reload [mine]}: re-reads every mine file, or one, e.g. after editing them by hand. Reports every mine
 * that can't be used, with its problems.
 */
public class ReloadCommand extends SubCommand {

    /** Problems shown per mine in chat; the console always has all of them. */
    private static final int MAX_PROBLEMS = 5;

    public ReloadCommand(CataMines plugin) {
        super(plugin, "reload", Message.RELOAD_USAGE, Message.RELOAD_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(this::reloadAll)
                .then(argument("mine", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            String partial = builder.getRemainingLowerCase();
                            mineFiles().stream()
                                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(partial))
                                    .forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(this::reloadOne));
    }

    private int reloadAll(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        registry().saveAllStates();
        plugin.prepareConfig(); // recreates a deleted config.yml
        plugin.reloadConfig();
        Lang.get().load();
        List<String> langProblems = Lang.get().problems();
        plugin.getItemLibrary().load(); // before the mines compile, they use its items
        plugin.getRuleLibrary().load(); // same for the rules they call
        plugin.getDropTables().load(); // and the drop tables they use
        List<String> defaultsProblems = plugin.loadMineDefaults();
        MineRegistry.LoadResult result;
        try {
            result = registry().loadAll();
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not reload mines", e);
            throw fail(sender, Message.COMMAND_ERROR, "reload");
        }
        plugin.getRuleTasks().cancelAll(); // delayed lines of the old rules
        plugin.getRuleLibrary().compileAll();
        plugin.getResetter().clearCache();
        plugin.getResetter().warmUp(registry().all());
        plugin.refreshAllGlow();

        Map<String, List<String>> suspended = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Mine mine : registry().all()) {
            List<String> problems = plugin.getResetter().problems(mine);
            if (!problems.isEmpty())
                suspended.put(mine.name(), problems);
        }
        Map<String, MineFormatException> broken = registry().broken();
        List<String> itemProblems = plugin.getItemLibrary().problems();
        List<String> ruleProblems = plugin.getRuleLibrary().problems();
        List<String> tableProblems = plugin.getDropTables().problems();
        if (suspended.isEmpty() && broken.isEmpty() && itemProblems.isEmpty() && ruleProblems.isEmpty() && tableProblems.isEmpty()
                && defaultsProblems.isEmpty()
                && langProblems.isEmpty()) {
            Message.RELOAD_SUCCESS.send(sender, result.loaded());
            return Command.SINGLE_SUCCESS;
        }
        Message.RELOAD_PROBLEMS.send(sender, result.loaded(),
                suspended.size() + broken.size() + (itemProblems.isEmpty() ? 0 : 1) + (ruleProblems.isEmpty() ? 0 : 1) + (tableProblems.isEmpty() ? 0 : 1)
                        + (defaultsProblems.isEmpty() ? 0 : 1) + (langProblems.isEmpty() ? 0 : 1));
        if (!langProblems.isEmpty()) {
            Message.RELOAD_LANG.send(sender);
            sendProblems(sender, langProblems);
        }
        if (!defaultsProblems.isEmpty()) {
            Message.RELOAD_DEFAULTS.send(sender);
            sendProblems(sender, defaultsProblems);
        }
        if (!itemProblems.isEmpty()) {
            Message.RELOAD_ITEMS.send(sender);
            sendProblems(sender, itemProblems);
        }
        if (!ruleProblems.isEmpty()) {
            Message.RELOAD_RULES.send(sender);
            sendProblems(sender, ruleProblems);
        }
        if (!tableProblems.isEmpty()) {
            Message.RELOAD_TABLES.send(sender);
            sendProblems(sender, tableProblems);
        }
        broken.forEach((name, e) -> {
            Message.RELOAD_BROKEN.send(sender, name);
            sendProblems(sender, e.getProblems());
        });
        suspended.forEach((name, problems) -> {
            Message.RELOAD_SUSPENDED.send(sender, name);
            sendProblems(sender, problems);
        });
        return Command.SINGLE_SUCCESS;
    }

    private int reloadOne(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        String name = StringArgumentType.getString(ctx, "mine");
        // Accept any capitalization, like other mine arguments
        name = mineFiles().stream().filter(name::equalsIgnoreCase).findFirst().orElse(name);
        MineRegistry.ReloadOutcome outcome;
        try {
            outcome = registry().reload(name);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not reload mine " + name, e);
            throw fail(sender, Message.COMMAND_ERROR, name);
        }
        switch (outcome) {
            case NOT_FOUND -> throw fail(sender, Message.RELOAD_MINE_NOT_FOUND, name);
            case REMOVED -> {
                plugin.refreshAllGlow();
                Message.RELOAD_MINE_REMOVED.send(sender, name);
            }
            case BROKEN -> {
                Message.RELOAD_BROKEN.send(sender, name);
                sendProblems(sender, registry().broken().get(name).getProblems());
            }
            case LOADED -> {
                Mine mine = registry().get(name).orElseThrow();
                plugin.refreshGlow(mine);
                List<String> problems = plugin.getResetter().problems(mine);
                if (problems.isEmpty()) {
                    Message.RELOAD_MINE_LOADED.send(sender, name);
                } else {
                    Message.RELOAD_SUSPENDED.send(sender, name);
                    sendProblems(sender, problems);
                }
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    private static void sendProblems(CommandSender sender, List<String> problems) {
        problems.stream().limit(MAX_PROBLEMS).forEach(problem -> Message.RELOAD_PROBLEM.send(sender, problem));
        if (problems.size() > MAX_PROBLEMS)
            Message.RELOAD_MORE.send(sender, problems.size() - MAX_PROBLEMS);
    }

    /** Loaded and broken mines, plus new files in the mines folder that weren't loaded yet. */
    private List<String> mineFiles() {
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(registry().fileNames());
        Path dir = registry().minesDir();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.map(p -> p.getFileName().toString())
                        .filter(f -> f.endsWith(".yml"))
                        .map(f -> f.substring(0, f.length() - ".yml".length()))
                        .forEach(names::add);
            } catch (IOException ignored) {
            }
        }
        return List.copyOf(names);
    }
}
