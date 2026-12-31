package org.unallocated.map;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The corrupted copy: the same places at the same coordinates, copied badly, the way a save with broken chunks looks:
 * whole squares of world missing or a few blocks out of place, patches that lost their texture, blocks that took the
 * wrong kind, and the further from the town, the more it breaks up into the void. Nothing decays: it is not old, it is
 * wrong. The mine hangs from it as the shell of its own gallery.
 */
final class Pocket {
    private static final List<double[]> ROAD = Town.lanternRoad();
    static final int MIN_X = -150, MAX_X = 120, MIN_Z = 700, MAX_Z = 910;
    /** A square of the copy that goes wrong as one piece. */
    private static final int CELL = 8;
    private final Site source; private final ServerLevel target; private final MineShape shape; private final int drift; private int written;
    private final Map<Block, Block[]> rot = new HashMap<>();
    private final Map<Block, Double> ratios = new HashMap<>();

    Pocket(Site source, ServerLevel target, MineShape shape, int drift) {
        this.source = source; this.target = target; this.shape = shape; this.drift = drift;
        // Now and then a block is simply another one.
        put(0.04, Blocks.GRASS_BLOCK, Blocks.SMOOTH_STONE, Blocks.OAK_PLANKS, Blocks.DIRT);
        for (Block b : List.of(Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.DARK_OAK_LEAVES)) put(0.3, b, Blocks.AIR);
        for (Block b : List.of(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS)) put(0.08, b, Blocks.STONE_BRICKS, Blocks.AIR, Blocks.BOOKSHELF);
        for (Block b : List.of(Blocks.STONE_BRICKS, Blocks.COBBLESTONE)) put(0.08, b, Blocks.OAK_PLANKS, Blocks.DIRT, Blocks.AIR);
        put(1, Blocks.LANTERN, Blocks.SOUL_LANTERN);
        put(1, Blocks.WATER, Blocks.CONCRETE.pick(DyeColor.BLACK));
    }
    private void put(double ratio, Block from, Block... to) { rot.put(from, to); ratios.put(from, ratio); }

    /** 0 in the town and along the lantern road, growing to 1 and beyond where the world has fallen away. */
    static double decay(double x, double z) {
        double d = Math.hypot(x - Town.PLAZA_X, z - Town.PLAZA_Z) - 62;
        for (double[] p : ROAD) d = Math.min(d, Math.hypot(x - p[0], z - p[1]) - 20);
        return d / 46;
    }

    /** Nothing that has to be walked lies near this square: it may go missing or move. */
    private static boolean spare(int cellX, int cellZ) {
        double x = cellX * CELL + CELL / 2.0, z = cellZ * CELL + CELL / 2.0;
        if (Math.hypot(x - Town.PLAZA_X, z - Town.PLAZA_Z) < Town.PLAZA_R + 12 || Math.hypot(x - 28, z - 800) < 26 || Math.hypot(x - Town.CABIN_X - 3, z - Town.CABIN_Z - 3) < 15) return false;
        for (double[] p : ROAD) if (Math.hypot(x - p[0], z - p[1]) < 15) return false;
        return x < 52 || z < 790 || z > 890; // the gallery hangs under the rest
    }

    int build() {
        for (int x = MIN_X; x <= MAX_X; x++) for (int z = MIN_Z; z <= MAX_Z; z++) {
            double decay = decay(x, z) + (Site.noise(x, 0, z, 14) - 0.5) * 0.7; if (decay > 1.05) continue;
            int cellX = Math.floorDiv(x, CELL), cellZ = Math.floorDiv(z, CELL), lift = 0;
            double wrong = Site.hash(cellX, 1, cellZ);
            if (spare(cellX, cellZ)) {
                if (wrong < 0.09) continue; // that square was never written
                if (wrong < 0.2) lift = (Site.hash(cellX, 2, cellZ) < 0.5 ? -1 : 1) * (3 + (int) (Site.hash(cellX, 3, cellZ) * 5));
            }
            boolean blank = Site.hash(cellX, 4, cellZ) < 0.07; // that square lost its texture
            int ground = source.ground(x, z); double thick = 11 - 8 * Math.max(0, decay) + Site.noise(x, 9, z, 7) * 6;
            for (int y = (int) (ground - thick); y < ground + 30; y++) {
                if (decay > 0.35 && Site.noise(x, y * 1.5, z, 9) < (decay - 0.35) * 0.95) continue;
                copy(x, y, z, lift, blank, false);
            }
        }
        for (int x = 56; x <= MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 4; x++) for (int z = 798; z <= 888; z++) for (int y = MineShape.START_Y - 6; y < 125; y++) {
            var s = shape.nearest(x + 0.5, y, z + 0.5); if (s == null) continue;
            double side = Math.hypot(x + 0.5 - s.x(), z + 0.5 - s.z()), up = y - s.y();
            if (side < s.r() + 4 && up > -5 && up < 8 && target.isEmptyBlock(new BlockPos(x, y, z))) copy(x, y, z, 0, false, true);
        }
        // The boarded drift too, with the camp behind its boards. Where the shaft goes on in the living mine, here it is filled: this is what one lands on.
        for (int x = 74; x <= Cave.SHAFT_X + 4; x++) for (int z = Cave.DRIFT_Z - 6; z <= Cave.DRIFT_Z + 6; z++) for (int y = drift - 3; y <= drift + 7; y++) if (target.isEmptyBlock(new BlockPos(x, y, z))) copy(x, y, z, 0, false, true);
        for (int x = Cave.SHAFT_X; x <= Cave.SHAFT_X + 1; x++) for (int z = Cave.DRIFT_Z - 1; z <= Cave.DRIFT_Z; z++) for (int y = drift - 3; y < drift; y++) target.setBlock(new BlockPos(x, y, z), Site.pick(x, y, z, Blocks.COBBLESTONE, Blocks.STONE, Blocks.ANDESITE).defaultBlockState(), Site.FLAGS);
        return written;
    }

    /** @param exact the mine is the one thing it copied well: nobody who falls into it may notice yet */
    private void copy(int x, int y, int z, int lift, boolean blank, boolean exact) {
        BlockPos from = new BlockPos(x, y, z), pos = from.above(lift); BlockState state = source.level.getBlockState(from);
        if (state.isAir()) return;
        Block[] to = exact ? null : rot.get(state.getBlock());
        if (to != null && Site.hash(x, y, z) < ratios.get(state.getBlock())) state = to[(int) (Site.hash(z, y, x) * to.length)].withPropertiesOf(state);
        if (state.isAir() || !state.getFluidState().isEmpty()) return;
        // The two colours a game shows where it has no texture.
        if (blank && state.isSolidRender()) state = Blocks.CONCRETE.pick((x + y + z & 1) == 0 ? DyeColor.MAGENTA : DyeColor.BLACK).defaultBlockState();
        target.setBlock(pos, state, Site.FLAGS); written++;
        if (source.level.getBlockEntity(from) instanceof SignBlockEntity was && target.getBlockEntity(pos) instanceof SignBlockEntity copy) {
            copy.setText(was.getText(SignTextSlot.FRONT), SignTextSlot.FRONT); copy.setText(was.getText(SignTextSlot.BACK), SignTextSlot.BACK); copy.setWaxed(true);
        }
    }
}
