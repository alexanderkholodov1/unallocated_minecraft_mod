package org.unallocated.client.route;

/** Chat lines go up from the bottom and the story's own texts are above them. The chat shows fewer lines rather than going under one. */
public final class ChatRoom {
    /** Vanilla leaves this much under the last line. */
    static final int BELOW = 40;
    /** What the console keeps on screen with the chat closed: its longest file, whole, with air between its parts, and wide enough to be read as prose. */
    static final int CONSOLE = 25 * 9, WIDE = 400;
    private ChatRoom() {}
    /** Too narrow for the chat and the server's board side by side. */
    public static boolean narrow(int screen) { return screen < 400; }
    /** The lines end where the board begins, or inside the screen when it is too narrow for a board. */
    static int width(int wanted, boolean console, int screen) { return Math.min(console ? Math.max(wanted, WIDE) : wanted, screen - (narrow(screen) ? 12 : 118)); }
    /** @param wanted the height the game would use @param top where the lowest of the story's texts ends, or 0 @param scale the player's chat size */
    static int height(int wanted, boolean console, int screen, int top, double scale) {
        int most = console ? Math.max(wanted, CONSOLE) : wanted; if (top <= 0) return most;
        return Math.max(0, Math.min(most, (int) ((screen - BELOW - top - 1) / Math.max(0.01, scale))));
    }
}
