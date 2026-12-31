package org.unallocated.route;

/**
 * How plain the repeating stretch has become to one player, by how far they have ever got into it, in blocks walked. The mine says nothing about it until
 * they have passed the same cart three times; on the fourth lap somebody is there.
 */
enum Loop {
    /** Nothing has repeated yet. */
    NEW,
    /** The same cart, again. */
    SAME,
    /** Somebody is digging. */
    KAI;

    private static final int PERIOD = org.unallocated.map.MineShape.PERIOD;
    /** Just past the cart for the third time. */
    static final double THIRD = 2 * PERIOD + org.unallocated.map.MineShape.CART + 3;
    /** From here on Kai is in the next copy: far behind the next bend, so nobody sees him appear. */
    static final double SOMEBODY = 2 * PERIOD + org.unallocated.map.MineShape.KAI + 5;

    static Loop of(double furthest) { return furthest >= SOMEBODY ? KAI : furthest >= THIRD ? SAME : NEW; }
}
