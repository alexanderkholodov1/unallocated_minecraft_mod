package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReadingTimeTest {
    @Test
    void countsTheWordsOfEveryText() { assertEquals(30, ReadingTime.ticks("", null, "  ")); assertEquals(30 + 16 * 5, ReadingTime.ticks("one two", " three  four five ")); }
}
