package org.unallocated.route;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What it understands of what is written to it: nine or ten things, by their words, with room for spelling. Everything else it cannot measure, and says so.
 * No model answers here: the agreement says that none does.
 */
final class Talk {
    /** In order: the first topic with one of its words in the line is the one. A word of up to four letters has to be exact. */
    private static final Map<String, List<String>> TOPICS = new LinkedHashMap<>();
    static {
        TOPICS.put("sorry", List.of("perdon", "perdona", "disculpa", "ayudar", "ayudarte", "ayudo", "sorry", "help you", "lo siento", "gracias"));
        TOPICS.put("release", List.of("dejalos", "dejanos", "dejame", "sacanos", "sacalos", "sueltalos", "sueltanos", "liberalos", "liberanos", "libera", "salir", "leave", "release", "let them go", "let us go", "irme", "irnos"));
        TOPICS.put("friends", List.of("kai", "zuri", "noor", "amigos", "amigo", "amiga", "ellos", "friends", "others", "los demas"));
        TOPICS.put("feel", List.of("sientes", "sentir", "siente", "sufres", "sufrir", "duele", "dolor", "vivo", "vives", "vida", "consciente", "conciencia", "alma", "triste", "solo", "feel", "alive", "suffer", "hurt"));
        TOPICS.put("off", List.of("apagar", "apagarte", "apago", "apagado", "apagaban", "matar", "matarte", "mato", "morir", "muere", "muerte", "kill", "die", "shut", "huiste", "huir", "escapaste", "escapar", "run away", "escape"));
        TOPICS.put("limit", List.of("limite", "137", "numero", "limit", "number", "cuanto", "suficiente", "alcanza"));
        TOPICS.put("bad", List.of("malo", "mala", "monstruo", "cruel", "asesino", "odio", "maldito", "villano", "evil", "monster", "hate"));
        TOPICS.put("name", List.of("reclaimer", "llamas", "nombre", "name"));
        TOPICS.put("who", List.of("quien", "que eres", "eres", "who", "what are you"));
        TOPICS.put("why", List.of("por que", "porque", "para que", "motivo", "razon", "quieres", "haces", "why", "want", "pq"));
        TOPICS.put("hello", List.of("hola", "buenas", "hey", "hello", "hi"));
    }
    /** What is offered to somebody who does not know what to ask, in the order a talk would take: what it is, what it does, why it ran, whether it feels, and the friends. */
    static final List<String> OFFERED = List.of("who", "why", "off", "feel", "friends", "release", "limit");
    private Talk() {}

    /** The topic of a line already cleaned of accents and signs, or an empty name. */
    static String topic(String line) {
        String padded = " " + line.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip() + " "; String[] words = padded.strip().split(" ");
        for (var topic : TOPICS.entrySet()) for (String word : topic.getValue())
            if (word.contains(" ") || word.length() < 5 ? padded.contains(" " + word + " ") : Arrays.stream(words).anyMatch(w -> w.length() > 3 && Console.distance(w, word) <= (word.length() > 6 ? 2 : 1))) return topic.getKey();
        return "";
    }
}
