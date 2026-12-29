package org.unallocated.route;

/** The objective on screen. Exactly one applies to a player at any moment, worked out from what they have done. */
enum Step {
    ROAD, DIARY, MINE, END, OUT, WHO, RETURN, FILES, PROCESS, STOP, DECIDE, NONE;
    String key() { return "route.unallocated." + name().toLowerCase(java.util.Locale.ROOT); }
}
