package org.unallocated.client.creature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.unallocated.content.ArtifactEntity;
import org.unallocated.content.ThreadEntity;
import org.unallocated.content.UnallocatedContent;

/** Draws a piece of somebody: their skin on a body that bends, the frames it is missing, and the threads that hold it. */
public final class ArtifactRenderer extends EntityRenderer<ArtifactEntity, ArtifactRenderState> {
    static final Identifier THREAD = UnallocatedContent.id("textures/entity/thread.png"); static final Identifier DOTS = UnallocatedContent.id("textures/entity/dissolve.png");
    private final ArtifactModel model = new ArtifactModel(ArtifactModel.createLayer().bakeRoot()); private final ItemModelResolver items;
    public ArtifactRenderer(EntityRendererProvider.Context context) { super(context); items = context.getItemModelResolver(); shadowRadius = 0.5F; }

    @Override public ArtifactRenderState createRenderState() { return new ArtifactRenderState(); }
    @Override protected AABB getBoundingBoxForCulling(ArtifactEntity e, float partial) { return e.tied() == ArtifactEntity.FREE ? super.getBoundingBoxForCulling(e, partial).inflate(1) : e.getBoundingBox().inflate(2).expandTowards(e.hand().x() - e.getX(), e.hand().y() - e.getY(), e.hand().z() - e.getZ()); }
    @Override public void extractRenderState(ArtifactEntity e, ArtifactRenderState s, float partial) {
        super.extractRenderState(e, s, partial); e.pose.at(partial, s.pose); s.bodyRot = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot); s.seed = e.getId(); s.whole = e.whole(); s.solid = e.solid(partial); s.tied = ThreadEntity.clientPuppet ? e.tied() : e.tied() == ArtifactEntity.SLACK ? ArtifactEntity.FREE : e.tied(); s.tiedFor = e.tiedFor() + partial;
        s.headYaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - s.bodyRot), -80, 80) * Mth.DEG_TO_RAD; s.headPitch = e.getXRot(partial) * Mth.DEG_TO_RAD;
        var hand = e.hand(); s.hand.set((float) (hand.x() - s.x), (float) (hand.y() - s.y), (float) (hand.z() - s.z));
        String skin = e.skin(); if (!skin.startsWith(ArtifactEntity.OWN)) s.skin = UnallocatedContent.id("textures/entity/soul/" + skin + ".png");
        else { var connection = Minecraft.getInstance().getConnection(); var info = connection == null ? null : connection.getPlayerInfo(skin.substring(ArtifactEntity.OWN.length())); if (info != null) s.skin = info.getSkin().body().texturePath(); else s.skin = UnallocatedContent.id("textures/entity/soul/soul_1.png"); }
        // Whoever hangs, or lies, or has just got up holds nothing. What hangs is lit by what holds it: it has to be seen against the sky.
        boolean holds = e.tied() <= ArtifactEntity.TAKEN && e.act() != org.unallocated.content.ArtifactPose.Act.RISE; if (e.tied() >= ArtifactEntity.TAKEN) s.lightCoords = Math.max(s.lightCoords & 0xFFFF, 0xB0) | Math.max(s.lightCoords & 0xFFFF0000, 0xB00000);
        items.updateForLiving(s.item, holds ? e.getMainHandItem() : net.minecraft.world.item.ItemStack.EMPTY, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, e);
    }
    @Override protected boolean shouldShowName(ArtifactEntity e, double far) { return e.seen() && e.isCustomNameVisible() && far < 64 * 64; }

    /** From its feet to the model's own space. */
    static void stand(PoseStack stack, float bodyRot) { stack.rotate(Axis.YP.rotationDegrees(180 - bodyRot)); stack.scale(-0.9375F, -0.9375F, 0.9375F); stack.translate(0, -1.501F, 0); }

    @Override public void submit(ArtifactRenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (s.solid > 0.01F) {
            // A frame now and then is in the wrong place, and what it should have been is left behind in red and blue.
            int beat = Mth.floor(s.ageInTicks / 2F); float odd = random(beat * 7 + s.seed); boolean broken = odd < 0.045F && !s.whole && s.tied != ArtifactEntity.CUT;
            stack.pushPose(); if (broken) stack.translate((random(beat + 5) - 0.5F) * 0.35F, 0, (random(beat + 9) - 0.5F) * 0.35F); stand(stack, s.bodyRot);
            RenderType whole = s.solid > 0.99F ? RenderTypes.entityCutout(s.skin) : RenderTypes.entityCutoutDissolve(s.skin, DOTS); int tint = (int) (s.solid * 255) << 24 | 0xFFFFFF;
            out.submitModel(model, s, stack, whole, s.lightCoords, OverlayTexture.NO_OVERLAY, tint, null, s.outlineColor);
            if (broken || s.solid < 0.99F) for (int i = 0; i < 2; i++) { stack.pushPose(); stack.translate(i == 0 ? 0.09F : -0.09F, 0, 0); out.submitModel(model, s, stack, RenderTypes.entityTranslucent(s.skin), 0xF000F0, OverlayTexture.NO_OVERLAY, i == 0 ? 0x58FF2030 : 0x5820E0FF, null, 0); stack.popPose(); }
            if (!s.item.isEmpty() && s.solid > 0.5F) { model.setupAnim(s); stack.pushPose(); model.toHand(stack); stack.translate(0, 0.3125F, -0.0625F); stack.rotate(Axis.XP.rotationDegrees(-90)); stack.rotate(Axis.YP.rotationDegrees(180)); s.item.submit(stack, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor); stack.popPose(); }
            stack.popPose();
        }
        if (s.tied != ArtifactEntity.FREE) threads(s, stack, out, camera);
        super.submit(s, stack, out, camera);
    }
    static float random(int n) { int h = n * 0x27d4eb2d; h ^= h >>> 15; h *= 0x2c1b3c6d; h ^= h >>> 12; return (h & 0xFFFFFF) / (float) 0x1000000; }

    private void threads(ArtifactRenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        model.setupAnim(s); PoseStack own = new PoseStack(); stand(own, s.bodyRot); Vector3f[] at = new Vector3f[ArtifactModel.TIES], along = new Vector3f[ArtifactModel.TIES], side = new Vector3f[ArtifactModel.TIES];
        for (int i = 0; i < at.length; i++) model.tie(own, i, at[i] = new Vector3f(), along[i] = new Vector3f(), side[i] = new Vector3f());
        Vector3f eye = new Vector3f((float) (camera.pos.x - s.x), (float) (camera.pos.y - s.y), (float) (camera.pos.z - s.z)); int tied = s.tied, seed = s.seed; float since = s.tiedFor, age = s.ageInTicks; Vector3f hand = new Vector3f(s.hand);
        out.submitCustomGeometry(stack, RenderTypes.entityCutout(THREAD), (pose, buffer) -> strings(new ThreadPen(pose, buffer, eye, age), at, along, side, hand, tied, since, seed));
    }
    /** @param hand where they end, all together */
    static void strings(ThreadPen pen, Vector3f[] at, Vector3f[] along, Vector3f[] side, Vector3f hand, int tied, float since, int seed) {
        for (int i = 0; i < at.length; i++) {
            pen.seed = seed * 8 + i; float r = i < ArtifactModel.BACK ? 0.117F : 0; Vector3f end = new Vector3f(hand).add(ArtifactRenderer.random(i + 3) * 0.9F - 0.45F, 0, ArtifactRenderer.random(i + 40) * 0.9F - 0.45F);
            if (tied == ArtifactEntity.SLACK && (i == ArtifactModel.ELBOW || i == ArtifactModel.ELBOW + 1 || i == ArtifactModel.BACK)) continue; // the ones that watch are few
            if (r > 0) pen.loop(at[i], along[i], side[i], r, tied == ArtifactEntity.SLACK ? 2 : 3);
            if (tied == ArtifactEntity.CUT) {
                // What is left on it lies about it; what is left above is pulled away.
                Vector3f loose = new Vector3f(at[i]).add(ArtifactRenderer.random(pen.seed) * 1.2F - 0.6F, -at[i].y + 0.03F, ArtifactRenderer.random(pen.seed + 90) * 1.2F - 0.6F); pen.strand(at[i], loose, 0.05F);
                if (since < 24) { float gone = since / 24F; pen.strand(new Vector3f(at[i]).lerp(end, 0.12F + 0.88F * gone * gone).add(0, 0.6F * (1 - gone), 0), end, 0.4F); }
            } else if (tied == ArtifactEntity.TAKEN) { float down = Mth.clamp(since / 26F - i * 0.04F, 0.02F, 1); pen.strand(end, new Vector3f(end).lerp(at[i], down * down * (3 - 2 * down)), 0.5F * (1 - down)); }
            else { pen.pulse = tied == ArtifactEntity.TAUT ? 0.8F : 0.35F; pen.strand(at[i], end, tied == ArtifactEntity.TAUT ? 0.05F : 1.1F + 0.5F * ArtifactRenderer.random(i + seed)); pen.pulse = 0; }
        }
    }
}
