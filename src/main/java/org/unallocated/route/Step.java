package org.unallocated.route;

/** The objective on screen. Exactly one applies to a player at any moment, worked out from what they have done. */
enum Step {
    ROAD, DIARY, MINE, END, OUT, WHO, RETURN, PACT, NAME, COMING, DEEPER, PROCESS, STOP, DECIDE, NONE;
    /** Depth a dead player needs before the console lets them do this. */
    int depth() { return switch (this) { case NAME -> 2; case PROCESS -> 3; default -> 1; }; }
    String key() { return "route.unallocated." + name().toLowerCase(java.util.Locale.ROOT); }
}
