package org.unallocated.route;

/**
 * How long the silence lasts. The bar on screen and the fight itself both ask here, so what the player reads is what happens. All in ticks. It does not run
 * at all until what the others write has been read.
 *
 * @param left what is left of the time to choose
 * @param whole how long it was
 */
record HoldClock(int left, int whole) {
    int ticks() { return Math.max(0, left); }
    /** What is left, from 1 to 0. */
    float share() { return Math.clamp(left / (float) Math.max(1, whole), 0, 1); }
    /** Whole seconds, never 0 while there is still time. */
    int seconds() { return (ticks() + 19) / 20; }
}
