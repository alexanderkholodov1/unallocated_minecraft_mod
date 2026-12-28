package org.unallocated.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Where the objective's arrow leads: never at the goal through walls, always at the next point a person can walk
 * straight to. It knows the gallery, the lantern road, the fountain in front of the spawn, and the doors of the houses
 * with a bed. Authoring follows it over the finished map and fails when it leads into something.
 */
public final class Way {
    /** The next point to walk to, and how many blocks of walking are left from there. */
    public record Next(BlockPos at, int rest) {}
    /** A point of the way. A curve may be cut a little; a corner or a door has to be passed first. */
    private record Point(Vec3 at, boolean curve) {}
    /** Something to go round, in block bounds. A house also has the spot in front of its door. */
    private record Solid(int x0, int z0, int x1, int z1, @Nullable Vec3 step) {
        boolean holds(Vec3 p, double wall) { return p.x > x0 + wall && p.x < x1 + 1 - wall && p.z > z0 + wall && p.z < z1 + 1 - wall; }
        boolean crosses(Vec3 a, Vec3 b) { return crosses(a, b, 0); }
        /** Whether the straight line between two points goes through it, or closer than {@code room} to it. */
        boolean crosses(Vec3 a, Vec3 b, double room) {
            double from = 0, to = 1;
            for (int k = 0; k < 2; k++) {
                double p = k == 0 ? a.x : a.z, d = (k == 0 ? b.x : b.z) - p, low = (k == 0 ? x0 : z0) - room, high = 1 + room + (k == 0 ? x1 : z1);
                if (Math.abs(d) < 1e-6) { if (p <= low || p >= high) return false; continue; }
                from = Math.max(from, Math.min((low - p) / d, (high - p) / d)); to = Math.min(to, Math.max((low - p) / d, (high - p) / d));
            }
            return from < to;
        }
        /** The middle of the doorway, in the wall. */
        Vec3 door() { return new Vec3(Math.clamp(step.x, x0 + 0.5, x1 + 0.5), step.y, Math.clamp(step.z, z0 + 0.5, z1 + 0.5)); }
        Vec3 inside() { Vec3 out = step.subtract(door()).normalize(); return door().subtract(out); }
        /** Whether the straight line between a point inside and one outside goes through the doorway. */
        boolean through(Vec3 a, Vec3 b) {
            Vec3 door = door(); boolean north = Math.abs(step.z - door.z) > 0.1; double p = north ? a.z : a.x, d = (north ? b.z : b.x) - p;
            for (double face = -0.5; face <= 0.5; face++) {
                double t = ((north ? door.z : door.x) + face - p) / d; if (!(t <= 1)) return false; t = Math.max(0, t);
                if (Math.abs(north ? a.x + (b.x - a.x) * t - door.x : a.z + (b.z - a.z) * t - door.z) > 0.45) return false;
            }
            return true;
        }
    }
    /** How far along a curve the arrow looks, and how close is close enough to a corner. */
    private static final double AHEAD = 4, REACHED = 0.8;
    private static final Solid FOUNTAIN = new Solid(Town.PLAZA_X - 4, Town.PLAZA_Z - 4, Town.PLAZA_X + 4, Town.PLAZA_Z + 4, null);
    /** The lamp post beside Noor's door. The check of the finished map tells when it is not there any more. */
    private static final Solid LAMP = new Solid(32, 810, 32, 810, null);

    private final Map<String, BlockPos> places; private final Solid noor; private final List<Vec3> gallery, road;

    public Way(Map<String, BlockPos> places) {
        this.places = places; BlockPos mouth = places.get("mine.mouth"), house = places.get("noor.house");
        gallery = new MineShape(mouth.getY()).samples().stream().map(s -> new Vec3(s.x(), s.y(), s.z())).toList();
        road = Town.trace(Town.LANTERN_ROAD).stream().map(p -> new Vec3(p[0], house.getY(), p[1])).toList();
        noor = new Solid(Town.NOOR_X, Town.NOOR_Z, Town.NOOR_X + Town.NOOR_W - 1, Town.NOOR_Z + Town.NOOR_D - 1, Vec3.atBottomCenterOf(house.north()));
    }

    /** @param byRoad the goal is somewhere along the lantern road, or at one of its ends */
    public Next next(Vec3 from, BlockPos to, boolean byRoad) {
        List<Point> path = new ArrayList<>(); Vec3 goal = Vec3.atBottomCenterOf(to), last = from;
        Solid home = home(to); boolean entering = home != null && !home.holds(from, 0.9);
        // In the doorway, in line with it or right beside it: straight in.
        if (entering && (home.holds(from, 0) || !home.crosses(from, home.step)) && (home.through(from, home.inside()) || flat(from, home.step) < 1.6))
            return pick(from, List.of(new Point(home.door(), false), new Point(home.inside(), false), new Point(goal, false)));
        int here = underground(from), there = underground(goal);
        if (here >= 0 && there < 0) { for (int i = here; i >= 0; i--) path.add(new Point(gallery.get(i), true)); last = gallery.getFirst(); }
        for (Solid house : home == null || home == noor ? List.of(noor) : List.of(noor, home)) if (house.holds(last, 0) && !(house == home)) {
            if (!house.through(last, house.step)) path.add(new Point(house.inside(), false));
            path.add(new Point(house.step, false)); last = house.step;
        }
        if (here >= 0 && there >= 0) { int step = there < here ? -1 : 1; for (int i = here; i != there; i += step) path.add(new Point(gallery.get(i), true)); }
        else if (byRoad && (home == null || entering)) {
            Vec3 end = there >= 0 ? gallery.getFirst() : entering ? home.step : goal; int a = nearest(road, last, false), b = nearest(road, end, false), step = b < a ? -1 : 1;
            // From close by, no detour by the middle of the road.
            if (a != b && flat(last, end) > 8) { last = round(path, last, road.get(a), true, home, 0); for (int i = a + step; i != b; i += step) path.add(new Point(last = road.get(i), true)); }
            if (there >= 0) for (int i = 0; i < there; i++) path.add(new Point(last = gallery.get(i), true));
        }
        if (entering) {
            round(path, last, home.step, false, home, 0); path.add(new Point(home.inside(), false)); path.add(new Point(goal, false));
        } else if (home != null || here >= 0 && there >= 0) path.add(new Point(goal, false)); else round(path, last, goal, false, home, 0);
        return pick(from, path);
    }
    private static Next pick(Vec3 from, List<Point> path) {
        double walked = 0; Vec3 last = from; int i = 0;
        for (; i < path.size() - 1; i++) {
            Point p = path.get(i); walked += flat(last, p.at); last = p.at;
            if (p.curve ? walked >= AHEAD : flat(from, p.at) > REACHED) break;
        }
        double rest = 0; for (int k = i; k + 1 < path.size(); k++) rest += flat(path.get(k).at, path.get(k + 1).at);
        return new Next(BlockPos.containing(path.get(i).at), (int) Math.round(rest));
    }
    /** Adds the way from one point to another, round whatever stands between them. */
    private Vec3 round(List<Point> path, Vec3 from, Vec3 to, boolean curve, @Nullable Solid home, int turns) {
        List<Solid> solids = home == null || home == noor ? List.of(noor, FOUNTAIN, LAMP) : List.of(home, noor, FOUNTAIN, LAMP);
        for (Solid s : solids) {
            // Room for the shoulders, unless one of the two points is already closer than that.
            double room = s.holds(from, -0.6) || s.holds(to, -0.6) ? 0 : 0.6;
            if (turns > 5 || s.holds(from, 0) || s.holds(to, 0) || !s.crosses(from, to, room)) continue;
            Vec3 best = null; double shortest = 1e9;
            for (int k = 0; k < 4; k++) {
                Vec3 corner = new Vec3((k & 1) == 0 ? s.x0 - 1.2 : s.x1 + 2.2, to.y, (k & 2) == 0 ? s.z0 - 1.2 : s.z1 + 2.2);
                double length = flat(from, corner) + flat(corner, to) + (s.crosses(corner, to) ? 4 : 0);
                if (length < shortest && flat(from, corner) > 0.1 && !s.crosses(from, corner, room) && solids.stream().noneMatch(other -> other.holds(corner, -0.3))) { best = corner; shortest = length; }
            }
            if (best == null) continue;
            round(path, from, best, false, home, turns + 1); return round(path, best, to, curve, home, turns + 1);
        }
        path.add(new Point(to, curve)); return to;
    }
    /** The house a goal is in, when it is known. A world saved by an older version only knows Noor's. */
    private @Nullable Solid home(BlockPos goal) {
        if (noor.holds(Vec3.atBottomCenterOf(goal), 0)) return noor;
        for (int n = 0; places.get("bed." + n) != null; n++) if (goal.equals(places.get("bed." + n)) && places.containsKey("home." + n + ".step")) {
            BlockPos low = places.get("home." + n + ".low"), high = places.get("home." + n + ".high");
            return new Solid(low.getX(), low.getZ(), high.getX(), high.getZ(), Vec3.atBottomCenterOf(places.get("home." + n + ".step")));
        }
        return null;
    }
    /** The nearest point of the gallery's centre line, two to a block from the mouth down, or -1 for whoever is not in the gallery. */
    public int underground(Vec3 p) {
        if (p.x < gallery.getFirst().x + 2) return -1;
        int i = nearest(gallery, p, true); return gallery.get(i).distanceTo(p) < 7 ? i : -1;
    }
    private static int nearest(List<Vec3> line, Vec3 p, boolean height) {
        int best = 0; double shortest = 1e18;
        for (int i = 0; i < line.size(); i++) { double d = height ? line.get(i).distanceToSqr(p) : flat(line.get(i), p); if (d < shortest) { shortest = d; best = i; } }
        return best;
    }
    private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
}
