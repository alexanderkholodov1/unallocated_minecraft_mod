package org.unallocated.client.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArrowHeightTest {
    @Test void aGoalOverOrUnderTheFeetIsNeverZeroMetres() {
        var under = ArrowHeight.of(0.3, -4, 0); assertEquals(".below", under.key()); assertEquals(4, under.climb()); assertFalse(under.turns());
        var over = ArrowHeight.of(2, 4, 0); assertEquals(".above", over.key()); assertTrue(over.turns(), "it still says which way the ladder is");
        assertEquals(13, ArrowHeight.of(0, -13, 30).climb(), "a ladder on the way counts, with more to walk after it");
    }
    @Test void whoeverStandsOnItIsToldSo() { var on = ArrowHeight.of(0.4, -0.56, 0); assertEquals(".here", on.key()); assertFalse(on.turns()); }
    @Test void slopesAndStepsStayPlain() {
        assertEquals("", ArrowHeight.of(9, 4, 20).key()); assertEquals("", ArrowHeight.of(1.5, 1, 0).key()); assertEquals("", ArrowHeight.of(3.9, -3, 80).key(), "going down the mine");
        assertEquals("", ArrowHeight.of(0.5, 0, 6).key(), "passing a point on the way is not getting there");
    }
}
