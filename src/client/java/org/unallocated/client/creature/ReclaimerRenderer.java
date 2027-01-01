package org.unallocated.client.creature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.unallocated.content.ReclaimerEntity;
import org.unallocated.content.ReclaimerPose;
import org.unallocated.content.UnallocatedContent;

/** Draws Reclaimer: the body, what glows in it, and the threads it ends in. */
public final class ReclaimerRenderer extends EntityRenderer<ReclaimerEntity, ReclaimerRenderState> {
    private static final Identifier TEXTURE = UnallocatedContent.id("textures/entity/reclaimer.png"), EYES = UnallocatedContent.id("textures/entity/reclaimer_eyes.png");
    private final ReclaimerModel model = new ReclaimerModel(ReclaimerModel.createLayer().bakeRoot());
    public ReclaimerRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ReclaimerRenderState createRenderState() { return new ReclaimerRenderState(); }
    @Override protected AABB getBoundingBoxForCulling(ReclaimerEntity e, float partial) { return e.getBoundingBox().inflate(16).expandTowards(0, 90, 0); }
    @Override public void extractRenderState(ReclaimerEntity e, ReclaimerRenderState s, float partial) {
        super.extractRenderState(e, s, partial); s.bodyRot = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot); s.scale = e.getScale(); s.fade = e.fade(); s.ageInTicks = e.level().getGameTime() % 1_000_000 + partial; s.threads = e.mode() != ReclaimerPose.Mode.SLUMP;
        for (int i = 0; i < s.body.length; i++) s.body[i] = e.pose.at(i, partial); for (int i = 0; i < s.tips.length; i++) s.tips[i] = e.pose.tip(i, partial); s.aims = e.mode() == ReclaimerPose.Mode.AIM; s.hangs = s.body[ReclaimerPose.ROLL] > 1.6F;
    }
    static void stand(PoseStack stack, float bodyRot, float scale) { stack.rotate(Axis.YP.rotationDegrees(180 - bodyRot)); stack.scale(-2 * scale, -2 * scale, 2 * scale); }

    @Override public void submit(ReclaimerRenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        stack.pushPose(); stand(stack, s.bodyRot, s.scale); int light = Math.max(s.lightCoords & 0xFFFF, 0xA0) | Math.max(s.lightCoords & 0xFFFF0000, 0xA00000);
        out.submitModel(model, s, stack, s.fade > 0 ? RenderTypes.entityCutoutDissolve(TEXTURE, ArtifactRenderer.DOTS) : RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, (int) ((1 - s.fade) * 255) << 24 | 0xFFFFFF, null, s.outlineColor); if (s.threads) out.submitModel(model, s, stack, RenderTypes.eyes(EYES), 0xF000F0, OverlayTexture.NO_OVERLAY, -1, null, 0);
        stack.popPose(); model.setupAnim(s); PoseStack own = new PoseStack(); stand(own, s.bodyRot, s.scale); Vector3f end = own.last().pose().transformPosition(model.end(s).div(16)), eye = new Vector3f((float) (camera.pos.x - s.x), (float) (camera.pos.y - s.y), (float) (camera.pos.z - s.z)); float age = s.ageInTicks, scale = s.scale; boolean hangs = s.hangs, on = s.threads;
        Vector3f[] tips = new Vector3f[ReclaimerPose.LEGS]; for (int i = 0; i < tips.length; i++) tips[i] = own.last().pose().transformPosition(new Vector3f(s.tips[i]).div(16));
        if (s.aims) {
            // The string: from above and below the hand in front to the one that draws it, and the needle lying across.
            Vector3f bow = own.last().pose().transformPosition(new Vector3f(s.tips[ReclaimerPose.LEGS]).div(16)), high = new Vector3f(bow).add(0, 2.1F * scale, 0), low = new Vector3f(bow).add(0, -2.1F * scale, 0), hand = own.last().pose().transformPosition(new Vector3f(s.tips[ReclaimerPose.LEGS + 1]).div(16));
            out.submitCustomGeometry(stack, RenderTypes.entityCutout(ArtifactRenderer.THREAD), (pose, buffer) -> { ThreadPen pen = new ThreadPen(pose, buffer, eye, age); pen.thick = 0.07F * scale; pen.seed = 901; pen.pulse = 1; pen.strand(high, hand, 0); pen.seed = 902; pen.strand(low, hand, 0); pen.seed = 903; pen.strand(high, bow, 0); pen.strand(low, bow, 0); pen.thick = 0.13F * scale; pen.seed = 904; pen.strand(hand, new Vector3f(bow).lerp(hand, -0.25F), 0); pen.pulse = 0; });
        }
        out.submitCustomGeometry(stack, RenderTypes.entityCutout(ArtifactRenderer.THREAD), (pose, buffer) -> threads(new ThreadPen(pose, buffer, eye, age), end, tips, hangs, on, scale)); super.submit(s, stack, out, camera);
    }
    /** Up into the sky while it hangs from them, trailing from it when it walks, and lying about it once it is off. */
    static void threads(ThreadPen pen, Vector3f end, Vector3f[] tips, boolean hangs, boolean on, float scale) {
        pen.thick = 0.03F * scale;
        for (int i = 0; i < 16; i++) {
            pen.seed = 700 + i; float a = i * 2.4F, r = (0.25F + 0.5F * ArtifactRenderer.random(i + 9)) * scale; Vector3f from = new Vector3f(end).add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
            if (hangs) { pen.pulse = 0.8F; pen.strand(from, new Vector3f(from).add(Mth.cos(a) * 2.2F, 95, Mth.sin(a) * 2.2F), 0); }
            else pen.strand(from, new Vector3f(from).add(Mth.cos(a) * (on ? 0.7F : 2.6F) * scale, -Math.min(end.y - 0.05F, (2.5F + 2.4F * ArtifactRenderer.random(i + 30)) * scale), Mth.sin(a) * (on ? 0.7F : 2.6F) * scale), on ? 0.1F : 0.02F);
        }
        if (hangs) for (int i = 0; i < tips.length; i++) for (int k = 0; k < 2; k++) { pen.seed = 800 + i * 3 + k; pen.strand(tips[i], new Vector3f(tips[i]).mul(0.55F, 1, 0.55F).add(k, 92, -k), 0); }
    }
}
