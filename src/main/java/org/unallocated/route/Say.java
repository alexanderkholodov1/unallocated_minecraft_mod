package org.unallocated.route;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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

/**
 * What the story shows and plays to one player. Every line is a language key.
 *
 * <p>Whatever the story says by itself waits for its turn: nothing appears while a book, a chest or a menu is open, and nothing before the last thing could
 * be read. Only the answers of the console come at once, because somebody is waiting for them.
 */
final class Say {
    static final int GREY = 0x9A9A9A, WHITE = 0xE8E8E8, RED = 0xD03030, GREEN = 0x55FF55, CYAN = 0x55FFFF, YELLOW = 0xFFFF55;
    /** What leaks out of the program, wherever it shows: a line of its own log, grey, with nobody's name before it. Nothing else has this colour, and the client makes it stutter. */
    static final int LEAK = 0x8F938F;
    /** When it speaks to somebody, which it only does at the end. */
    static final int ITS = 0xFF8C80;
    private Say() {}
    static MutableComponent text(String key, int color, Object... args) { return Component.translatable(key, args).withColor(color); }
    static void line(ServerPlayer p, String key, int color, Object... args) { p.sendSystemMessage(text(key, color, args)); }
    static void raw(ServerPlayer p, String text, int color) { p.sendSystemMessage(Component.literal(text).withColor(color)); }
    static void gap(ServerPlayer p) { p.sendSystemMessage(Component.empty()); }

    // ------------------------------------------------------------------ one thing at a time
    /** @param offer worth showing only until the player says something */
    private record Waiting(Component text, boolean over, boolean offer, Runnable with) {}
    private static final class Turn { final ArrayDeque<Waiting> waiting = new ArrayDeque<>(); int free; }
    private static final Map<UUID, Turn> TURNS = new HashMap<>();
    private static Turn turn(ServerPlayer p) { return TURNS.computeIfAbsent(p.getUUID(), id -> new Turn()); }
    /** A line of the story in the chat, when it can be read. */
    static void tell(ServerPlayer p, String key, int color, Object... args) { tell(p, text(key, color, args), null); }
    /** @param with what happens together with the line, or null */
    static void tell(ServerPlayer p, Component line, Runnable with) { turn(p).waiting.add(new Waiting(line, false, false, with)); }
    /** A thought or a remark over the hotbar, when it can be read: flavour, never the only instruction. */
    static void bar(ServerPlayer p, String key, Object... args) { turn(p).waiting.add(new Waiting(Component.translatable(key, args), true, false, null)); }
    /** Something the player may answer with: gone from the queue as soon as they answer. */
    static void offer(ServerPlayer p, Component line) { turn(p).waiting.add(new Waiting(line, false, true, null)); }
    /** Whoever writes is not still reading: what was waiting is said now, without the offers, and the next line does not wait either. */
    static void catchUp(ServerPlayer p) {
        Turn t = turn(p); for (Waiting next; (next = t.waiting.poll()) != null;) if (!next.offer) say(p, next);
        t.free = 0;
    }
    private static void say(ServerPlayer p, Waiting next) {
        if (next.over) p.sendOverlayMessage(next.text); else p.sendSystemMessage(next.text);
        if (next.with != null) next.with.run();
    }
    /** Somebody speaking in the chat. */
    static void voice(ServerPlayer p, String who, String key, int color, Object... args) { tell(p, Component.literal("<" + who + "> ").append(Component.translatable(key, args)).withColor(color), null); }
    /** The same, at this very moment: whoever says it is in front of the player, moving with it. */
    static void speak(ServerPlayer p, String who, String key, int color, Object... args) { p.sendSystemMessage(Component.literal("<" + who + "> ").append(Component.translatable(key, args)).withColor(color)); }
    static boolean busy(ServerPlayer p) { return CoreNetworking.signals(p).busy(); }
    /** Whether everything told so far has been on screen long enough to be read. */
    static boolean read(ServerPlayer p) { Turn t = turn(p); return t.waiting.isEmpty() && now(p) >= t.free && !busy(p); }
    private static int now(ServerPlayer p) { return p.level().getServer().getTickCount(); }
    static void turns(ServerPlayer p) {
        Turn t = turn(p); if (t.waiting.isEmpty() || now(p) < t.free || busy(p)) return;
        Waiting next = t.waiting.poll(); t.free = now(p) + ReadingTime.pace(next.text.getString()); say(p, next);
    }
    /** What was still to be said belongs to a moment that is over. */
    static void hush(ServerPlayer p) { TURNS.remove(p.getUUID()); }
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
