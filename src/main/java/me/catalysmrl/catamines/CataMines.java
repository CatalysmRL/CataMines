package me.catalysmrl.catamines;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.catalysmrl.catamines.api.CataMinesApi;
import me.catalysmrl.catamines.apiimpl.Api;
import me.catalysmrl.catamines.apiimpl.ApiEvents;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.gui.MenuListener;
import me.catalysmrl.catamines.hologram.Holograms;
import me.catalysmrl.catamines.items.DropEffects;
import me.catalysmrl.catamines.items.DropTables;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.reset.MineListener;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.reset.ResetScheduler;
import me.catalysmrl.catamines.reset.SuspendedMines;
import me.catalysmrl.catamines.rules.BuiltInComponents;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.utils.ConfigFiles;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.reset.BlockHealth;
import me.catalysmrl.catamines.reset.GlowingBlocks;
import me.catalysmrl.catamines.reset.DeathListener;
import me.catalysmrl.catamines.reset.PresenceListener;
import me.catalysmrl.catamines.reset.Regenerator;
import me.catalysmrl.catamines.rules.Freezing;
import me.catalysmrl.catamines.rules.MineMobs;
import me.catalysmrl.catamines.rules.Popups;
import me.catalysmrl.catamines.rules.RuleLibrary;
import me.catalysmrl.catamines.rules.RuleTasks;
import me.catalysmrl.catamines.rules.WorldComponents;
import me.catalysmrl.catamines.runtime.FeatureUsage;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MiningStats;
import me.catalysmrl.catamines.runtime.MineOrders;
import me.catalysmrl.catamines.runtime.PityCounters;
import me.catalysmrl.catamines.runtime.Variables;
import me.catalysmrl.catamines.skript.SkriptHook;
import me.catalysmrl.catamines.utils.UpdateChecker;
import me.catalysmrl.catamines.utils.placeholders.CataMinePlaceHolders;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldguard.MineRegions;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.AdvancedPie;
import org.bstats.charts.SimplePie;
import org.bstats.charts.SingleLineChart;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.stream.Stream;

public final class CataMines extends JavaPlugin {

    private static CataMines INSTANCE;

    public static CataMines getInstance() {
        return INSTANCE;
    }

    private final RuleRegistry ruleRegistry = new RuleRegistry();
    private MineRegistry mineRegistry;
    private ItemLibrary itemLibrary;
    private BlockHealth blockHealth;
    private MineMobs mineMobs;
    private Regenerator regenerator;
    private GlowingBlocks glowingBlocks;
    private RuleLibrary ruleLibrary;
    private DropTables dropTables;
    private DropEffects dropEffects;
    private PityCounters pity;
    private MineOrders mineOrders;
    private MiningStats stats;
    private final RuleTasks ruleTasks = new RuleTasks(this);
    private MineResetter resetter;
    private Variables variables;
    private Holograms holograms;
    private Metrics metrics;
    private ResetScheduler resetScheduler;
    private @Nullable MineRegions mineRegions;
    private UpdateChecker updateChecker;

    @Override
    public void onLoad() {
        INSTANCE = this;
        if (isPaper())
            prepareConfig();
    }

    @Override
    public void onEnable() {
        if (!isPaper()) {
            getLogger().severe("CataMines 3 needs Paper 1.21 or newer (or a fork of it, like Purpur). "
                    + "For Spigot, use CataMines 2: https://www.spigotmc.org/resources/96457");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        CompatibilityProvider.checkCompatibility();
        new Lang(this).load();

        // Before the mines: converted CataMines 2 mines save their custom items in it
        itemLibrary = new ItemLibrary(new File(getDataFolder(), "items.yml"), getLogger());
        itemLibrary.load();
        if (!new File(getDataFolder(), DropTables.FILE).exists())
            saveResource(DropTables.FILE, false);
        dropTables = new DropTables(
                getDataFolder().toPath().resolve(DropTables.FILE), getLogger());
        dropTables.load();
        moveOldDataFiles();
        mineRegistry = new MineRegistry(getDataFolder().toPath().resolve("mines"),
                getDataFolder().toPath().resolve("data").resolve("mines"), getLogger());
        mineRegistry.setV2Items(itemLibrary::importV2);
        mineRegistry.setV2Worlds(key -> {
            NamespacedKey parsed = NamespacedKey.fromString(key);
            World world = parsed == null ? null : Bukkit.getWorld(parsed);
            return world == null ? null : world.getName();
        });
        try {
            MineRegistry.LoadResult result = mineRegistry.loadAll();
            getLogger().info("Loaded " + result.loaded() + " mines"
                    + (result.failed().isEmpty() ? "" : ", " + result.failed().size() + " failed (see above)"));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not load mines", e);
        }

        variables = new Variables(getDataFolder().toPath().resolve("data").resolve("variables.yml"));
        try {
            variables.load();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not load variables.yml", e);
        }
        mineRegistry.setVariables(variables);
        stats = new MiningStats(getDataFolder().toPath().resolve("data").resolve("stats.yml"));
        try {
            stats.load();
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load stats.yml", e);
        }
        mineRegistry.addListener(new MineRegistry.ChangeListener() {
            @Override
            public void renamed(Mine mine,
                    MineDefinition before) {
                stats.renameMine(before.name(), mine.name());
                mineOrders.renameMine(before.name(), mine.name());
            }
        });
        pity = new PityCounters(getDataFolder().toPath().resolve("data").resolve("pity.yml"));
        try {
            pity.load();
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load pity.yml", e);
        }
        mineOrders = new MineOrders(getDataFolder().toPath().resolve("data").resolve("mine-orders.yml"));
        try {
            mineOrders.load();
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load mine-orders.yml", e);
        }
        // Rules change variables often (every block): save them every minute instead
        getServer().getScheduler().runTaskTimerAsynchronously(this, this::saveVariables, 1200, 1200);

        BuiltInComponents.register(ruleRegistry);
        if (!new File(getDataFolder(), "rules.yml").exists())
            saveResource("rules.yml", false);
        ruleLibrary = new RuleLibrary(getDataFolder().toPath().resolve("rules.yml"),
                ruleRegistry, getLogger());
        ruleLibrary.load();
        resetter = new MineResetter(this, mineRegistry, new File(getDataFolder(), "schematics"),
                CompatibilityProvider.isFaweEnabled(), ruleRegistry);
        loadMineDefaults();
        // One tick later, when all worlds are loaded and other plugins had a chance to register rule components:
        // prepare every mine so the first reset doesn't lag
        getServer().getScheduler().runTask(this, () -> {
            ruleLibrary.compileAll();
            resetter.warmUp(mineRegistry.all());
        });
        ItemHooks.refreshBlockIds();
        // ItemsAdder, Oraxen and Nexo load their items later: mines using them get another try then
        ItemHooks.whenItemsLoad(this, () -> {
            ItemHooks.refreshBlockIds();
            resetter.clearCache();
            resetter.warmUp(mineRegistry.all());
        });
        if (CompatibilityProvider.isWorldGuardEnabled()) {
            mineRegions = new MineRegions(this);
            mineRegistry.addListener(mineRegions);
        }
        resetScheduler = new ResetScheduler(this, mineRegistry, resetter);
        resetScheduler.start();
        holograms = new Holograms(this, mineRegistry, resetter);
        holograms.start();
        getServer().getPluginManager().registerEvents(holograms, this);
        // The API for other plugins (CataMinesApi.get())
        mineRegistry.addListener(new ApiEvents(this));
        Api api = new Api(this);
        getServer().getServicesManager().register(CataMinesApi.class, api, this,
                ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(api, this); // removes what plugins added when they stop
        // Holograms and open menus show the new second on the tick it changes, like the boss bar
        resetScheduler.onSecondsChanged(mines -> {
            holograms.update(mines);
            MenuListener.refreshLive();
        });
        dropEffects = new DropEffects(this);
        dropEffects.start();
        blockHealth = new BlockHealth(this);
        glowingBlocks = new GlowingBlocks(this);
        getServer().getPluginManager().registerEvents(glowingBlocks, this);
        mineRegistry.addListener(new MineRegistry.ChangeListener() {
            @Override
            public void changed(Mine mine,
                    MineDefinition before) {
                refreshGlow(mine);
            }

            @Override
            public void renamed(Mine mine,
                    MineDefinition before) {
                glowingBlocks.remove(before.name());
                refreshGlow(mine);
            }

            @Override
            public void deleted(MineDefinition definition) {
                glowingBlocks.remove(definition.name());
            }
        });
        // Once the worlds are there
        getServer().getScheduler().runTask(this, () -> mineRegistry.all().forEach(this::refreshGlow));
        regenerator = new Regenerator(this, mineRegistry);
        getServer().getPluginManager().registerEvents(regenerator, this);
        getServer().getPluginManager().registerEvents(new MineListener(this, mineRegistry, resetter, blockHealth,
                regenerator), this);
        getServer().getPluginManager().registerEvents(
                new PresenceListener(mineRegistry, resetter), this);
        getServer().getPluginManager().registerEvents(new SuspendedMines(mineRegistry, resetter,
                new File(getDataFolder(), "schematics")), this);
        getServer().getPluginManager().registerEvents(new DeathListener(mineRegistry, resetter), this);
        mineMobs = new MineMobs(this, mineRegistry);
        getServer().getPluginManager().registerEvents(mineMobs, this);
        getServer().getScheduler().runTask(this, mineMobs::start);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);

        if (CompatibilityProvider.isSkriptEnabled()) {
            boolean on;
            try {
                on = SkriptHook.enable(this);
            } catch (LinkageError e) {
                getLogger().warning("Skript support is off: this Skript version isn't supported: " + e);
                on = false;
            }
            if (!on)
                CompatibilityProvider.skriptFailed();
        }

        CataCommand cataCommand = new CataCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> cataCommand.register(event.registrar()));

        if (CompatibilityProvider.isPapiEnabled())
            new CataMinePlaceHolders(this).register();

        setupMetrics();
        updateChecker = new UpdateChecker(this);
        updateChecker.start();
    }

    @Override
    public void onDisable() {
        if (holograms != null)
            holograms.stop();
        if (dropEffects != null)
            dropEffects.stop();
        if (regenerator != null)
            regenerator.growAll(); // before the glow stops: regenerated blocks still get theirs
        WorldComponents.restoreBlocks();
        Freezing.stop();
        Popups.stop();
        if (blockHealth != null)
            blockHealth.clear();
        if (glowingBlocks != null)
            glowingBlocks.stop();
        if (resetScheduler != null)
            resetScheduler.stop();
        if (resetter != null)
            resetter.shutdown();
        if (metrics != null)
            metrics.shutdown();
        if (mineRegistry != null)
            mineRegistry.saveAllStates();
        if (variables != null)
            saveVariables();
        INSTANCE = null;
    }

    /** Paper, not Spigot: commands and texts use Paper-only APIs. */
    private static boolean isPaper() {
        try {
            Class.forName("io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private void setupMetrics() {
        metrics = new Metrics(this, 12889);
        metrics.addCustomChart(new SimplePie("we_implementation",
                () -> CompatibilityProvider.isFaweEnabled() ? "FastAsyncWorldEdit" : "WorldEdit"));
        metrics.addCustomChart(new SingleLineChart("mines", () -> mineRegistry.all().size()));
        // Only counts and names of features are sent, nothing about the mines themselves
        metrics.addCustomChart(new SimplePie("mine_count",
                () -> FeatureUsage.countRange(mineRegistry.all().size())));
        metrics.addCustomChart(new AdvancedPie("features", this::usedFeatures));
        metrics.addCustomChart(new AdvancedPie("integrations", () -> {
            Map<String, Integer> installed = new HashMap<>();
            for (String name : List.of("PlaceholderAPI", "WorldGuard", "Vault", "Skript", "Multiverse-Core"))
                if (getServer().getPluginManager().isPluginEnabled(name))
                    installed.put(name, 1);
            return installed;
        }));
        metrics.addCustomChart(new SimplePie("from_v2", () -> {
            File[] backups = new File(getDataFolder(), "mines/v2-backup").listFiles();
            return backups != null && backups.length > 0 ? "Yes" : "No";
        }));
        metrics.addCustomChart(new SimplePie("language",
                () -> getConfig().getString("language", "en").toLowerCase(Locale.ROOT)));
    }

    /** Each feature the mines use, once (bStats adds them up over all servers). */
    private Map<String, Integer> usedFeatures() {
        List<MineDefinition> definitions = mineRegistry.all().stream()
                .map(Mine::definition).toList();
        Map<String, Integer> used = new HashMap<>();
        for (String feature : FeatureUsage.of(definitions))
            used.put(feature, 1);
        if (!ruleLibrary.names().isEmpty())
            used.put("Rule library", 1);
        if (!itemLibrary.names().isEmpty())
            used.put("Item library", 1);
        if (mineRegions != null) {
            try {
                if (definitions.stream().anyMatch(d -> !mineRegions.existing(d).isEmpty()))
                    used.put("WorldGuard regions", 1);
            } catch (RuntimeException ignored) {
                // WorldGuard's regions weren't readable just now; counted next time
            }
        }
        return used;
    }

    public @Nullable UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public MineRegistry getMineRegistry() {
        return mineRegistry;
    }

    /** Variables set by rules. */
    public Variables getVariables() {
        return variables;
    }

    private void saveVariables() {
        try {
            variables.saveIfChanged();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not save variables.yml", e);
        }
        try {
            if (stats != null)
                stats.saveIfChanged();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not save stats.yml", e);
        }
        try {
            if (pity != null)
                pity.saveIfChanged();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not save pity.yml", e);
        }
        try {
            if (mineOrders != null)
                mineOrders.saveIfChanged();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not save mine-orders.yml", e);
        }
    }

    /** Register custom actions, targeters and conditions here (in your plugin's onEnable). */
    public RuleRegistry getRuleRegistry() {
        return ruleRegistry;
    }

    /**
     * Creates config.yml if it doesn't exist (also after it was deleted), or adds the settings a newer version
     * brought to it. Call before {@link #reloadConfig()}.
     */
    public void prepareConfig() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.exists()) {
            saveDefaultConfig();
            return;
        }
        try (InputStream in = getResource("config.yml")) {
            if (in == null)
                return;
            String bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String own = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (ConfigFiles.isV2Config(own)) {
                moveV2Files();
                saveDefaultConfig();
                return;
            }
            String renamed = ConfigFiles.replaceBroadcastDistance(own);
            ConfigFiles.Update update = ConfigFiles.addMissing(bundled, renamed, Set.of("worldguard.flags"));
            if (!update.changed() && renamed.equals(own))
                return;
            Files.copy(file.toPath(), new File(getDataFolder(), "config.yml.old").toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file.toPath(), update.yaml(), StandardCharsets.UTF_8);
            if (!renamed.equals(own))
                getLogger().info("config.yml: broadcast-distance is now messages-to and countdown-to");
            if (update.changed())
                getLogger().info("config.yml: added new settings " + String.join(", ", update.added()));
        } catch (YAMLException e) {
            // reported when the config is read
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not update config.yml", e);
        }
    }

    /**
     * Moves the files of CataMines 2 that nothing reads anymore (config.yml, default_properties.yml, languages/) to
     * {@code v2-backup/}, so the new config.yml starts clean. The mine files are converted on their own.
     */
    private void moveV2Files() throws IOException {
        Path folder = getDataFolder().toPath();
        Path backup = folder.resolve("v2-backup");
        Files.createDirectories(backup);
        for (String name : List.of("config.yml", "default_properties.yml", "languages")) {
            Path from = folder.resolve(name);
            if (Files.exists(from))
                Files.move(from, backup.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
        getLogger().info("Moved the config and language files of CataMines 2 to v2-backup/. Set the prefix, texts and "
                + "language again in the new config.yml and lang/ files.");
    }

    /**
     * Betas before 3.0.0 kept the mine states in {@code data/<mine>.yml} and stats.yml, pity.yml, variables.yml in the
     * top folder. Moves them to where they are now ({@code data/mines/}, {@code data/}), once.
     */
    private void moveOldDataFiles() {
        Path folder = getDataFolder().toPath();
        Path data = folder.resolve("data");
        Path states = data.resolve("mines");
        List<String> managed = List.of("stats.yml", "pity.yml", "variables.yml");
        int moved = 0;
        try {
            if (Files.isDirectory(data) && !Files.exists(states)) {
                Files.createDirectories(states);
                try (Stream<Path> files = Files.list(data)) {
                    for (Path file : files.toList()) {
                        String name = file.getFileName().toString();
                        if (Files.isRegularFile(file) && name.endsWith(".yml") && !managed.contains(name)) {
                            Files.move(file, states.resolve(name));
                            moved++;
                        }
                    }
                }
            }
            for (String name : managed) {
                Path old = folder.resolve(name);
                if (Files.isRegularFile(old) && !Files.exists(data.resolve(name))) {
                    Files.createDirectories(data);
                    Files.move(old, data.resolve(name));
                    moved++;
                }
            }
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not move the data files of an older version to data/", e);
        }
        if (moved > 0)
            getLogger().info("Moved " + moved + " data files of an older version to data/ (stats, pity, variables, "
                    + "mine states).");
    }

    /**
     * (Re)reads {@code mine-defaults} from {@code config.yml}. On problems the previous defaults stay in use.
     *
     * @return the problems, empty if it was read fine
     */
    public List<String> loadMineDefaults() {
        File file = new File(getDataFolder(), "config.yml");
        MineDefaults defaults;
        try {
            String yaml = file.exists() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : "";
            resetter.setMsPerTick(getConfig().getInt("reset-ms-per-tick", 10));
            defaults = MineReader.readDefaults(yaml);
        } catch (MineFormatException e) {
            getLogger().warning(e.getMessage());
            return e.getProblems().stream().map(p -> "config.yml: " + p).toList();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not read config.yml", e);
            return List.of("config.yml: can't read file: " + e.getMessage());
        }
        // Hologram defaults and presets: holograms.yml
        File holograms = new File(getDataFolder(), "holograms.yml");
        try {
            if (!holograms.exists())
                saveResource("holograms.yml", false);
            defaults = MineReader.readHolograms(Files.readString(holograms.toPath(), StandardCharsets.UTF_8),
                    defaults);
            resetter.setDefaults(defaults);
            return List.of();
        } catch (MineFormatException e) {
            // The rest of the defaults still apply; holograms keep their previous looks
            getLogger().warning(e.getMessage());
            resetter.setDefaults(defaults.withHolograms(resetter.defaults().hologram(),
                    resetter.defaults().hologramPresets()));
            return e.getProblems().stream().map(p -> "holograms.yml: " + p).toList();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not read holograms.yml", e);
            resetter.setDefaults(defaults.withHolograms(resetter.defaults().hologram(),
                    resetter.defaults().hologramPresets()));
            return List.of("holograms.yml: can't read file: " + e.getMessage());
        }
    }

    /** Puts the glow on every mine again, after {@code /cm reload}. */
    public void refreshAllGlow() {
        if (glowingBlocks == null)
            return;
        glowingBlocks.clear();
        mineRegistry.all().forEach(this::refreshGlow);
    }

    /** Puts the glow on the mine's blocks with {@code glow} again (after a reset or a change). */
    public void refreshGlow(Mine mine) {
        if (glowingBlocks == null)
            return;
        try {
            glowingBlocks.refresh(mine, resetter.compile(mine));
        } catch (CompiledMine.CompileException e) {
            glowingBlocks.remove(mine.name());
        }
    }

    public @Nullable GlowingBlocks getGlowingBlocks() {
        return glowingBlocks;
    }

    public BlockHealth getBlockHealth() {
        return blockHealth;
    }

    public MineMobs getMineMobs() {
        return mineMobs;
    }

    public ItemLibrary getItemLibrary() {
        return itemLibrary;
    }

    /** Blocks mined per player. */
    public MiningStats getStats() {
        return stats;
    }

    public MineOrders getMineOrders() {
        return mineOrders;
    }

    /** Tries without a drop, for drops with pity. */
    public PityCounters getPity() {
        return pity;
    }

    /** Glows, beams and names of dropped items. */
    public DropEffects getDropEffects() {
        return dropEffects;
    }

    /** The named drop lists of drop-tables.yml. */
    public DropTables getDropTables() {
        return dropTables;
    }

    /** The named rules of rules.yml. */
    public RuleLibrary getRuleLibrary() {
        return ruleLibrary;
    }

    public RuleTasks getRuleTasks() {
        return ruleTasks;
    }

    /** The WorldGuard regions of mines, or null without WorldGuard. */
    public @Nullable MineRegions getMineRegions() {
        return mineRegions;
    }

    public Holograms getHolograms() {
        return holograms;
    }

    public MineResetter getResetter() {
        return resetter;
    }

    public ResetScheduler getResetScheduler() {
        return resetScheduler;
    }
}
