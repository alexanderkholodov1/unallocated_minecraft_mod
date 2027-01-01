package org.unallocated.client.route;

import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * How everything that leaks out of the program looks, in the agreement, in the chat and in the console: it comes in broken and settles into words, and now
 * and then a letter gives way again. Marked by its colour, which nothing else uses.
 */
public final class Leak {
    /** The same as Say.LEAK on the server. */
    public static final int COLOR = 0x8F938F;
    private static final long SETTLES = 900;
    private Leak() {}

    public static boolean marked(Style style) { return style.getColor() != null && style.getColor().getValue() == COLOR; }
    /** A line that stutters from now on wherever it carries the colour. */
    public static FormattedCharSequence line(FormattedCharSequence text) {
        long born = System.nanoTime();
        return sink -> text.accept((at, style, letter) -> sink.accept(at, style, marked(style) ? letter(letter, at, (System.nanoTime() - born) / 1_000_000) : letter));
    }
    public static String text(String text, long age) {
        var out = new StringBuilder(); for (int i = 0; i < text.length(); i++) out.appendCodePoint(letter(text.charAt(i), i, age)); return out.toString();
    }
    private static int letter(int letter, int at, long age) {
        if (letter == ' ') return letter;
        if (age < SETTLES) return chance(at, age / 70) < 0.9 * (1 - age / (double) SETTLES) ? '\u2592' : letter;
        // Every few seconds, for a blink.
        return age % 4300 < 130 && chance(at, age / 4300) < 0.12 ? '\u2592' : letter;
    }
    private static double chance(int at, long when) { long h = (at * 0x9E3779B97F4A7C15L) ^ (when * 0xC2B2AE3D27D4EB4FL); h ^= h >>> 31; h *= 0xD6E8FEB86659FD93L; return (h >>> 40) / (double) (1 << 24); }
}
