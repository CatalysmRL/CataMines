package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class V2MigratorTest {

    /** As CataMines 2.5 saved it. */
    static final String V2 = """
            Mine:
              ==: de.c4t4lysm.catamines.utils.mine.mines.CuboidCataMine
              name: Gold Mine
              region:
                type: CUBOID
                world: world
                p1:
                  ==: org.bukkit.Location
                  world: world
                  x: 20.0
                  y: 60.0
                  z: -5.0
                  pitch: 0.0
                  yaw: 0.0
                p2:
                  ==: org.bukkit.Location
                  world: world
                  x: 10.0
                  y: 70.0
                  z: 5.0
                  pitch: 0.0
                  yaw: 0.0
              composition:
              - block: minecraft:stone
                chance: 70.0
                addLootTable: false
                lootTable: []
              - block: minecraft:gold_ore
                chance: 30.0
                addLootTable: false
                lootTable:
                - item:
                    ==: org.bukkit.inventory.ItemStack
                    v: 3465
                    type: GOLD_INGOT
                    amount: 2
                  chance: 50.0
                  fortune: true
              - block: minecraft:dirt
                chance: 0.0
                addLootTable: false
                lootTable: []
              resetMode: TIME_PERCENTAGE
              resetDelay: 300
              countdown: 120
              resetPercentage: 20.0
              replaceMode: true
              teleportPlayers: true
              teleportPlayersToResetLocation: true
              isStopped: false
              warn:
                warnHotbar: true
                warnHotbarMessage: '&a%seconds%'
                enableWarn: true
                warnGlobal: false
                warnMessage: '%cm% &b%mine% &7resets in %seconds% %time%!/nGet out!'
                resetMessage: default
                warnSeconds:
                - 5
                - 60
                - 20
                warnDistance: 10
              minEfficiencyLvl: 3
              teleportLocation:
                ==: org.bukkit.Location
                world: world
                x: 0.0
                y: 64.0
                z: 0.0
                pitch: 0.0
                yaw: 0.0
              teleportResetLocation:
                ==: org.bukkit.Location
                world: world
                x: 15.5
                y: 71.0
                z: 0.5
                pitch: 10.0
                yaw: 90.0
            """;

    @Test
    void recognizesV2Files() {
        assertTrue(V2Migrator.isV2(V2));
        assertFalse(V2Migrator.isV2("format-version: 1\nregions: {}"));
        assertFalse(V2Migrator.isV2("not: [valid"));
    }

    @Test
    void convertsAMine() throws MineFormatException {
        V2Migrator.Result result = V2Migrator.migrate(V2, "gold", V2Migrator::plainItem);
        MineDefinition mine = result.definition();
        assertEquals("gold", mine.name());
        assertEquals("Gold Mine", mine.displayName());

        RegionDefinition.Cuboid region = (RegionDefinition.Cuboid) mine.regions().get("main");
        assertEquals("world", region.world());
        assertEquals(new RegionDefinition.Vec3(10, 60, -5), region.min());
        assertEquals(new RegionDefinition.Vec3(20, 70, 5), region.max());

        Step step = mine.variants().get("main").steps().getFirst();
        assertEquals(Step.Refill.AIR, step.refill());
        List<BlockEntry> blocks = ((Step.Blocks) step.content()).entries();
        assertEquals(2, blocks.size(), "dirt with chance 0 is left out");
        assertEquals("stone", blocks.get(0).block());
        assertEquals(70, blocks.get(0).weight());
        assertEquals(Drops.NONE, blocks.get(0).drops(), "an empty loot table keeps the vanilla drops");
        Drops gold = blocks.get(1).drops();
        assertTrue(gold.replace());
        assertEquals(new Drops.Item("gold_ingot", 2, 2, 50, true, List.of()), gold.items().getFirst());

        assertEquals(Duration.ofMinutes(5), mine.reset().timer());
        assertEquals(BlocksLeft.percent(20), mine.reset().remaining());

        MineSettings settings = mine.settings();
        assertEquals(MineSettings.ResetTeleport.LOCATION, settings.resetTeleport());
        assertEquals(new MineSettings.Position("world", 15.5, 71, 0.5, 90, 10), settings.resetTeleportLocation());
        assertEquals(true, settings.warnings());
        assertEquals(true, settings.resetMessage());
        assertEquals(MineSettings.Countdown.ACTIONBAR, settings.countdown());
        assertEquals("@playersNearMine{d=10}", settings.messagesTo());
        assertEquals("@playersNearMine{d=10}", settings.countdownTo());
        assertEquals(List.of(Duration.ofSeconds(60), Duration.ofSeconds(20), Duration.ofSeconds(5)),
                settings.warningTimes());
        assertEquals("<prefix> &b<mine> &7resets in <time-long>!<newline>Get out!", settings.warningText());
        assertNull(settings.resetText(), "default = the language file's text");
        assertNull(settings.countdownText());
        assertEquals(List.of("enchant{e=efficiency, min=3}"), settings.breakRequires());

        assertTrue(result.notes().stream().anyMatch(n -> n.contains("dirt")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("teleport location")));
    }

    @Test
    void theResultIsAValidMineFile() throws MineFormatException {
        MineDefinition mine = V2Migrator.migrate(V2, "gold", V2Migrator::plainItem).definition();
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "gold"));
    }

    @Test
    void resetModes() throws MineFormatException {
        MineDefinition time = V2Migrator.migrate(V2.replace("TIME_PERCENTAGE", "TIME"), "a",
                V2Migrator::plainItem).definition();
        assertEquals(Duration.ofMinutes(5), time.reset().timer());
        assertNull(time.reset().remaining());

        MineDefinition percent = V2Migrator.migrate(V2.replace("TIME_PERCENTAGE", "PERCENTAGE"), "a",
                V2Migrator::plainItem).definition();
        assertNull(percent.reset().timer());
        assertEquals(BlocksLeft.percent(20), percent.reset().remaining());

        V2Migrator.Result stopped = V2Migrator.migrate(V2.replace("isStopped: false", "isStopped: true"), "a",
                V2Migrator::plainItem);
        assertNull(stopped.definition().reset().timer());
        assertNull(stopped.definition().reset().remaining());
        assertTrue(stopped.notes().stream().anyMatch(n -> n.contains("stopped")));
    }

    @Test
    void itemsThatCantBeConvertedAreLeftOut() throws MineFormatException {
        V2Migrator.Result result = V2Migrator.migrate(V2, "gold", (stack, itemName) -> {
            throw new IllegalArgumentException("unknown item");
        });
        Step step = result.definition().variants().get("main").steps().getFirst();
        Drops gold = ((Step.Blocks) step.content()).entries().get(1).drops();
        assertTrue(gold.items().isEmpty());
        assertTrue(gold.replace(), "CataMines 2 still replaced the vanilla drops");
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("unknown item")));
    }

    @Test
    void itemsGetANameForTheLibrary() throws MineFormatException {
        List<String> names = new ArrayList<>();
        V2Migrator.Result result = V2Migrator.migrate(V2, "Gold Mine", (stack, name) -> {
            names.add(name);
            return new V2Migrator.Item("@" + name, 2);
        });
        assertEquals(List.of("gold_mine_gold_ore_1"), names);
        Step step = result.definition().variants().get("main").steps().getFirst();
        Drops gold = ((Step.Blocks) step.content()).entries().get(1).drops();
        assertEquals("@gold_mine_gold_ore_1", gold.items().getFirst().item());
    }

    @Test
    void sameTypeTwiceIsToldApartByStates() throws MineFormatException {
        String twice = V2.replace("block: minecraft:dirt\n    chance: 0.0", "block: minecraft:stone[foo=bar]\n    chance: 5.0");
        Step step = V2Migrator.migrate(twice, "a", V2Migrator::plainItem).definition().variants().get("main")
                .steps().getFirst();
        List<BlockEntry> blocks = ((Step.Blocks) step.content()).entries();
        assertEquals(BlockEntry.MatchBy.STATES, blocks.get(0).matchBy());
        assertEquals(BlockEntry.MatchBy.TYPE, blocks.get(1).matchBy(), "gold_ore is there once");
        assertEquals(BlockEntry.MatchBy.STATES, blocks.get(2).matchBy());
    }

    @Test
    void readsAndWritesMatchBy() throws MineFormatException {
        MineDefinition mine = V2Migrator.migrate(V2, "gold", V2Migrator::plainItem).definition();
        Step step = mine.variants().get("main").steps().getFirst();
        Step.Blocks blocks = (Step.Blocks) step.content();
        List<BlockEntry> changed = List.of(blocks.entries().get(0).withMatchBy(BlockEntry.MatchBy.NBT),
                blocks.entries().get(1));
        MineDefinition edited = mine.withVariant("main", mine.variants().get("main")
                .withStep(0, step.withContent(new Step.Blocks(changed))));
        String yaml = MineWriter.write(edited);
        assertTrue(yaml.contains("match-by: nbt"));
        assertEquals(1, yaml.split("match-by", -1).length - 1, "type is the default and isn't written");
        assertEquals(edited, MineReader.read(yaml, "gold"));

        MineFormatException e = assertThrows(MineFormatException.class,
                () -> MineReader.read(yaml.replace("match-by: nbt", "match-by: exact"), "gold"));
        assertTrue(e.getProblems().getFirst().contains("isn't one of type, states, nbt"), e.getProblems().toString());
    }

    @Test
    void aMineWithoutRegionCantBeConverted() {
        String noRegion = "Mine:\n  name: x\n  composition: []\n";
        MineFormatException e = assertThrows(MineFormatException.class,
                () -> V2Migrator.migrate(noRegion, "x", V2Migrator::plainItem));
        assertTrue(e.getProblems().getFirst().contains("no region"));
    }

    @Test
    void texts() {
        assertNull(V2Migrator.text("default", 0));
        assertEquals("<time> left in <mine>", V2Migrator.text("%formattedseconds% left in %mine%", 0));
        assertEquals("<mine.remaining-percent>% left, resets at 25%",
                V2Migrator.text("%remainingblocksper%% left, resets at %resetpercentage%%", 25));
    }

    @Test
    void theRegistryConvertsOldFilesOnLoad(@TempDir Path dir) throws Exception {
        Path mines = dir.resolve("mines");
        Files.createDirectories(mines);
        Files.writeString(mines.resolve("Gold Mine.yml"), V2);
        MineRegistry registry = new MineRegistry(mines, dir.resolve("data"), Logger.getAnonymousLogger());

        MineRegistry.LoadResult result = registry.loadAll();
        assertEquals(1, result.loaded(), () -> result.failed().toString());
        assertTrue(registry.contains("Gold_Mine"));
        assertFalse(Files.exists(mines.resolve("Gold Mine.yml")));
        assertTrue(Files.readString(mines.resolve("Gold_Mine.yml")).contains("format-version"));
        assertEquals(V2, Files.readString(mines.resolve("v2-backup").resolve("Gold Mine.yml")));

        // Loading again finds the converted file
        assertEquals(1, registry.loadAll().loaded());
    }

    private static String v26(String region) {
        return """
                Mine:
                  ==: de.c4t4lysm.catamines.utils.mine.mines.CuboidCataMine
                  name: shaped
                  region:
                """ + region.indent(4) + """
                  composition:
                  - block: minecraft:stone
                    chance: 100.0
                    addLootTable: false
                    lootTable: []
                  resetMode: PERCENTAGE
                  resetDelay: 0
                  resetPercentage: 10.0
                  replaceMode: false
                  teleportPlayers: true
                  teleportPlayersToResetLocation: true
                  isStopped: false
                  teleportResetLocation:
                    ==: org.bukkit.Location
                    world_key: minecraft:overworld
                    x: 5.5
                    y: 90.0
                    z: 7.5
                    pitch: 0.0
                    yaw: 0.0
                """;
    }

    private static RegionDefinition region26(String region) throws MineFormatException {
        MineDefinition mine = V2Migrator.migrate(v26(region), "shaped", V2Migrator::plainItem,
                key -> key.equals("minecraft:overworld") ? "Reveille" : null).definition();
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "shaped"));
        return mine.regions().get("main");
    }

    @Test
    void polygonsOf26() throws MineFormatException {
        RegionDefinition.Poly2d poly = (RegionDefinition.Poly2d) region26("""
                type: POLYGONAL2D
                world: Reveille
                minY: 29
                maxY: 87
                p0: 10,20
                p1: 11,21
                p2: 30,40
                p3: 10,20
                """);
        assertEquals("Reveille", poly.world());
        assertEquals(29, poly.minY());
        assertEquals(87, poly.maxY());
        assertEquals(List.of(new RegionDefinition.Vec2(10, 20), new RegionDefinition.Vec2(11, 21),
                new RegionDefinition.Vec2(30, 40)), poly.points(), "the closing point isn't kept twice");
    }

    @Test
    void otherShapesOf26() throws MineFormatException {
        assertEquals(new RegionDefinition.Cuboid("w", new RegionDefinition.Vec3(1, 2, 3),
                new RegionDefinition.Vec3(4, 5, 6)), region26("type: CUBOID\nworld: w\nminP: 4,2,6\nmaxP: 1,5,3\n"));
        assertEquals(new RegionDefinition.Cylinder("w", new RegionDefinition.Vec3(10, 5, -3),
                        new RegionDefinition.Radius2(4.5, 4.5), 5, 20),
                region26("type: CYLINDER\nworld: w\ncenter: 10.0,12.5,-3.0\nradius: 4.5,4.5\nminY: 5\nmaxY: 20\n"));
        assertEquals(new RegionDefinition.Ellipsoid("w", new RegionDefinition.Vec3(10, 64, -3),
                        new RegionDefinition.Radius3(5, 3, 5)),
                region26("type: ELLIPSOID\nworld: w\ncenter: 10.0,64.0,-3.0\nradius: 5.0,3.0,5.0\n"));
        RegionDefinition.Convex convex = (RegionDefinition.Convex) region26(
                "type: CONVEXPOLYHEDRAL\nworld: w\np0: 0,0,0\np1: 10,0,0\np2: 0,10,0\np3: 0,0,10\n");
        assertEquals(4, convex.points().size());
    }

    @Test
    void locationsWithAWorldKey() throws MineFormatException {
        MineSettings settings = V2Migrator.migrate(v26("type: CUBOID\nworld: w\nminP: 0,0,0\nmaxP: 1,1,1\n"),
                "shaped", V2Migrator::plainItem, key -> key.equals("minecraft:overworld") ? "Reveille" : null)
                .definition().settings();
        assertEquals(MineSettings.ResetTeleport.LOCATION, settings.resetTeleport());
        assertEquals("Reveille", settings.resetTeleportLocation().world());
    }

    @Test
    void warnGlobalSendsTheMessagesToEveryoneButKeepsTheCountdownNear() throws MineFormatException {
        MineSettings settings = V2Migrator.migrate(V2.replace("warnGlobal: false", "warnGlobal: true"), "gold",
                V2Migrator::plainItem).definition().settings();
        assertEquals("@server", settings.messagesTo());
        assertEquals("@playersNearMine{d=10}", settings.countdownTo());
    }
}
