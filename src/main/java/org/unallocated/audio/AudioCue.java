package org.unallocated.audio;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Named audio contract. Only SCREAMER is a loud/startling cue. A bed runs until another one takes over from it. */
public enum AudioCue {
    AMBIENT("ambient", false, 0, List.of(
            new Layer("audio.ambient_drone", 0.55f, 1.0f, 0))),
    // A theme never replaces the drone under it: the town and the copy carry both.
    TOWN("town", false, 0, List.of(new Layer("music.town", 0.45f, 1.0f, 0), new Layer("audio.town_drone", 0.4f, 1.0f, 0))),
    COPY("copy", false, 0, List.of(new Layer("music.copy", 0.6f, 1.0f, 0), new Layer("audio.copy_drone", 0.5f, 0.85f, 0))),
    CABIN("cabin", false, 0, List.of(new Layer("music.cabin", 0.55f, 1.0f, 0))),
    TALK("talk", false, 0, List.of(new Layer("music.talk", 0.5f, 1.0f, 0))),
    FIGHT1("fight1", false, 0, List.of(new Layer("music.fight1", 0.6f, 1.0f, 0))),
    FIGHT2("fight2", false, 0, List.of(new Layer("music.fight2", 0.6f, 1.0f, 0))),
    FIGHT3("fight3", false, 0, List.of(new Layer("music.fight3", 0.6f, 1.0f, 0))),
    STUN("stun", false, 0, List.of(new Layer("music.stun", 0.6f, 1.0f, 0))),
    FALL("fall", false, 0, List.of(new Layer("music.fall", 0.8f, 1.0f, 0))),
    COMPLETE("complete", false, 0, List.of(new Layer("music.complete", 0.7f, 1.0f, 0))),
    /** No bed at all: whichever is playing fades. */
    QUIET("quiet", false, 0, List.of()),
    THREADS("threads", false, 48, List.of(
            new Layer("audio.thread_string", 0.7f, 1.0f, 0),
            new Layer("audio.thread_chime", 0.35f, 1.0f, 0))),
    MUFFLE("muffle", false, 12, List.of(
            new Layer("audio.breath", 0.8f, 1.0f, 0))),
    SCREAMER("screamer", true, 10, List.of(
            new Layer("audio.screamer_impact", 1.0f, 1.0f, 0),
            new Layer("audio.screamer_crack", 0.7f, 1.0f, 0)));

    private final String id;
    private final boolean loud;
    private final int durationTicks;
    private final List<Layer> layers;

    AudioCue(String id, boolean loud, int durationTicks, List<Layer> layers) {
        this.id = id;
        this.loud = loud;
        this.durationTicks = durationTicks;
        this.layers = layers;
    }

    public String id() { return id; }
    public boolean loud() { return loud; }
    /** Zero denotes a bed that runs until explicitly stopped. */
    public int durationTicks() { return durationTicks; }
    public boolean bed() { return durationTicks == 0; }
    public List<Layer> layers() { return layers; }

    public static AudioCue byId(String id) {
        for (AudioCue cue : values()) {
            if (cue.id.equals(id)) return cue;
        }
        throw new IllegalArgumentException("Unknown audio cue: " + id);
    }

    public record Layer(SoundEvent sound, float volume, float pitch, int loopDelay) {
        Layer(String path, float volume, float pitch, int loopDelay) {
            this(SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath("unallocated", path)), volume, pitch, loopDelay);
        }
    }
}
