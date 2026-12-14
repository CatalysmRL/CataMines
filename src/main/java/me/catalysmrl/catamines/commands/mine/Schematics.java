package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sk89q.worldedit.EmptyClipboardException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardWriter;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.math.transform.Transform;
import com.sk89q.worldedit.session.ClipboardHolder;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.RegionDefinition;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;

/**
 * The {@code [schematic]} argument of {@code /cm create} and {@code /cm region add}: {@code clipboard} (the player's
 * WorldEdit clipboard, saved into {@code plugins/CataMines/schematics/}), a file in that folder, or a file in
 * WorldEdit's own schematics folder (copied over). It's placed where {@code //paste} would put it.
 */
final class Schematics {

    static final String CLIPBOARD = "clipboard";

    private Schematics() {
    }

    static File folder(CataMines plugin) {
        return new File(plugin.getDataFolder(), "schematics");
    }

    /** Suggests {@code clipboard} and the schematics of both folders. */
    static void suggest(CataMines plugin, CommandSender sender, SuggestionsBuilder builder) {
        String partial = builder.getRemainingLowerCase();
        Set<String> names = new TreeSet<>(files(folder(plugin)));
        for (File folder : worldEditFolders(sender))
            names.addAll(files(folder));
        List<String> all = new ArrayList<>();
        all.add(CLIPBOARD);
        all.addAll(names);
        all.stream()
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(partial))
                .map(name -> name.chars().allMatch(c -> StringReader.isAllowedInUnquotedString((char) c))
                        ? name : '"' + name + '"')
                .forEach(builder::suggest);
    }

    /**
     * A schematic region from the argument, placed at the player.
     *
     * @param saveAs file name (without extension) for a saved clipboard; {@code -2}, {@code -3}, ... is added if taken
     */
    static RegionDefinition.Schematic region(CataMines plugin, Player player, String argument,
            String saveAs) throws CommandSyntaxException {
        Location at = player.getLocation();
        RegionDefinition.Vec3 origin = new RegionDefinition.Vec3(at.getBlockX(), at.getBlockY(), at.getBlockZ());
        String world = at.getWorld().getName();
        if (argument.equalsIgnoreCase(CLIPBOARD)) {
            ClipboardHolder holder;
            try {
                holder = WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player)).getClipboard();
            } catch (EmptyClipboardException e) {
                throw CommandErrors.create(player, Message.CREATE_CLIPBOARD_EMPTY);
            }
            Integer rotate = rotation(holder.getTransform());
            if (rotate == null)
                throw CommandErrors.create(player, Message.CREATE_CLIPBOARD_TRANSFORM);
            String file = save(plugin, player, holder, saveAs);
            Message.CREATE_CLIPBOARD_SAVED.send(player, file);
            return new RegionDefinition.Schematic(world, file, origin, rotate);
        }
        if (argument.contains("/") || argument.contains("\\") || argument.contains(".."))
            throw CommandErrors.create(player, Message.CREATE_INVALID_SCHEMATIC, argument);
        File own = new File(folder(plugin), argument);
        if (!own.isFile()) {
            File found = worldEditFolders(player).stream().map(folder -> new File(folder, argument))
                    .filter(File::isFile).findFirst()
                    .orElseThrow(() -> CommandErrors.create(player, Message.CREATE_INVALID_SCHEMATIC, argument));
            try {
                Files.createDirectories(folder(plugin).toPath());
                Files.copy(found.toPath(), own.toPath());
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not copy schematic " + found, e);
                throw CommandErrors.create(player, Message.CREATE_SCHEMATIC_COPY_FAILED, argument);
            }
        }
        return new RegionDefinition.Schematic(world, argument, origin, 0);
    }

    /**
     * The {@code rotate:} for a clipboard turned with {@code //rotate}: 0, 90, 180 or 270; null if it's flipped or
     * turned some other way (that can't be stored).
     */
    static @Nullable Integer rotation(Transform transform) {
        if (transform.isIdentity())
            return 0;
        if (!(transform instanceof AffineTransform affine))
            return null;
        for (int rotate = 0; rotate < 360; rotate += 90) {
            double[] expected = new AffineTransform().rotateY(-rotate).coefficients();
            double[] actual = affine.coefficients();
            boolean same = true;
            for (int i = 0; i < expected.length && same; i++)
                same = Math.abs(expected[i] - actual[i]) < 1e-6;
            if (same)
                return rotate;
        }
        return null;
    }

    private static String save(CataMines plugin, Player player, ClipboardHolder holder,
            String saveAs) throws CommandSyntaxException {
        ClipboardFormat format = format();
        if (format == null)
            throw CommandErrors.create(player, Message.CREATE_CLIPBOARD_SAVE_FAILED);
        String extension = format.getPrimaryFileExtension();
        File folder = folder(plugin);
        File file = new File(folder, saveAs + "." + extension);
        for (int i = 2; file.exists(); i++)
            file = new File(folder, saveAs + "-" + i + "." + extension);
        try {
            Files.createDirectories(folder.toPath());
            try (ClipboardWriter writer = format.getWriter(new FileOutputStream(file))) {
                writer.write(holder.getClipboard());
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save the clipboard of " + player.getName(), e);
            file.delete();
            throw CommandErrors.create(player, Message.CREATE_CLIPBOARD_SAVE_FAILED);
        }
        return file.getName();
    }

    /** The current Sponge schematic format, looked up by name: WorldEdit and FastAsyncWorldEdit name theirs differently. */
    private static @Nullable ClipboardFormat format() {
        for (String alias : List.of("sponge", "schem", "fast", "sponge.3")) {
            ClipboardFormat format = ClipboardFormats.findByAlias(alias);
            if (format != null)
                return format;
        }
        return null;
    }

    /** WorldEdit's schematics folder, and with FastAsyncWorldEdit the player's own one inside it. */
    private static List<File> worldEditFolders(CommandSender sender) {
        try {
            WorldEdit worldEdit = WorldEdit.getInstance();
            File folder = worldEdit.getWorkingDirectoryPath(worldEdit.getConfiguration().saveDir).toFile();
            List<File> folders = new ArrayList<>(List.of(folder));
            if (sender instanceof Player player)
                folders.add(new File(folder, player.getUniqueId().toString()));
            return folders;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static List<String> files(File folder) {
        Set<String> extensions = Set.of(ClipboardFormats.getFileExtensionArray());
        File[] files = folder.listFiles(file -> file.isFile()
                && extensions.contains(extension(file.getName())));
        return files == null ? List.of() : Arrays.stream(files).map(File::getName).toList();
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
