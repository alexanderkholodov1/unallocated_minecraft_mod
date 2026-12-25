package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TitleScreen.class)
public interface TitleSplashAccessor {
    @Accessor("splash") void unallocated$splash(SplashRenderer splash);
}
