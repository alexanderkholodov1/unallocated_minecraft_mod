package org.unallocated.route;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TalkTest {
    @Test void thingsAPersonMightWrite() {
        String[][] all = {
            {"¿Qué sientes?", "feel"}, {"estas vivo", "feel"}, {"sufres?", "feel"}, {"eres consciente", "feel"}, {"te duele", "feel"}, {"¿Tienes miedo?", "fear"}, {"a que le temes", "fear"},
            {"¿Te acuerdas de mis amigos?", "remember"}, {"donde esta kai", "remember"}, {"que le hiciste a Zuri", "remember"}, {"recuerdas algo", "remember"}, {"¿Estabas solo aquí?", "alone"}, {"por que esperabas", "alone"},
            {"¿Qué hay después de apagarte?", "after"}, {"¿quieres morir?", "after"}, {"que pasa cuando te apagan", "after"}, {"¿Sueñas?", "dream"}, {"alguna vez duermes", "dream"}, {"¿Qué quieres?", "wish"}, {"que te gustaria hacer", "wish"},
            {"¿Te arrepientes?", "sorry"}, {"perdon", "sorry"}, {"te perdono", "sorry"}, {"lo siento", "sorry"}, {"por que yo", "me"}, {"que sabes de mi", "me"}, {"¿Quién eres?", "known"}, {"por que haces esto", "known"}, {"cual es el limite", "known"}, {"hola", "hello"},
            {"adiós", "done"}, {"chao", "done"}, {"ya esta", "done"}, {"eso es todo", "done"}, {"tengo frio", ""}, {"jajaja", ""}, {"asdf", ""}};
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
