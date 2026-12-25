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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;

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
