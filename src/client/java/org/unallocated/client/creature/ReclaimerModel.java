package org.unallocated.client.creature;

import static org.unallocated.content.ReclaimerPose.*;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Somebody's trunk, far too big, sewn to the legs of a spider. It has no legs of its own: it ends in the threads it hangs from. Its face is a mask, sewn shut
 * down the middle, that opens like two doors on what is really there. Three of the people it kept look out of its body.
 */
public final class ReclaimerModel extends EntityModel<ReclaimerRenderState> {
    private static final float LONG = 32;
    private final ModelPart core, chest, head; private final ModelPart[] neck = new ModelPart[4], mask = new ModelPart[2], hand = new ModelPart[2]; private final ModelPart[][] legs = new ModelPart[LEGS][3], arms = new ModelPart[2][2], fingers = new ModelPart[2][5];

    public ReclaimerModel(ModelPart root) {
        super(root); core = root.getChild("core"); chest = core.getChild("waist").getChild("chest"); ModelPart at = chest; for (int i = 0; i < 4; i++) at = neck[i] = at.getChild("neck_" + i); head = at.getChild("head"); for (int i = 0; i < 2; i++) mask[i] = head.getChild("mask_" + i);
        for (ModelPart kept : new ModelPart[] {chest.getChild("kept_0"), chest.getChild("kept_1"), core.getChild("kept_2")}) kept.setInitialPose(kept.getInitialPose().scaled(1.35F));
        for (int i = 0; i < LEGS; i++) for (int k = 0; k < 3; k++) legs[i][k] = root.getChild("leg_" + i + "_" + k);
        for (int i = 0; i < 2; i++) { for (int k = 0; k < 2; k++) arms[i][k] = root.getChild("arm_" + i + "_" + k); hand[i] = root.getChild("hand_" + i); for (int f = 0; f < 5; f++) fingers[i][f] = hand[i].getChild("finger_" + f); }
    }
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition(); PartDefinition root = mesh.getRoot(), core = root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(120, 0).addBox(-8, -10, -6, 16, 12, 12), PartPose.ZERO);
        PartDefinition waist = core.addOrReplaceChild("waist", CubeListBuilder.create().texOffs(84, 0).addBox(-5, -14, -4, 10, 16, 8), PartPose.offsetAndRotation(0, -9, 1, 0.12F, 0, 0));
        CubeListBuilder trunk = CubeListBuilder.create().texOffs(0, 0).addBox(-13, -26, -8, 26, 26, 16).texOffs(160, 60).addBox(-19, -27, -5, 10, 10, 10).addBox(9, -27, -5, 10, 10, 10);
        for (int i = 0; i < 5; i++) trunk.texOffs(80, 100).addBox(-11, -5 - 4.5F * i, -10, 22, 2, 3); for (int i = 0; i < 5; i++) trunk.texOffs(140, 80).addBox(-1, -5 - 5 * i, 7, 2, 4, 6);
        PartDefinition chest = waist.addOrReplaceChild("chest", trunk, PartPose.offsetAndRotation(0, -12, 0, -0.1F, 0, 0)), at = chest;
        // Sewn on where there was room.
        chest.addOrReplaceChild("kept_0", CubeListBuilder.create().texOffs(112, 42).addBox(-4, -4, -1, 8, 8, 2), PartPose.offsetAndRotation(8.5F, -17, -9.6F, -0.05F, -0.35F, 0.3F)); chest.addOrReplaceChild("kept_1", CubeListBuilder.create().texOffs(132, 42).addBox(-4, -4, -1, 8, 8, 2), PartPose.offsetAndRotation(-7.5F, -8, -10.2F, 0.1F, 0.3F, -0.45F));
        core.addOrReplaceChild("kept_2", CubeListBuilder.create().texOffs(152, 42).addBox(-4, -4, -1, 8, 8, 2), PartPose.offsetAndRotation(2, -4, -6.6F, 0.05F, 0.1F, 0.2F));
        for (int i = 0; i < 4; i++) at = at.addOrReplaceChild("neck_" + i, CubeListBuilder.create().texOffs(176, 0).addBox(-3, -7, -3, 6, 8, 6).texOffs(140, 80).addBox(-1, -5, 2.5F, 2, 3, 3), PartPose.offset(0, i == 0 ? -25 : -6, 0));
        PartDefinition head = at.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 42).addBox(-8, -19, -7, 16, 20, 14), PartPose.offset(0, -6, 0));
        for (int i = 0; i < 2; i++) head.addOrReplaceChild("mask_" + i, CubeListBuilder.create().texOffs(i == 0 ? 60 : 86, 42).addBox(i == 0 ? 0 : -10, -22, -3, 10, 26, 3), PartPose.offset(i == 0 ? -10 : 10, 0, -7.2F));
        int[][] leg = {{0, 80, 5}, {0, 92, 4}, {0, 102, 3}}, arm = {{0, 110, 6}, {0, 124, 5}};
        for (int i = 0; i < LEGS; i++) for (int k = 0; k < 3; k++) { CubeListBuilder c = CubeListBuilder.create().texOffs(leg[k][0], leg[k][1]).addBox(0, -leg[k][2] / 2F, -leg[k][2] / 2F, LONG, leg[k][2], leg[k][2]); if (k == 0) c.texOffs(140, 80).addBox(27, -8, -2, 2, 6, 4).texOffs(140, 80).addBox(20, -6, -2, 2, 4, 4); root.addOrReplaceChild("leg_" + i + "_" + k, c, PartPose.ZERO); }
        for (int i = 0; i < 2; i++) {
            for (int k = 0; k < 2; k++) root.addOrReplaceChild("arm_" + i + "_" + k, CubeListBuilder.create().texOffs(arm[k][0], arm[k][1]).addBox(0, -arm[k][2] / 2F, -arm[k][2] / 2F, LONG, arm[k][2], arm[k][2]), PartPose.ZERO);
            PartDefinition palm = root.addOrReplaceChild("hand_" + i, CubeListBuilder.create().texOffs(80, 80).addBox(-4, -1, -2, 8, 10, 4), PartPose.ZERO);
            for (int f = 0; f < 5; f++) palm.addOrReplaceChild("finger_" + f, CubeListBuilder.create().texOffs(110, 80).addBox(-1, 0, -1, 2, 10, 2), f == 4 ? PartPose.offset(i == 0 ? 4 : -4, 2, 0) : PartPose.offset(-3.2F + 2.15F * f, 8.5F, 0)).addOrReplaceChild("claw", CubeListBuilder.create().texOffs(120, 80).addBox(-1, 0, -1, 2, 9, 2), PartPose.offset(0, 9.5F, 0));
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override public void setupAnim(ReclaimerRenderState s) {
        super.setupAnim(s); float[] v = s.body; float t = s.ageInTicks, limp = v[LIMP], breath = Mth.sin(t * 0.07F) * (1 - limp);
        core.y = v[HEIGHT]; core.z = 8 * (1 - v[ROLL] / Mth.PI); core.xRot = v[LEAN]; core.zRot = v[ROLL] + v[SWAY]; chest.xScale = 1 + 0.02F * breath; chest.zScale = 1 + 0.04F * breath; chest.xRot += 0.03F * breath;
        for (int i = 0; i < 4; i++) { neck[i].xRot = v[NECK] * 0.2F; neck[i].zRot = 0.06F * Mth.sin(t * 0.05F + i) * (1 - limp); } head.xRot = v[NECK] * 0.2F; head.zRot = v[TILT] + limp * 0.4F;
        mask[0].yRot = v[OPEN] * 1.85F; mask[1].yRot = -v[OPEN] * 1.85F;
        Matrix4f body = new Matrix4f().translate(core.x, core.y, core.z).rotateZYX(core.zRot, core.yRot, core.xRot).translate(0, -9, 1).rotateX(0.12F).translate(0, -12, 0).rotateX(chest.xRot);
        for (int i = 0; i < LEGS; i++) {
            float side = i % 2 == 0 ? -1 : 1, mine = v[ROLL] > 1.6F ? -side : side; Vector3f hip = body.transformPosition(new Vector3f(mine * 11, -21 + 7 * (i / 2), 6)), tip = s.tips[i], out = new Vector3f(tip.x - hip.x, 0, tip.z - hip.z); if (out.lengthSquared() < 1) out.set(side, 0, 0); out.normalize();
            float hung = Mth.clamp(v[ROLL] / Mth.PI, 0, 1); Vector3f ankle = new Vector3f(tip).add(-out.x * 9, Mth.lerp(hung, -19, 17), -out.z * 9), knee = bend(hip, ankle, 42, 46, new Vector3f(out).mul(0.35F + 0.8F * hung).add(0, Mth.lerp(hung, -1, 0.5F), 0));
            segment(legs[i][0], hip, knee); segment(legs[i][1], knee, ankle); segment(legs[i][2], ankle, tip);
        }
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1, mine = v[ROLL] > 1.6F ? -side : side; Vector3f shoulder = body.transformPosition(new Vector3f(mine * 15, -22, -1)), wrist = s.tips[LEGS + i], elbow = bend(shoulder, wrist, 42, 44, new Vector3f(side * 1.3F, 0.35F, 0.5F)); segment(arms[i][0], shoulder, elbow); segment(arms[i][1], elbow, wrist);
            Vector3f way = new Vector3f(wrist).sub(elbow).normalize(); hand[i].setPos(wrist.x, wrist.y, wrist.z); hand[i].xRot = (float) Math.asin(Mth.clamp(way.z, -1, 1)); hand[i].zRot = (float) Mth.atan2(-way.x, Math.max(0.001F, Math.abs(way.y)) * (way.y < 0 ? -1 : 1));
            float grip = v[OPEN] * 0.5F; for (int f = 0; f < 5; f++) { ModelPart one = fingers[i][f]; float play = 0.18F * Mth.sin(t * 0.13F + f * 1.1F + i * 2) * (1 - limp); one.xRot = -0.25F - grip - play; one.zRot = f == 4 ? side * -0.9F : (f - 1.5F) * -0.16F; one.getChild("claw").xRot = 0.55F + grip + play; }
        }
    }
    /** Where the joint between two bones goes: as far out as their lengths let it, on the side it is told. */
    private static Vector3f bend(Vector3f a, Vector3f b, float first, float second, Vector3f side) {
        Vector3f way = new Vector3f(b).sub(a); float d = Math.max(1, way.length()); way.div(d); float along = Mth.clamp((first * first - second * second + d * d) / (2 * d), 0, first), off = Mth.sqrt(Math.max(16, first * first - along * along)); Vector3f up = new Vector3f(side).fma(-side.dot(way), way); if (up.lengthSquared() < 1e-4F) up.set(0, -1, 0);
        return new Vector3f(a).fma(along * (d > first + second ? d / (first + second) : 1), way).fma(off, up.normalize());
    }
    /** Lays a bone from one joint to the next, as long as it has to be. */
    private static void segment(ModelPart part, Vector3f a, Vector3f b) {
        float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, length = Mth.sqrt(dx * dx + dy * dy + dz * dz); if (length < 1e-3F) return;
        part.setPos(a.x, a.y, a.z); part.xRot = 0; part.yRot = (float) Math.asin(Mth.clamp(-dz / length, -1, 1)); part.zRot = (float) Mth.atan2(dy, dx); part.xScale = length / LONG;
    }
    /** Where the trunk ends and the threads begin. */
    Vector3f end(ReclaimerRenderState s) { return new Matrix4f().translate(core.x, core.y, core.z).rotateZYX(core.zRot, core.yRot, core.xRot).transformPosition(new Vector3f(0, 1, 0)); }
}
