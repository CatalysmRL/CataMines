package me.catalysmrl.catamines;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.gui.MenuListener;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.model.yaml.MineFormatException;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.reset.MineListener;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.reset.ResetScheduler;
import me.catalysmrl.catamines.rules.BuiltInComponents;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.utils.ConfigFiles;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.utils.placeholders.CataMinePlaceHolders;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.AdvancedPie;
import org.bstats.charts.SimplePie;
import org.bstats.charts.SingleLineChart;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public final class CataMines extends JavaPlugin {

    private static CataMines INSTANCE;

    public static CataMines getInstance() {
        return INSTANCE;
    }

    private final RuleRegistry ruleRegistry = new RuleRegistry();
    private MineRegistry mineRegistry;
    private ItemLibrary itemLibrary;
    private me.catalysmrl.catamines.reset.BlockHealth blockHealth;
    private me.catalysmrl.catamines.reset.Regenerator regenerator;
    private me.catalysmrl.catamines.reset.GlowingBlocks glowingBlocks;
    private me.catalysmrl.catamines.rules.RuleLibrary ruleLibrary;
    private me.catalysmrl.catamines.items.DropTables dropTables;
    private me.catalysmrl.catamines.items.DropEffects dropEffects;
    private me.catalysmrl.catamines.runtime.PityCounters pity;
    private me.catalysmrl.catamines.runtime.MiningStats stats;
    private final me.catalysmrl.catamines.rules.RuleTasks ruleTasks = new me.catalysmrl.catamines.rules.RuleTasks(this);
    private MineResetter resetter;
    private me.catalysmrl.catamines.runtime.Variables variables;
    private me.catalysmrl.catamines.hologram.Holograms holograms;
    private Metrics metrics;
    private ResetScheduler resetScheduler;
    private @org.jetbrains.annotations.Nullable me.catalysmrl.catamines.worldguard.MineRegions mineRegions;
    private CataCommand cataCommand;
    private me.catalysmrl.catamines.utils.UpdateChecker updateChecker;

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
        if (!new File(getDataFolder(), me.catalysmrl.catamines.items.DropTables.FILE).exists())
            saveResource(me.catalysmrl.catamines.items.DropTables.FILE, false);
        dropTables = new me.catalysmrl.catamines.items.DropTables(
                getDataFolder().toPath().resolve(me.catalysmrl.catamines.items.DropTables.FILE), getLogger());
        dropTables.load();
        moveOldDataFiles();
        mineRegistry = new MineRegistry(getDataFolder().toPath().resolve("mines"),
                getDataFolder().toPath().resolve("data").resolve("mines"), getLogger());
        mineRegistry.setV2Items(itemLibrary::importV2);
        mineRegistry.setV2Worlds(key -> {
            org.bukkit.NamespacedKey parsed = org.bukkit.NamespacedKey.fromString(key);
            org.bukkit.World world = parsed == null ? null : org.bukkit.Bukkit.getWorld(parsed);
            return world == null ? null : world.getName();
        });
        try {
            MineRegistry.LoadResult result = mineRegistry.loadAll();
            getLogger().info("Loaded " + result.loaded() + " mines"
                    + (result.failed().isEmpty() ? "" : ", " + result.failed().size() + " failed (see above)"));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not load mines", e);
        }

        variables = new me.catalysmrl.catamines.runtime.Variables(getDataFolder().toPath().resolve("data").resolve("variables.yml"));
        try {
            variables.load();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not load variables.yml", e);
        }
        mineRegistry.setVariables(variables);
        stats = new me.catalysmrl.catamines.runtime.MiningStats(getDataFolder().toPath().resolve("data").resolve("stats.yml"));
        try {
            stats.load();
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load stats.yml", e);
        }
        mineRegistry.addListener(new MineRegistry.ChangeListener() {
            @Override
            public void renamed(me.catalysmrl.catamines.runtime.Mine mine,
                    me.catalysmrl.catamines.model.MineDefinition before) {
                stats.renameMine(before.name(), mine.name());
            }
        });
        pity = new me.catalysmrl.catamines.runtime.PityCounters(getDataFolder().toPath().resolve("data").resolve("pity.yml"));
        try {
            pity.load();
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load pity.yml", e);
        }
        // Rules change variables often (every block): save them every minute instead
        getServer().getScheduler().runTaskTimerAsynchronously(this, this::saveVariables, 1200, 1200);

        BuiltInComponents.register(ruleRegistry);
        if (!new File(getDataFolder(), "rules.yml").exists())
            saveResource("rules.yml", false);
        ruleLibrary = new me.catalysmrl.catamines.rules.RuleLibrary(getDataFolder().toPath().resolve("rules.yml"),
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
        me.catalysmrl.catamines.items.ItemHooks.refreshBlockIds();
        // ItemsAdder, Oraxen and Nexo load their items later: mines using them get another try then
        me.catalysmrl.catamines.items.ItemHooks.whenItemsLoad(this, () -> {
            me.catalysmrl.catamines.items.ItemHooks.refreshBlockIds();
            resetter.clearCache();
            resetter.warmUp(mineRegistry.all());
        });
        if (CompatibilityProvider.isWorldGuardEnabled()) {
            mineRegions = new me.catalysmrl.catamines.worldguard.MineRegions(this);
            mineRegistry.addListener(mineRegions);
        }
        resetScheduler = new ResetScheduler(this, mineRegistry, resetter);
        resetScheduler.start();
        holograms = new me.catalysmrl.catamines.hologram.Holograms(this, mineRegistry, resetter);
        holograms.start();
        getServer().getPluginManager().registerEvents(holograms, this);
        // The API for other plugins (CataMinesApi.get())
        mineRegistry.addListener(new me.catalysmrl.catamines.apiimpl.ApiEvents(this));
        me.catalysmrl.catamines.apiimpl.Api api = new me.catalysmrl.catamines.apiimpl.Api(this);
        getServer().getServicesManager().register(me.catalysmrl.catamines.api.CataMinesApi.class, api, this,
                org.bukkit.plugin.ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(api, this); // removes what plugins added when they stop
        // Holograms and open menus show the new second on the tick it changes, like the boss bar
        resetScheduler.onSecondsChanged(mines -> {
            holograms.update(mines);
            MenuListener.refreshLive();
        });
        dropEffects = new me.catalysmrl.catamines.items.DropEffects(this);
        dropEffects.start();
        blockHealth = new me.catalysmrl.catamines.reset.BlockHealth(this);
        glowingBlocks = new me.catalysmrl.catamines.reset.GlowingBlocks(this);
        getServer().getPluginManager().registerEvents(glowingBlocks, this);
        mineRegistry.addListener(new MineRegistry.ChangeListener() {
            @Override
            public void changed(me.catalysmrl.catamines.runtime.Mine mine,
                    me.catalysmrl.catamines.model.MineDefinition before) {
                refreshGlow(mine);
            }

            @Override
            public void renamed(me.catalysmrl.catamines.runtime.Mine mine,
                    me.catalysmrl.catamines.model.MineDefinition before) {
                glowingBlocks.remove(before.name());
                refreshGlow(mine);
            }

            @Override
            public void deleted(me.catalysmrl.catamines.model.MineDefinition definition) {
                glowingBlocks.remove(definition.name());
            }
        });
        // Once the worlds are there
        getServer().getScheduler().runTask(this, () -> mineRegistry.all().forEach(this::refreshGlow));
        regenerator = new me.catalysmrl.catamines.reset.Regenerator(this, mineRegistry);
        getServer().getPluginManager().registerEvents(regenerator, this);
        getServer().getPluginManager().registerEvents(new MineListener(this, mineRegistry, resetter, blockHealth,
                regenerator), this);
        getServer().getPluginManager().registerEvents(
                new me.catalysmrl.catamines.reset.PresenceListener(mineRegistry, resetter), this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);

        if (CompatibilityProvider.isSkriptEnabled()) {
            boolean on;
            try {
                on = me.catalysmrl.catamines.skript.SkriptHook.enable(this);
            } catch (LinkageError e) {
                getLogger().warning("Skript support is off: this Skript version isn't supported: " + e);
                on = false;
            }
            if (!on)
                CompatibilityProvider.skriptFailed();
        }

        cataCommand = new CataCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> cataCommand.register(event.registrar()));

        if (CompatibilityProvider.isPapiEnabled())
            new CataMinePlaceHolders(this).register();

        setupMetrics();
        updateChecker = new me.catalysmrl.catamines.utils.UpdateChecker(this);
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
        me.catalysmrl.catamines.rules.WorldComponents.restoreBlocks();
        me.catalysmrl.catamines.rules.Freezing.stop();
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
                () -> me.catalysmrl.catamines.runtime.FeatureUsage.countRange(mineRegistry.all().size())));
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
                () -> getConfig().getString("language", "en").toLowerCase(java.util.Locale.ROOT)));
    }

    /** Each feature the mines use, once (bStats adds them up over all servers). */
    private Map<String, Integer> usedFeatures() {
        List<me.catalysmrl.catamines.model.MineDefinition> definitions = mineRegistry.all().stream()
                .map(me.catalysmrl.catamines.runtime.Mine::definition).toList();
        Map<String, Integer> used = new HashMap<>();
        for (String feature : me.catalysmrl.catamines.runtime.FeatureUsage.of(definitions))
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

    public me.catalysmrl.catamines.utils.@org.jetbrains.annotations.Nullable UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public MineRegistry getMineRegistry() {
        return mineRegistry;
    }

    /** Variables set by rules. */
    public me.catalysmrl.catamines.runtime.Variables getVariables() {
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
    }

    /** Register custom actions, targeters and conditions here (in your plugin's onEnable). */
    public RuleRegistry getRuleRegistry() {
        return ruleRegistry;
    }

    /**
     * (Re)reads {@code mine-defaults} from {@code config.yml}. On problems the previous defaults stay in use.
     *
     * @return the problems, empty if it was read fine
     */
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
        try (java.io.InputStream in = getResource("config.yml")) {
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
            ConfigFiles.Update update = ConfigFiles.addMissing(bundled, renamed, java.util.Set.of("worldguard.flags"));
            if (!update.changed() && renamed.equals(own))
                return;
            Files.copy(file.toPath(), new File(getDataFolder(), "config.yml.old").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file.toPath(), update.yaml(), StandardCharsets.UTF_8);
            if (!renamed.equals(own))
                getLogger().info("config.yml: broadcast-distance is now messages-to and countdown-to");
            if (update.changed())
                getLogger().info("config.yml: added new settings " + String.join(", ", update.added()));
        } catch (org.yaml.snakeyaml.error.YAMLException e) {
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
        java.nio.file.Path folder = getDataFolder().toPath();
        java.nio.file.Path backup = folder.resolve("v2-backup");
        Files.createDirectories(backup);
        for (String name : List.of("config.yml", "default_properties.yml", "languages")) {
            java.nio.file.Path from = folder.resolve(name);
            if (Files.exists(from))
                Files.move(from, backup.resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        getLogger().info("Moved the config and language files of CataMines 2 to v2-backup/. Set the prefix, texts and "
                + "language again in the new config.yml and lang/ files.");
    }

    /**
     * Betas before 3.0.0 kept the mine states in {@code data/<mine>.yml} and stats.yml, pity.yml, variables.yml in the
     * top folder. Moves them to where they are now ({@code data/mines/}, {@code data/}), once.
     */
    private void moveOldDataFiles() {
        java.nio.file.Path folder = getDataFolder().toPath();
        java.nio.file.Path data = folder.resolve("data");
        java.nio.file.Path states = data.resolve("mines");
        List<String> managed = List.of("stats.yml", "pity.yml", "variables.yml");
        int moved = 0;
        try {
            if (Files.isDirectory(data) && !Files.exists(states)) {
                Files.createDirectories(states);
                try (java.util.stream.Stream<java.nio.file.Path> files = Files.list(data)) {
                    for (java.nio.file.Path file : files.toList()) {
                        String name = file.getFileName().toString();
                        if (Files.isRegularFile(file) && name.endsWith(".yml") && !managed.contains(name)) {
                            Files.move(file, states.resolve(name));
                            moved++;
                        }
                    }
                }
            }
            for (String name : managed) {
                java.nio.file.Path old = folder.resolve(name);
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

    public List<String> loadMineDefaults() {
        File file = new File(getDataFolder(), "config.yml");
        me.catalysmrl.catamines.model.MineDefaults defaults;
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

    /** Puts the glow on the mine's blocks with {@code glow} again (after a reset or a change). */
    /** Puts the glow on every mine again, after {@code /cm reload}. */
    public void refreshAllGlow() {
        if (glowingBlocks == null)
            return;
        glowingBlocks.clear();
        mineRegistry.all().forEach(this::refreshGlow);
    }

    public void refreshGlow(me.catalysmrl.catamines.runtime.Mine mine) {
        if (glowingBlocks == null)
            return;
        try {
            glowingBlocks.refresh(mine, resetter.compile(mine));
        } catch (me.catalysmrl.catamines.worldedit.CompiledMine.CompileException e) {
            glowingBlocks.remove(mine.name());
        }
    }

    public @org.jetbrains.annotations.Nullable me.catalysmrl.catamines.reset.GlowingBlocks getGlowingBlocks() {
        return glowingBlocks;
    }

    public me.catalysmrl.catamines.reset.BlockHealth getBlockHealth() {
        return blockHealth;
    }

    public ItemLibrary getItemLibrary() {
        return itemLibrary;
    }

    /** Blocks mined per player. */
    public me.catalysmrl.catamines.runtime.MiningStats getStats() {
        return stats;
    }

    /** Tries without a drop, for drops with pity. */
    public me.catalysmrl.catamines.runtime.PityCounters getPity() {
        return pity;
    }

    /** Glows, beams and names of dropped items. */
    public me.catalysmrl.catamines.items.DropEffects getDropEffects() {
        return dropEffects;
    }

    /** The named drop lists of drop-tables.yml. */
    public me.catalysmrl.catamines.items.DropTables getDropTables() {
        return dropTables;
    }

    /** The named rules of rules.yml. */
    public me.catalysmrl.catamines.rules.RuleLibrary getRuleLibrary() {
        return ruleLibrary;
    }

    public me.catalysmrl.catamines.rules.RuleTasks getRuleTasks() {
        return ruleTasks;
    }

    /** The WorldGuard regions of mines, or null without WorldGuard. */
    public @org.jetbrains.annotations.Nullable me.catalysmrl.catamines.worldguard.MineRegions getMineRegions() {
        return mineRegions;
    }

    public me.catalysmrl.catamines.hologram.Holograms getHolograms() {
        return holograms;
    }

    public MineResetter getResetter() {
        return resetter;
    }

    public ResetScheduler getResetScheduler() {
        return resetScheduler;
    }

    public CataCommand getCataCommand() {
        return cataCommand;
    }
}
