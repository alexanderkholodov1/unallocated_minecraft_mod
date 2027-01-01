package org.unallocated.client.creature;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Vector3f;
import org.unallocated.content.ReclaimerPose;

/** Reclaimer at one moment, in the space of its model. */
public final class ReclaimerRenderState extends EntityRenderState {
    public final float[] body = new float[ReclaimerPose.VALUES]; public final Vector3f[] tips = new Vector3f[ReclaimerPose.LIMBS];
    public float bodyRot, scale = 1, fade; public boolean hangs, threads, aims;
}
