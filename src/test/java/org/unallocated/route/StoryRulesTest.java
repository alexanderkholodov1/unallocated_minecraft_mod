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
        assertEquals(Map.of("Route.java", 3, "Showdown.java", 1, "TownScene.java", 1), moves);
    }
    /** Its name is found out in its own files. Nothing that can be read before that says it. */
    @Test void nobodySaysItsNameBeforeItsFiles() throws IOException {
        var texts = com.google.gson.JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/unallocated/lang/es_ec.json"))).getAsJsonObject(); List<String> wrong = new ArrayList<>();
        for (var each : texts.entrySet()) if (each.getKey().matches("(map|item|intro|contract|spy|tape|death|tab)\\..*|book\\.unallocated\\.(diary|kai|zuri|score|watch|home|recording|trick|room)\\..*|route\\.unallocated\\.(road|diary|mine|end|out|who|arena|corner|files|again|room|welcome|try|broke|cabin|landed).*") && each.getValue().getAsString().toLowerCase(java.util.Locale.ROOT).contains("reclaim")) wrong.add(each.getKey());
        assertTrue(wrong.isEmpty(), wrong::toString);
    }
    /** Every language has the same texts, and every text a line of code asks for is there. */
    @Test void noTextIsMissing() throws IOException {
        var keys = new java.util.TreeMap<String, java.util.Set<String>>(); try (var files = Files.list(Path.of("src/main/resources/assets/unallocated/lang"))) { for (Path f : files.toList()) keys.put(f.getFileName().toString(), com.google.gson.JsonParser.parseString(Files.readString(f)).getAsJsonObject().keySet()); }
        var es = keys.get("es_ec.json"); for (var each : keys.entrySet()) assertEquals(new java.util.TreeSet<>(es), new java.util.TreeSet<>(each.getValue()), each.getKey());
        List<String> wrong = new ArrayList<>(); var key = java.util.regex.Pattern.compile("\"((?:route|shell|fight|talk|scene|map|book|item|death|tape|spy|intro|contract|ending|tab)\\.unallocated\\.[a-zA-Z0-9_.]*)\"");
        for (String root : new String[] {"src/main/java", "src/client/java"}) try (var files = Files.walk(Path.of(root))) { for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) { var m = key.matcher(Files.readString(f)); while (m.find()) { String k = m.group(1); if (!es.contains(k) && es.stream().noneMatch(x -> x.startsWith(k))) wrong.add(f.getFileName() + " " + k); } } }
        for (Step step : Step.values()) if (step != Step.NONE) for (String end : new String[] {"", ".help1", ".help2"}) if (!es.contains(step.key() + end)) wrong.add(step.key() + end);
        assertTrue(wrong.isEmpty(), wrong::toString);
    }
    /** A goal and something that is said never share a text: one of them would be shown in the place of the other. */
    @Test void noGoalIsAlsoALine() throws IOException {
        List<String> wrong = new ArrayList<>(); try (var files = Files.walk(Path.of("src/main/java"))) { for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) { String s = Files.readString(f); for (Step step : Step.values()) if (s.contains("\"" + step.key() + "\"")) wrong.add(f.getFileName() + " " + step); } }
        assertTrue(wrong.isEmpty(), wrong::toString);
    }
    /** Whatever the arrow leads to is worked out while the world loads: the first time takes long enough to be felt as a frozen game. */
    @Test void everyGoalOfTheArrowIsReadyBefore() throws IOException {
        String s = Files.readString(Path.of("src/main/java/org/unallocated/route/Route.java")); int from = s.indexOf("BlockPos at = help < 2 ? null : switch (step)"); assertTrue(from > 0); String goals = s.substring(from, s.indexOf("default -> null", from));
        // What is only asked about, to know whether they are already there, is followed by a question.
        var place = java.util.regex.Pattern.compile("state\\.place\\(\"([a-z.]+)\"\\)(?!\\.)").matcher(goals); int found = 0;
        while (place.find()) { found++; assertTrue(org.unallocated.map.Way.TOWN.contains(place.group(1)) || org.unallocated.map.Way.COPY.contains(place.group(1)), place.group(1)); } assertTrue(found > 7, "goals found: " + found);
    }
}
