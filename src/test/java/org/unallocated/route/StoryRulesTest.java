package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Two things that were put right and came back once. They do not come back again. */
class StoryRulesTest {
    /** What walks in the copy has one name on every screen. */
    @Test void anArtifactIsNeverCalledARecording() throws IOException {
        List<String> wrong = new ArrayList<>();
        try (var files = Files.list(Path.of("src/main/resources/assets/unallocated/lang"))) {
            for (Path file : files.filter(f -> f.getFileName().toString().startsWith("es_")).toList())
                for (String line : Files.readAllLines(file)) if (line.toLowerCase(java.util.Locale.ROOT).matches(".*: \".*grabaci.*")) wrong.add(file.getFileName() + " " + line.strip());
        }
        assertTrue(wrong.isEmpty(), wrong::toString);
    }
    /** Nobody is put somewhere else behind a dark screen. Only these may move a player: joining, asking for help, coming back to life, and tests. */
    @Test void thePlayerIsNotMovedAnywhereElse() throws IOException {
        Map<String, Integer> moves = new TreeMap<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                int n = Files.readString(file).split("Say\\.move\\(", -1).length - 1; if (n > 0) moves.put(file.getFileName().toString(), n);
            }
        }
        assertEquals(Map.of("Route.java", 4, "Showdown.java", 1, "TownScene.java", 1), moves);
    }
}
