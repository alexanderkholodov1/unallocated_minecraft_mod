package org.unallocated.map;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Walks the finished map the way a player's legs can: steps and jumps of one block, ladders, water, doors, any drop.
 * Authoring fails when a place of the story cannot be reached, and names every hole that lets someone in but not out.
 */
final class Walk {
    /** Lower than this the story itself brings a lost player back to the road. */
    private static final int LOST = 66;
    record Node(int x, int z, int half) {}
    private final ServerLevel level; private final int minX, maxX, minZ, maxZ; private double climb = 1.05;
    private final Map<Node, List<Node>> back = new HashMap<>(); private final Set<Node> seen = new HashSet<>(), edges = new HashSet<>();

    Walk(ServerLevel level, int minX, int maxX, int minZ, int maxZ) { this.level = level; this.minX = minX; this.maxX = maxX; this.minZ = minZ; this.maxZ = maxZ; }

    private BlockState at(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }
    /** Height of the solid part of a block, or 0 when a body passes through it. */
    private double solid(int x, int y, int z) {
        BlockState s = at(x, y, z);
        if (s.isAir() || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock || s.getBlock() instanceof LadderBlock) return 0;
        var shape = s.getCollisionShape(level, new BlockPos(x, y, z)); return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }
    private boolean room(int x, double feet, int z, double height) {
        for (int y = (int) Math.floor(feet - 1); y < feet + height; y++) if (y + solid(x, y, z) > feet + 0.01 && solid(x, y, z) > 0) return false;
        return true;
    }
    private List<Node> next(Node n) {
        List<Node> out = new ArrayList<>(); double feet = n.half / 2.0; int here = (int) Math.floor(feet);
        boolean ladder = at(n.x, here, n.z).getBlock() instanceof LadderBlock || at(n.x, here - 1, n.z).getBlock() instanceof LadderBlock;
        if (at(n.x, here, n.z).getBlock() instanceof LadderBlock && room(n.x, feet + 1, n.z, 1.8)) out.add(new Node(n.x, n.z, n.half + 2));
        if (ladder && solid(n.x, here - 1, n.z) == 0) out.add(new Node(n.x, n.z, n.half - 2));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int x = n.x + d.getStepX(), z = n.z + d.getStepZ(); if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
            if (at(x, here, z).getBlock() instanceof LadderBlock && room(x, feet, z, 1.8)) out.add(new Node(x, z, here * 2));
            boolean floor = false;
            for (int y = here + 1; y > here - 40 && y > level.getMinY(); y--) {
                double h = solid(x, y, z); boolean water = h == 0 && !at(x, y, z).getFluidState().isEmpty(); if (h == 0 && !water) continue;
                floor = true; double top = y + (water ? 0.5 : h); if (top > feet + climb) continue;
                if (!room(x, Math.max(top, feet), z, 1.8) || top > feet && !room(n.x, top, n.z, 1.8)) { if (top <= feet) break; continue; }
                if (room(x, top, z, 1.8)) { out.add(new Node(x, z, (int) Math.round(top * 2))); break; }
                if (top <= feet) break;
            }
            if (!floor) edges.add(n);
        }
        return out;
    }
    /** Only what can be walked without ever pressing the jump key. */
    Walk noJump() { climb = 0.55; return this; }
    /** Everywhere legs can take a player from here. */
    Walk from(BlockPos start) {
        ArrayDeque<Node> queue = new ArrayDeque<>(); Node first = new Node(start.getX(), start.getZ(), start.getY() * 2);
        for (int half = start.getY() * 2 + 2; half > start.getY() * 2 - 8; half--) if (room(first.x, half / 2.0, first.z, 1.8) && !room(first.x, half / 2.0 - 0.5, first.z, 1.8)) { first = new Node(first.x, first.z, half); break; }
        queue.add(first); seen.add(first);
        while (!queue.isEmpty()) { Node n = queue.poll(); for (Node m : next(n)) { back.computeIfAbsent(m, k -> new ArrayList<>()).add(n); if (seen.add(m)) queue.add(m); } }
        return this;
    }
    private Node reached(BlockPos place) {
        for (Node n : seen) if (Math.abs(n.x - place.getX()) <= 1 && Math.abs(n.z - place.getZ()) <= 1 && Math.abs(n.half / 2.0 - place.getY()) <= 2.1) return n;
        return null;
    }
    /**
     * Where a body, shoulders and all, stands after moving its feet to a point nearby, or null when something stops it:
     * it walks on the highest ground under it and jumps up one block only when walking does not get it there.
     */
    private @Nullable Vec3 stride(Vec3 at, double x, double z) {
        for (double climb : new double[] {0.55, 1.05}) {
            double floor = Double.NaN;
            for (int k = 0; k < 4; k++) {
                int cx = (int) Math.floor(x + ((k & 1) == 0 ? -0.29 : 0.29)), cz = (int) Math.floor(z + ((k & 2) == 0 ? -0.29 : 0.29));
                for (int half = (int) Math.floor((at.y + climb) * 2); half >= at.y * 2 - 7; half--) if (seen.contains(new Node(cx, cz, half))) { if (!(half / 2.0 <= floor)) floor = half / 2.0; break; }
            }
            if (Double.isNaN(floor)) continue;
            boolean room = true;
            for (int k = 0; k < 4 && room; k++) room = room((int) Math.floor(x + ((k & 1) == 0 ? -0.29 : 0.29)), floor + 0.07, (int) Math.floor(z + ((k & 2) == 0 ? -0.29 : 0.29)), 1.73); // a carpet or a bed's edge is not a wall
            if (room) return new Vec3(x, floor, z);
        }
        return null;
    }
    /** Whether walking straight from one point gets to another. */
    boolean straight(Vec3 from, Vec3 to) {
        double far = Math.hypot(to.x - from.x, to.z - from.z); Vec3 at = from;
        for (double d = 0.2; d <= far && at != null; d += 0.2) at = stride(at, from.x + (to.x - from.x) * d / far, from.z + (to.z - from.z) * d / far);
        return at != null;
    }
    /** Follows the arrow from a place to its goal. Returns what stopped it, or null when it gets there. */
    @Nullable String follow(Way way, Vec3 from, BlockPos goal, boolean byRoad) {
        Node foot = reached(BlockPos.containing(from)); if (foot == null) return null; // nobody can stand there
        return follow(way, foot, goal, byRoad, new HashSet<>());
    }
    /** @param good positions, to a quarter of a block, from which this goal is already known to be reached */
    private @Nullable String follow(Way way, Node foot, BlockPos goal, boolean byRoad, Set<Long> good) {
        Set<Long> passed = new HashSet<>(); int again = 0;
        Vec3 at = new Vec3(foot.x + 0.5, foot.half / 2.0, foot.z + 0.5);
        for (int steps = 0; steps < 4000; steps++) {
            long here = (Math.round(at.x * 4) & 0xFFFFFF) << 40 | (Math.round(at.z * 4) & 0xFFFFFF) << 16 | (Math.round(at.y * 2) & 0xFFFF);
            if (good.contains(here)) { good.addAll(passed); return null; }
            if (!passed.add(here) && ++again > 500) break;
            Way.Next next = way.next(this, at, goal, byRoad); Vec3 to = Vec3.atBottomCenterOf(next.at()); double far = Math.hypot(to.x - at.x, to.z - at.z);
            boolean last = next.at().getX() == goal.getX() && next.at().getZ() == goal.getZ(); if (last && far < 1.8) { good.addAll(passed); return null; }
            // One step towards the arrow, sliding along whatever is in the way as the game does.
            double go = Math.min(0.25, far) / Math.max(0.01, far); double x = at.x + (to.x - at.x) * go, z = at.z + (to.z - at.z) * go;
            Vec3 moved = stride(at, x, z); if (moved == null && Math.abs(x - at.x) > 0.001) moved = stride(at, x, at.z); if (moved == null && Math.abs(z - at.z) > 0.001) moved = stride(at, at.x, z);
            if (moved == null) return "stops at " + BlockPos.containing(at).toShortString() + " towards " + next.at().toShortString();
            at = moved;
        }
        return "goes round in circles from " + foot.x + ", " + foot.half / 2 + ", " + foot.z;
    }
    /** How often the arrow swings by more than a quarter turn from one step to the next while someone obeys it: each one looks like a goal that moves. */
    List<String> swings(Way way, Vec3 from, BlockPos goal, boolean byRoad) {
        List<String> out = new ArrayList<>(); Vec3 at = from; double before = Double.NaN;
        for (int steps = 0; steps < 4000 && at != null; steps++) {
            Way.Next next = way.next(this, at, goal, byRoad); Vec3 to = Vec3.atBottomCenterOf(next.at()); double far = Math.hypot(to.x - at.x, to.z - at.z);
            if (Math.hypot(goal.getX() + 0.5 - at.x, goal.getZ() + 0.5 - at.z) < 3) break;
            double turn = Math.toDegrees(Math.atan2(to.z - at.z, to.x - at.x));
            if (!Double.isNaN(before) && far > 0.5 && Math.abs(net.minecraft.util.Mth.wrapDegrees(turn - before)) > 80) out.add(BlockPos.containing(at).toShortString() + " to " + next.at().toShortString());
            before = turn; double go = Math.min(0.25, far) / Math.max(0.01, far), x = at.x + (to.x - at.x) * go, z = at.z + (to.z - at.z) * go;
            Vec3 moved = stride(at, x, z); if (moved == null && Math.abs(x - at.x) > 0.001) moved = stride(at, x, at.z); if (moved == null && Math.abs(z - at.z) > 0.001) moved = stride(at, at.x, z); at = moved;
        }
        return out;
    }
    /** Every spot inside an area from which a player who only obeys the arrow never gets to the goal, each with why. */
    List<String> strays(Way way, BlockPos goal, boolean byRoad, Predicate<BlockPos> area) {
        List<String> out = new ArrayList<>(); Set<Long> good = new HashSet<>();
        for (Node n : seen) {
            BlockPos here = new BlockPos(n.x, n.half >> 1, n.z); if (!area.test(here)) continue;
            String stop = follow(way, n, goal, byRoad, good); if (stop != null) out.add("from " + here.toShortString() + ": " + stop);
        }
        out.sort(null); return out;
    }
    /**
     * For every spot that can reach a goal, the next spot on the cheapest walk there; a spot at the goal leads to itself.
     * A road is cheaper than open ground, a step up costs a little, and a fall that would hurt is never worth it.
     */
    Map<Node, Node> toward(BlockPos goal, @Nullable Predicate<BlockPos> road) {
        record Step(Node node, double cost) {}
        Map<Node, Node> toward = new HashMap<>(); Map<Node, Double> costs = new HashMap<>();
        var queue = new PriorityQueue<Step>((a, b) -> Double.compare(a.cost, b.cost));
        for (Node n : seen) if (Math.abs(n.x - goal.getX()) <= 1 && Math.abs(n.z - goal.getZ()) <= 1 && Math.abs(n.half / 2.0 - goal.getY()) <= 2.1) { toward.put(n, n); costs.put(n, 0.0); queue.add(new Step(n, 0)); }
        while (!queue.isEmpty()) {
            Step s = queue.poll(); if (s.cost > costs.get(s.node)) continue;
            double price = road == null || road.test(new BlockPos(s.node.x, s.node.half >> 1, s.node.z)) ? 1 : 1.7;
            for (Node m : back.getOrDefault(s.node, List.of())) {
                int up = s.node.half - m.half; double cost = s.cost + price + (up > 0 ? 0.6 : 0) + (up < -6 ? 1000 : 0);
                if (cost < costs.getOrDefault(m, 1e18)) { costs.put(m, cost); toward.put(m, s.node); queue.add(new Step(m, cost)); }
            }
        }
        return toward;
    }
    /** The spots from where a player stands to the goal, or none for one who is off the map of legs. */
    List<Vec3> path(Map<Node, Node> toward, Vec3 from) {
        List<Vec3> out = new ArrayList<>(); int x = (int) Math.floor(from.x), z = (int) Math.floor(from.z); Node n = null;
        for (int r = 0; r <= 1 && n == null; r++) for (int dx = -r; dx <= r && n == null; dx++) for (int dz = -r; dz <= r && n == null; dz++)
            for (int half = (int) Math.round(from.y * 2) + 1; half >= from.y * 2 - 4 && n == null; half--) if (toward.containsKey(new Node(x + dx, z + dz, half))) n = new Node(x + dx, z + dz, half);
        while (n != null && out.size() < 800) { out.add(new Vec3(n.x + 0.5, n.half / 2.0, n.z + 0.5)); Node next = toward.get(n); n = n.equals(next) ? null : next; }
        return out;
    }
    int size() { return seen.size(); }
    List<String> unreachable(Map<String, BlockPos> places) { return places.entrySet().stream().filter(e -> reached(e.getValue()) == null).map(e -> e.getKey() + " " + e.getValue().toShortString()).toList(); }
    /** Feet positions someone can get into and never out of. Stepping off into the void counts as a way out. */
    List<BlockPos> traps(BlockPos home) {
        ArrayDeque<Node> queue = new ArrayDeque<>(); Set<Node> free = new HashSet<>(); Node start = reached(home); if (start == null) return List.of(home);
        queue.add(start); free.add(start); queue.addAll(edges); free.addAll(edges);
        while (!queue.isEmpty()) for (Node m : back.getOrDefault(queue.poll(), List.of())) if (free.add(m)) queue.add(m);
        return seen.stream().filter(n -> !free.contains(n) && n.half >= 2 * LOST).map(n -> new BlockPos(n.x, n.half >> 1, n.z)).toList();
    }
}
