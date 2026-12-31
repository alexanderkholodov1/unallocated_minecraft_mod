package org.unallocated.route;

/**
 * How long the silence lasts. The bar on screen and the fight itself both ask here, so what the player reads is what happens. All in ticks.
 *
 * @param left what is left of the time to choose; it only starts to run after the notice
 * @param notice what is left of the notice, in which the others are read
 * @param whole how long the time to choose was
 */
record HoldClock(int left, int notice, int whole) {
    int ticks() { return Math.max(0, left) + Math.max(0, notice); }
    /** What is left of the time to choose, from 1 to 0. It stays full while there is something to read. */
    float share() { return Math.clamp(left / (float) Math.max(1, whole), 0, 1); }
    /** Whole seconds, never 0 while there is still time. */
    int seconds() { return (ticks() + 19) / 20; }
}
