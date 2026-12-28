package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/**
 * What a dead player types reaches the console of its server. It never asks for a command it has not shown, and it
 * understands a leading slash, capitals, a missing word and small spelling mistakes.
 */
final class Console {
    static final int PID = 7331;
    private static final List<String> COMMANDS = List.of("help", "ls", "cat", "ps", "kill", "set", "echo", "whoami", "exit");
    private static final List<String> FILES = List.of("readme", "reclaim.cfg", "contract.txt", "reclaim.log", "noor.txt");
    private Console() {}

    /** A first word that a living player would only type to reach the console. */
    static boolean known(String line) { String first = clean(line).split(" ")[0]; return COMMANDS.contains(first) || first.equals("params"); }

    static String clean(String raw) { return raw.strip().toLowerCase(Locale.ROOT).replaceAll("^[/>$#\\s]+", "").replaceAll("[\"'`<>«»]+(?=\\s|$)|(?<=\\s|^)[\"'`«»]+", "").replaceAll("\\s+", " ").strip(); }

    static void read(Route route, ServerPlayer p, Traveler t, String raw) {
        RouteState s = route.state; String line = clean(raw);
        if (line.isEmpty()) return;
        Say.raw(p, "> " + raw.strip(), Say.WHITE);
        // Stopped, anything that carries one of the two answers is the answer.
        if (s.fight == Fight.HELD && !s.awake && route.fight.answer(p, line)) return;
        // The right idea before its time: say so, and never "I do not understand".
        if (line.contains("threshold") && s.fight != Fight.HELD) { Say.line(p, "shell.unallocated.locked", Say.RED); suggest(route, p, t); return; }
        String[] words = line.split(" "); String command = command(words[0]);
        if (command.isEmpty() && file(line) != null) command = "cat";
        if (command.isEmpty() && line.matches("\\d{2,5}")) command = "kill";
        switch (command) {
            case "help" -> help(p, t, s);
            case "ls" -> list(p, t);
            case "cat" -> open(route, p, t, words);
            case "ps" -> processes(route, p, t);
            case "kill" -> kill(route, p, t, line);
            case "set", "echo" -> Say.line(p, s.fight == Fight.HELD ? s.awake ? "shell.unallocated.awake" : "shell.unallocated." + command + ".wrong" : "shell.unallocated.locked", Say.RED);
            case "whoami" -> Say.line(p, "shell.unallocated.whoami", Say.GREY, p.getGameProfile().name(), t.depth());
            case "exit" -> Say.line(p, "shell.unallocated.exit", Say.RED);
            default -> { Say.line(p, "shell.unallocated.unknown", Say.GREY, words[0]); suggest(route, p, t); }
        }
    }

    private static String command(String word) {
        String same = switch (word) {
            case "?", "ayuda", "man", "commands", "comandos" -> "help"; case "dir", "files", "list" -> "ls";
            case "less", "more", "type", "open", "read", "leer", "abrir", "nano", "vim", "vi", "view" -> "cat";
            case "top", "htop", "tasklist", "procesos", "processes" -> "ps"; case "pkill", "killall", "stop", "taskkill", "detener", "matar" -> "kill";
            case "quit", "logout", "salir" -> "exit"; default -> word; };
        if (COMMANDS.contains(same)) return same;
        for (String c : COMMANDS) if (c.length() > 2 && same.length() > 2 && distance(same, c) <= 1) return c;
        return "";
    }
    private static String file(String text) {
        String name = text.contains("/") ? text.substring(text.lastIndexOf('/') + 1) : text; name = name.strip();
        if (name.isEmpty()) return null;
        for (String f : FILES) if (f.equals(name) || f.startsWith(name) && name.length() > 3 && !f.startsWith("reclaim")) return f;
        if (name.contains("cfg") || name.contains("config")) return "reclaim.cfg";
        if (name.contains("log")) return "reclaim.log";
        for (String f : FILES) if (distance(f, name) <= 2) return f;
        return name.startsWith("reclaim") ? "reclaim" : null;
    }
    static int distance(String a, String b) {
        int[] row = new int[b.length() + 1]; for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) { int left = row[0]; row[0] = i; for (int j = 1; j < row.length; j++) { int up = row[j]; row[j] = Math.min(Math.min(row[j], row[j - 1]) + 1, left + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); left = up; } }
        return row[b.length()];
    }

    private static void help(ServerPlayer p, Traveler t, RouteState s) {
        Say.line(p, "shell.unallocated.help", Say.GREY, t.depth());
        Say.line(p, "shell.unallocated.help.ls", Say.WHITE); Say.line(p, "shell.unallocated.help.cat", Say.WHITE);
        Say.line(p, "shell.unallocated.help.ps", t.depth() >= 3 ? Say.WHITE : Say.GREY); Say.line(p, "shell.unallocated.help.kill", t.depth() >= 3 ? Say.WHITE : Say.GREY);
        if (t.depth() < 3) Say.line(p, "shell.unallocated.help.deeper", Say.GREY, t.depth());
        list(p, t);
    }
    private static void list(ServerPlayer p, Traveler t) {
        for (String f : FILES) {
            boolean open = depth(f) <= t.depth();
            Say.line(p, open ? "shell.unallocated.file" : "shell.unallocated.file.deeper", open ? Say.CYAN : Say.GREY, f.equals("readme") ? "README" : f, depth(f));
        }
    }
    private static int depth(String file) { return file.equals("reclaim.log") || file.equals("noor.txt") ? 2 : 1; }

    private static void open(Route route, ServerPlayer p, Traveler t, String[] words) {
        String asked = words.length > 1 ? words[words.length - 1] : words[0]; String f = file(asked);
        // "cat reclaim" could be either: the one that opens here and is still unread.
        if ("reclaim".equals(f)) f = t.depth() >= 2 && route.state.knows(RouteState.LIMIT) ? "reclaim.log" : "reclaim.cfg";
        if (f == null) { Say.line(p, words.length > 1 ? "shell.unallocated.nofile" : "shell.unallocated.whichfile", Say.GREY, asked); list(p, t); return; }
        if (depth(f) > t.depth()) { Say.line(p, "shell.unallocated.denied", Say.RED, f, depth(f), t.depth()); return; }
        String key = "shell.unallocated." + f.replace(".txt", "").replace(".", "_") + ".";
        int lines = switch (f) { case "readme" -> 3; case "reclaim.cfg" -> 4; case "contract.txt" -> 3; case "reclaim.log" -> 4; default -> 4; };
        route.reads(t, java.util.stream.IntStream.range(0, lines).mapToObj(i -> key + i).toArray(String[]::new));
        for (int i = 0; i < lines; i++) Say.line(p, key + i, i == marked(f) ? Say.YELLOW : f.equals("noor.txt") || f.equals("readme") ? Say.WHITE : Say.GREY);
        switch (f) {
            case "reclaim.cfg" -> route.learn(p, RouteState.LIMIT); case "contract.txt" -> route.learn(p, RouteState.CONTRACT);
            case "reclaim.log" -> route.learn(p, RouteState.LOG); case "noor.txt" -> route.learn(p, RouteState.NAME); default -> { }
        }
        if (t.depth() == 1 && !route.state.knows(RouteState.LIMIT, RouteState.CONTRACT) || t.depth() == 2 && !route.state.knows(RouteState.LOG, RouteState.NAME)) suggest(route, p, t);
    }
    private static int marked(String file) { return switch (file) { case "reclaim.cfg" -> 2; case "contract.txt" -> 1; case "reclaim.log" -> 3; case "noor.txt" -> 2; default -> -1; }; }

    private static void processes(Route route, ServerPlayer p, Traveler t) {
        if (t.depth() < 3) { Say.line(p, "shell.unallocated.denied", Say.RED, "ps", 3, t.depth()); return; }
        for (int i = 0; i < 6; i++) Say.line(p, "shell.unallocated.ps." + i, i == 4 ? Say.YELLOW : Say.GREY, PID);
        route.learn(p, RouteState.PID); route.fight.call(p);
    }
    private static void kill(Route route, ServerPlayer p, Traveler t, String line) {
        RouteState s = route.state; boolean right = line.contains(String.valueOf(PID)) || line.contains("reclaim");
        if (t.depth() < 3) { Say.line(p, "shell.unallocated.denied", Say.RED, "kill", 3, t.depth()); return; }
        if (s.fight == Fight.NONE || s.fight == Fight.LANDING) { route.fight.call(p); Say.line(p, "shell.unallocated.kill.absent", Say.RED); return; }
        if (s.fight == Fight.HELD && !s.awake) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); route.fight.choices(p); return; }
        if (right) {
            route.learn(p, RouteState.PID); String refusal = route.fight.refusal(p);
            if (refusal == null) route.fight.stop(p); else Say.line(p, refusal, Say.RED);
            return;
        }
        Say.line(p, line.matches(".*\\d.*") ? "shell.unallocated.kill.wrong" : "shell.unallocated.kill.which", Say.RED); suggest(route, p, t);
    }

    /** After anything that led nowhere: one line that would work right now. */
    static void suggest(Route route, ServerPlayer p, Traveler t) {
        String next = next(route.state, t); if (!next.isEmpty()) p.sendSystemMessage(Component.translatable("shell.unallocated.try", Component.literal(next).withColor(Say.YELLOW)).withColor(Say.GREY));
    }
    static String next(RouteState s, Traveler t) {
        if (s.fight == Fight.LANDING || s.fight == Fight.HUNT || s.awake) return s.knows(RouteState.PID) ? "kill " + PID : "ps";
        if (s.fight == Fight.HELD) return "";
        List<String> files = new ArrayList<>();
        if (!s.knows(RouteState.LIMIT)) files.add("cat reclaim.cfg"); if (!s.knows(RouteState.CONTRACT)) files.add("cat contract.txt");
        if (files.isEmpty() && t.depth() >= 2) { if (!s.knows(RouteState.LOG)) files.add("cat reclaim.log"); if (!s.knows(RouteState.NAME)) files.add("cat noor.txt"); }
        return !files.isEmpty() ? files.getFirst() : t.depth() >= 3 ? "ps" : "";
    }
}
