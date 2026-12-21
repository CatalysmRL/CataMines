package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static me.catalysmrl.catamines.model.yaml.MineReaderTest.assertProblem;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.mine;
import static me.catalysmrl.catamines.model.yaml.MineReaderTest.problems;
import static org.junit.jupiter.api.Assertions.*;

class HologramFormatTest {

    @Test
    void plainHologramsStayAsTheyWere() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants: { v: { steps: [] } }
                holograms:
                  - { world: w, x: 2.5, y: 7, z: 2.5, lines: [ "<gold>Gold", "Resets in <mine.next-reset>" ] }
                """), "test");
        Hologram hologram = mine.holograms().getFirst();
        assertEquals(Hologram.at("w", 2.5, 7, 2.5, null).edit(t -> t.withLines(Hologram.texts(List.of("<gold>Gold",
                "Resets in <mine.next-reset>")))), hologram);
        assertFalse(MineDefaults.NONE.effective(hologram).animated());
        String written = MineWriter.write(mine);
        assertTrue(written.contains("- <gold>Gold"), written);
        assertFalse(written.contains("facing"), written);
    }

    @Test
    void readsEveryOption() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants: { v: { steps: [] } }
                holograms:
                  - world: w
                    x: 0
                    y: 70
                    z: 0
                    preset: title
                    facing: fixed
                    yaw: 90
                    pitch: -10
                    view-range: 128
                    spacing: 0.1
                    float: 0.3
                    float-time: 2.5s
                    spin: 8s
                    size: 1.5
                    background: none
                    lines:
                      - text: "<gold><bold>MINE #1"
                        size: 4
                        outline: "#3b1f00"
                        outline-width: 2
                        shadow: false
                        brightness: 15
                      - frames: [ "Resets in <mine.next-reset>", "<mine.remaining-percent>% left" ]
                        frame-time: 3s
                        opacity: 80
                        see-through: true
                        align: left
                        line-width: 300
                        background: "#80000000"
                      - { item: diamond_pickaxe, size: 0.75, spin: 4s, glow: aqua }
                      - { block: "diamond_ore", brightness: 12 }
                      - plain
                """), "test");
        Hologram h = mine.holograms().getFirst();
        assertEquals("title", h.preset());
        HologramTemplate t = h.own();
        assertEquals(HologramTemplate.Facing.FIXED, t.facing());
        assertEquals(90, t.yaw());
        assertEquals(-10, t.pitch());
        assertEquals(128, t.viewRange());
        assertEquals(0.1, t.spacing());
        assertEquals(0.3, t.floatHeight());
        assertEquals(50, t.floatTicks());
        assertEquals(160, t.spinTicks());
        assertEquals(1.5, t.style().size());
        assertEquals("none", t.style().background());
        assertTrue(t.animated());

        HologramLine.Text title = (HologramLine.Text) t.lines().get(0);
        assertEquals(new HologramStyle(4.0, false, "#3b1f00", 2, null, null, 15, null, null, null), title.style());
        HologramLine.Text frames = (HologramLine.Text) t.lines().get(1);
        assertEquals(2, frames.frames().size());
        assertEquals(60, frames.frameTicks());
        assertEquals("Resets in <mine.next-reset>", frames.frame(59));
        assertEquals("<mine.remaining-percent>% left", frames.frame(60));
        assertEquals("Resets in <mine.next-reset>", frames.frame(120));
        assertEquals(new HologramStyle(null, null, null, null, "#80000000", 80, null, true, "left", 300),
                frames.style());
        assertEquals(new HologramLine.Item("diamond_pickaxe", false, 0.75, 80, "aqua", null), t.lines().get(2));
        assertEquals(new HologramLine.Item("diamond_ore", true, 1, null, null, 12), t.lines().get(3));
        assertEquals(HologramLine.Text.of("plain"), t.lines().get(4));

        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void ownValuesGoOverThePresetOverTheDefault() throws Exception {
        MineDefaults defaults = MineReader.readHolograms("""
                defaults:
                  background: none
                  brightness: 15
                  float: 0.1
                presets:
                  title:
                    size: 2
                    outline: black
                    float: 0.3
                    spin: 8s
                    lines: [ "<gold><mine.display-name>", "<gray><mine.next-reset>" ]
                  plain:
                    lines: [ "<mine.display-name>" ]
                """, MineDefaults.NONE);
        assertEquals(List.of("plain", "title"), List.copyOf(defaults.hologramPresets().keySet()));

        Hologram titled = Hologram.at("w", 0, 0, 0, "title").edit(t -> t.withSpin(0)
                .withStyle(HologramStyle.NONE.withSize(3.0)));
        HologramTemplate shown = defaults.effective(titled);
        assertEquals(3, shown.style().sizeOrDefault()); // its own
        assertEquals("black", shown.style().outlineColor()); // the preset's
        assertEquals("none", shown.style().backgroundOrDefault()); // the default's
        assertEquals(15, shown.style().brightness());
        assertEquals(0.3, shown.floatOrDefault()); // the preset's over the default's
        assertNull(shown.spin()); // "spin: off" of its own over the preset's
        assertEquals(2, shown.lines().size());

        // Own lines replace the preset's as a whole
        Hologram own = titled.edit(t -> t.withLines(Hologram.texts(List.of("mine"))));
        assertEquals(1, defaults.effective(own).lines().size());

        // No preset (or an unknown one): only the default
        HologramTemplate plain = defaults.effective(Hologram.at("w", 0, 0, 0, "gone"));
        assertEquals(0.1, plain.floatOrDefault());
        assertTrue(plain.lines().isEmpty()); // the language file's
        assertEquals(1, plain.style().sizeOrDefault());
    }

    @Test
    void spinOffIsWrittenAndReadBack() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants: { v: { steps: [] } }
                holograms:
                  - { world: w, x: 0, y: 70, z: 0, preset: title, spin: off }
                """), "test");
        assertEquals(0, mine.holograms().getFirst().own().spinTicks());
        assertTrue(MineWriter.write(mine).contains("spin: 'off'") || MineWriter.write(mine).contains("spin: off"));
        assertEquals(mine, MineReader.read(MineWriter.write(mine), "test"));
    }

    @Test
    void theBundledFilesRead() throws Exception {
        MineDefaults defaults = MineReader.readHolograms(Files.readString(Path.of("src/main/resources/holograms.yml")),
                MineReader.readDefaults(Files.readString(Path.of("src/main/resources/config.yml"))));
        assertFalse(defaults.hologramPresets().isEmpty());
        for (HologramTemplate preset : defaults.hologramPresets().values())
            assertFalse(preset.lines().isEmpty());
        assertEquals(HologramTemplate.Facing.PLAYER, defaults.hologram().facing());
        assertFalse(defaults.settings().equals(MineSettings.NONE)); // config.yml kept
    }

    @Test
    void lineStylesGoOverTheHolograms() {
        HologramStyle hologram = new HologramStyle(2.0, null, "black", null, "none", null, null, null, null, null);
        HologramStyle line = HologramStyle.NONE.withSize(4.0).withOutline("none", null);
        HologramStyle effective = line.over(hologram);
        assertEquals(4, effective.sizeOrDefault());
        assertNull(effective.outlineColor());
        assertEquals("none", effective.backgroundOrDefault());
        assertTrue(effective.shadowOrDefault());
        assertEquals(200, HologramStyle.NONE.lineWidthOrDefault());
    }

    @Test
    void backgrounds() {
        assertNull(HologramStyle.argb("default"));
        assertEquals(0, HologramStyle.argb("none"));
        assertEquals(0x40ff0000, HologramStyle.argb("#ff0000"));
        assertEquals(0x80000000, HologramStyle.argb("#80000000"));
    }

    @Test
    void timesAreWrittenSoTheyReadBack() {
        assertEquals("3s", MineWriter.time(60));
        assertEquals("2m", MineWriter.time(2400));
        assertEquals("2.5s", MineWriter.time(50));
        assertEquals("0.35s", MineWriter.time(7));
        assertEquals(7, Ticks.parse("0.35s").orElseThrow());
    }

    @Test
    void wrongValuesAreProblems() {
        List<String> problems = problems(mine("""
                variants: { v: { steps: [] } }
                holograms:
                  - world: w
                    x: 0
                    y: 70
                    z: 0
                    preset: "Big Title"
                    facing: sideways
                    float: 9
                    spin: 1
                    size: 20
                    outline: rainbow
                    background: red
                    lines:
                      - { text: a, frames: [ b ] }
                      - { item: stone, block: stone }
                      - { block: "chest{Items:[]}" }
                      - { text: a, opacity: 5, align: middle, outline-width: 4 }
                      - { item: stone, glow: sparkly, wobble: true }
                      - { size: 2 }
                """));
        assertProblem(problems, "holograms[0].preset: must be a preset's name");
        assertProblem(problems, "holograms[0].facing: must be player, vertical, horizontal or fixed");
        assertProblem(problems, "holograms[0].float: must be 0 to 5");
        assertProblem(problems, "holograms[0].spin: must be a time");
        assertProblem(problems, "holograms[0].size: must be 0.1 to 10");
        assertProblem(problems, "holograms[0].outline: must be none, a color name");
        assertProblem(problems, "holograms[0].background: must be default, none");
        assertProblem(problems, "holograms[0].lines[0]: has both text and frames");
        assertProblem(problems, "holograms[0].lines[1]: has both item and block");
        assertProblem(problems, "holograms[0].lines[2].block: can't have NBT");
        assertProblem(problems, "holograms[0].lines[3].opacity: must be 10 to 100");
        assertProblem(problems, "holograms[0].lines[3].align: must be left, center or right");
        assertProblem(problems, "holograms[0].lines[3].outline-width: must be 1 to 3");
        assertProblem(problems, "holograms[0].lines[4].glow: must be a color name");
        assertProblem(problems, "holograms[0].lines[4].wobble: unknown key");
        assertProblem(problems, "holograms[0].lines[5]: needs text, frames, item or block");
    }

    @Test
    void wrongPresetsAreProblems() {
        MineFormatException e = assertThrows(MineFormatException.class, () -> MineReader.readHolograms("""
                defaults: { world: w, size: 99 }
                presets:
                  "Bad Name": { size: 2 }
                  ok: { lines: [ { wobble: 1 } ] }
                extra: 1
                """, MineDefaults.NONE));
        assertProblem(e.getProblems(), "defaults.world: unknown key");
        assertProblem(e.getProblems(), "defaults.size: must be 0.1 to 10");
        assertProblem(e.getProblems(), "presets.Bad Name: isn't a valid name");
        assertProblem(e.getProblems(), "presets.ok.lines[0]: needs text, frames, item or block");
        assertProblem(e.getProblems(), "extra: unknown key");
        // Holograms aren't part of config.yml anymore
        assertThrows(MineFormatException.class, () -> MineReader.readDefaults("""
                mine-defaults:
                  hologram: { size: 2 }
                """));
    }

    @Test
    void iconWordsShowTheMinesIcons() {
        assertEquals("icon", HologramLine.Item.of("ICON", false).iconKind());
        assertEquals("variant", HologramLine.Item.of("variant", false).iconKind());
        assertEquals("next-variant", HologramLine.Item.of("next-variant", false).iconKind());
        assertNull(HologramLine.Item.of("next-variant", true).iconKind(), "a block line is a real block");
        assertNull(HologramLine.Item.of("diamond", false).iconKind());
        assertTrue(HologramLine.Item.of("variant", false).isIcon());
    }

    @Test
    void showAndHideByVariant() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants: { main: { steps: [] }, jackpot: { steps: [] }, mega: { steps: [] } }
                holograms:
                  - { world: w, x: 0, y: 70, z: 0, hide: { next: jackpot } }
                  - { world: w, x: 0, y: 70, z: 0, show: { next: [ jackpot, mega ] } }
                  - { world: w, x: 0, y: 70, z: 0, show: { now: jackpot, next: main } }
                  - { world: w, x: 0, y: 70, z: 0 }
                """), "test");
        Hologram.When normal = mine.holograms().get(0).when();
        Hologram.When teaser = mine.holograms().get(1).when();
        Hologram.When both = mine.holograms().get(2).when();
        assertEquals(List.of("jackpot"), normal.hideNext());
        assertEquals(List.of("jackpot", "mega"), teaser.showNext());
        assertTrue(mine.holograms().get(3).when().always());

        assertTrue(normal.shown(List.of("main"), List.of("main")));
        assertFalse(normal.shown(List.of("main"), List.of("jackpot")));
        assertFalse(teaser.shown(List.of("main"), List.of("main")));
        assertTrue(teaser.shown(List.of("main"), List.of("mega")));
        assertTrue(teaser.shown(List.of("main"), List.of("main", "jackpot")), "one of the variants is enough");
        assertTrue(both.shown(List.of("jackpot"), List.of("main")));
        assertFalse(both.shown(List.of("jackpot"), List.of("jackpot")), "now and next must both match");
        assertFalse(both.shown(List.of("main"), List.of("main")));

        // Written back: one variant without a list
        String written = MineWriter.write(mine);
        assertTrue(written.contains("next: jackpot"), written);
        assertEquals(mine, MineReader.read(written, "test"));
    }

    @Test
    void variantsInTheMenu() {
        Hologram.When when = Hologram.When.ALWAYS.with("jackpot", Hologram.When.Mode.SHOW_NEXT);
        assertEquals(Hologram.When.Mode.SHOW_NEXT, when.mode("jackpot"));
        when = when.with("jackpot", Hologram.When.Mode.HIDE_NOW);
        assertEquals(List.of(), when.showNext());
        assertEquals(List.of("jackpot"), when.hideNow());
        assertTrue(when.with("jackpot", Hologram.When.Mode.ANY).always());
    }

    @Test
    void renamingOrDeletingAVariantChangesTheHolograms() throws Exception {
        MineDefinition mine = MineReader.read(mine("""
                variants: { main: { steps: [] }, jackpot: { steps: [] } }
                holograms:
                  - { world: w, x: 0, y: 70, z: 0, show: { next: jackpot }, hide: { now: main } }
                """), "test");
        Hologram.When renamed = mine.withVariantRenamed("jackpot", "gold").holograms().getFirst().when();
        assertEquals(List.of("gold"), renamed.showNext());
        Hologram.When deleted = mine.withoutVariant("main").holograms().getFirst().when();
        assertEquals(List.of(), deleted.hideNow());
        assertEquals(List.of("jackpot"), deleted.showNext());
    }

    @Test
    void wrongShowAndHideAreProblems() {
        List<String> problems = problems(mine("""
                variants: { main: { steps: [] } }
                holograms:
                  - { world: w, x: 0, y: 70, z: 0, show: { next: gold }, hide: { soon: main } }
                  - { world: w, x: 0, y: 70, z: 0, show: {} }
                """));
        assertProblem(problems, "holograms[0].show.next: unknown variant 'gold' (variants: main)");
        assertProblem(problems, "holograms[0].hide.soon: unknown key");
        assertProblem(problems, "holograms[1].show: needs now: or next:");
    }
}
