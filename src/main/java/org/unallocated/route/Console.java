package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/**
 * What is written in the chat of the damaged copy reaches the console of the server. It never asks for a command it has not shown, marks the ones not tried
 * yet, and understands a leading slash, capitals, accents, a missing word and small spelling mistakes.
 */
final class Console {
    static final int STEPS = 101, FIGURE = 102, DOOR = 103, PID = 7331, WATCHMAN = 7332;
    private static final List<String> COMMANDS = List.of("help", "ls", "cat", "ps", "kill", "limite", "medir", "whoami", "exit");
    /** Name, what reading it teaches, language key, lines, the line that matters, and after which lines there is air. */
    private record File(String name, String fact, String key, int lines, int marked, List<Integer> air) {}
    private static final List<File> FILES = List.of(
        new File("LEEME.txt", RouteState.README, "shell.unallocated.readme.", 5, -1, List.of(0, 1, 2, 3)),
        new File("procedimiento.txt", RouteState.STEPS, "shell.unallocated.steps.", 9, 5, List.of(0, 5, 7)),
        new File("registro.log", RouteState.LOG, "shell.unallocated.log.", 7, 2, List.of(2, 5)),
        new File("ficha_estudio.txt", RouteState.STUDIO, "shell.unallocated.studio.", 7, 4, List.of(0, 2, 3, 5)));
    /** The card of whoever made it is in a folder that only opens while it is not there to keep it shut. */
    private static boolean there(RouteState s, File f) { return !f.fact().equals(RouteState.STUDIO) || s.off.contains(PID) || s.knows(RouteState.STUDIO); }
    private Console() {}

    /** A first word that somebody in the town would only type to reach the console. */
    static boolean known(String line) { return COMMANDS.contains(clean(line).split(" ")[0]); }

    static String clean(String raw) {
        String plain = java.text.Normalizer.normalize(raw.strip().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return plain.replaceAll("^[/>$#\\s]+", "").replaceAll("[\"'`<>«»¿?¡!]+(?=\\s|$)|(?<=\\s|^)[\"'`«»¿¡]+", "").replaceAll("\\s+", " ").strip();
    }

    static void read(Route route, ServerPlayer p, String raw) {
        RouteState s = route.state; String line = clean(raw); if (line.isEmpty() && !raw.strip().equals("?")) return; if (line.isEmpty()) line = "help";
        if (s.fight == Fight.ASK) { route.fight.talk(p, raw.strip(), line); return; }
        Say.gap(p); Say.raw(p, "> " + raw.strip(), 0xFFFFFF);
        // Whoever writes again has finished reading: nobody waits for the time a slower reader would need.
        if (s.visit == 2 && !s.knows(RouteState.NOTICED) && s.knows(RouteState.README, RouteState.STEPS, RouteState.LOG)) route.traveler(p).pending = Math.min(route.traveler(p).pending, 30);
        if (s.visit == 3 && s.knows(RouteState.STUDIO)) route.programs.read(p);
        // Nothing leaks on a console that somebody is using: what it had to say on its own waits until this has been read.
        String[] words = line.split(" "); String command = command(words[0]);
        if (s.fight != Fight.NONE) { if (s.fight != Fight.STUN) Say.line(p, "shell.unallocated.cut", Say.GREY); else if (command.equals("help") || !route.fight.order(p, line)) route.fight.choices(p); return; }
        boolean early = s.visit == 2 && List.of("ps", "kill").contains(command); if (early && s.knows(RouteState.NOTICED)) { Say.gap(p); Say.line(p, "shell.unallocated.coming", Say.LEAK); route.later(24, () -> route.caught(p)); return; }
        if (command.isEmpty() && file(s, line) != null) command = "cat";
        if (command.isEmpty() && s.visit > 2 && line.matches("\\d{3,5}")) command = "kill";
        if (early || List.of("limite", "medir").contains(command)) command = "";
        if (command.equals("ps") || command.equals("kill")) { s.known.add("used." + command); if (s.visit > 3) s.known.add("used.last"); }
        Say.gap(p);
        switch (command) {
            case "help" -> help(route, p);
            case "ls" -> list(s, p);
            case "cat" -> open(route, p, words);
            case "ps" -> processes(route, p);
            case "kill" -> kill(route, p, line);
            case "whoami" -> Say.line(p, "shell.unallocated.whoami", Say.GREY, p.getGameProfile().name());
            case "exit" -> Say.line(p, "shell.unallocated.exit", Say.GREY);
            default -> { Say.line(p, "shell.unallocated.unknown", Say.GREY, words[0]); suggest(p); }
        }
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
            String whole = f.name().toLowerCase(Locale.ROOT); if (!there(s, f)) continue;
            if (distance(whole.substring(0, whole.indexOf('.')), stem) <= 1 || distance(whole, name) <= 2 || f.fact().equals(stem) || f.fact().equals(RouteState.STUDIO) && (stem.contains("ficha") || stem.contains("estudio")) || f.fact().equals(RouteState.LOG) && stem.equals("log")) return f;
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
    /** Only what can be used by now. Once it has noticed somebody, the list is longer, and it does not let them finish reading it. */
    private static void help(Route route, ServerPlayer p) {
        RouteState s = route.state; boolean found = s.visit == 2 && s.knows(RouteState.NOTICED); for (String c : List.of("ls", "cat", "ps", "kill")) if (s.visit > 2 || found || c.length() != 2 && c.length() != 4 || c.equals("ls")) command(s, p, c);
        if (found) route.reading.shown(p);
    }
    private static void list(RouteState s, ServerPlayer p) {
        for (File f : FILES) if (there(s, f)) { MutableComponent line = Component.literal("  " + f.name()).withColor(Say.WHITE); p.sendSystemMessage(f.fact().equals(RouteState.STUDIO) && !s.knows(f.fact()) ? line.append(Say.text("shell.unallocated.new", Say.YELLOW)) : line); }
    }
    private static void open(Route route, ServerPlayer p, String[] words) {
        String asked = words[words.length - 1]; File f = file(route.state, asked);
        if (f == null) { Say.line(p, words.length > 1 ? "shell.unallocated.nofile" : "shell.unallocated.whichfile", Say.GREY, asked); list(route.state, p); return; }
        String[] all = new String[f.lines()];
        for (int i = 0; i < f.lines(); i++) { all[i] = ProgramsScene.plain(f.key() + i); if (f.fact().equals(RouteState.LOG) && i == f.lines() - 1) signed(p); Say.line(p, f.key() + i, i == f.marked() ? Say.YELLOW : Say.WHITE, p.getGameProfile().name()); if (f.air().contains(i)) Say.gap(p); }
        Traveler t = route.traveler(p); if (route.state.visit == 2) t.pending = ReadingTime.ticks(all); // it says nothing while this can still be being read
        if (f.fact().equals(RouteState.STUDIO)) route.programs.reading(p, all); route.learn(p, f.fact());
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
        RouteState s = route.state; Say.line(p, "shell.unallocated.ps.head", Say.GREY);
        for (int n : List.of(STEPS, FIGURE, DOOR, PID, WATCHMAN)) {
            boolean off = s.off.contains(n), hidden = n == WATCHMAN && s.visit < 4;
            Say.line(p, "shell.unallocated.ps", off ? 0x6A6A6A : n >= PID ? Say.YELLOW : Say.WHITE, n, hidden ? Component.translatable("shell.unallocated.program.hidden") : name(n), Component.translatable(off ? "shell.unallocated.ps.off" : hidden ? "shell.unallocated.ps.hidden" : "shell.unallocated.ps." + n));
        }
        route.learn(p, RouteState.PID);
    }
    private static void kill(Route route, ServerPlayer p, String line) {
        int number = number(line);
        if (number < 0) number = named(line) ? PID : line.contains("vigil") && route.state.visit > 3 ? WATCHMAN : line.contains("paso") ? STEPS : line.contains("figura") ? FIGURE : line.contains("sacar") || line.contains("cabana") ? DOOR : -1;
        if (number < 0) { Say.line(p, "shell.unallocated.kill.which", Say.GREY); return; }
        if ((number < STEPS || number > DOOR) && number != PID && number != WATCHMAN) { Say.line(p, "shell.unallocated.kill.wrong", Say.GREY, number); return; }
        route.programs.kill(p, number);
    }
    /** After something it does not understand: the one command that tells the others. */
    private static void suggest(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("shell.unallocated.try", Component.literal("help").withColor(Say.YELLOW)).withColor(Say.GREY));
    }
    /** What to type, for somebody who has been lost long enough. */
    static String next(RouteState s) {
        if (s.fight != Fight.NONE || s.visit < 2) return "";
        if (s.visit == 2) { if (s.known.isEmpty() || s.knows(RouteState.NOTICED)) return "help"; for (File f : FILES) if (there(s, f) && !s.knows(f.fact())) return "cat " + f.name(); return "help"; }
        if (s.off.contains(PID)) return s.knows(RouteState.STUDIO) ? "" : "cat ficha_estudio.txt"; if (s.visit > 3) return s.knows("used.last") ? "kill " + WATCHMAN : "ps";
        return !s.knows("used.ps") ? "ps" : "kill " + (s.off.contains(DOOR) ? PID : DOOR);
    }
}
