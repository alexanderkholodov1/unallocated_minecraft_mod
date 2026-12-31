package org.unallocated.route;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/** The copy of the town, whoever is in it and whatever for: its ground, its recordings, and on the first visit yours. */
final class CopyScene extends Scene {
    CopyScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        BlockPos mouth = state.place("mine.mouth");
        if (!t.out && t.fell && !t.dead && p.getY() < mouth.getY() - 3 && route.time % 140 == 0)
            Say.sound(pocket(), p.blockPosition().offset(8, 0, 0), route.time % 280 == 0 ? UnallocatedContent.RECLAIMER_CLICK : UnallocatedContent.RECLAIMER_BREATH, 1.2F, 0.6F);
        if (!t.out && t.fell && !t.dead) passing(p, t);
        if (t.fell && !t.dead && state.fight == Fight.NONE && route.time >= t.miscopyAt) miscopy(p, t);
        glass(p, t);
        if (!t.dead && !t.seen) { BlockPos kai = state.places.get("kai.spot"); if (kai != null && kai.closerToCenterThan(p.position(), 16)) { t.seen = true; Say.line(p, "route.unallocated.seen", Say.WHITE); } }
        if (!t.out && p.getX() < mouth.getX() + 3 && p.getY() > mouth.getY() - 5) { t.out = true; state.setDirty(); Say.bar(p, "route.unallocated.same"); }
        if (p.getY() < 44 && state.fight == Fight.NONE) {
            // A second fall right after the first means the last firm ground was an island: go back to the road itself.
            boolean again = route.time - t.fallen < 1200; t.fallen = route.time;
            BlockPos back = t.safe != null && !again ? t.safe : t.out ? state.place("self.road") : state.place("mine.end");
            Say.cover(p, 0, 2, 8, 14); Say.move(p, pocket(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, p.getYRot(), 0); Say.bar(p, "route.unallocated.void");
        }
        if (route.time % 10 == 0 && p.onGround() && firm(p)) t.safe = p.blockPosition();
        if (t.dead) {
            if (route.time % 30 == 0 && state.fight.ordinal() < Fight.COMPLETE.ordinal()) Bodies.threads(pocket(), p, state.places);
            return;
        }
        echo(p, "kai.spot", "Kai", "route.unallocated.kai", 120); echo(p, "zuri.spot", "Zuri", "route.unallocated.zuri", 170); echo(p, "noor.spot", "Noor", "route.unallocated.noor", 150);
        if (t.fell && t.taken < 0) {
            // It stands in the road with your skin, turned away. Coming close, it turns, and it comes.
            BlockPos at = state.place("self"); if (!at.closerToCenterThan(p.position(), 90)) return;
            var self = bodies.self(pocket(), p, at, 90); double near = self.distanceTo(p);
            if (near < 20 && route.time % 50 == 0) Say.sound(pocket(), self.blockPosition(), UnallocatedContent.RECLAIMER_BREATH, 0.8F, 1.2F);
            if (near < 11 && !t.stalked) { t.stalked = true; Say.sound(pocket(), self.blockPosition(), UnallocatedContent.RECLAIMER_CLICK, 2, 0.6F); }
            if (!t.stalked) return;
            bodies.approach(p, t.stalkTicks++ < 24 ? 0 : 0.32);
            if (self.distanceTo(p) < 2.4) { Say.scare(p); t.taken = 46; }
        }
    }
    /** An artefact: says its one sentence to whoever comes near, again and again, three times a visit: enough to
     *  hear that it only has one, and not so many that the chat loses what matters. */
    private void echo(ServerPlayer p, String spot, String name, String key, int every) {
        BlockPos at = state.places.get(spot);
        if (at == null) return;
        var heard = route.traveler(p).echoes;
        if (!at.closerToCenterThan(p.position(), 18)) heard.remove(name);
        else if (route.time % every == 0 && at.closerToCenterThan(p.position(), 12) && heard.merge(name, 1, Integer::sum) <= 3)
            p.sendSystemMessage(Component.literal("<" + name + "> ").append(Component.translatable(key)).withColor(Say.GREY));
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
