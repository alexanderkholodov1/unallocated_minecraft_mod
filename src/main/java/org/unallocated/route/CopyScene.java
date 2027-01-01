package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Trace;
import org.unallocated.route.RouteState.Traveler;

/** The copy of the town, whoever is in it and whatever for: its ground, its recordings, and on the first visit yours. */
final class CopyScene extends Scene {
    CopyScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        BlockPos mouth = state.place("mine.mouth");
        if (t.fell && !t.dead && state.fight == Fight.NONE && t.out && route.time >= t.miscopyAt) miscopy(p, t);
        glass(p, t);
        if (!t.out && p.getX() < mouth.getX() + 3 && p.getY() > mouth.getY() - 5) arrival(p, t);
        if (p.getY() < 44 && state.fight == Fight.NONE && !route.fall.on(p)) {
            // A second fall right after the first means the last firm ground was an island: further back, then.
            boolean again = route.time - t.fallen < 1200; t.fallen = route.time;
            BlockPos back = t.safe != null && !again ? t.safe : t.firm != null ? t.firm : t.dead ? state.place("arena") : state.place("self.road");
            route.fall.again(p, t, Vec3.atBottomCenterOf(back)); return;
        }
        route.fall.remember(p, t);
        if (route.time % 10 == 0 && p.onGround() && firm(p)) { if (t.safe != null && !t.safe.closerThan(p.blockPosition(), 14)) t.firm = t.safe; t.safe = p.blockPosition(); }
        if (state.fight == Fight.NONE && !state.off.contains(Console.PID)) Tape.ALL.forEach((id, tape) -> echo(p, t, id, tape));
        if (t.dead) { if (route.time % 30 == 0 && state.fight == RouteState.Fight.NONE) Bodies.threads(pocket(), p); return; }
        if (t.fell && t.out && t.taken < 0) yourself(p, t);
    }
    /** Out of a mine that was the same as theirs, into a town that is not: nothing at all for a moment, and then all of it. */
    private void arrival(ServerPlayer p, Traveler t) {
        t.out = true; state.setDirty(); route.music(p, ""); AudioSounds.stop(p);
        route.later(22, () -> { Say.sound(p.level(), p.blockPosition(), UnallocatedContent.ARRIVAL, 2, 1); Say.screen(p, "FOV", 40, 1); Say.bar(p, "route.unallocated.same"); });
    }
    /** It stands in the road and does what you did there, looking where you looked. Coming close, it stops, it turns, and it comes. */
    private void yourself(ServerPlayer p, Traveler t) {
        BlockPos at = state.place("self"); if (!at.closerToCenterThan(p.position(), 90)) return;
        var self = bodies.self(pocket(), p, at, 90); double near = self.distanceTo(p);
        if (!t.stalked) bodies.retrace(pocket(), walked(t, at), route.time);
        if (near < 34 && !t.own && p.hasLineOfSight(self)) { t.own = true; Say.bar(p, "route.unallocated.own"); }
        if (near < 20 && route.time % 50 == 0) Say.sound(pocket(), self.blockPosition(), UnallocatedContent.RECLAIMER_BREATH, 0.8F, 1.2F);
        if (near < 11 && !t.stalked) { t.stalked = true; t.stalkTicks = 0; Say.sound(pocket(), self.blockPosition(), UnallocatedContent.GLITCH, 2, 0.6F); }
        if (!t.stalked) return;
        bodies.approach(p, t.stalkTicks++ < 34 ? 0 : 0.32);
        // There is no getting away from it: out of its reach for long, up a wall or a pillar, it takes them all the same.
        if (self.distanceTo(p) < 2.4) { Say.scare(p); t.taken = 46; }
        else if (t.stalkTicks > 180) t.taken = 0; // out of its reach: it is in front of them the next moment, where they see who does it
    }
    /** What was seen of them on this road, or, when the game was closed since, the walk that everybody takes along it. */
    private static List<Trace> walked(Traveler t, BlockPos at) {
        if (t.trail.size() >= 40) return List.copyOf(t.trail);
        var walk = new ArrayList<Trace>(); double y = at.getY();
        for (int i = 0; i < 60; i++) walk.add(new Trace(at.getX() - 6 + i * 0.22, y, at.getZ() + 0.5, i < 40 ? -90 : -90 + (i - 40) * 4, 0, false)); for (int i = 0; i < 25; i++) walk.add(new Trace(at.getX() + 7.2, y, at.getZ() + 0.5, -10, i / 2F, false));
        t.trail.addAll(walk); return walk;
    }
    /** Each says its one sentence whenever it gets to it, to whoever is near: a few times, so that it is plain that it only has one. */
    private void echo(ServerPlayer p, Traveler t, String id, Tape tape) {
        BlockPos at = state.places.get(id + ".spot"); if (at == null) return;
        if (!at.closerToCenterThan(p.position(), 22)) { t.echoes.remove(id); return; }
        if (!tape.speaks(route.time) || !at.closerToCenterThan(p.position(), 14) || Say.busy(p) || t.echoes.merge(id, 1, Integer::sum) > (t.dead ? 1 : 3)) return;
        Say.speak(p, tape.name(), "route.unallocated." + id, Say.GREY);
        if (id.equals("kai") && t.echoes.get(id) == 2 && !t.seen) { t.seen = true; Say.bar(p, "route.unallocated.seen"); }
    }
    /** A hand on a recording: it comes apart, and what the program wrote under it can be read. */
    void touched(ServerPlayer p, String id) {
        if (state.fight != Fight.NONE || bodies.artifact(id) == null) return;
        bodies.shatter(pocket(), id, route.time + 60); Say.sound(pocket(), p.blockPosition(), UnallocatedContent.GLITCH, 1.4F, 0.7F); Say.tell(p, Component.translatable("tape.unallocated." + id).withColor(Say.LEAK), null);
    }
    private boolean firm(ServerPlayer p) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!pocket().getBlockState(p.blockPosition().offset(x, -1, z)).isSolidRender()) return false;
        return true;
    }
    /** Behind their back a patch of ground stops being what it was. It stays just as solid. */
    private void miscopy(ServerPlayer p, Traveler t) {
        // Seldom, never on a beat, and only a few times: enough to be noticed, not enough to turn the place into a board.
        boolean first = t.miscopyAt == 0; t.miscopyAt = route.time + 400 + p.getRandom().nextInt(900);
        if (first || t.miscopied >= 6) return;
        ServerLevel level = pocket(); Vec3 back = Vec3.directionFromRotation(0, p.getYRot() + p.getRandom().nextInt(101) - 50).scale(-(6 + p.getRandom().nextInt(10)));
        BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.position().add(back))).below();
        if (Math.abs(at.getY() - p.getY()) > 6) return;
        for (BlockPos each : BlockPos.betweenClosed(at, at.offset(1, 0, 1))) if (level.getBlockState(each).isSolidRender() && level.getBlockEntity(each) == null)
            level.setBlock(each, Blocks.CONCRETE.pick((each.getX() + each.getZ() & 1) == 0 ? DyeColor.MAGENTA : DyeColor.BLACK).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        t.miscopied++; // without a sound: it is found on turning round, never watched being swapped
    }
}
