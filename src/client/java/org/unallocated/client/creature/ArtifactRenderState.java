package org.unallocated.client.creature;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.unallocated.content.ArtifactPose;

/** An artifact at one moment: how it holds itself, what it wears and carries, and which threads hold it. */
public final class ArtifactRenderState extends EntityRenderState {
    public final float[] pose = new float[ArtifactPose.JOINTS];
    public Identifier skin; public float bodyRot, headYaw, headPitch, solid = 1, tiedFor; public int tied, seed; public boolean whole;
    /** Where its threads end, from its feet. */
    public final Vector3f hand = new Vector3f();
    public final ItemStackRenderState item = new ItemStackRenderState();
}
