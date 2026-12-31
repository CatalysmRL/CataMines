package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.model.yaml.MineWriter;
import me.catalysmrl.catamines.model.yaml.V2Migrator;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * The loaded mines. Mine files live in {@code mines/<name>.yml}, runtime state in {@code data/mines/<name>.yml}.
 * Every change to a definition is written to its file right away.
 */
public final class MineRegistry {

    private final Path minesDir;
    private final Path stateDir;
    private final Logger logger;
    private final Map<String, Mine> mines = new ConcurrentHashMap<>();
    private final Map<String, MineFormatException> broken = new ConcurrentHashMap<>();
    /** Where broken mines are, as far as their file or an earlier load tells. */
    private final Map<String, Collection<RegionDefinition>> brokenRegions = new ConcurrentHashMap<>();
    /** The regions of each mine when its file could last be read. */
    private final Map<String, Collection<RegionDefinition>> lastRegions = new ConcurrentHashMap<>();
    private @Nullable Variables variables;
    private BiFunction<Map<?, ?>, String, V2Migrator.Item> v2Items = V2Migrator::plainItem;
    private Function<String, @Nullable String> v2Worlds = key -> null;
    private final List<ChangeListener> listeners = new CopyOnWriteArrayList<>();

    public MineRegistry(Path minesDir, Path stateDir, Logger logger) {
        this.minesDir = minesDir;
        this.stateDir = stateDir;
        this.logger = logger;
    }

    /** Variables that move along when a mine is renamed and go away when it's deleted. */
    public void setVariables(@Nullable Variables variables) {
        this.variables = variables;
    }

    /** Told about changes made through this registry (not about files reloaded by hand). */
    public interface ChangeListener {

        /** A new mine (also by undo). */
        default void created(Mine mine) {
        }

        /** @param before the definition before the change */
        default void changed(Mine mine, MineDefinition before) {
        }

        /** @param before the definition under the old name */
        default void renamed(Mine mine, MineDefinition before) {
        }

        default void deleted(MineDefinition definition) {
        }
    }

    public void addListener(ChangeListener listener) {
        listeners.add(listener);
    }

    private void tell(Consumer<ChangeListener> event) {
        for (ChangeListener listener : listeners) {
            try {
                event.accept(listener);
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "A mine change listener failed", e);
            }
        }
    }

    /** Converts the items of CataMines 2 loot tables when old mine files are converted. */
    public void setV2Items(BiFunction<Map<?, ?>, String, V2Migrator.Item> v2Items) {
        this.v2Items = v2Items;
    }

    /** Finds the name of a world by its key (minecraft:overworld) when old mine files are converted. */
    public void setV2Worlds(Function<String, @Nullable String> v2Worlds) {
        this.v2Worlds = v2Worlds;
    }

    /** Mine files that couldn't be loaded, by file name. */
    public record LoadResult(int loaded, Map<String, MineFormatException> failed) {
    }

    /** What {@link #reload(String)} did. */
    public enum ReloadOutcome {
        /** The file was read and the mine is (back) in use. */
        LOADED,
        /** The file has problems; see {@link #broken()}. The mine is out of use until it's fixed. */
        BROKEN,
        /** The file is gone, so the mine was removed. */
        REMOVED,
        /** No such file and no such mine. */
        NOT_FOUND
    }

    /** (Re)loads every mine file. Mines whose file is broken are left out and remembered in {@link #broken()}. */
    public synchronized LoadResult loadAll() throws IOException {
        mines.values().forEach(this::rememberRegions);
        Files.createDirectories(minesDir);
        Files.createDirectories(stateDir);
        mines.clear();
        broken.clear();
        brokenRegions.clear();

        List<Path> files;
        try (Stream<Path> stream = Files.list(minesDir)) {
            files = stream.filter(p -> p.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            load(fileName.substring(0, fileName.length() - ".yml".length()));
        }
        Map<String, MineFormatException> failed = new TreeMap<>();
        broken.forEach((name, e) -> failed.put(name + ".yml", e));
        return new LoadResult(mines.size(), failed);
    }

    /**
     * Re-reads one mine's file, e.g. after fixing it by hand. A mine that's already loaded keeps its state (blocks
     * left, last reset); a new file is picked up.
     */
    public synchronized ReloadOutcome reload(String name) throws IOException {
        if (!MineReader.NAME.matcher(name).matches())
            return ReloadOutcome.NOT_FOUND;
        if (!Files.exists(mineFile(name))) {
            Mine removed = mines.remove(name);
            if (removed != null)
                saveState(removed);
            return removed != null | forgetBroken(name) ? ReloadOutcome.REMOVED : ReloadOutcome.NOT_FOUND;
        }
        return load(name) ? ReloadOutcome.LOADED : ReloadOutcome.BROKEN;
    }

    /** Reads a mine's file. A mine that's already loaded keeps its state. @return false if the file is broken */
    private boolean load(String name) {
        Path file = mineFile(name);
        String text = "";
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
            if (V2Migrator.isV2(text)) {
                name = migrateV2(name, text);
                file = mineFile(name);
            }
            MineDefinition definition = MineReader.read(Files.readString(file, StandardCharsets.UTF_8), name);
            broken.remove(name);
            brokenRegions.remove(name);
            Mine existing = mines.get(name);
            if (existing != null) {
                setDefinition(existing, definition);
            } else {
                MineState state = new MineState();
                Path stateFile = stateFile(name);
                if (Files.exists(stateFile))
                    MineStateIO.read(Files.readString(stateFile, StandardCharsets.UTF_8), state);
                if (state.created() == 0) // mines from before this was kept: when their file was made
                    state.setCreated(fileCreated(file));
                mines.put(name, new Mine(definition, state));
            }
            return true;
        } catch (MineFormatException e) {
            markBroken(name, e, text);
            logger.warning(e.getMessage());
        } catch (IOException e) {
            markBroken(name, new MineFormatException(name + ".yml", List.of("can't read file: " + e.getMessage())), text);
            logger.log(Level.WARNING, "Could not read " + file, e);
        }
        return false;
    }

    /**
     * Converts a CataMines 2 mine file: the original goes to {@code mines/v2-backup/}, the converted mine takes its
     * place (under a valid name). @return the mine's name
     */
    private String migrateV2(String name, String text) throws MineFormatException, IOException {
        String newName = name.replaceAll("[^A-Za-z0-9_-]", "_");
        if (!newName.equals(name) && Files.exists(mineFile(newName)))
            throw new MineFormatException(name + ".yml", List.of("is a CataMines 2 mine, but its new name "
                    + newName + " is taken. Rename one of the files"));
        V2Migrator.Result result = V2Migrator.migrate(text, newName, v2Items, v2Worlds);
        Path backupDir = minesDir.resolve("v2-backup");
        Files.createDirectories(backupDir);
        Files.copy(mineFile(name), backupDir.resolve(name + ".yml"), StandardCopyOption.REPLACE_EXISTING);
        writeDefinition(result.definition());
        if (!newName.equals(name))
            Files.delete(mineFile(name));
        logger.info("Converted CataMines 2 mine " + name + (newName.equals(name) ? "" : " (now " + newName + ")")
                + "; the old file is in mines/v2-backup.");
        result.notes().forEach(note -> logger.warning("Mine " + newName + ": " + note));
        return newName;
    }

    private void markBroken(String name, MineFormatException e, String text) {
        broken.put(name, e);
        Mine removed = mines.remove(name);
        if (removed != null) {
            rememberRegions(removed);
            saveState(removed);
        }
        Collection<RegionDefinition> regions = MineReader.readRegions(text);
        brokenRegions.put(name, regions.isEmpty() ? lastRegions.getOrDefault(name, List.of()) : regions);
    }

    private void rememberRegions(Mine mine) {
        lastRegions.put(mine.name(), List.copyOf(mine.definition().regions().values()));
    }

    private boolean forgetBroken(String name) {
        brokenRegions.remove(name);
        return broken.remove(name) != null;
    }

    /** The regions of the {@link #broken()} mines, as far as they're known. */
    public Map<String, Collection<RegionDefinition>> brokenRegions() {
        return Collections.unmodifiableMap(brokenRegions);
    }

    /**
     * Mines whose file couldn't be read, by name, sorted. They aren't in use, but their names stay taken so their
     * files aren't overwritten.
     */
    public Map<String, MineFormatException> broken() {
        return Collections.unmodifiableMap(new TreeMap<>(broken));
    }

    /** Names of mine files: loaded and broken mines. */
    public List<String> fileNames() {
        List<String> names = new ArrayList<>(mines.keySet());
        names.addAll(broken.keySet());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Names of mine files like {@link #fileNames()}, the newest mine first. */
    public List<String> newestFirst() {
        Map<String, Long> created = new HashMap<>();
        for (String name : fileNames()) {
            Mine mine = mines.get(name);
            created.put(name, mine != null && mine.state().created() > 0 ? mine.state().created()
                    : fileCreated(mineFile(name)));
        }
        List<String> names = new ArrayList<>(created.keySet());
        names.sort(Comparator.<String>comparingLong(created::get).reversed()
                .thenComparing(String.CASE_INSENSITIVE_ORDER));
        return names;
    }

    private static long fileCreated(Path file) {
        try {
            return Files.readAttributes(file, BasicFileAttributes.class).creationTime()
                    .toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    public Collection<Mine> all() {
        return Collections.unmodifiableCollection(mines.values());
    }

    /** Mine names, sorted. */
    public List<String> names() {
        return mines.keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public Optional<Mine> get(String name) {
        return Optional.ofNullable(mines.get(name));
    }

    /** Whether the name is taken, by a loaded or a broken mine. */
    public boolean contains(String name) {
        return mines.containsKey(name) || broken.containsKey(name);
    }

    /** Adds a new mine and writes its file. */
    public synchronized Mine create(MineDefinition definition) throws IOException {
        if (contains(definition.name()))
            throw new IllegalStateException("Mine " + definition.name() + " already exists");
        writeDefinition(definition);
        Mine mine = new Mine(definition, new MineState());
        mines.put(definition.name(), mine);
        mine.state().setCreated(System.currentTimeMillis());
        saveState(mine);
        tell(l -> l.created(mine));
        return mine;
    }

    /** Replaces a mine's definition (same name) and writes its file. */
    public synchronized void update(Mine mine, MineDefinition definition) throws IOException {
        if (!definition.name().equals(mine.name()))
            throw new IllegalArgumentException("Use rename() to change a mine's name");
        MineDefinition before = mine.definition();
        writeDefinition(definition);
        setDefinition(mine, definition);
        if (before != definition)
            tell(l -> l.changed(mine, before));
    }

    /** Swaps in an edited definition. The next reset is rolled again if steps were moved, added or removed. */
    private void setDefinition(Mine mine, MineDefinition definition) {
        MineDefinition before = mine.definition();
        mine.setDefinition(definition);
        if (stepsMoved(before, definition)) {
            mine.state().rollAgain();
            saveState(mine);
        }
    }

    /** Whether the variants are in another order, or one got or lost steps or has the same ones in another order. */
    private static boolean stepsMoved(MineDefinition before, MineDefinition after) {
        if (before.variants().keySet().equals(after.variants().keySet()) && !before.sameVariantOrder(after))
            return true;
        return after.variants().entrySet().stream().anyMatch(entry -> {
            Variant old = before.variants().get(entry.getKey());
            if (old == null)
                return false;
            List<Step> from = old.steps();
            List<Step> to = entry.getValue().steps();
            return from.size() != to.size() || !from.equals(to) && Set.copyOf(from).equals(Set.copyOf(to));
        });
    }

    /** Creates or replaces a mine with exactly this definition (used by undo). */
    public synchronized Mine put(MineDefinition definition) throws IOException {
        Mine existing = mines.get(definition.name());
        if (existing != null) {
            update(existing, definition);
            return existing;
        }
        return create(definition);
    }

    public synchronized void rename(Mine mine, MineDefinition renamed) throws IOException {
        String oldName = mine.name();
        String newName = renamed.name();
        MineDefinition before = mine.definition();
        if (contains(newName))
            throw new IllegalStateException("Mine " + newName + " already exists");
        writeDefinition(renamed);
        Files.deleteIfExists(mineFile(oldName));
        if (Files.exists(stateFile(oldName)))
            Files.move(stateFile(oldName), stateFile(newName), StandardCopyOption.REPLACE_EXISTING);
        mines.remove(oldName);
        mine.setDefinition(renamed);
        mines.put(newName, mine);
        if (variables != null)
            variables.renameMine(oldName, newName);
        tell(l -> l.renamed(mine, before));
    }

    public synchronized void delete(Mine mine) throws IOException {
        Files.deleteIfExists(mineFile(mine.name()));
        Files.deleteIfExists(stateFile(mine.name()));
        mines.remove(mine.name(), mine);
        if (variables != null)
            variables.deleteMine(mine.name());
        tell(l -> l.deleted(mine.definition()));
    }

    public void saveState(Mine mine) {
        try {
            writeAtomically(stateFile(mine.name()), MineStateIO.write(mine.state()));
        } catch (IOException e) {
            logger.log(Level.WARNING, "Could not save state of mine " + mine.name(), e);
        }
    }

    public void saveAllStates() {
        new ArrayList<>(mines.values()).forEach(this::saveState);
    }

    public Path minesDir() {
        return minesDir;
    }

    private void writeDefinition(MineDefinition definition) throws IOException {
        writeAtomically(mineFile(definition.name()), MineWriter.write(definition));
    }

    private Path mineFile(String name) {
        return minesDir.resolve(name + ".yml");
    }

    private Path stateFile(String name) {
        return stateDir.resolve(name + ".yml");
    }

    /** Writes to a temp file first, so a crash mid-write never leaves a half-written file. */
    private static void writeAtomically(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
