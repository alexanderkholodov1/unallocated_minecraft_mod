package org.unallocated.route;

/** What the player is after. Exactly one applies at any moment, worked out from what they have done; the last ones are the stages of the fight. */
enum Step {
    /** The first town, the mine, and the copy by accident. */
    ROAD, DIARY, MINE, END, OUT, WHO,
    /** The second town: what Zuri left in the arena. The way out of the textures, from here on. */
    ARENA, CORNER,
    /** The second visit: its files, and what it says once it has noticed. */
    FILES, AGAIN,
    /** The third town: Kai's room. The third visit: its processes, itself among them, and what can be read while it is off. */
    ROOM, PROCESSES, STUDIO,
    /** The fourth town: the far cabin. The last visit: the one that switches it on again. */
    CABIN, WATCHMAN, SHOTS, PUPPETS, MOUTH, STUN, ASK,
    NONE;
    String key() { return "route.unallocated." + name().toLowerCase(java.util.Locale.ROOT); }
}
