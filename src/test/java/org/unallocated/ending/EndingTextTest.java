package org.unallocated.ending;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Without a loaded language the English fallback is used; the lang files carry the Spanish text. */
class EndingTextTest {
    @Test void withoutAnAgreementItOnlyThanks() {
        String text = EndingText.message(Optional.empty());
        assertEquals("Thank you for your data.", text);
        assertFalse(text.contains("You said")); // do not invent a consent receipt
    }

    @Test void recallsOnlyTheActualAgreementAndPreservesItsCase() {
        assertTrue(EndingText.message(Optional.of("  DE ACUERDO  ")).contains("You said \"DE ACUERDO\"."));
        assertTrue(EndingText.message(Optional.of("I Agree")).contains("You said \"I Agree\"."));
        for (String invalid : new String[] {"", "unallocated", "De acuerdo\norden", "§kDe acuerdo"}) {
            assertFalse(EndingText.message(Optional.of(invalid)).contains("You said"));
        }
    }
}
