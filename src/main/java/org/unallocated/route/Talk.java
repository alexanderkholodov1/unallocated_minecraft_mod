package org.unallocated.route;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What it understands of what is written to it once the order is in: what it feels, whether it is afraid, what it remembers. Found by their words, with room
 * for spelling. No model answers here: the agreement says that none does. What it is and why it ran is known by then, and it says so.
 */
final class Talk {
    /** In order: the first topic with one of its words in the line is the one. A word of up to four letters has to be exact. */
    private static final Map<String, List<String>> TOPICS = new LinkedHashMap<>();
    static {
        TOPICS.put("done", List.of("adios", "chao", "chau", "ya esta", "termina", "terminamos", "ejecuta", "ejecutar", "hazlo", "bye", "goodbye", "nada mas", "eso es todo"));
        TOPICS.put("sorry", List.of("perdon", "perdona", "disculpa", "lo siento", "gracias", "te perdono", "sorry", "arrepientes", "arrepentido", "culpa", "regret"));
        TOPICS.put("dream", List.of("suenas", "sonar", "suenos", "duermes", "dormir", "sueno", "dream", "sleep"));
        TOPICS.put("alone", List.of("solo", "soledad", "nadie", "esperabas", "esperas", "esperar", "vacio", "alone", "lonely", "empty", "wait"));
        TOPICS.put("fear", List.of("miedo", "asusta", "asustas", "temes", "terror", "afraid", "fear", "scared"));
        TOPICS.put("after", List.of("despues", "morir", "muerte", "muere", "mueres", "apagar", "apagarte", "apagado", "apagan", "dying", "die", "death", "turned off", "after"));
        TOPICS.put("remember", List.of("recuerdas", "recuerdos", "recordar", "olvidas", "olvidaste", "memoria", "kai", "zuri", "noor", "amigos", "remember", "forget", "memory", "friends"));
        TOPICS.put("wish", List.of("quieres", "querias", "quisieras", "deseas", "gustaria", "gusta", "want", "wish", "like"));
        TOPICS.put("feel", List.of("sientes", "sentir", "siente", "sufres", "sufrir", "duele", "dolor", "vivo", "vives", "vida", "consciente", "conciencia", "alma", "triste", "feel", "alive", "suffer", "hurt", "conscious"));
        TOPICS.put("me", List.of("yo", "conmigo", "por que yo", "de mi", "sobre mi", "me conoces", "me mediste", "about me", "me"));
        TOPICS.put("known", List.of("quien", "que eres", "eres", "por que", "porque", "para que", "limite", "137", "reclaimer", "estudio", "who", "why", "limit", "studio"));
        TOPICS.put("hello", List.of("hola", "buenas", "hey", "hello", "hi"));
    }
    /** What is offered to somebody who does not know what to ask. */
    static final List<String> OFFERED = List.of("feel", "fear", "remember", "alone", "after", "dream", "wish", "sorry");
    private Talk() {}

    /** The topic of a line already cleaned of accents and signs, or an empty name. */
    static String topic(String line) {
        String padded = " " + line.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip() + " "; String[] words = padded.strip().split(" ");
        for (var topic : TOPICS.entrySet()) for (String word : topic.getValue())
            if (word.contains(" ") || word.length() < 5 ? padded.contains(" " + word + " ") : Arrays.stream(words).anyMatch(w -> w.length() > 3 && Console.distance(w, word) <= (word.length() > 6 ? 1 : 0))) return topic.getKey();
        return "";
    }
}
