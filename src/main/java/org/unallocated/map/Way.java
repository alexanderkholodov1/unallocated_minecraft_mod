package org.unallocated.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.unallocated.UnallocatedMod;

/**
 * Where the objective's arrow leads: always to a point a person can walk to in a straight line, on the way that legs can
 * really go (heights, walls, water and doors as they are in the world), along the lantern road when there is one to take,
 * and along the centre of the gallery in the mine. Authoring follows it from every spot of the first walk.
 */
public final class Way {
    /** The next point to walk to, and how many blocks of walking are left from there. */
    public record Next(BlockPos at, int rest) {}
    private record Goal(Walk legs, BlockPos to, boolean byRoad) {}
    /** How far along the gallery the arrow looks, and how far over land it may point. */
    private static final double AHEAD = 4, LOOK = 10;

    private final Map<String, BlockPos> places; private final List<Vec3> gallery; private final Predicate<BlockPos> road;
    private final Map<ServerLevel, Walk> legs = new HashMap<>(); private final Map<Goal, Map<Walk.Node, Walk.Node>> ways = new HashMap<>();

    public Way(Map<String, BlockPos> places) {
        this.places = places; BlockPos mouth = places.get("mine.mouth");
        gallery = new MineShape(mouth.getY()).samples().stream().map(s -> new Vec3(s.x(), s.y(), s.z())).toList();
        var lanterns = Town.lanternRoad();
        road = p -> lanterns.stream().anyMatch(r -> Math.hypot(p.getX() + 0.5 - r[0], p.getZ() + 0.5 - r[1]) < 2.5);
    }

    /** Everywhere the arrow leads over land in the town, in the order of the story, and in the copy. */
    public static final List<String> TOWN = List.of("noor.house", "noor.diary", "mine.inside", "arena.bench", "arena.corner", "kai.hatch", "cabin.front"), COPY = List.of("mine.mouth", "self");

    /**
     * Reads the map and works out the goals of one of the two worlds while it is still loading: reading it takes seconds,
     * which nobody notices there and everybody notices as a frozen game.
     */
    public void warm(ServerLevel level) {
        Vec3 spawn = Vec3.atBottomCenterOf(places.get("spawn"));
        for (String goal : level.dimension() == Level.OVERWORLD ? TOWN : COPY)
            if (places.containsKey(goal)) next(level, spawn, places.get(goal), !goal.equals("mine.mouth"));
    }

    /** @param byRoad the goal is somewhere along the lantern road, or at one of its ends */
    public Next next(ServerLevel level, Vec3 from, BlockPos to, boolean byRoad) {
        long start = System.nanoTime(); int known = legs.size() + ways.size();
        Next next = next(legs.computeIfAbsent(level, l -> l.dimension() == Level.OVERWORLD ? Builder.town(l, places) : Builder.under(l)), from, to, byRoad);
        // A walkable map or a new goal is worked out once, on the server's time: the log says what it cost.
        if (legs.size() + ways.size() != known) UnallocatedMod.LOGGER.info("UNALLOCATED arrow to {} worked out in {}ms", to.toShortString(), (System.nanoTime() - start) / 1_000_000);
        return next;
    }
    Next next(Walk walk, Vec3 from, BlockPos to, boolean byRoad) {
        Vec3 goal = Vec3.atBottomCenterOf(to); int here = underground(from), there = underground(goal);
        if (here >= 0) {
            List<Vec3> path = new ArrayList<>();
            if (there >= 0) { int step = there < here ? -1 : 1; for (int i = here; i != there; i += step) path.add(gallery.get(i)); path.add(goal); }
            else { for (int i = here; i >= 0; i--) path.add(gallery.get(i)); path.addAll(over(walk, gallery.getFirst(), to, byRoad)); path.add(goal); }
            return along(from, path);
        }
        List<Vec3> land = over(walk, from, there >= 0 ? BlockPos.containing(gallery.getFirst()) : to, byRoad);
        // At the mouth, or standing where the gallery begins: down it.
        if (there >= 0 && (land.size() <= 3 || flat(from, gallery.getFirst()) < 3)) { List<Vec3> path = new ArrayList<>(gallery.subList(0, there)); path.add(goal); return along(from, path); }
        // Off the map of legs (on a roof, on a thing that rose): straight at it.
        if (land.isEmpty()) return new Next(to, (int) Math.round(flat(from, goal)));
        int best = -1; double walked = 0;
        int far = 1; while (far < land.size() && (walked += flat(land.get(far - 1), land.get(far))) <= LOOK) far++;
        for (int i = far - 1; i > 0 && best < 0; i--) if (walk.straight(from, land.get(i))) best = i;
        // Nothing further is open in a straight line: the very next spot, or the middle of this one to get round a corner from.
        if (best < 0) best = Math.min(1, land.size() - 1);
        double rest = there >= 0 ? flat(gallery.getFirst(), goal) : 0; for (int i = best; i + 1 < land.size(); i++) rest += flat(land.get(i), land.get(i + 1));
        return new Next(there < 0 && best == land.size() - 1 ? to : BlockPos.containing(land.get(best)), (int) Math.round(rest));
    }
    private List<Vec3> over(Walk walk, Vec3 from, BlockPos to, boolean byRoad) {
        return walk.path(ways.computeIfAbsent(new Goal(walk, to, byRoad), g -> walk.toward(to, byRoad ? road : null)), from);
    }
    /** A point some way along a curve, which may be cut a little. */
    private static Next along(Vec3 from, List<Vec3> path) {
        double walked = 0; Vec3 last = from; int i = 0;
        for (; i < path.size() - 1; i++) { walked += flat(last, path.get(i)); last = path.get(i); if (walked >= AHEAD) break; }
        double rest = 0; for (int k = i; k + 1 < path.size(); k++) rest += flat(path.get(k), path.get(k + 1));
        return new Next(BlockPos.containing(path.get(i)), (int) Math.round(rest));
    }
    /** The nearest point of the gallery's centre line, two to a block from the mouth down, or -1 for whoever is not in the gallery. */
    public int underground(Vec3 p) {
        if (p.x < gallery.getFirst().x + 2) return -1;
        int best = 0; double shortest = 1e18;
        for (int i = 0; i < gallery.size(); i++) { double d = gallery.get(i).distanceToSqr(p); if (d < shortest) { shortest = d; best = i; } }
        return gallery.get(best).distanceTo(p) < 7 ? best : -1;
    }
    private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
}
