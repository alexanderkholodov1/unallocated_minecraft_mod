package org.unallocated.client.creature;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Where the thread runs, relative to its knot (blocks), and how it trembles. */
public final class ThreadRenderState extends LivingEntityRenderState {
    public float dx, dy, dz;
    public int shape;
}
