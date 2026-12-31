package org.unallocated.client.creature;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Vector3f;

/** A thread at one moment: its shape, where it ends up there, and how long it has been falling, if it is. */
public final class ThreadRenderState extends EntityRenderState { public final Vector3f sky = new Vector3f(); public int shape, seed; public float falling; public boolean loose; }
