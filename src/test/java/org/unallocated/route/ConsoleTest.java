package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConsoleTest {
    @Test
    void understandsWhatAPersonTypes() {
        assertEquals("limite 40", Console.clean("  /Límite  40 ")); assertEquals("help", Console.command("ayuda")); assertEquals("cat", Console.command("leer")); assertEquals("kill", Console.command("apagar"));
        assertEquals("limite", Console.command("limte")); assertEquals("", Console.command("hola"));
    }

    @Test
    void tellsAnOrderFromAnythingElse() {
        for (String order : new String[] {"limite 0", "limite 83", "set 50", "40", "medir reclaimer", "medir kai", "reclaimer", "reclaimr"}) assertTrue(Console.isOrder(order), order);
        for (String other : new String[] {"help", "ls", "cat leeme.txt", "ps", "kill 7331", "kill reclaimer", "7332", "hola", "que hago"}) assertFalse(Console.isOrder(other), other);
        assertEquals(83, Console.number("limite 83")); assertEquals(-1, Console.number("limite"));
    }
}
