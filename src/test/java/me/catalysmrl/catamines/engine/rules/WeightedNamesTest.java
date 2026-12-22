package me.catalysmrl.catamines.engine.rules;

import me.catalysmrl.catamines.engine.rules.WeightedNames.Entry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WeightedNamesTest {

    @Test
    void readsNamesAndWeights() {
        assertEquals(List.of(new Entry("treasure", "10"), new Entry("trap", "2.5"), new Entry("nothing", "1"),
                new Entry("rare", "<var.mine.luck> * 2")),
                WeightedNames.parse("treasure:10, trap : 2.5,nothing, rare:<var.mine.luck> * 2"));
        for (String wrong : List.of("", "a:1,", ":5", "a:"))
            assertThrows(IllegalArgumentException.class, () -> WeightedNames.parse(wrong), wrong);
    }

    @Test
    void picksByWeight() {
        List<Entry> entries = WeightedNames.parse("a:1, b:3, never:0");
        Random random = new Random(1);
        int[] picked = new int[2];
        for (int i = 0; i < 4000; i++)
            picked[WeightedNames.pick(entries, Double::parseDouble, random).name().equals("a") ? 0 : 1]++;
        assertEquals(1000, picked[0], 120);
        assertEquals(3000, picked[1], 120);
        assertNull(WeightedNames.pick(WeightedNames.parse("a:0"), Double::parseDouble, random));
    }
}
