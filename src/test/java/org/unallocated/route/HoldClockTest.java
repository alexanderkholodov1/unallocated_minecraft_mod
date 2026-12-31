package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HoldClockTest {
    /** Runs one silence as the fight does: every tick must promise the same moment, and the bar only goes down. */
    @Test
    void itKeepsWhatItPromises() {
        for (int whole : new int[] {Showdown.COUNTDOWN, Showdown.SHORTER}) {
            int left = whole; HoldClock clock = new HoldClock(left, whole); int promised = clock.ticks(); float share = clock.share(); assertEquals(1, share);
            for (int gone = 1; gone <= promised; gone++) {
                left--;
                clock = new HoldClock(left, whole); assertEquals(promised - gone, clock.ticks()); assertTrue(clock.share() <= share); share = clock.share();
            }
            assertEquals(0, clock.ticks()); assertEquals(0, share);
        }
    }

    @Test
    void aSecondIsNeverShownAsNone() { assertEquals(1, new HoldClock(1, 20).seconds()); assertEquals(0, new HoldClock(0, 20).seconds()); assertEquals(2, new HoldClock(21, 40).seconds()); }
}
