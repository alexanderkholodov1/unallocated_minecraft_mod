package org.unallocated.route;

/**
 * How plain the repeating stretch has become to one player, by how far they ever got into it, in blocks walked. They pass
 * the candles once as anything else, are sent to look at them the second time, and are told to turn round before a third.
 */
enum Loop {
    /** Nothing has repeated yet: the arrow leads on, and the metres go down to the second sight of the candles. */
    NEW,
    /** The same candles are in sight again: the goal is those candles, and nothing leads further on. */
    SAME,
    /** Walked past them, or long beside them: the goal says that there is no end. */
    ENDLESS;

    private static final int PERIOD = org.unallocated.map.MineShape.PERIOD;
    /** Where the candles come into sight the second and the third time. */
    static final double SECOND = 1.3 * PERIOD, THIRD = 2.3 * PERIOD;
    /** Whoever never turns round gets through all the same, a little after having passed the candles for the third time. */
    static final double OPENS = 3 * PERIOD;
    /** Ticks near the candles until the goal says the rest. */
    static final int LONG = 300;

    static Loop of(double furthest, int wraps, int ticks) {
        return furthest >= 2 * PERIOD || ticks >= LONG ? ENDLESS : furthest >= SECOND || wraps > 0 ? SAME : NEW;
    }
}
