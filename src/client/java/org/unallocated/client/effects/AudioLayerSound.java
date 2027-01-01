package org.unallocated.client.effects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioCue;

/** Bounded one-shots and a quiet bed; no long scream tails or stacking loops. */
final class AudioLayerSound extends AbstractTickableSoundInstance {
    private final AudioCue cue;
    private final float targetVolume;
    private int age;
    private int elapsedTicks;
    /** Ticks left of a bed that another one has taken over from, or -1. */
    private int leaving = -1;

    AudioLayerSound(AudioCue cue, AudioCue.Layer layer, Vec3 position) {
        // A bed is music to the game: a pause, such as the one an open book makes, silences every other category.
        super(layer.sound(), cue.loud() ? SoundSource.HOSTILE : cue.bed() ? SoundSource.MUSIC : SoundSource.AMBIENT, RandomSource.create());
        this.cue = cue;
        targetVolume = layer.volume();
        pitch = layer.pitch();
        looping = cue.bed();
        delay = layer.loopDelay();
        relative = cue != AudioCue.THREADS;
        attenuation = relative ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
        x = relative ? 0 : position.x;
        y = relative ? 0 : position.y;
        z = relative ? 0 : position.z;
        // A bed is already heard on its first tick: a book may open right after it and hold the fade where it is.
        volume = looping ? targetVolume * 0.35f : targetVolume;
    }

    // AbstractSoundInstance multiplies these fields by the resolved vanilla/resource-pack
    // sample's gain and pitch. Apply authored bounds AFTER that resolution, retaining fades.
    @Override
    public float getVolume() {
        return isStopped() ? 0f : Math.clamp(super.getVolume(), 0f, Math.max(0f, volume));
    }

    @Override
    public float getPitch() { return Math.clamp(super.getPitch(), 0.5f, 2f); }

    void leave() { if (leaving < 0) leaving = 50; }
    boolean isLeaving() { return leaving >= 0; }

    void finish() {
        volume = 0f;
        stop();
    }

    // A short vanilla sample can finish before SoundEngine ticks it again. Keep the logical lifetime
    // bounded independently, including while paused, so bookkeeping never retains expired layers.
    void expireTick() {
        if (isStopped()) return;
        elapsedTicks++;
        if (cue.durationTicks() > 0 && elapsedTicks >= cue.durationTicks()) finish();
    }

    @Override
    public void tick() {
        // Vanilla stop() clears looping, and the engine can still tick a retired instance.
        // It must never fall through to the finite-cue envelope with ambient's zero duration.
        if (isStopped()) return;
        age++;
        if (Minecraft.getInstance().level == null
                || (cue.durationTicks() > 0 && age >= cue.durationTicks())) {
            finish();
            return;
        }
        if (cue.bed()) {
            if (leaving >= 0 && --leaving < 0) { finish(); return; }
            volume = targetVolume * Math.min(1f, 0.35f + age / 60f) * (leaving < 0 ? 1 : leaving / 50f);
        } else {
            int fadeTicks = cue.loud() ? 4 : 10;
            volume = targetVolume * Math.clamp((cue.durationTicks() - age) / (float) fadeTicks, 0f, 1f);
        }
    }
}
