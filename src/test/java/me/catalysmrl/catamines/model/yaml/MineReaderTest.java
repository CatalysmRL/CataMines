package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.Xp;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MineReaderTest {

    static String resource(String name) throws IOException {
        try (InputStream in = MineReaderTest.class.getResourceAsStream("/mines/" + name)) {
            assertNotNull(in, "missing test resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static MineDefinition readExample() throws Exception {
        return MineReader.read(resource("Diamond_Mine.yml"), "Diamond_Mine");
    }

    /** Wraps a variants/regions snippet into a minimal valid mine. */
    static String mine(String body) {
        return """
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                """ + body;
    }

    static List<String> problems(String yaml) {
        MineFormatException e = assertThrows(MineFormatException.class, () -> MineReader.read(yaml, "test"));
        return e.getProblems();
    }

    static void assertProblem(List<String> problems, String expectedStart) {
        assertTrue(problems.stream().anyMatch(p -> p.startsWith(expectedStart)),
                () -> "expected a problem starting with '" + expectedStart + "', got " + problems);
    }

    @Test
    void readsSpecExample() throws Exception {
        MineDefinition mine = readExample();

        assertEquals("Diamond_Mine", mine.name());
        assertEquals("&bDiamond Mine", mine.displayName());
        assertEquals(List.of("cube", "center"), List.copyOf(mine.regions().keySet()));
        assertEquals(new RegionDefinition.Cuboid("world",
                new RegionDefinition.Vec3(109, 109, 109), new RegionDefinition.Vec3(111, 111, 111)),
                mine.regions().get("center"));
        assertEquals(RollMode.WEIGHTED, mine.variantsRoll());

        Variant normal = mine.variants().get("normal");
        assertEquals(90, normal.weight());
        assertEquals(RollMode.ALL, normal.stepsRoll());
        assertEquals(new Step.Blocks(List.of(new BlockEntry("glass", 100, Triggers.NONE))),
                normal.steps().getFirst().content());

        Variant jackpot = mine.variants().get("jackpot");
        assertEquals(10, jackpot.weight());
        // The YAML anchor *ores resolves to the same blocks as in "normal"
        assertEquals(normal.steps().getFirst().content(), jackpot.steps().get(0).content());

        Step center = jackpot.steps().get(1);
        assertEquals("center", center.region());
        BlockEntry diamondBlock = ((Step.Blocks) center.content()).entries().getFirst();
        assertEquals("diamond_block", diamondBlock.block());
        assertTrue(diamondBlock.drops().replace());
        assertEquals(3, diamondBlock.drops().items().size());
        assertTrue(diamondBlock.drops().items().getFirst().fortune());

        List<Triggers.Rule> rules = diamondBlock.triggers().get("break");
        assertEquals(2, rules.size());
        Triggers.Rule vip = rules.get(0);
        assertEquals(List.of("permission{p=mines.vip}"), vip.conditions());
        assertEquals(2, vip.actions().size());
        assertTrue(vip.isFinal());
        assertFalse(vip.shorthand());
        Triggers.Rule normalRule = rules.get(1);
        assertTrue(normalRule.shorthand());
        assertEquals(List.of("message{m=\"&bYou found a rare diamond block!\"} @trigger"), normalRule.actions());

        assertEquals(Duration.ofMinutes(10), mine.reset().timer());
        assertEquals(BlocksLeft.percent(25), mine.reset().remaining());
        assertTrue(mine.triggers().get("reset").isEmpty());
        assertEquals(1, mine.triggers().get("warning").size());
        assertEquals(true, mine.settings().warnings());
        // The old broadcast-distance: the same distance for both
        assertEquals("@playersNearMine{d=10}", mine.settings().messagesTo());
        assertEquals("@playersNearMine{d=10}", mine.settings().countdownTo());
    }

    @Test
    void appliesDefaults() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  only:
                    steps:
                      - fill: cube
                        pattern: "##ores"
                """), "Defaults");

        assertEquals("Defaults", mine.name());
        assertEquals("Defaults", mine.displayName());
        Variant only = mine.variants().get("only");
        assertEquals(Variant.DEFAULT_WEIGHT, only.weight());
        assertEquals(RollMode.ALL, only.stepsRoll());
        assertEquals(Step.DEFAULT_CHANCE, only.steps().getFirst().chance());
        assertEquals(new Step.Pattern("##ores"), only.steps().getFirst().content());
        assertNull(mine.reset().timer());
        assertTrue(mine.triggers().isEmpty());
        assertEquals(MineSettings.NONE, mine.settings());
    }

    @Test
    void readsAllRegionTypes() throws Exception {
        MineDefinition mine = MineReader.read("""
                format-version: 1
                regions:
                  a: { type: cuboid, world: w, min: [0, 0, 0], max: [1, 1, 1] }
                  b: { type: poly2d, world: w, points: [[0, 0], [5, 0], [5, 5]], min-y: 10, max-y: 20 }
                  c: { type: ellipsoid, world: w, center: [0, 64, 0], radius: [5, 3.5, 5] }
                  d: { type: cylinder, world: w, center: [0, 64, 0], radius: [4, 4], min-y: 60, max-y: 70 }
                  e: { type: convex, world: w, points: [[0, 0, 0], [5, 0, 0], [0, 5, 0], [0, 0, 5]] }
                  f: { type: schematic, world: w, file: dome.schem, origin: [0, 64, 0], rotate: 90 }
                variants:
                  v:
                    steps:
                      - { fill: a, pattern: stone }
                      - { fill: f }
                """, "test");

        assertInstanceOf(RegionDefinition.Cuboid.class, mine.regions().get("a"));
        assertEquals(3, ((RegionDefinition.Poly2d) mine.regions().get("b")).points().size());
        assertEquals(new RegionDefinition.Radius3(5, 3.5, 5), ((RegionDefinition.Ellipsoid) mine.regions().get("c")).radius());
        assertEquals(70, ((RegionDefinition.Cylinder) mine.regions().get("d")).maxY());
        assertEquals(4, ((RegionDefinition.Convex) mine.regions().get("e")).points().size());
        assertEquals(90, ((RegionDefinition.Schematic) mine.regions().get("f")).rotate());
        assertInstanceOf(Step.Schematic.class, mine.variants().get("v").steps().get(1).content());
    }

    @Test
    void schematicRegionsPasteOrServeAsShapes() throws Exception {
        MineDefinition mine = MineReader.read("""
                format-version: 1
                regions:
                  dome: { type: schematic, world: w, file: dome.schem, origin: [0, 64, 0] }
                variants:
                  v:
                    steps:
                      - { fill: dome }
                      - { fill: dome, blocks: [ { block: stone, weight: 1 } ], replace: air }
                      - { fill: dome, pattern: "##ores" }
                """, "test");
        List<Step> steps = mine.variants().get("v").steps();
        assertInstanceOf(Step.Schematic.class, steps.get(0).content()); // pastes it as it is
        assertInstanceOf(Step.Blocks.class, steps.get(1).content()); // fills its shape
        assertEquals(Step.Refill.AIR, steps.get(1).refill());
        assertEquals(new Step.Pattern("##ores"), steps.get(2).content());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void simplePercentPatternBecomesBlockList() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        pattern: "65%stone,35%diamond_ore"
                """), "test");

        assertEquals(new Step.Blocks(List.of(
                new BlockEntry("stone", 65, Triggers.NONE),
                new BlockEntry("diamond_ore", 35, Triggers.NONE))),
                mine.variants().get("v").steps().getFirst().content());
    }

    @Test
    void readsRollModesAndStepChance() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants-roll: cycle
                variants:
                  v:
                    steps-roll: each
                    steps:
                      - { fill: cube, pattern: stone, chance: 12.5 }
                """), "test");

        assertEquals(RollMode.CYCLE, mine.variantsRoll());
        assertEquals(RollMode.EACH, mine.variants().get("v").stepsRoll());
        assertEquals(12.5, mine.variants().get("v").steps().getFirst().chance());
    }

    @Test
    void reportsUnknownRegionWithPathAndAlternatives() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, pattern: stone }
                      - { fill: centre, pattern: stone }
                """));
        assertProblem(problems, "variants.v.steps[1].fill: unknown region 'centre' (regions: cube)");
    }

    @Test
    void reportsTyposInKeysAndTriggers() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    wieght: 5
                    steps:
                      - fill: cube
                        pattern: stone
                        on-brake: [ "message{m=hi}" ]
                """));
        assertProblem(problems, "variants.v.wieght: unknown key");
        assertProblem(problems, "variants.v.steps[0].on-brake: unknown trigger");
    }

    @Test
    void collectsAllProblemsAtOnce() {
        List<String> problems = problems("""
                format-version: 2
                regions:
                  cube: { type: sphere, world: world }
                variants:
                  v:
                    weight: -1
                    steps: []
                reset:
                  timer: soon
                  remaining: 150%
                """);
        assertProblem(problems, "format-version: made by a newer CataMines");
        assertProblem(problems, "regions.cube.type: unknown region type 'sphere'");
        assertProblem(problems, "variants.v.weight: must be greater than 0");
        assertProblem(problems, "reset.timer: 'soon' isn't a duration");
        assertProblem(problems, "reset.remaining: '150%' must be a percent from 0% to 99%");
    }

    @Test
    void reportsContentProblems() {
        List<String> problems = problems("""
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                  dome: { type: schematic, world: world, file: dome.schem, origin: [0, 0, 0] }
                variants:
                  v:
                    steps:
                      - { fill: cube }
                      - { fill: cube, pattern: stone, blocks: [ { block: stone, weight: 1 } ] }
                      - { fill: dome, pattern: stone }
                      - { fill: cube, blocks: [ { block: stone, weight: 0 } ] }
                """);
        assertProblem(problems, "variants.v.steps[0]: needs blocks or pattern");
        assertProblem(problems, "variants.v.steps[1]: has both blocks and pattern");
        assertProblem(problems, "variants.v.steps[3].blocks[0].weight: must be greater than 0");
        assertTrue(problems.stream().noneMatch(p -> p.startsWith("variants.v.steps[2]")), problems::toString);
    }

    @Test
    void reportsRuleProblems() {
        List<String> problems = problems(mine("""
                variants:
                  v:
                    steps:
                      - fill: cube
                        pattern: stone
                        on-break:
                          - if: [ "permission{p=vip}" ]
                          - { do: [ "message{m=hi}" ], final: maybe }
                          - { do: [ "message{m=hi}" ], then: [ "x" ] }
                """));
        assertProblem(problems, "variants.v.steps[0].on-break[0].do: is required");
        assertProblem(problems, "variants.v.steps[0].on-break[1].final: must be true or false");
        assertProblem(problems, "variants.v.steps[0].on-break[2].then: unknown key");
    }

    @Test
    void reportsNameAndStructureProblems() {
        assertProblem(problems("format-version: 1\nname: Other\n"), "name: 'Other' doesn't match the file name");
        assertProblem(problems(""), "file: is empty");
        assertProblem(problems("- just\n- a list\n"), "file: must be a section with keys");
        assertProblem(problems("format-version: 1\n"), "regions: is required");
        assertProblem(problems("regions: [\n"), "invalid YAML");
        assertProblem(problems(mine("variants:\n  bad name!: { steps: [ { fill: cube, pattern: stone } ] }\n")),
                "variants.bad name!: name may only contain");
    }

    @Test
    void exceptionMessageListsEveryProblem() {
        MineFormatException e = assertThrows(MineFormatException.class,
                () -> MineReader.read("format-version: 1\n", "broken"));
        assertEquals("broken.yml", e.getSource());
        assertTrue(e.getMessage().startsWith("broken.yml: 2 problems"), e.getMessage());
        assertTrue(e.getMessage().contains("\n - regions: is required"), e.getMessage());
        assertTrue(e.getMessage().contains("\n - variants: is required"), e.getMessage());
    }

    @Test
    void readsAndWritesXp() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                settings: { xp: 0 }
                variants:
                  v:
                    steps:
                      - fill: cube
                        blocks:
                          - { block: stone, weight: 1 }
                          - { block: diamond_ore, weight: 1, xp: 2-6 }
                          - { block: gold_ore, weight: 1, xp: vanilla }
                """), "test");
        assertEquals(new Xp(0, 0), mine.settings().xp());
        List<BlockEntry> entries = ((Step.Blocks) mine.variants().get("v").steps().getFirst().content()).entries();
        assertNull(entries.get(0).xp());
        assertEquals(new Xp(2, 6), entries.get(1).xp());
        assertEquals(Xp.VANILLA, entries.get(2).xp());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));

        assertProblem(problems(mine("""
                settings: { xp: lots }
                variants: { v: { steps: [] } }
                """)), "settings.xp: must be vanilla");
        assertProblem(problems(mine("""
                variants:
                  v:
                    steps:
                      - { fill: cube, blocks: [ { block: stone, weight: 1, xp: 6-2 } ] }
                """)), "variants.v.steps[0].blocks[0].xp: the range 6-2 goes down");
    }

    @Test
    void readsAndWritesCutSpheres() throws Exception {
        MineDefinition mine = MineReader.read("""
                format-version: 1
                regions:
                  dome: { type: ellipsoid, world: w, center: [0, 64, 0], radius: [10, 10, 10], min-y: 64 }
                variants: { v: { steps: [] } }
                """, "test");
        RegionDefinition.Ellipsoid dome = (RegionDefinition.Ellipsoid) mine.regions().get("dome");
        assertEquals(64, dome.minY());
        assertNull(dome.maxY());
        assertEquals(64, dome.lowestY());
        assertEquals(74, dome.highestY());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
        assertFalse(MineWriter.write(mine.withRegion("dome", dome.withCut(null, null))).contains("min-y"));

        assertProblem(problems("""
                format-version: 1
                regions:
                  dome: { type: ellipsoid, world: w, center: [0, 64, 0], radius: [10, 10, 10], min-y: 80 }
                variants: { v: { steps: [] } }
                """), "regions.dome: min-y/max-y cut away the whole ellipsoid");
    }

    @Test
    void readsAndWritesHolograms() throws Exception {
        MineDefinition mine = MineReader.read("""
                format-version: 1
                regions:
                  main: { type: cuboid, world: w, min: [0, 0, 0], max: [4, 4, 4] }
                variants: { v: { steps: [] } }
                holograms:
                  - { world: w, x: 2.5, y: 7, z: 2.5 }
                  - world: w
                    x: 0
                    y: 6.25
                    z: 0
                    lines: ["<aqua><mine.display-name>", "", "Left: <mine.remaining-percent>%"]
                """, "test");
        assertEquals(2, mine.holograms().size());
        assertEquals(List.of(), mine.holograms().get(0).own().lines());
        assertEquals(3, mine.holograms().get(1).own().lines().size());
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void movesRegions() {
        RegionDefinition.Ellipsoid dome = new RegionDefinition.Ellipsoid("w", new RegionDefinition.Vec3(0, 64, 0),
                new RegionDefinition.Radius3(5, 5, 5), 64, null);
        assertEquals(new RegionDefinition.Ellipsoid("x", new RegionDefinition.Vec3(10, 74, 0),
                new RegionDefinition.Radius3(5, 5, 5), 74, null), dome.moved("x", 10, 10, 0));
        assertEquals(new RegionDefinition.Cuboid("w", new RegionDefinition.Vec3(1, 2, 3), new RegionDefinition.Vec3(2, 3, 4)),
                new RegionDefinition.Cuboid("w", new RegionDefinition.Vec3(0, 0, 0), new RegionDefinition.Vec3(1, 1, 1))
                        .moved("w", 1, 2, 3));
    }
}
