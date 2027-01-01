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
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Placement helpers that follow the natural ground. Nothing here levels a rectangle: every change fades into the land. */
final class Site {
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    final ServerLevel level;
    private final Map<Long, Integer> ground = new HashMap<>();
    /** Where feet stand on a column that was reshaped, half blocks included. */
    private final Map<Long, Double> surface = new HashMap<>();
    private final Set<Long> taken = new HashSet<>();
    private final Set<BlockPos> touched = new HashSet<>();
    private final List<Runnable> late = new ArrayList<>();

    Site(ServerLevel level) { this.level = level; }

    static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
    /** Stable noise in 0..1 for one block. */
    static double hash(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h ^= h >>> 32; h *= 0xD6E8FEB86659FD93L; h ^= h >>> 32; h *= 0xD6E8FEB86659FD93L; h ^= h >>> 32;
        return (h >>> 11) / (double) (1L << 53);
    }
    /** Smooth noise in 0..1 with features about {@code size} blocks wide. */
    static double noise(double x, double y, double z, double size) {
        double fx = x / size, fy = y / size, fz = z / size;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy), z0 = (int) Math.floor(fz);
        double tx = fade(fx - x0), ty = fade(fy - y0), tz = fade(fz - z0), sum = 0;
        for (int i = 0; i < 8; i++) sum += hash(x0 + (i & 1), y0 + (i >> 1 & 1), z0 + (i >> 2)) * ((i & 1) == 1 ? tx : 1 - tx)
            * ((i >> 1 & 1) == 1 ? ty : 1 - ty) * ((i >> 2) == 1 ? tz : 1 - tz);
        return sum;
    }
    private static double fade(double t) { return t * t * (3 - 2 * t); }
    static Block pick(int x, int y, int z, Block... blocks) { return blocks[(int) (hash(x, y, z) * blocks.length)]; }

    BlockState get(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }
    void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }
    void set(int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        level.setBlock(pos, state, FLAGS);
        if (!state.isAir()) touched.add(pos);
    }

    private static boolean plant(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || !s.isSolid() || s.is(Blocks.BAMBOO) || s.is(Blocks.CACTUS)
            || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
            || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BEE_NEST);
    }
    /** Height of the natural ground block, before anything was built on it. */
    int ground(int x, int z) {
        return ground.computeIfAbsent(key(x, z), k -> {
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            while (y > level.getMinY() && plant(get(x, y, z))) y--;
            return y;
        });
    }
    /** Average of the natural ground around a column. */
    double soft(double x, double z, int radius) {
        double sum = 0; int n = 0;
        for (int i = -radius; i <= radius; i += 2) for (int j = -radius; j <= radius; j += 2) { sum += ground((int) Math.floor(x) + i, (int) Math.floor(z) + j); n++; }
        return sum / n;
    }

    boolean free(int x, int z) { return !taken.contains(key(x, z)); }
    void take(int x, int z) { taken.add(key(x, z)); }

    /** Takes down whole trees that stand on or over a column, never half of one. */
    void clearAbove(int x, int z, int from) {
        for (int y = from; y < from + 34; y++) {
            BlockState s = get(x, y, z);
            if (s.isAir()) continue;
            if (trunk(s)) fell(new BlockPos(x, y, z)); else if (plant(s)) set(x, y, z, Blocks.AIR);
        }
    }
    /** Fills natural caves and shafts under the town: nobody should fall into a hole that is not part of the story. */
    int seal(int minX, int maxX, int minZ, int maxZ) {
        int filled = 0;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            List<Integer> around = new ArrayList<>(); for (int i = -8; i <= 8; i += 4) for (int j = -8; j <= 8; j += 4) around.add(ground(x + i, z + j));
            around.sort(null); int usual = around.get(around.size() / 2), top = ground(x, z);
            if (top < usual - 5) {
                boolean lake = !get(x, top + 1, z).getFluidState().isEmpty() && get(x, usual, z).isAir() && top > usual - 12;
                if (!lake) { for (int y = top; y < usual - 1; y++) set(x, y, z, Blocks.STONE); set(x, usual - 1, z, Blocks.DIRT); set(x, usual, z, Blocks.GRASS_BLOCK); ground.put(key(x, z), usual); top = usual; filled++; }
            }
            for (int y = top - 1; y > 20; y--) { BlockState s = get(x, y, z); if (s.isAir() || !s.getFluidState().isEmpty() || !s.isSolid()) { level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), FLAGS); filled++; } }
        }
        return filled;
    }
    /** Adds rock on top of a column, as part of the land from now on. */
    void raise(int x, int z, int top, Block block) {
        int natural = ground(x, z); clearAbove(x, z, natural + 1);
        for (int y = natural; y < top; y++) set(x, y, z, pick(x, y, z, Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.COBBLESTONE));
        set(x, top, z, block); ground.put(key(x, z), top);
    }
    /** Fells the tree rooted on this column, if there is one. */
    void thin(int x, int z) { int y = ground(x, z) + 1; BlockPos pos = new BlockPos(x, y, z); if (get(x, y, z).is(BlockTags.LOGS) && !touched.contains(pos)) fell(pos); }
    private static boolean trunk(BlockState s) { return s.is(BlockTags.LOGS) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK); }
    private void fell(BlockPos start) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start)); Set<BlockPos> logs = new HashSet<>(List.of(start));
        while (!queue.isEmpty() && logs.size() < 220) {
            BlockPos p = queue.poll();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1)))
                if (!logs.contains(q) && !touched.contains(q) && trunk(level.getBlockState(q))) { logs.add(q.immutable()); queue.add(q.immutable()); }
        }
        for (BlockPos p : logs) {
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-4, -2, -4), p.offset(4, 3, 4)))
                if (level.getBlockState(q).is(BlockTags.LEAVES) && !touched.contains(q)) level.setBlock(q, Blocks.AIR.defaultBlockState(), FLAGS);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        }
    }

    /** Reshapes one column so its walking surface is at {@code h}; half blocks become slabs so roads never need a jump. */
    void column(int x, int z, double h, Block top, Block slab) {
        int natural = ground(x, z), y = (int) Math.floor(h + 0.25), was = (int) Math.floor(surface(x, z)), low = Math.min(Math.min(natural, was), y);
        boolean half = slab != null && h + 0.25 - y >= 0.5;
        clearAbove(x, z, low + 1);
        for (int i = y + 1; i <= Math.max(natural, was) + 1; i++) set(x, i, z, Blocks.AIR); // whatever an earlier pass left here
        for (int i = low - 1; i < y; i++) set(x, i, z, Blocks.DIRT);
        surface.put(key(x, z), half ? y + 0.5 : y);
        set(x, y, z, top);
        if (half) set(x, y + 1, z, slab.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
    }
    /** Height of the ground as it is now: the natural one until something reshaped it. */
    double surface(int x, int z) { Double h = surface.get(key(x, z)); return h == null ? ground(x, z) : h; }
    /**
     * Takes every bank, gully and pit out of the open land of a rectangle: from anywhere to anywhere the ground rises or
     * drops at most one block every two. What is built stays as it is and the land goes to meet it; ponds stay ponds.
     */
    int relax(int minX, int maxX, int minZ, int maxZ) {
        int w = maxX - minX + 1, d = maxZ - minZ + 1, changed = 0; double[] now = new double[w * d], up = new double[w * d], low = new double[w * d]; boolean[] pond = new boolean[w * d];
        for (int i = 0; i < w; i++) for (int j = 0; j < d; j++) {
            int k = i * d + j, x = minX + i, z = minZ + j; now[k] = surface(x, z); pond[k] = free(x, z) && !get(x, (int) Math.floor(now[k]) + 1, z).getFluidState().isEmpty();
            boolean built = !free(x, z); up[k] = built ? now[k] : 1e6; low[k] = built ? now[k] : -1e6;
        }
        spread(up, low, w, d);
        for (int k = 0; k < now.length; k++) { double to = pond[k] ? now[k] : low[k] > up[k] ? (low[k] + up[k]) / 2 : Math.clamp(now[k], low[k], up[k]); up[k] = pond[k] ? 1e6 : to; low[k] = pond[k] ? -1e6 : to; }
        spread(up, low, w, d);
        for (int i = 1; i < w - 1; i++) for (int j = 1; j < d - 1; j++) {
            int k = i * d + j, x = minX + i, z = minZ + j; if (pond[k] || !free(x, z)) continue;
            int want = (int) Math.round((up[k] + low[k]) / 2); if (want != (int) Math.floor(now[k])) { column(x, z, want, Blocks.GRASS_BLOCK, null); changed++; }
        }
        return changed;
    }
    /** The highest and the lowest each spot may be for what stands around it, half a block to every step away. */
    private static void spread(double[] up, double[] low, int w, int d) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < w; i++) for (int j = 0; j < d; j++) { if (i > 0) near(up, low, i * d + j, (i - 1) * d + j); if (j > 0) near(up, low, i * d + j, i * d + j - 1); }
            for (int i = w - 1; i >= 0; i--) for (int j = d - 1; j >= 0; j--) { if (i < w - 1) near(up, low, i * d + j, (i + 1) * d + j); if (j < d - 1) near(up, low, i * d + j, i * d + j + 1); }
        }
    }
    private static void near(double[] up, double[] low, int k, int from) { up[k] = Math.min(up[k], up[from] + 0.5); low[k] = Math.max(low[k], low[from] - 0.5); }
    /** Eases the land around something built at height {@code h}: {@code t} is 0 beside it and 1 where the land is untouched. */
    void shoulder(int x, int z, double h, double t) {
        if (!free(x, z)) return;
        int natural = ground(x, z); double e = fade(Math.clamp(t, 0, 1)), want = h + (natural - h) * e;
        if (Math.abs(want - natural) < 0.5) return;
        column(x, z, want, Blocks.GRASS_BLOCK, null);
    }

    void sign(int x, int y, int z, BlockState state, String... keys) {
        set(x, y, z, state); BlockPos pos = new BlockPos(x, y, z);
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < 4; i++) lines.add(i >= keys.length ? Component.empty() : keys[i].startsWith("map.") ? Component.translatable(keys[i]) : Component.literal(keys[i]));
        late.add(() -> {
            if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) throw new IllegalStateException("No sign at " + pos + ": " + level.getBlockState(pos));
            boolean lit = keys.length > 0 && keys[0].endsWith(".claim"); var text = new SignText(lines, lines, lit ? DyeColor.WHITE : DyeColor.BLACK, lit);
            sign.setText(text, SignTextSlot.FRONT); sign.setText(text, SignTextSlot.BACK); sign.setWaxed(true);
        });
    }
    void post(int x, int y, int z, Direction reader, String... keys) {
        // On half a block a post hangs in the air: it gets a whole one.
        BlockState under = get(x, y - 1, z); if (under.hasProperty(BlockStateProperties.SLAB_TYPE)) set(x, y - 1, z, under.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        sign(x, y, z, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, switch (reader) { case SOUTH -> 0; case WEST -> 4; case NORTH -> 8; default -> 12; }), keys);
    }
    void wallSign(int x, int y, int z, Direction out, String... keys) {
        sign(x, y, z, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out), keys);
    }
    void later(Runnable action) { late.add(action); }

    /** Joins fences, panes and stairs, then writes signs and book stands. */
    void finish() {
        for (BlockPos pos : List.copyOf(touched)) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
            if (joined != state && !joined.isAir()) level.setBlock(pos, joined, FLAGS);
        }
        // A thing put on half a block shows daylight under it: on firm ground that half block is made whole.
        for (BlockPos pos : List.copyOf(touched)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof net.minecraft.world.level.block.SlabBlock && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM
                    && !level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.below()).isSolidRender())
                level.setBlock(pos, state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE), FLAGS);
        }
        // Whatever would fall in the game must not be found hanging.
        List<String> hanging = new ArrayList<>();
        for (BlockPos pos : List.copyOf(touched)) { BlockState state = level.getBlockState(pos); if (!state.isAir() && !state.is(Blocks.DIRT_PATH) && !state.canSurvive(level, pos)) hanging.add(state.getBlock().getDescriptionId() + " " + pos.toShortString()); }
        org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED map hanging={} {}", hanging.size(), hanging.subList(0, Math.min(12, hanging.size())));
        for (int x = -130; x <= 70; x++) for (int z = 720; z <= 900; z++) for (int y = ground(x, z) - 3; y < ground(x, z) + 14; y++) {
            BlockPos pos = new BlockPos(x, y, z); BlockState state = level.getBlockState(pos); if (state.isAir() || touched.contains(pos) || state.isSolidRender() || !state.getFluidState().isEmpty() || state.canSurvive(level, pos)) continue;
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
        }
        org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED map loose leaves={}", looseLeaves());
        late.forEach(Runnable::run);
    }
    /** Leaves that no trunk holds any more, because their tree was felled, are taken down as the game itself would in time: none hangs in the sky over the town. */
    private int looseLeaves() {
        Map<BlockPos, Integer> held = new HashMap<>(); Set<BlockPos> leaves = new HashSet<>(); ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (int x = -140; x <= 80; x++) for (int z = 710; z <= 905; z++) for (int y = Math.max(60, ground(x, z)); y < ground(x, z) + 34; y++) {
            BlockPos pos = new BlockPos(x, y, z); BlockState state = level.getBlockState(pos); if (state.isAir()) continue;
            if (state.is(BlockTags.LEAVES)) leaves.add(pos); else if (state.is(BlockTags.LOGS)) { held.put(pos, 0); queue.add(pos); }
        }
        while (!queue.isEmpty()) { BlockPos p = queue.poll(); int far = held.get(p); if (far >= 6) continue; for (Direction d : Direction.values()) { BlockPos q = p.relative(d); if (leaves.contains(q) && !held.containsKey(q)) { held.put(q, far + 1); queue.add(q); } } }
        int gone = 0; for (BlockPos pos : leaves) if (!held.containsKey(pos) && pos.getX() > -134 && pos.getX() < 74 && pos.getZ() > 716 && pos.getZ() < 899) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS); gone++; }
        return gone;
    }
}
