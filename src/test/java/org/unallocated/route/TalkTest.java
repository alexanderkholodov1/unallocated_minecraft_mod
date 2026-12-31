package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TalkTest {
    @Test void fortyThingsAPersonMightWrite() {
        String[][] all = {
            {"¿Quién eres?", "who"}, {"que eres", "who"}, {"eres un bot?", "who"}, {"quien sos", "who"}, {"¿Por qué haces esto?", "why"}, {"para que", "why"}, {"que quieres", "why"}, {"por qué a mí", "why"},
            {"donde esta kai", "friends"}, {"¿dónde están mis amigos?", "friends"}, {"que le hiciste a Zuri", "friends"}, {"noor sigue viva?", "friends"}, {"déjalos ir", "release"}, {"dejalos salir", "release"}, {"sácanos de aquí", "release"}, {"quiero salir", "release"}, {"libera a noor", "release"},
            {"cual es el limite", "limit"}, {"137", "limit"}, {"nadie llega a 137", "limit"}, {"cuanto miedo hace falta", "limit"}, {"te voy a apagar", "off"}, {"te voy a matar", "off"}, {"por que huiste", "off"}, {"¿quieres morir?", "off"},
            {"¿sientes algo?", "feel"}, {"estas vivo", "feel"}, {"sufres?", "feel"}, {"eres consciente", "feel"}, {"te duele", "feel"}, {"perdon", "sorry"}, {"puedo ayudarte", "sorry"}, {"lo siento", "sorry"},
            {"eres malo", "bad"}, {"monstruo", "bad"}, {"te odio", "bad"}, {"como te llamas", "name"}, {"Reclaimer", "name"}, {"hola", "hello"},
            {"tengo frio", ""}, {"jajaja", ""}, {"no se que decir", ""}, {"asdf", ""}};
        for (String[] each : all) assertEquals(each[1], Talk.topic(Console.clean(each[0])), each[0]);
    }
    /** What is offered is written for the player and then read here like anything else: each question has to get its own answer, in both languages. */
    @Test void everyOfferedQuestionGetsItsOwnAnswer() throws Exception {
        for (String language : new String[] {"es_ec", "en_us"}) try (var in = getClass().getResourceAsStream("/assets/unallocated/lang/" + language + ".json")) {
            var texts = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (String topic : Talk.OFFERED) { String line = texts.get("talk.unallocated.ask." + topic).getAsString(); assertEquals(topic, Talk.topic(Console.clean(line)), language + ": " + line); }
        }
    }
}
