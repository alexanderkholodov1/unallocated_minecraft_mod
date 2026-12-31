package org.unallocated.client.creature;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A taut thread made of short stretched segments: it sags a little in the middle and trembles, as if something at the
 * other end were listening. Model space: pixels, y down, the entity's feet at y = 24, world +z is model -z.
 */
public final class ThreadModel extends EntityModel<ThreadRenderState> {
    private static final int SEGMENTS = 11;
    private static final float LENGTH = 16F;
    private final ModelPart[] segments = new ModelPart[SEGMENTS];
    private final ModelPart knot;
    /** The strand that rises from the knot into the sky, where the Reclaimer listens. */
    private final ModelPart sky;

    public ThreadModel(ModelPart root) {
        super(root);
        for (int i = 0; i < SEGMENTS; i++) segments[i] = root.getChild("segment_" + i);
        knot = root.getChild("knot");
        sky = root.getChild("sky");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        for (int i = 0; i < SEGMENTS; i++)
            root.addOrReplaceChild("segment_" + i, CubeListBuilder.create().texOffs(0, 0).addBox(0F, -0.4F, -0.4F, LENGTH, 0.8F, 0.8F), PartPose.ZERO);
        root.addOrReplaceChild("sky", CubeListBuilder.create().texOffs(0, 0).addBox(0F, -0.6F, -0.6F, LENGTH, 1.2F, 1.2F), PartPose.ZERO);
        root.addOrReplaceChild("knot", CubeListBuilder.create().texOffs(0, 4).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 16);
    }

    /** Somebody standing with their arms a little away from the body, drawn in one line: x and height in blocks. */
    private static final float[][] BODY = {{-0.18F, 0.05F}, {-0.2F, 0.75F}, {-0.45F, 0.7F}, {-0.34F, 1.4F}, {-0.24F, 1.45F}, {-0.24F, 1.9F}, {0.24F, 1.9F}, {0.24F, 1.45F}, {0.34F, 1.4F}, {0.45F, 0.7F}, {0.2F, 0.75F}, {0.18F, 0.05F}};

    @Override
    public void setupAnim(ThreadRenderState state) {
        super.setupAnim(state);
        float tremble = Mth.sin(state.ageInTicks * 0.9F) * 0.25F; boolean strand = state.shape == org.unallocated.content.ThreadEntity.STRAND; knot.visible = strand;
        if (strand) {
            float sx = state.dx * 8F, sy = -state.dy * 8F, sz = -state.dz * 8F;
            float span = Mth.sqrt(sx * sx + sy * sy + sz * sz);
            float px = -sx, py = 14F - sy, pz = -sz;
            for (int i = 0; i < SEGMENTS; i++) {
                float t1 = (i + 1) / (float) SEGMENTS;
                float sag = Mth.sin(t1 * Mth.PI) * (span * 0.06F + tremble);
                float x = -sx + 2F * sx * t1, y = 14F - sy + 2F * sy * t1 + sag, z = -sz + 2F * sz * t1;
                segment(segments[i], px, py, pz, x, y, z);
                px = x; py = y; pz = z;
            }
            knot.y = 14F + span * 0.06F + tremble;
            knot.yRot = state.ageInTicks * 0.05F;
        } else for (int i = 0; i < SEGMENTS; i++) {
            float[] a = point(state, i, tremble), b = point(state, i + 1, tremble); segment(segments[i], a[0], a[1], a[2], b[0], b[1], b[2]);
        }
        float from = strand ? knot.y : state.shape == org.unallocated.content.ThreadEntity.RING ? 22F : 24F - 1.9F * 16F;
        float sway = Mth.sin(state.ageInTicks * 0.05F) * 6F;
        segment(sky, 0F, from, 0F, sway, from - 1400F, sway * 0.5F);
    }
    /** A corner of the ring or of the outline, in the model's pixels. */
    private static float[] point(ThreadRenderState state, int i, float tremble) {
        if (state.shape == org.unallocated.content.ThreadEntity.RING) { double a = i * 2 * Math.PI / SEGMENTS; return new float[] {(float) Math.cos(a) * 15F, 22F + tremble * 2, (float) Math.sin(a) * 15F}; }
        float[] p = BODY[i % BODY.length]; return new float[] {p[0] * 16F, 24F - p[1] * 16F + tremble * (i % 3 - 1), 0F};
    }

    private static void segment(ModelPart part, float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-3F) return;
        part.x = x0; part.y = y0; part.z = z0;
        part.yRot = (float) Math.asin(Mth.clamp(-dz / length, -1F, 1F));
        part.zRot = (float) Mth.atan2(dy, dx);
        part.xScale = length / LENGTH;
    }
}
