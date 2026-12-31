package org.unallocated.route;

import java.util.List;
import java.util.Map;

/**
 * What was recorded of a person: where they were, where they looked and what their hands did, moment by moment, and then the same again. Positions are
 * blocks from the place where it plays. The world they moved through has changed since, so some of what they do no longer meets anything.
 */
record Tape(String name, String skin, int length, int speaks, List<Key> keys) {
    /** From this tick on: walking from here towards the next key, looking there, doing that. */
    record Key(int at, double x, double z, float yaw, float pitch, String act) {}
    record Frame(double x, double z, double lift, float yaw, float pitch, boolean crouch, boolean swing, boolean cut) {}

    static final Map<String, Tape> ALL = Map.of(
        // He gets up, goes to the tunnel he was digging, digs, says it, sets the last stone, and steps onto a road that is no longer there.
        "kai", new Tape("Kai", "soul_2", 230, 112, List.of(
            new Key(0, -5, 1, -90, 0, "walk"), new Key(34, 0, 0, 180, 40, "dig"), new Key(104, 0, 0, 180, 5, "stand"), new Key(146, 0, 0, 90, 60, "build"), new Key(176, -1, 0.5, 90, 0, "walk"), new Key(206, -4, 2, 90, 0, "fall"), new Key(224, -4, 2, 90, 0, "stand"))),
        // She sows a row, straightens up, goes to his door and knocks. Nobody opens.
        "zuri", new Tape("Zuri", "soul_3", 260, 176, List.of(
            new Key(0, -3, 2, 90, 60, "sow"), new Key(80, 1, 2, 90, 60, "stand"), new Key(94, 1, 2, 160, 0, "walk"), new Key(134, 3, -2, -90, 0, "knock"), new Key(172, 3, -2, -90, -8, "stand"), new Key(214, 3, -2, 20, 0, "stand"), new Key(236, 3, -2, 60, 0, "walk"), new Key(256, 0, 0, 60, 0, "stand"))),
        // She writes at a table, makes up her mind, and walks into a wall that was not in her way.
        "noor", new Tape("Noor", "soul_4", 240, 108, List.of(
            new Key(0, 0, 0, 90, 55, "write"), new Key(96, 0, 0, 90, 0, "stand"), new Key(136, 0, 0, 0, 0, "walk"), new Key(164, 0, 3, 0, 0, "bump"), new Key(228, 0, 3, 0, 20, "stand"))),
        // Somebody from another server, cutting down a tree that stood there and not here.
        "stranger", new Tape("\u2592\u2592\u2592\u2592\u2592", "soul_5", 220, 128, List.of(
            new Key(0, 0, 0, -90, 0, "chop"), new Key(50, 0, 0, -90, -35, "chop"), new Key(120, 0, 0, -90, -60, "stand"), new Key(156, 0, 0, 180, 0, "walk"), new Key(176, 0, -2, 180, 30, "sit"))));

    Frame frame(int time) {
        int t = Math.floorMod(time, length), skip = length * 2 / 5; if (t >= skip && t < skip + 9) t = skip; // a few frames are missing: it stays, and then it is further on
        int i = 0; while (i + 1 < keys.size() && keys.get(i + 1).at <= t) i++;
        Key a = keys.get(i), b = i + 1 < keys.size() ? keys.get(i + 1) : a; double k = b.at > a.at ? (t - a.at) / (double) (b.at - a.at) : 0, x = a.x + (b.x - a.x) * k, z = a.z + (b.z - a.z) * k, lift = 0;
        int since = t - a.at; float yaw = a.yaw, pitch = a.pitch; boolean swing = false, crouch = false;
        switch (a.act) {
            case "walk" -> yaw = (float) Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
            case "dig" -> swing = since % 7 == 0; case "chop" -> swing = since % 8 == 0; case "knock" -> swing = since % 6 == 0 && since / 18 % 2 == 0;
            case "build" -> { crouch = true; swing = since == 12; } case "sow" -> { crouch = since / 20 % 2 == 0; swing = since % 20 == 6; }
            case "write" -> { swing = since % 26 == 0; yaw += (float) Math.sin(since * 0.08) * 3; } case "bump" -> z -= 0.12 * Math.abs(Math.sin(since * 0.35)); case "sit" -> crouch = true;
            case "fall" -> lift = -0.05 * since * since; default -> { }
        }
        return new Frame(x, z, lift, yaw, pitch, crouch, swing, t >= length - 4);
    }
    boolean speaks(int time) { return Math.floorMod(time, length) == speaks; }
}
