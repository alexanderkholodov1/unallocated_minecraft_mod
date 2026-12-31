package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Fight;

/**
 * What somebody connected through the program types reaches the console of the server. It never asks for a command it has not shown, marks the ones not tried
 * yet, and understands a leading slash, capitals, accents, a missing word and small spelling mistakes.
 */
final class Console {
    static final int STEPS = 101, FIGURE = 102, DOOR = 103, RETURN = 104, PID = 7331, WATCHMAN = 7332;
    private static final List<String> COMMANDS = List.of("help", "ls", "cat", "ps", "kill", "limite", "medir", "whoami", "exit");
    /** Name, what reading it teaches, language key, lines, the line that matters, and the visit it first appears on. */
    private record File(String name, String fact, String key, int lines, int marked, int visit) {}
    private static final List<File> FILES = List.of(
        new File("LEEME.txt", RouteState.README, "shell.unallocated.readme.", 6, -1, 1),
        new File("ordenes.txt", RouteState.ORDERS, "shell.unallocated.orders.", 6, 4, 1),
        new File("registro.log", RouteState.LOG, "shell.unallocated.log.", 7, 5, 1),
        new File("zuri.rec", RouteState.TAPE, "shell.unallocated.tape.", 7, -1, 2));
    private Console() {}

    /** A first word that somebody in the town would only type to reach the console. */
    static boolean known(String line) { return COMMANDS.contains(clean(line).split(" ")[0]); }

    static String clean(String raw) {
        String plain = java.text.Normalizer.normalize(raw.strip().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return plain.replaceAll("^[/>$#\\s]+", "").replaceAll("[\"'`<>«»¿?¡!]+(?=\\s|$)|(?<=\\s|^)[\"'`«»¿¡]+", "").replaceAll("\\s+", " ").strip();
    }

    static void read(Route route, ServerPlayer p, String raw) {
        RouteState s = route.state; String line = clean(raw); if (line.isEmpty() && !raw.strip().equals("?")) return; if (line.isEmpty()) line = "help";
        if (s.fight == Fight.TALK) { route.fight.talk(p, raw.strip(), line); return; }
        Say.gap(p); Say.raw(p, "> " + raw.strip(), 0xFFFFFF);
        // Nothing leaks on a console that somebody is using: what it had to say on its own waits until this has been read.
        String[] words = line.split(" "); String command = command(words[0]);
        if (s.visit == 1 && s.knows(RouteState.NOTICED)) { if (command.equals("help")) Say.line(p, "shell.unallocated.help.cut", Say.LEAK); route.later(command.equals("help") ? 30 : 8, () -> route.caught(p)); return; }
        if (s.fight == Fight.SILENCE && route.fight.order(p, line) || s.fight == Fight.NONE && route.programs.order(p, line)) return;
        if (command.isEmpty() && file(s, line) != null) command = "cat";
        if (command.isEmpty() && s.visit > 1 && line.matches("\\d{3,5}")) command = "kill";
        if (!command.isEmpty() && !allowed(s, command)) command = "";
        if (command.equals("ps") || command.equals("kill")) s.known.add("used." + command);
        Say.gap(p);
        switch (command) {
            case "help" -> help(route, p);
            case "ls" -> list(s, p);
            case "cat" -> open(route, p, words);
            case "ps" -> processes(route, p);
            case "kill" -> kill(route, p, line);
            case "limite", "medir" -> Say.line(p, "shell.unallocated.locked", Say.GREY);
            case "whoami" -> Say.line(p, "shell.unallocated.whoami", Say.GREY, p.getGameProfile().name());
            case "exit" -> Say.line(p, "shell.unallocated.exit", Say.GREY);
            default -> { Say.line(p, "shell.unallocated.unknown", Say.GREY, words[0]); suggest(p); }
        }
    }
    /** What this visit has: reading first, its programs on the second, its orders once they have been seen. */
    private static boolean allowed(RouteState s, String command) {
        return switch (command) { case "ps", "kill" -> s.visit > 1; case "limite", "medir" -> s.knows(RouteState.OPTIONS); default -> true; };
    }

    static String command(String word) {
        String same = switch (word) {
            case "?", "ayuda", "man", "commands", "comandos" -> "help"; case "dir", "files", "list", "archivos", "ver" -> "ls";
            case "less", "more", "type", "open", "read", "leer", "abrir", "nano", "vim", "vi", "view" -> "cat";
            case "top", "htop", "tasklist", "procesos", "processes", "programas" -> "ps"; case "pkill", "killall", "stop", "taskkill", "detener", "matar", "apagar" -> "kill";
            case "limit", "set", "umbral", "threshold" -> "limite"; case "measure" -> "medir";
            case "quit", "logout", "salir" -> "exit"; default -> word; };
        if (COMMANDS.contains(same)) return same;
        for (String c : COMMANDS) if (c.length() > 2 && same.length() > 2 && distance(same, c) <= 1) return c;
        return "";
    }
    /** Its name, however it is written. */
    static boolean named(String line) { return java.util.Arrays.stream(line.split("[^a-z]+")).anyMatch(w -> w.length() >= 7 && distance(w, "reclaimer") <= 2); }
    /** The number in a line, or -1. */
    static int number(String line) { var m = java.util.regex.Pattern.compile("\\d{1,6}").matcher(line); return m.find() ? Integer.parseInt(m.group()) : -1; }
    /** Something that changes its orders: a limit, or a name to measure. A bare number or its bare name will do. */
    static boolean isOrder(String line) {
        String c = command(line.split(" ")[0]); return c.equals("limite") || c.equals("medir") || c.isEmpty() && (named(line) || line.matches("\\d+") && number(line) < 1000);
    }
    /** By name with or without its ending, or close enough to it. */
    private static File file(RouteState s, String text) {
        String name = text.contains("/") ? text.substring(text.lastIndexOf('/') + 1) : text; name = name.strip(); if (name.length() < 3) return null;
        String stem = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
        for (File f : FILES) {
            String whole = f.name().toLowerCase(Locale.ROOT); if (f.visit() > s.visit) continue;
            if (distance(whole.substring(0, whole.indexOf('.')), stem) <= 1 || distance(whole, name) <= 2 || f.fact().equals(stem)) return f;
        }
        return null;
    }
    static int distance(String a, String b) {
        int[] row = new int[b.length() + 1]; for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) { int left = row[0]; row[0] = i; for (int j = 1; j < row.length; j++) { int up = row[j]; row[j] = Math.min(Math.min(row[j], row[j - 1]) + 1, left + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); left = up; } }
        return row[b.length()];
    }


    static MutableComponent name(int number) { return Component.translatable("shell.unallocated.program." + number); }
    private static void command(RouteState s, ServerPlayer p, String c) {
        MutableComponent line = Say.text("shell.unallocated.help." + c, Say.WHITE); boolean fresh = List.of("ps", "kill").contains(c) && !s.knows("used." + c);
        p.sendSystemMessage(fresh ? line.append(Say.text("shell.unallocated.new", Say.YELLOW)) : line);
    }
    /** Only what can be used by now. */
    private static void help(Route route, ServerPlayer p) {
        RouteState s = route.state; for (String c : List.of("ls", "cat", "ps", "kill")) if (allowed(s, c)) command(s, p, c);
        if (s.fight == Fight.SILENCE) route.fight.choices(p); else if (s.off.contains(PID)) route.programs.options(p);
    }
    private static void list(RouteState s, ServerPlayer p) {
        for (File f : FILES) if (f.visit() <= s.visit) {
            MutableComponent line = Component.literal("  " + f.name()).withColor(Say.WHITE); p.sendSystemMessage(f.visit() > 1 && !s.knows(f.fact()) ? line.append(Say.text("shell.unallocated.new", Say.YELLOW)) : line);
        }
    }
    private static void open(Route route, ServerPlayer p, String[] words) {
        String asked = words[words.length - 1]; File f = file(route.state, asked);
        if (f == null) { Say.line(p, words.length > 1 ? "shell.unallocated.nofile" : "shell.unallocated.whichfile", Say.GREY, asked); list(route.state, p); return; }
        if (f.fact().equals(RouteState.TAPE)) { route.programs.tape(p); return; }
        // Prose has air between its paragraphs; a list is a list.
        for (int i = 0; i < f.lines(); i++) {
            if (i > 0 && (f.fact().equals(RouteState.README) || f.fact().equals(RouteState.ORDERS) && i == 4 || f.fact().equals(RouteState.LOG) && (i == 2 || i == 6))) Say.gap(p);
            if (f.fact().equals(RouteState.LOG) && i == f.marked()) signed(p);
            Say.line(p, f.key() + i, i == f.marked() ? Say.YELLOW : f.fact().equals(RouteState.ORDERS) && i == 5 ? Say.GREY : Say.WHITE, p.getGameProfile().name());
        }
        route.traveler(p).wait = 0; route.learn(p, f.fact());
    }
    /** When the player accepted the agreement, from the receipt on their own computer. Nobody else is shown it. */
    private static void signed(ServerPlayer p) {
        if (!p.level().getServer().isSingleplayerOwner(p.nameAndId())) return;
        try {
            new org.unallocated.contract.ContractStore(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()).read().ifPresent(receipt -> {
                var at = receipt.acceptedAt().atZone(java.time.ZoneId.systemDefault());
                Say.line(p, "shell.unallocated.log.signed", Say.WHITE, p.getGameProfile().name(), at.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), at.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
            });
        } catch (java.io.IOException unreadable) { org.unallocated.UnallocatedMod.LOGGER.warn("UNALLOCATED log: the receipt could not be read"); }
    }
    private static void processes(Route route, ServerPlayer p) {
        var numbers = new ArrayList<>(List.of(STEPS, FIGURE, DOOR, RETURN, PID)); if (route.state.visit > 2) numbers.add(WATCHMAN); // it acted once: now it can be seen
        for (int n : numbers) {
            boolean off = route.state.off.contains(n) || n == PID && route.state.fight == Fight.SILENCE;
            Say.line(p, "shell.unallocated.ps", off ? 0x6A6A6A : n == PID ? Say.YELLOW : Say.WHITE, n, name(n), Component.translatable(off ? "shell.unallocated.ps.off" : "shell.unallocated.ps." + n));
        }
        route.learn(p, RouteState.PID);
    }
    private static void kill(Route route, ServerPlayer p, String line) {
        int number = number(line);
        if (number < 0) number = named(line) ? PID : line.contains("vigil") ? WATCHMAN : line.contains("paso") ? STEPS : line.contains("figura") ? FIGURE : line.contains("puerta") ? DOOR : line.contains("regreso") ? RETURN : -1;
        if (number < 0) { Say.line(p, "shell.unallocated.kill.which", Say.GREY); return; }
        if (number != WATCHMAN && (number < STEPS || number > RETURN) && number != PID || number == WATCHMAN && route.state.visit < 3) { Say.line(p, "shell.unallocated.kill.wrong", Say.GREY, number); return; }
        if (route.state.fight == Fight.NONE || number <= RETURN) route.programs.kill(p, number); else route.fight.kill(p, number);
    }
    /** After something it does not understand: the one command that tells the others. */
    private static void suggest(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("shell.unallocated.try", Component.literal("help").withColor(Say.YELLOW)).withColor(Say.GREY));
    }
    /** What to type, for somebody who has been lost long enough. */
    static String next(RouteState s) {
        if (s.fight == Fight.BLIND) return "kill " + PID;
        if (s.fight != Fight.NONE || s.off.contains(PID)) return "";
        if (s.visit == 1) { if (s.known.isEmpty()) return "help"; for (File f : FILES) if (f.visit() == 1 && !s.knows(f.fact())) return "cat " + f.name(); return ""; }
        return !s.knows("used.ps") ? "ps" : "kill " + PID;
    }
}
