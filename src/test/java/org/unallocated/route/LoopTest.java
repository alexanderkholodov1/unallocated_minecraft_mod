package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.unallocated.map.MineShape;

class LoopTest {
    private static final double P = MineShape.PERIOD;

    @Test void itGetsPlainerWithTheWalkAndNeverLess() {
        Loop before = Loop.NEW;
        for (double u = 0; u <= 5 * P; u++) { Loop now = Loop.of(u); assertTrue(now.compareTo(before) >= 0, "at " + u); before = now; }
        assertEquals(Loop.KAI, before);
    }
    @Test void theFirstTwoFurnacesSayNothing() {
        assertEquals(Loop.NEW, Loop.of(MineShape.CART + 5)); assertEquals(Loop.NEW, Loop.of(P + MineShape.CART + 5)); assertEquals(Loop.SAME, Loop.of(2 * P + MineShape.CART + 5));
    }
    @Test void nobodyAppearsInSight() { assertTrue(3 * P + MineShape.KAI - Loop.SOMEBODY > 30, "he is a whole bend ahead when he comes"); }
    @Test void theFurnaceIsTheSameInEveryCopy() {
        for (int copy = 0; copy < MineShape.COPIES; copy++) assertEquals(MineShape.bench(0).offset(copy * MineShape.PERIOD, 0, 0), MineShape.bench(copy));
    }
}
