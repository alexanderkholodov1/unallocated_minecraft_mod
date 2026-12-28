package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.unallocated.map.MineShape;

class LoopTest {
    private static final double P = MineShape.PERIOD;

    @Test void itGetsPlainerWithTheWalkAndNeverLess() {
        Loop before = Loop.NEW;
        for (double u = 0; u <= Loop.OPENS; u++) { Loop now = Loop.of(u, u > 2.5 * P ? 1 : 0, 0); assertTrue(now.compareTo(before) >= 0, "at " + u); before = now; }
        assertEquals(Loop.ENDLESS, before, "told to turn round before the floor opens by itself");
    }
    @Test void theFirstCandlesSayNothingAndTheSecondAreInFront() {
        double candles = MineShape.candles(MineShape.START_X).getX() + 0.5 - MineShape.START_X;
        assertEquals(Loop.NEW, Loop.of(candles + 5, 0, 0));
        assertEquals(Loop.SAME, Loop.of(Loop.SECOND, 0, 0)); assertTrue(Loop.SECOND < candles + P - 5, "said while there is still a way to go to them");
    }
    @Test void theArrowPointsAtTheSameCandlesAsLongAsTheyAreTheGoal() {
        for (double u = Loop.SECOND; Loop.of(u, 0, 0) == Loop.SAME; u += 0.25) assertEquals(MineShape.candles(MineShape.START_X + 1.5 * P), MineShape.candles(MineShape.START_X + u), "at " + u);
    }
    @Test void standingBesideThemIsEnoughToBeTold() { assertEquals(Loop.ENDLESS, Loop.of(Loop.SECOND, 0, Loop.LONG)); }
    @Test void whoeverComesBackHasStillSeenIt() { assertEquals(Loop.SAME, Loop.of(1, 1, 0)); }
}
