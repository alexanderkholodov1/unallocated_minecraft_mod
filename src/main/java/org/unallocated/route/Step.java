package org.unallocated.route;

/** What the player is after. Exactly one applies at any moment, worked out from what they have done; the third visit's are the stages of the fight. */
enum Step {
    /** The first town and the mine. */
    ROAD, DIARY, MINE, END,
    /** The first visit: alive, reading, and found out. */
    OUT, WHO, FILES, NOTICED,
    /** The second town and the second visit. */
    GALLERY, SHAFT, PROGRAMS, OPTIONS,
    /** The third town and the third visit. */
    CABIN, DOWN, SQUARE, TALK, MEASURE, PUPPETS, BLIND, SILENCE,
    NONE;
    String key() { return "route.unallocated." + name().toLowerCase(java.util.Locale.ROOT); }
}
