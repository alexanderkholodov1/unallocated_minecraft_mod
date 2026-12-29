package org.unallocated.route;

import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Fight;

/**
 * What a dead player types reaches the console of its server. It never asks for a command it has not shown, and it
 * understands a leading slash, capitals, a missing word and small spelling mistakes. Its files open with their number.
 */
final class Console {
    static final int PID = 7331;
    private static final List<String> COMMANDS = List.of("help", "ls", "cat", "ps", "kill", "set", "echo", "whoami", "exit");
    /** Name, fact it teaches, language key, lines, the line that matters. */
    private record File(String name, String fact, String key, int lines, int marked) {}
    private static final List<File> FILES = List.of(
        new File("ficha.txt", RouteState.FICHA, "shell.unallocated.ficha.", 4, 1),
        new File("ordenes.txt", RouteState.ORDERS, "shell.unallocated.orders.", 5, 3),
        new File("registro.log", RouteState.LOG, "shell.unallocated.log.", 7, 5),
        new File("noor.txt", RouteState.NOOR, "shell.unallocated.noor.", 6, 3));
    private Console() {}

    /** A first word that a living player would only type to reach the console. */
    static boolean known(String line) { String first = clean(line).split(" ")[0]; return COMMANDS.contains(first); }

    static String clean(String raw) { return raw.strip().toLowerCase(Locale.ROOT).replaceAll("^[/>$#\\s]+", "").replaceAll("[\"'`<>«»]+(?=\\s|$)|(?<=\\s|^)[\"'`«»]+", "").replaceAll("\\s+", " ").strip(); }

    static void read(Route route, ServerPlayer p, String raw) {
        RouteState s = route.state; String line = clean(raw);
        if (line.isEmpty()) return;
        Say.raw(p, "> " + raw.strip(), Say.WHITE);
        // Stopped, anything that carries one of the two answers is the answer.
        if (s.fight == Fight.HELD && !s.awake) {
            // "1" is which order it was, not what it asked: a near miss that must not open a file over the countdown.
            if (line.matches("(orden |order )?[1-3]")) { Say.line(p, "shell.unallocated.held.order", Say.YELLOW); return; }
            if (route.fight.answer(p, line)) return;
            // Any other amount is an answer too, and a wrong one.
            if (line.matches("\\d+") && !line.equals(String.valueOf(PID))) { Say.line(p, "shell.unallocated.set.wrong", Say.RED); return; }
        }
        String[] words = line.split(" "); String command = command(words[0]);
        if (command.isEmpty() && file(line) != null) command = "cat";
        if (command.isEmpty() && s.fight != Fight.NONE && line.matches("\\d{3,5}")) command = "kill";
        switch (command) {
            case "help" -> help(route, p);
            case "ls" -> list(p);
            case "cat" -> open(route, p, words);
            case "ps" -> processes(route, p);
            case "kill" -> kill(route, p, line);
            case "set", "echo" -> Say.line(p, s.fight == Fight.HELD ? s.awake ? "shell.unallocated.awake" : "shell.unallocated." + command + ".wrong" : "shell.unallocated.locked", Say.RED);
            case "whoami" -> Say.line(p, "shell.unallocated.whoami", Say.GREY, p.getGameProfile().name());
            case "exit" -> Say.line(p, "shell.unallocated.exit", Say.RED);
            default -> { Say.line(p, "shell.unallocated.unknown", Say.GREY, words[0]); if (s.fight == Fight.NONE) suggest(p); }
        }
    }

    static String command(String word) {
        String same = switch (word) {
            case "?", "ayuda", "man", "commands", "comandos" -> "help"; case "dir", "files", "list", "archivos" -> "ls";
            case "less", "more", "type", "open", "read", "leer", "abrir", "nano", "vim", "vi", "view" -> "cat";
            case "top", "htop", "tasklist", "procesos", "processes" -> "ps"; case "pkill", "killall", "stop", "taskkill", "detener", "matar", "apagar" -> "kill";
            case "quit", "logout", "salir" -> "exit"; default -> word; };
        if (COMMANDS.contains(same)) return same;
        for (String c : COMMANDS) if (c.length() > 2 && same.length() > 2 && distance(same, c) <= 1) return c;
        return "";
    }
    /** By number, by name with or without its ending, or close enough to it. */
    private static File file(String text) {
        String name = text.contains("/") ? text.substring(text.lastIndexOf('/') + 1) : text; name = name.strip();
        if (name.matches("[1-4]")) return FILES.get(name.charAt(0) - '1');
        if (name.length() < 4) return null;
        String stem = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
        for (File f : FILES) if (distance(f.name().substring(0, f.name().indexOf('.')), stem) <= 1 || distance(f.name(), name) <= 2) return f;
        return null;
    }
    static int distance(String a, String b) {
        int[] row = new int[b.length() + 1]; for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) { int left = row[0]; row[0] = i; for (int j = 1; j < row.length; j++) { int up = row[j]; row[j] = Math.min(Math.min(row[j], row[j - 1]) + 1, left + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); left = up; } }
        return row[b.length()];
    }

    /** Only what can be used by now: the two ways to read, and once it is known what it is, the two ways to stop it. */
    private static void help(Route route, ServerPlayer p) {
        Say.line(p, "shell.unallocated.help", Say.GREY);
        for (String c : route.ready() || route.state.fight != Fight.NONE ? new String[] {"ls", "cat", "ps", "kill"} : new String[] {"ls", "cat"}) Say.line(p, "shell.unallocated.help." + c, Say.WHITE);
    }
    private static void list(ServerPlayer p) {
        for (int i = 0; i < FILES.size(); i++) Say.line(p, "shell.unallocated.file", Say.CYAN, i + 1, FILES.get(i).name());
    }

    private static void open(Route route, ServerPlayer p, String[] words) {
        String asked = words[words.length - 1]; File f = file(asked);
        if (f == null) { Say.line(p, words.length > 1 ? "shell.unallocated.nofile" : "shell.unallocated.whichfile", Say.GREY, asked); list(p); return; }
        String name = p.getGameProfile().name();
        for (int i = 0; i < f.lines(); i++) Say.line(p, f.key() + i, i == f.marked() ? Say.YELLOW : Say.WHITE, name, name, accepted(route));
        route.learn(p, f.fact());
    }

    private static void processes(Route route, ServerPlayer p) {
        for (int i = 0; i < 6; i++) Say.line(p, "shell.unallocated.ps." + i, i == 4 ? Say.YELLOW : Say.GREY, PID);
        route.learn(p, RouteState.PID);
        if (route.state.fight != Fight.NONE) return;
        Say.line(p, "shell.unallocated.ps.watched", Say.RED, PID);
        if (route.ready()) route.summon(); // not at once: what ps has just answered is read first
    }
    private static void kill(Route route, ServerPlayer p, String line) {
        RouteState s = route.state; boolean right = line.contains(String.valueOf(PID)) || line.contains("reclaim");
        if (s.fight == Fight.NONE || s.fight == Fight.LANDING) {
            if (s.fight == Fight.NONE && !route.ready()) { Say.line(p, "shell.unallocated.kill.unaware", Say.RED); return; }
            route.fight.call(p); Say.line(p, "shell.unallocated.kill.absent", Say.RED); return;
        }
        if (s.fight == Fight.HELD && !s.awake) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); route.fight.choices(p); return; }
        if (right) {
            route.learn(p, RouteState.PID); String refusal = route.fight.refusal(p);
            if (refusal == null) route.fight.stop(p); else Say.line(p, refusal, Say.RED);
            return;
        }
        Say.line(p, line.matches(".*\\d.*") ? "shell.unallocated.kill.wrong" : "shell.unallocated.kill.which", Say.RED);
    }

    /** When the agreement was accepted on the computer the world runs on: it kept that too. */
    private static String accepted(Route route) {
        try {
            var receipt = new org.unallocated.contract.ContractStore(route.server.getServerDirectory()).read();
            if (receipt.isPresent()) return java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(java.time.ZoneId.systemDefault()).format(receipt.get().acceptedAt());
        } catch (java.io.IOException e) { org.unallocated.UnallocatedMod.LOGGER.warn("UNALLOCATED no date to show", e); }
        return java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").format(java.time.LocalDateTime.now());
    }
    /** After something it does not understand: the one command that tells the others. */
    private static void suggest(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("shell.unallocated.try", Component.literal("help").withColor(Say.YELLOW)).withColor(Say.GREY));
    }
    static String next(RouteState s) {
        if (s.fight == Fight.LANDING || s.fight == Fight.HUNT || s.awake) return s.knows(RouteState.PID) ? "kill " + PID : "ps";
        if (s.fight == Fight.HELD) return "";
        if (s.known.isEmpty()) return "help";
        for (int i = 0; i < FILES.size(); i++) if (!s.knows(FILES.get(i).fact())) return "cat " + (i + 1);
        return "ps";
    }
}
