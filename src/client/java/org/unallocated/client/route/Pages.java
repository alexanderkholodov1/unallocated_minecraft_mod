package org.unallocated.client.route;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;

/** The pages outside the world (agreement, message, closing) grow with the window, always by whole pixels, whatever interface scale the player has. */
public final class Pages {
    public static final int LINE = 12;
    private Pages() {}

    /** How many times the size of the interface's text a page is written in. */
    public static float scale() {
        var window = Minecraft.getInstance().getWindow(); int gui = Math.max(1, window.getGuiScale());
        int pixels = Math.min(window.getWidth() / 440, window.getHeight() / 290); return Math.max(gui, pixels) / (float) gui;
    }
    /** Lines from the top left corner of a block, given in interface pixels. */
    public static void lines(GuiGraphicsExtractor g, Font font, List<FormattedCharSequence> lines, float x, float y, float scale, int color) {
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), 0, i * LINE, color, false);
        g.pose().popMatrix();
    }
    public static void centered(GuiGraphicsExtractor g, Font font, FormattedCharSequence line, int width, float y, float scale, int color) {
        lines(g, font, List.of(line), (width - font.width(line) * scale) / 2, y, scale, color);
    }
    public static SoundInstance sound(String id, float volume, float pitch) {
        var sound = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("unallocated", id)), pitch, volume);
        Minecraft.getInstance().getSoundManager().play(sound); return sound;
    }
}
