package me.catalysmrl.catamines;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.reset.MineListener;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.reset.ResetScheduler;
import me.catalysmrl.catamines.rules.BuiltInComponents;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.utils.message.LocaleBootstrap;
import me.catalysmrl.catamines.utils.placeholders.CataMinePlaceHolders;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bstats.charts.SingleLineChart;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public final class CataMines extends JavaPlugin {

    private static CataMines INSTANCE;

    public static CataMines getInstance() {
        return INSTANCE;
    }

    private final RuleRegistry ruleRegistry = new RuleRegistry();
    private MineRegistry mineRegistry;
    private ItemLibrary itemLibrary;
    private MineResetter resetter;
    private ResetScheduler resetScheduler;
    private CataCommand cataCommand;

    @Override
    public void onLoad() {
        INSTANCE = this;
        saveDefaultConfig();
    }

    @Override
    public void onEnable() {
        CompatibilityProvider.checkCompatibility();
        new LocaleBootstrap(this).init();

        mineRegistry = new MineRegistry(getDataFolder().toPath().resolve("mines"),
                getDataFolder().toPath().resolve("data"), getLogger());
        try {
            MineRegistry.LoadResult result = mineRegistry.loadAll();
            getLogger().info("Loaded " + result.loaded() + " mines"
                    + (result.failed().isEmpty() ? "" : ", " + result.failed().size() + " failed (see above)"));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not load mines", e);
        }

        itemLibrary = new ItemLibrary(new File(getDataFolder(), "items.yml"), getLogger());
        itemLibrary.load();
        BuiltInComponents.register(ruleRegistry);
        resetter = new MineResetter(this, mineRegistry, new File(getDataFolder(), "schematics"),
                CompatibilityProvider.isFaweEnabled(), ruleRegistry);
        // One tick later, when all worlds are loaded and other plugins had a chance to register rule components:
        // prepare every mine so the first reset doesn't lag
        getServer().getScheduler().runTask(this, () -> resetter.warmUp(mineRegistry.all()));
        resetScheduler = new ResetScheduler(this, mineRegistry, resetter);
        resetScheduler.start();
        getServer().getPluginManager().registerEvents(new MineListener(this, mineRegistry, resetter), this);

        cataCommand = new CataCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> cataCommand.register(event.registrar()));

        if (CompatibilityProvider.isPapiEnabled())
            new CataMinePlaceHolders(this).register();

        setupMetrics();
    }

    @Override
    public void onDisable() {
        if (resetScheduler != null)
            resetScheduler.stop();
        if (mineRegistry != null)
            mineRegistry.saveAllStates();
        INSTANCE = null;
    }

    private void setupMetrics() {
        Metrics metrics = new Metrics(this, 12889);
        metrics.addCustomChart(new SimplePie("we_implementation",
                () -> CompatibilityProvider.isFaweEnabled() ? "FastAsyncWorldEdit" : "WorldEdit"));
        metrics.addCustomChart(new SingleLineChart("mines", () -> mineRegistry.all().size()));
    }

    public MineRegistry getMineRegistry() {
        return mineRegistry;
    }

    /** Register custom actions, targeters and conditions here (in your plugin's onEnable). */
    public RuleRegistry getRuleRegistry() {
        return ruleRegistry;
    }

    public ItemLibrary getItemLibrary() {
        return itemLibrary;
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
