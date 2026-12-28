package org.unallocated.route;

/**
 * How long it stays stopped. The bar on screen and the fight itself both ask here, so what the player reads is what happens. All in ticks.
 *
 * @param left what is left of the countdown that ends the game; it only starts to run after the notice
 * @param held time since it was last stopped
 * @param sleep how long it stays stopped this time
 * @param notice what is left of the notice
 */
record HoldClock(int left, int held, int sleep, int notice) {
    /** With less than this left when it would wake, it does not: the last stretch is all for typing. */
    static final int LAST = 25 * 20;

    /** Until it wakes for good and the game ends. */
    int forGood() { return Math.max(0, left) + Math.max(0, notice); }
    /** Until it wakes and has to be stopped again; 0 when it wakes now, -1 when it will not before the end. */
    int again() { int wait = Math.max(0, sleep - held); return forGood() - wait < LAST ? -1 : wait; }
    /** Until the player can no longer type, whichever way that comes. */
    int toType() { return again() < 0 ? forGood() : again(); }
    /** What is left of this chance to type, from 1 to 0. */
    float share() { return toType() / (float) Math.max(1, toType() + held); }
    /** Whole seconds, never 0 while there is still time. */
    static int seconds(int ticks) { return (ticks + 19) / 20; }
}
