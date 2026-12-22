package me.catalysmrl.catamines.engine;

import me.catalysmrl.catamines.engine.Vein.Pos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VeinTest {

    private static final Pos START = new Pos(0, 0, 0);

    @Test
    void followsConnectedBlocksNearestFirst() {
        Set<Pos> ore = Set.of(START, new Pos(1, 0, 0), new Pos(2, 0, 0), new Pos(2, 1, 0), new Pos(5, 0, 0));
        assertEquals(List.of(new Pos(1, 0, 0), new Pos(2, 0, 0), new Pos(2, 1, 0)),
                Vein.connected(START, ore::contains, false, 100));
    }

    @Test
    void cornersConnectOnlyIfWanted() {
        Set<Pos> ore = Set.of(START, new Pos(1, 1, 1));
        assertEquals(List.of(), Vein.connected(START, ore::contains, false, 100));
        assertEquals(List.of(new Pos(1, 1, 1)), Vein.connected(START, ore::contains, true, 100));
    }

    @Test
    void stopsAtTheLimit() {
        assertEquals(64, Vein.connected(START, pos -> true, true, 64).size());
        assertEquals(0, Vein.connected(START, pos -> true, true, 0).size());
    }
}
