package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * What the author has approved stays word for word, and what the author has turned down does not come back. Rewriting an approved text breaks the build on purpose:
 * {@code approved-texts.json} only changes together with the author's yes to the new words.
 */
class ApprovedTextsTest {
    private static com.google.gson.JsonObject json(Path file) throws IOException { return com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject(); }

    @Test void approvedTextsAreUntouched() throws IOException {
        var texts = json(Path.of("src/main/resources/assets/unallocated/lang/es_ec.json")); List<String> wrong = new ArrayList<>();
        for (var each : json(Path.of("src/test/resources/approved-texts.json")).getAsJsonObject("approved").entrySet())
            if (!each.getValue().equals(texts.get(each.getKey()))) wrong.add(each.getKey() + " was approved as: " + each.getValue().getAsString());
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @Test void turnedDownWordsStayOut() throws IOException {
        var rejected = json(Path.of("src/test/resources/approved-texts.json")).getAsJsonArray("rejected"); List<String> wrong = new ArrayList<>();
        try (var files = Files.list(Path.of("src/main/resources/assets/unallocated/lang"))) {
            for (Path file : files.toList()) for (var text : json(file).entrySet()) for (var words : rejected)
                if (text.getValue().getAsString().toLowerCase(Locale.ROOT).contains(words.getAsString().toLowerCase(Locale.ROOT))) wrong.add(file.getFileName() + " " + text.getKey() + ": " + words.getAsString());
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }
}
