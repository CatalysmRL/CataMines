package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.UpdateChecker;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The versions of CataMines, the server, WorldEdit, Java and the plugins it works with, to copy into a bug report. */
public class VersionCommand extends SubCommand {

    /** Optional plugins CataMines works with. */
    private static final List<String> HOOKS = List.of("PlaceholderAPI", "WorldGuard", "Vault", "Skript",
            "Multiverse-Core", "ItemsAdder", "Oraxen", "Nexo", "MMOItems", "MythicMobs");

    public VersionCommand(CataMines plugin) {
        super(plugin, "version", Message.VERSION_USAGE, Message.VERSION_DESCRIPTION, "ver");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            CommandSender sender = sender(ctx);
            Map<String, String> lines = report();
            me.catalysmrl.catamines.command.ChatLayout.header(sender, Message.VERSION_HEADER.component(sender));
            StringBuilder copy = new StringBuilder();
            lines.forEach((name, value) -> {
                Message.VERSION_LINE.send(sender, name, value);
                copy.append(name).append(": ").append(value).append('\n');
            });
            // Players get a button in the footer that copies the lines
            if (sender instanceof Player)
                me.catalysmrl.catamines.command.ChatLayout.footer(sender, Message.VERSION_COPY.component(sender)
                        .clickEvent(ClickEvent.copyToClipboard(copy.toString().strip())));
            else
                me.catalysmrl.catamines.command.ChatLayout.footer(sender);
            return Command.SINGLE_SUCCESS;
        });
    }

    private Map<String, String> report() {
        Map<String, String> lines = new LinkedHashMap<>();
        String version = plugin.getPluginMeta().getVersion();
        UpdateChecker updates = plugin.getUpdateChecker();
        String newer = updates == null ? null : updates.newer();
        lines.put("CataMines", version + (newer == null ? "" : " (" + newer + " is out)"));
        lines.put("Server", Bukkit.getName() + " " + Bukkit.getVersion());
        String worldEdit = CompatibilityProvider.isFaweEnabled() ? "FastAsyncWorldEdit" : "WorldEdit";
        lines.put("WorldEdit", worldEdit + " " + pluginVersion(worldEdit));
        lines.put("Java", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        List<String> hooks = new ArrayList<>();
        for (String name : HOOKS) {
            Plugin hook = Bukkit.getPluginManager().getPlugin(name);
            if (hook != null)
                hooks.add(name + " " + hook.getPluginMeta().getVersion() + (hook.isEnabled() ? "" : " (disabled)"));
        }
        lines.put("Plugins", hooks.isEmpty() ? "-" : String.join(", ", hooks));
        int suspended = 0;
        for (Mine mine : registry().all())
            if (!plugin.getResetter().problems(mine).isEmpty())
                suspended++;
        lines.put("Mines", registry().all().size() + " loaded, " + suspended + " suspended, "
                + registry().broken().size() + " with file errors");
        return lines;
    }

    private static String pluginVersion(String name) {
        Plugin found = Bukkit.getPluginManager().getPlugin(name);
        return found == null ? "?" : found.getPluginMeta().getVersion();
    }
}
