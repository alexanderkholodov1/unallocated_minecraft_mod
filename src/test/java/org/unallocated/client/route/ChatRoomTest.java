package org.unallocated.client.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChatRoomTest {
    @Test
    void theChatNeverReachesTheTextAboveIt() {
        for (int screen = 240; screen <= 540; screen += 13) for (int top = 1; top < screen; top += 7) for (double scale : new double[] {0.3, 0.5, 1}) for (int wanted : new int[] {20, 90, 180}) {
            int lines = ChatRoom.height(wanted, true, screen, top, scale) / 9;
            assertTrue(lines == 0 || screen - ChatRoom.BELOW - lines * 9 * scale >= top, screen + " " + top + " " + scale);
        }
    }

    @Test
    void withNothingAboveItIsTheGamesOwn() { assertEquals(90, ChatRoom.height(90, false, 240, 0, 1)); assertEquals(ChatRoom.CONSOLE, ChatRoom.height(180, true, 540, 100, 1)); }

    @Test
    void theLinesEndInsideTheScreenAndBeforeTheBoard() {
        for (int screen = 320; screen <= 960; screen++) { int end = 4 + ChatRoom.width(320, false, screen) + 4; assertTrue(end <= (ChatRoom.narrow(screen) ? screen : screen - 110), "at " + screen); }
        assertEquals(320, ChatRoom.width(320, false, 480)); assertEquals(40, ChatRoom.width(40, false, 320));
    }

    @Test
    void theConsoleKeepsItsLongestFileOnScreen() { assertEquals(ChatRoom.CONSOLE, ChatRoom.height(90, true, 480, 80, 1)); }
}
