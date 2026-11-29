package me.catalysmrl.catamines;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.listeners.BlockListeners;
import me.catalysmrl.catamines.managers.MineManager;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.utils.message.LocaleBootstrap;
import me.catalysmrl.catamines.utils.placeholders.CataMinePlaceHolders;
import me.catalysmrl.catamines.api.rewards.RewardManager;
import me.catalysmrl.catamines.api.rewards.parser.RewardParser;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bstats.charts.SingleLineChart;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class CataMines extends JavaPlugin {

    private static CataMines INSTANCE;

    public static CataMines getInstance() {
        return INSTANCE;
    }

    private MineManager mineManager;
    private CataCommand cataCommand;
    private RewardManager rewardManager;
    private RewardParser rewardParser;

    @Override
    public void onLoad() {
        INSTANCE = this;

        saveDefaultConfig();
    }

    @Override
    public void onEnable() {
        CompatibilityProvider.checkCompatibility();

        new LocaleBootstrap(this).init();

        mineManager = new MineManager(this);
        
        // Setup Reward Engine
        rewardManager = new RewardManager();
        rewardParser = new RewardParser(rewardManager);
        
        // Register default Handlers
        rewardManager.registerAction("actionbar", new me.catalysmrl.catamines.mine.rewards.actions.ActionBarAction());
        rewardManager.registerAction("command", new me.catalysmrl.catamines.mine.rewards.actions.CommandAction());
        rewardManager.registerAction("giveitem", new me.catalysmrl.catamines.mine.rewards.actions.GiveItemAction());
        
        rewardManager.registerTargeter("trigger", new me.catalysmrl.catamines.mine.rewards.targeters.TriggerTargeter());
        rewardManager.registerTargeter("playersinradius", new me.catalysmrl.catamines.mine.rewards.targeters.PlayersInRadiusTargeter());
        
        rewardManager.registerCondition("haspermission", new me.catalysmrl.catamines.mine.rewards.conditions.PermissionCondition());

        registerCommands();
        registerListeners();

        if (CompatibilityProvider.isPapiEnabled()) {
            new CataMinePlaceHolders(this).register();
        }

        setupMetrics();
    }

    @Override
    public void onDisable() {
        INSTANCE = null;

        // Properly disable MineManager
        mineManager.shutDown();
        mineManager = null;
    }

    private void setupMetrics() {
        final Metrics metrics = new Metrics(this, 12889);
        metrics.addCustomChart(new SimplePie("we_implementation",
                () -> CompatibilityProvider.isFaweEnabled() ? "FastAsyncWorldEdit" : "WorldEdit"));

        metrics.addCustomChart(new SingleLineChart("mines", () -> mineManager.getMines().size()));
    }

    private void registerCommands() {
        cataCommand = new CataCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> cataCommand.register(event.registrar()));
    }

    private void registerListeners() {
        getLogger().info("Registering listeners");
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new BlockListeners(mineManager), this);
        pm.registerEvents(new me.catalysmrl.catamines.mine.rewards.listeners.RewardListener(this), this);
    }

    public MineManager getMineManager() {
        return mineManager;
    }

    public CataCommand getCataCommand() {
        return cataCommand;
    }

    public RewardManager getRewardManager() {
        return rewardManager;
    }

    public RewardParser getRewardParser() {
        return rewardParser;
    }
}
