package org.unallocated.route;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.unallocated.audio.AudioSounds;
import org.unallocated.core.network.CoreNetworking;
import org.unallocated.core.network.CorePayloads.EffectPayload;

/** What the story shows and plays to one player. Every line is a language key. */
final class Say {
    static final int GREY = 0x9A9A9A, WHITE = 0xE8E8E8, RED = 0xD03030, GREEN = 0x55FF55, CYAN = 0x55FFFF, YELLOW = 0xFFFF55;
    private Say() {}
    static MutableComponent text(String key, int color, Object... args) { return Component.translatable(key, args).withColor(color); }
    static void line(ServerPlayer p, String key, int color, Object... args) { p.sendSystemMessage(text(key, color, args)); }
    static void raw(ServerPlayer p, String text, int color) { p.sendSystemMessage(Component.literal(text).withColor(color)); }
    /** A thought or a remark over the hotbar: flavour, never the only instruction. */
    static void bar(ServerPlayer p, String key, Object... args) { p.sendOverlayMessage(Component.translatable(key, args)); }
    static void title(ServerPlayer p, Component title, Component under, int stay) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(6, stay, 20));
        p.connection.send(new ClientboundSetSubtitleTextPacket(under)); p.connection.send(new ClientboundSetTitleTextPacket(title));
    }
    static void untitle(ServerPlayer p) { p.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(false)); }
    static void effect(ServerPlayer p, String id, CompoundTag data, int ticks) { CoreNetworking.send(p, new EffectPayload("route." + id, data, ticks)); }
    /** Covers the screen with a colour: ticks to appear, to stay and to leave. */
    static void cover(ServerPlayer p, int color, int in, int hold, int out) {
        CompoundTag tag = new CompoundTag(); tag.putInt("color", color); tag.putInt("in", in); tag.putInt("hold", hold); tag.putInt("out", out); effect(p, "cover", tag, in + hold + out);
    }
    static void screen(ServerPlayer p, String effect, int ticks, double strength) {
        strength = Math.clamp(strength, -1, 1); // the client refuses anything else and leaves the world
        CompoundTag tag = new CompoundTag(); tag.putString("effect", effect); tag.putDouble("strength", strength); effect(p, "interface", tag, ticks);
    }
    /** A scare: the face, the hit, and the console closes. */
    static void scare(ServerPlayer p) { AudioSounds.play(p, "screamer", p.position()); effect(p, "scare", new CompoundTag(), 14); }
    static void sound(ServerLevel level, BlockPos at, SoundEvent sound, float volume, float pitch) { level.playSound(null, at, sound, SoundSource.HOSTILE, volume, pitch); }
    static void dust(ServerLevel level, ParticleOptions what, double x, double y, double z, int count, double spread) { level.sendParticles(what, x, y, z, count, spread, spread, spread, 0.02); }
    static void move(ServerPlayer p, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        p.fallDistance = 0; p.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true); p.setDeltaMovement(0, 0, 0);
    }
}
