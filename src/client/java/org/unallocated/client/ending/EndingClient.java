package org.unallocated.client.ending;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.unallocated.client.mixin.route.TitleSplashAccessor;
import org.unallocated.ending.ContractReceiptLookup;
import org.unallocated.ending.EndingText;

/** Remembers which ending was reached until the title screen has shown it. Nothing is written to disk. */
public final class EndingClient {
    private static boolean splash, closing; private static String id = "";
    private EndingClient() {}
    public static void initialize() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> { splash = false; id = ""; });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> { if (screen instanceof TitleScreen) closing = false; if (screen instanceof TitleScreen && splash) ((TitleSplashAccessor) screen).unallocated$splash(new SplashRenderer(splash())); });
    }
    public static boolean hasEndingSplash() { return splash; }
    public static void story(String ending) { id = ending; closing = true; }
    /** True once, for the first screen after the last scene. */
    public static boolean takeClosing() { boolean was = closing; closing = false; return was; }
    public static Component splash() { return id.isEmpty() ? EndingText.splash() : Component.translatable("ending.unallocated." + id + ".splash"); }

    /** Called by vanilla's disconnect screen factory; Minecraft still owns the entire teardown. */
    public static Screen screen(DisconnectionDetails details) {
        if (!(details.reason().getContents() instanceof TranslatableContents text) || !EndingText.REASON_KEY.equals(text.getKey())) return null;
        splash = true;
        if (id.isEmpty()) return new DisconnectedScreen(new TitleScreen(), EndingText.title(), EndingText.component(ContractReceiptLookup.read(Minecraft.getInstance().gameDirectory.toPath())), EndingText.returnButton());
        String key = "ending.unallocated." + id;
        return new EndingScreen(Component.translatable(key + ".title"), Component.empty().append(Component.translatable("ending.unallocated.studio")).append("\n").append(Component.translatable("ending.unallocated.hunt")).append("\n").append(Component.translatable(key + ".text")).append("\n").append(Component.translatable(key + ".last")), EndingText.returnButton(), id);
    }
}
