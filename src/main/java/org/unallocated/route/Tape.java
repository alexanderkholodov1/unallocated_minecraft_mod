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
    record Frame(double x, double z, double lift, float yaw, float pitch, org.unallocated.content.ArtifactPose.Act act, boolean cut) {}

    static final Map<String, Tape> ALL = Map.of(
        // He gets up, goes to the tunnel he was digging, digs, says it, sets the last stone, and steps onto a road that is no longer there.
        "kai", new Tape("Kai", "soul_2", 230, 112, List.of(
            new Key(0, -5, 1, -90, 0, "walk"), new Key(34, 0, 0, 180, 40, "dig"), new Key(104, 0, 0, 180, 5, "stand"), new Key(146, 0, 0, 90, 60, "build"), new Key(176, -1, 0.5, 90, 0, "walk"), new Key(206, -4, 2, 90, 0, "fall"), new Key(224, -4, 2, 90, 0, "stand"))),
        // She comes running, crouches into a corner and pushes, and goes down through the floor a little. Then she is back where she began.
        "zuri", new Tape("Zuri", "soul_3", 240, 96, List.of(
            new Key(0, -6, 2, -90, 0, "walk"), new Key(44, 2, 0, -135, 0, "stand"), new Key(60, 2, 0, -135, 30, "crouch"), new Key(120, 2, 0, -135, 30, "sink"), new Key(206, 2, 0, -135, 30, "stand"), new Key(214, 2, 0, 90, 0, "walk"))),
        // She carries a flower to where there used to be ground in front of a door, puts it down, steps back to look at it, and goes for another.
        "noor", new Tape("Noor", "soul_4", 240, 118, List.of(
            new Key(0, -4, -2, 0, 0, "walk"), new Key(50, 0, 1, 0, 50, "stand"), new Key(74, 0, 1, 0, 60, "build"), new Key(100, 0, 1, 0, 30, "stand"), new Key(112, 0, 1, 0, 0, "walk"), new Key(128, 0, -0.5, 0, 15, "stand"), new Key(190, 0, -0.5, 0, 0, "walk"))),
        // Somebody from another server, cutting down a tree that stood there and not here.
        "stranger", new Tape("\u2592\u2592\u2592\u2592\u2592", "soul_5", 220, 128, List.of(
            new Key(0, 0, 0, -90, 0, "chop"), new Key(50, 0, 0, -90, -35, "chop"), new Key(120, 0, 0, -90, -60, "stand"), new Key(156, 0, 0, 180, 0, "walk"), new Key(176, 0, -2, 180, 30, "stand"))));

    Frame frame(int time) {
        int t = Math.floorMod(time, length), skip = length * 2 / 5; if (t >= skip && t < skip + 9) t = skip; // a few frames are missing: it stays, and then it is further on
        int i = 0; while (i + 1 < keys.size() && keys.get(i + 1).at <= t) i++;
        Key a = keys.get(i), b = i + 1 < keys.size() ? keys.get(i + 1) : a; double k = b.at > a.at ? (t - a.at) / (double) (b.at - a.at) : 0, x = a.x + (b.x - a.x) * k, z = a.z + (b.z - a.z) * k, lift = 0;
        int since = t - a.at; float yaw = a.yaw, pitch = 0;
        switch (a.act) {
            case "walk" -> yaw = (float) Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
            case "write" -> yaw += (float) Math.sin(since * 0.08) * 3; case "bump" -> z -= 0.12 * Math.abs(Math.sin(since * 0.35));
            case "fall" -> lift = -0.05 * since * since; case "sink" -> lift = -Math.min(1.3, since * 0.016); default -> { }
        }
        return new Frame(x, z, lift, yaw, pitch, org.unallocated.content.ArtifactPose.Act.valueOf(a.act.equals("sink") ? "CROUCH" : a.act.toUpperCase(java.util.Locale.ROOT)), t >= length - 4);
    }
    boolean speaks(int time) { return Math.floorMod(time, length) == speaks; }
}
