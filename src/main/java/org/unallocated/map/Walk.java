package org.unallocated.map;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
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
    private record Node(int x, int z, int half) {}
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
    /** What stops legs that go in a straight line from one place to another, up to {@code close} blocks before it, or null. */
    private @Nullable String blocked(Vec3 from, Vec3 to, double close) {
        double far = Math.hypot(to.x - from.x, to.z - from.z), feet = from.y;
        for (double d = 0; d <= far - close; d += 0.2) {
            int x = (int) Math.floor(from.x + (to.x - from.x) * d / far), z = (int) Math.floor(from.z + (to.z - from.z) * d / far); double best = 1e9;
            for (int half = (int) Math.round(feet * 2) + 2; half >= feet * 2 - 5; half--) if (seen.contains(new Node(x, z, half)) && Math.abs(half / 2.0 - feet) < Math.abs(best - feet)) best = half / 2.0;
            if (best > 1e8 && (at(x, (int) feet, z).is(BlockTags.LOGS) || at(x, (int) feet + 1, z).is(BlockTags.LOGS))) continue; // a tree: anyone walks round it
            if (best > 1e8) return x + ", " + (int) feet + ", " + z; feet = best;
        }
        return null;
    }
    /** Follows the arrow from a place to its goal. Returns what stopped it, or null when it gets there. */
    @Nullable String follow(Way way, Vec3 from, BlockPos goal, boolean byRoad) {
        Vec3 at = from; Node foot = reached(BlockPos.containing(at)); if (foot == null) return null; // nobody can stand there
        at = new Vec3(foot.x + 0.5, foot.half / 2.0, foot.z + 0.5);
        for (int steps = 0; steps < 2000; steps++) {
            Way.Next next = way.next(at, goal, byRoad); Vec3 to = Vec3.atBottomCenterOf(next.at()); double far = Math.hypot(to.x - at.x, to.z - at.z);
            boolean last = next.at().getX() == goal.getX() && next.at().getZ() == goal.getZ(); if (last && far < 1.8) return null;
            String stop = blocked(at, to, last ? 1.6 : 0); if (stop != null) return "blocked by " + stop + " at " + BlockPos.containing(at).toShortString() + " towards " + next.at().toShortString();
            // One stride, on the ground that is there.
            double go = Math.min(0.5, far) / Math.max(0.01, far); double x = at.x + (to.x - at.x) * go, z = at.z + (to.z - at.z) * go, y = at.y;
            for (int half = (int) Math.round(at.y * 2) + 2; half >= at.y * 2 - 5; half--) if (seen.contains(new Node((int) Math.floor(x), (int) Math.floor(z), half))) { y = half / 2.0; break; }
            at = new Vec3(x, y, z);
        }
        return "goes nowhere from " + BlockPos.containing(from).toShortString();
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
