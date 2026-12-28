package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HoldClockTest {
    /** Runs one stop as the fight does. Every tick must promise the same moment. Returns the ticks it lasted, negative when it ended the game. */
    private static int run(int left, int sleep, int notice) {
        HoldClock clock = new HoldClock(left, 0, sleep, notice);
        int promised = clock.toType(), forGood = clock.forGood(); boolean last = clock.again() < 0; float share = 1.01F;
        for (int held = 1; ; held++) {
            if (notice > 0) notice--; else left--;
            clock = new HoldClock(left, held, sleep, notice);
            assertEquals(promised - held, clock.toType(), "the time to type is kept"); assertEquals(forGood - held, clock.forGood(), "the time to the end is kept");
            assertEquals(last, clock.again() < 0, "it never changes its mind"); assertTrue(clock.share() < share, "the bar only goes down"); share = clock.share();
            if (clock.forGood() == 0) { assertEquals(0, share); return -held; }
            if (clock.again() == 0) { assertEquals(0, share); return held; }
        }
    }

    @Test
    void theFirstStopSaysWhenItWakesAndKeepsIt() {
        HoldClock clock = new HoldClock(Showdown.COUNTDOWN, 0, Showdown.FIRST_SLEEP, Showdown.NOTICE);
        assertEquals(50, HoldClock.seconds(clock.toType()), "not the 170 s to the end"); assertEquals(170, HoldClock.seconds(clock.forGood()));
        assertEquals(Showdown.FIRST_SLEEP, run(Showdown.COUNTDOWN, Showdown.FIRST_SLEEP, Showdown.NOTICE));
    }

    @Test
    void laterStopsToo() {
        for (int left = Showdown.SLEEP + HoldClock.LAST; left <= Showdown.COUNTDOWN + 5 * Showdown.EACH_CAPTURE; left += 7) assertEquals(Showdown.SLEEP, run(left, Showdown.SLEEP, 0));
    }

    @Test
    void theLastStretchGoesToTheEndAndSaysSo() {
        for (int left = 1; left < Showdown.SLEEP + HoldClock.LAST; left += 7) {
            HoldClock clock = new HoldClock(left, 0, Showdown.SLEEP, 0);
            assertEquals(-1, clock.again()); assertEquals(clock.forGood(), clock.toType()); assertEquals(-left, run(left, Showdown.SLEEP, 0));
        }
    }

    @Test
    void aSecondIsNeverShownAsNone() { assertEquals(1, HoldClock.seconds(1)); assertEquals(0, HoldClock.seconds(0)); assertEquals(2, HoldClock.seconds(21)); }
}
