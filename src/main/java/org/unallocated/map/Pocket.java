package org.unallocated.map;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import org.unallocated.content.UnallocatedContent;

/**
 * The corrupted copy: the same places at the same coordinates, rotten, as a slab that breaks up into the void the
 * further it gets from the town. Under it there is nothing. The mine hangs from it as the shell of its own gallery.
 */
final class Pocket {
    private static final List<double[]> ROAD = Town.lanternRoad();
    static final int MIN_X = -150, MAX_X = 120, MIN_Z = 700, MAX_Z = 910;
    private final Site source; private final ServerLevel target; private final MineShape shape; private int written;
    private final Map<Block, Block[]> rot = new HashMap<>();
    private final Map<Block, Double> ratios = new HashMap<>();

    Pocket(Site source, ServerLevel target, MineShape shape) {
        this.source = source; this.target = target; this.shape = shape;
        put(0.34, Blocks.GRASS_BLOCK, UnallocatedContent.ROT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT);
        for (Block b : List.of(Blocks.DIRT, Blocks.DIRT_PATH, Blocks.FARMLAND)) put(0.4, b, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, UnallocatedContent.ROT);
        for (Block b : List.of(Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.DARK_OAK_LEAVES)) put(0.62, b, Blocks.AIR, Blocks.AIR, UnallocatedContent.WEB);
        for (Block b : List.of(Blocks.OAK_LOG, Blocks.BIRCH_LOG, Blocks.SPRUCE_LOG)) put(0.35, b, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.MANGROVE_ROOTS);
        for (Block b : List.of(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS)) put(0.3, b, Blocks.DARK_OAK_PLANKS, Blocks.STRIPPED_DARK_OAK_WOOD, Blocks.AIR);
        for (Block b : List.of(Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE)) put(0.45, b, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.TUFF);
        for (Block b : List.of(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE)) put(0.35, b, Blocks.COARSE_DIRT, Blocks.GRAVEL, UnallocatedContent.ROT);
        for (Block b : List.of(Blocks.STONE, Blocks.COBBLESTONE)) put(0.4, b, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.MOSSY_COBBLESTONE);
        for (Block b : List.of(Blocks.GLASS_PANE, Blocks.WALL_TORCH, Blocks.WHEAT, Blocks.CARROTS)) put(0.6, b, Blocks.AIR);
        for (Block b : List.of(Blocks.WOOL.pick(DyeColor.RED), Blocks.WOOL.pick(DyeColor.BLUE), Blocks.WOOL.pick(DyeColor.LIME), Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.WOOL.pick(DyeColor.WHITE))) put(0.5, b, Blocks.WOOL.pick(DyeColor.GRAY), Blocks.WOOL.pick(DyeColor.BLACK));
        put(1, Blocks.LANTERN, Blocks.SOUL_LANTERN);
        put(1, Blocks.WATER, UnallocatedContent.ROT, Blocks.CONCRETE.pick(DyeColor.BLACK));
    }
    private void put(double ratio, Block from, Block... to) { rot.put(from, to); ratios.put(from, ratio); }

    /** 0 in the town and along the lantern road, growing to 1 and beyond where the world has fallen away. */
    static double decay(double x, double z) {
        double d = Math.hypot(x - Town.PLAZA_X, z - Town.PLAZA_Z) - 62;
        for (double[] p : ROAD) d = Math.min(d, Math.hypot(x - p[0], z - p[1]) - 20);
        return d / 46;
    }

    int build() {
        for (int x = MIN_X; x <= MAX_X; x++) for (int z = MIN_Z; z <= MAX_Z; z++) {
            double decay = decay(x, z) + (Site.noise(x, 0, z, 14) - 0.5) * 0.7; if (decay > 1.05) continue;
            int ground = source.ground(x, z); double thick = 11 - 8 * Math.max(0, decay) + Site.noise(x, 9, z, 7) * 6;
            for (int y = (int) (ground - thick); y < ground + 30; y++) {
                if (decay > 0 && Site.noise(x, y * 1.5, z, 9) < decay * 0.95) continue;
                copy(x, y, z);
            }
        }
        for (int x = 56; x <= MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 4; x++) for (int z = 798; z <= 888; z++) for (int y = MineShape.START_Y - 6; y < 125; y++) {
            var s = shape.nearest(x + 0.5, y, z + 0.5); if (s == null) continue;
            double side = Math.hypot(x + 0.5 - s.x(), z + 0.5 - s.z()), up = y - s.y();
            if (side < s.r() + 4 && up > -5 && up < 8 && target.isEmptyBlock(new BlockPos(x, y, z))) copy(x, y, z);
        }
        return written;
    }

    private void copy(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z); BlockState state = source.level.getBlockState(pos);
        if (state.isAir()) return;
        Block[] to = rot.get(state.getBlock());
        if (to != null && Site.hash(x, y, z) < ratios.get(state.getBlock())) state = to[(int) (Site.hash(z, y, x) * to.length)].withPropertiesOf(state);
        else if (state.is(BlockTags.FLOWERS)) state = Blocks.DEAD_BUSH.defaultBlockState();
        if (state.isAir() || !state.getFluidState().isEmpty()) return;
        target.setBlock(pos, state, Site.FLAGS); written++;
        if (source.level.getBlockEntity(pos) instanceof SignBlockEntity from && target.getBlockEntity(pos) instanceof SignBlockEntity copy) {
            copy.setText(from.getText(SignTextSlot.FRONT), SignTextSlot.FRONT); copy.setText(from.getText(SignTextSlot.BACK), SignTextSlot.BACK); copy.setWaxed(true);
        }
    }
}
