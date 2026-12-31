package org.unallocated.client.creature;

import static org.unallocated.content.ArtifactPose.*;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Vector3f;

/** Somebody's body with every joint a player's lacks: waist, neck, elbows and knees. It wears any skin, both of its layers, cut where the joints are. */
public final class ArtifactModel extends EntityModel<ArtifactRenderState> {
    private final ModelPart all, waist, chest, head; private final ModelPart[] upper = new ModelPart[2], fore = new ModelPart[2], thigh = new ModelPart[2], shin = new ModelPart[2];

    public ArtifactModel(ModelPart root) {
        super(root); all = root.getChild("all"); waist = all.getChild("waist"); chest = waist.getChild("chest"); head = chest.getChild("head");
        for (int i = 0; i < 2; i++) { upper[i] = chest.getChild("upper_" + i); fore[i] = upper[i].getChild("fore"); thigh[i] = all.getChild("thigh_" + i); shin[i] = thigh[i].getChild("shin"); }
    }
    private static CubeListBuilder piece(int u, int v, int overU, int overV, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d).texOffs(overU, overV).addBox(x, y, z, w, h, d, new CubeDeformation(0.25F));
    }
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition(); PartDefinition all = mesh.getRoot().addOrReplaceChild("all", CubeListBuilder.create(), PartPose.offset(0, 12, 0));
        PartDefinition waist = all.addOrReplaceChild("waist", piece(16, 22, 16, 38, -4, -6, -2, 8, 6, 4), PartPose.ZERO), chest = waist.addOrReplaceChild("chest", piece(16, 16, 16, 32, -4, -6, -2, 8, 6, 4), PartPose.offset(0, -6, 0));
        chest.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8).texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.5F)), PartPose.offset(0, -6, 0));
        for (int i = 0; i < 2; i++) {
            int armU = i == 0 ? 40 : 32, armV = i == 0 ? 16 : 48, sleeveU = i == 0 ? 40 : 48, sleeveV = i == 0 ? 32 : 48, legU = i == 0 ? 0 : 16, legV = i == 0 ? 16 : 48, side = i == 0 ? -1 : 1;
            chest.addOrReplaceChild("upper_" + i, piece(armU, armV, sleeveU, sleeveV, i == 0 ? -3 : -1, -2, -2, 4, 6, 4), PartPose.offset(5 * side, -4, 0)).addOrReplaceChild("fore", piece(armU, armV + 6, sleeveU, sleeveV + 6, -2, 0, -2, 4, 6, 4), PartPose.offset(side, 4, 0));
            all.addOrReplaceChild("thigh_" + i, piece(legU, legV, 0, i == 0 ? 32 : 48, -2, 0, -2, 4, 6, 4), PartPose.offset(1.9F * side, 0, 0)).addOrReplaceChild("shin", piece(legU, legV + 6, 0, i == 0 ? 38 : 54, -2, 0, -2, 4, 6, 4), PartPose.offset(0, 6, 0));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }
    @Override public void setupAnim(ArtifactRenderState s) {
        super.setupAnim(s); float[] p = s.pose; boolean hangs = s.tied == org.unallocated.content.ArtifactEntity.TAUT;
        all.y += p[LIFT]; all.xRot = p[TILT_X]; all.yRot = p[TILT_Y]; all.zRot = p[TILT_Z]; waist.xRot = p[WAIST_X]; chest.xRot = p[CHEST_X]; chest.yRot = p[CHEST_Y]; chest.zRot = p[CHEST_Z];
        head.xRot = p[HEAD_X] + s.headPitch; head.yRot = p[HEAD_Y] + s.headYaw; head.zRot = p[HEAD_Z];
        for (int i = 0; i < 2; i++) {
            int a = ARM + 4 * i, l = LEG + 4 * i; upper[i].xRot = p[a + SHOULDER_X]; upper[i].yRot = p[a + SHOULDER_Y]; upper[i].zRot = p[a + SHOULDER_Z]; fore[i].xRot = p[a + ELBOW_X]; fore[i].zRot = p[l + ELBOW_Z];
            thigh[i].xRot = p[l + HIP_X]; thigh[i].zRot = p[l + HIP_Z]; shin[i].xRot = p[l + KNEE_X];
            // Pulled by its threads, it comes a little apart at the joints.
            if (hangs) { fore[i].y += 0.9F; shin[i].y += 0.9F; upper[i].x += i == 0 ? -0.6F : 0.6F; thigh[i].y += 0.7F; }
        }
        if (hangs) { head.y -= 0.7F; chest.y -= 0.5F; }
    }
    /** The joints threads are tied to: wrists, elbows, knees, the back and the crown. */
    static final int WRIST = 0, ELBOW = 2, KNEE = 4, BACK = 6, CROWN = 7, TIES = 8;
    /** Where one of them is, and which way the limb runs there, through a pose that already has the figure's place in it. */
    void tie(PoseStack stack, int which, Vector3f at, Vector3f along, Vector3f side) {
        stack.pushPose(); all.translateAndRotate(stack); float x = 0, y = 0, z = 0;
        if (which == KNEE || which == KNEE + 1) { thigh[which - KNEE].translateAndRotate(stack); y = 6.2F; }
        else { waist.translateAndRotate(stack); chest.translateAndRotate(stack);
            if (which == BACK) { y = -5; z = 2.4F; } else if (which == CROWN) { head.translateAndRotate(stack); y = -8.4F; }
            else { int i = which & 1; upper[i].translateAndRotate(stack); if (which >= ELBOW) { x = i == 0 ? -1 : 1; y = 4.2F; } else { fore[i].translateAndRotate(stack); y = 4.6F; } } }
        stack.last().pose().transformPosition(at.set(x / 16, y / 16, z / 16)); stack.last().pose().transformDirection(along.set(0, 1, 0)).normalize(); stack.last().pose().transformDirection(side.set(1, 0, 0)).normalize(); stack.popPose();
    }
    void toHand(PoseStack stack) { all.translateAndRotate(stack); waist.translateAndRotate(stack); chest.translateAndRotate(stack); upper[0].translateAndRotate(stack); fore[0].translateAndRotate(stack); }
}
