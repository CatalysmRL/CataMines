package me.catalysmrl.catamines.items;

import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * The named drop lists of {@code drop-tables.yml}, used in drops with {@code table: name}. Mines compile the tables
 * they use, so after a reload of this file the mines are compiled again.
 */
public final class DropTables {

    public static final String FILE = "drop-tables.yml";

    private final Path file;
    private final Logger logger;
    private volatile Map<String, Drops> tables = Map.of();
    private volatile int version;
    private final List<String> problems = new ArrayList<>();

    public DropTables(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** (Re)reads the file. Problems are logged and kept for {@link #problems()}; then no table is available. */
    public void load() {
        tables = Map.of();
        version++;
        problems.clear();
        if (!Files.exists(file))
            return;
        try {
            tables = MineReader.readDropTables(Files.readString(file, StandardCharsets.UTF_8));
        } catch (MineFormatException e) {
            e.getProblems().forEach(problem -> problems.add(FILE + ": " + problem));
        } catch (IOException e) {
            problems.add(FILE + ": " + e.getMessage());
        }
        problems.forEach(logger::warning);
    }

    /** Goes up with every {@link #load()}, so compiled copies of the tables know when they're out of date. */
    public int version() {
        return version;
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    public @Nullable Drops get(String name) {
        return tables.get(name);
    }

    public List<String> names() {
        return List.copyOf(tables.keySet());
    }
}
