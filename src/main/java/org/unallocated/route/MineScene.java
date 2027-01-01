package org.unallocated.route;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import org.unallocated.UnallocatedMod;
import org.unallocated.audio.AudioSounds;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Traveler;

/**
 * The mine: a stretch that repeats and says nothing about it, somebody digging in it, and a floor that stops holding whoever walks on once they have read
 * what that somebody left. Nothing breaks and no hole is left: it is the player who goes through.
 */
final class MineScene extends Scene {
    /** One turn of what was recorded of Kai: three strokes, his line, a cut. */
    static final int TURN = 132;
    /** A moment after closing the note he leaves, and then so many steps. */
    private static final int AFTER_NOTE = 30, STEPS_ON = 34;
    MineScene(Route route) { super(route); }

    /** Blocks walked into the repeating stretch, laps included. Turning round takes the laps off the way back, never off this. */
    static double along(ServerPlayer p, Traveler t) { return p.getX() - MineShape.START_X + t.wraps * MineShape.PERIOD; }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (!t.mine && p.getY() < state.place("mine.mouth").getY() - 2 && state.place("mine.inside").closerToCenterThan(p.position(), 9)) { t.mine = true; route.read(p, t); SpyglassBait.clear(p, "mine"); state.setDirty(); }
        if (t.falling > 0) { route.fall.tick(p, t); return; }
        boolean here = route.inStretch(p, MineShape.START_X), near = route.inStretch(p, MineShape.START_X - 34);
        if (state.visit > 1) return;
        if (t.mine && t.kai < 2 && (near || p.getX() > state.place("mine.inside").getX() - 6 && p.getX() < MineShape.START_X && p.getY() < state.place("mine.mouth").getY())) digging(p, t);
        if (!here) {
            t.crack = -1; if (t.wraps > 0 && t.kai < 2 && !t.leaving && p.getX() < MineShape.START_X - 3 && near) { t.leaving = true; Say.bar(p, "route.unallocated.loop.out"); }
            if (!near) t.leaving = false; return;
        }
        repeat(p, t); kai(p, t); if (t.crack < 0) return;
        // For half a second the ground is there and is not, and then they are through it.
        if (t.crack % 6 == 0) { Say.sound(p.level(), p.blockPosition(), UnallocatedContent.SLIP, 0.7F + t.crack * 0.04F, 0.8F + t.crack * 0.015F); Say.screen(p, "FOV", 6, t.crack % 12 == 0 ? 0.3 : -0.3); }
        if (++t.crack > 20) { t.crack = -1; AudioSounds.play(p, "muffle", p.position()); route.fall.begin(p, t); }
    }

    // ------------------------------------------------------------------ the lap
    private void repeat(ServerPlayer p, Traveler t) {
        double before = along(p, t);
        // On: from the third copy to the same spot of the second. Back: from any copy to the same spot of the first, so that one turn is enough to leave.
        if (p.getX() >= MineShape.WRAP_X) shift(p, t, -1);
        else if (p.getX() > MineShape.START_X + MineShape.PERIOD + 2 && p.getKnownMovement().x < -0.02) { if (++t.turned > 24) { shift(p, t, -(int) ((p.getX() - MineShape.START_X) / MineShape.PERIOD)); t.turned = 0; } }
        else if (p.getKnownMovement().x > 0.02) t.turned = 0;
        if (!t.cart && before >= Loop.THIRD) { t.cart = true; Say.bar(p, "route.unallocated.loop.again"); }
    }
    private static void shift(ServerPlayer p, Traveler t, int copies) {
        if (copies == 0) return; t.wraps -= copies; p.teleportRelative(copies * MineShape.PERIOD, 0, 0); UnallocatedMod.LOGGER.info("UNALLOCATED mine lap={} shift={}", t.wraps, copies);
    }

    // ------------------------------------------------------------------ Kai
    private int beat() { return Math.floorMod(route.time, TURN); }
    /**
     * Somebody digs further on, always behind the next bend: stone being hit again and again, and then the block that gives. It is heard from the mouth of the mine on, as
     * her notebook says, and where it comes from is the way to go; a block only carries so far, so it sounds on that side of them, a little nearer with every lap.
     */
    private void digging(ServerPlayer p, Traveler t) {
        int beat = beat(); boolean gives = beat == 24 || beat == 47; if (!gives && (beat % 4 != 0 || beat > 46)) return;
        for (int copy = 0; copy < MineShape.COPIES; copy++) {
            BlockPos at = MineShape.kai(copy); boolean there = route.loop(p, t) == Loop.KAI; if (there ? !at.closerToCenterThan(p.position(), 21) && at.getX() < p.getX() : at.getX() < p.getX() + 6) continue;
            var ears = p.getEyePosition(); var way = net.minecraft.world.phys.Vec3.atCenterOf(at.relative(net.minecraft.core.Direction.NORTH)).subtract(ears); double far = way.length(), heard = Math.min(far, p.getX() < MineShape.START_X ? 19 : 17 - 2.5 * Math.min(2, t.wraps)); var from = ears.add(way.scale(heard / Math.max(0.1, far)));
            var stone = Blocks.STONE.defaultBlockState().getSoundType(); p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(gives ? stone.getBreakSound() : stone.getHitSound()), SoundSource.BLOCKS, from.x, from.y, from.z, gives ? 2 : 1.7F, gives ? 0.8F : 0.5F, p.getRandom().nextLong())); return;
        }
    }
    private void kai(ServerPlayer p, Traveler t) {
        boolean there = t.kai < 2 && route.loop(p, t) == Loop.KAI; bodies.kais(server.overworld(), there, beat(), p);
        if (there) {
            int copy = Math.clamp(Math.round((p.getX() - MineShape.START_X - MineShape.KAI) / MineShape.PERIOD), 0, MineShape.COPIES - 1); if (!bodies.kaiIn(copy)) return;
            BlockPos at = MineShape.kai(copy); double far = Math.sqrt(at.distToCenterSqr(p.position()));
            if (t.kai == 0 && far < 13) { t.kai = 1; state.setDirty(); Say.bar(p, "route.unallocated.kai.met"); }
            if (far < 14 && beat() == 52 && !Say.busy(p)) { t.heard++; Say.speak(p, "Kai", t.heard < 3 ? "route.unallocated.kai" : "route.unallocated.kai.cut", Say.GREY); }
            if (beat() == 96 && far < 14) p.level().playSound(null, at, UnallocatedContent.GLITCH, SoundSource.HOSTILE, 0.8F, 0.8F);
            // Whoever stays to listen sees it break by itself.
            if (t.heard >= 3 && far < 8 && beat() == 78) touched(p, t);
            return;
        }
        if (t.kai < 2) return;
        // Only once it has been read and put away, and only under somebody who walks on.
        if (t.note && !Say.busy(p)) t.noted++; if (t.noted > AFTER_NOTE && t.noted < 10_000) { t.noted = AFTER_NOTE + 1; if (p.onGround() && p.getKnownMovement().horizontalDistance() > 0.06 && ++t.corner > STEPS_ON && t.crack < 0) { t.noted = 10_000; t.corner = 0; t.crack = 0; } }
    }
    /** He screams, comes apart, and what the program knows of him is left on the floor. */
    void touched(ServerPlayer p, Traveler t) {
        if (t.kai >= 2) return;
        t.kai = 2; Say.hush(p); bodies.breakKais(server.overworld()); Say.scare(p); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.SHRIEK, 1.2F, 0.9F); state.setDirty(); route.papers(server.getPlayerList().getPlayers());
        UnallocatedMod.LOGGER.info("UNALLOCATED mine Kai is gone, lap={}", t.wraps);
    }
}
