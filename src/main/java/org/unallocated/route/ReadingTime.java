package org.unallocated.route;

/** The one reading pace of the story, for a slow reader: a second and a half to notice a text, then about 75 words a minute. */
public final class ReadingTime {
    private ReadingTime() {}
    public static int ticks(String... texts) {
        int words = 0; for (String text : texts) if (text != null && !text.isBlank()) words += text.strip().split("\\s+").length;
        return 30 + 16 * words;
    }
    /** From one line of the chat to the next. The line stays, so this is the time to take it in, not the time it is there. */
    public static int pace(String text) { return Math.clamp(24 + 8L * text.strip().split("\\s+").length, 40, 150); }
}
