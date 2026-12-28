package org.unallocated.route;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.unallocated.UnallocatedMod;
import org.unallocated.audio.AudioSounds;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.core.Act;
import org.unallocated.core.CoreRuntime;
import org.unallocated.map.Builder;
import org.unallocated.map.MineShape;
import org.unallocated.map.Way;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/**
 * The story, as docs/design/ROUTE.md tells it. A step is never stored as "where the script is": it is worked out every
 * tick from what the player has done, so dying, leaving, falling or skipping ahead can only ever land on a valid one.
 */
public final class Route {
    private static final Map<MinecraftServer, Route> SERVERS = new IdentityHashMap<>();
    private static final double STRETCH_TOP = MineShape.START_Y + 9;
    final MinecraftServer server; final RouteState state; final Bodies bodies = new Bodies(); final Showdown fight;
    private final List<BlockPos> souls = new ArrayList<>(); private int time; private @Nullable Way way;

    private Route(MinecraftServer server) {
        this.server = server; state = RouteState.get(server); fight = new Showdown(this);
        for (int i = 0; state.places.containsKey("soul." + i); i++) souls.add(state.places.get("soul." + i));
    }
    public static void initialize() {
        ServerLifecycleEvents.SERVER_STOPPED.register(SERVERS::remove);
        // The arrow's maps are read as the first player comes in, still behind the loading screen.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> { Route r = of(server); if (r != null && r.state.places.containsKey("spawn")) { r.way().warm(server.overworld()); r.way().warm(r.pocket()); } });
        ServerTickEvents.END_SERVER_TICK.register(server -> { Route r = of(server); if (r != null) r.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> { Route r = SERVERS.get(server); if (r != null) { r.traveler(handler.getPlayer()).fresh = true; r.fight.leave(handler.getPlayer()); } });
    }
    /** The running story of an UNALLOCATED world, or null in any other world. */
    public static @Nullable Route of(MinecraftServer server) {
        if (server == null || !server.isSameThread() || !CoreRuntime.get(server).state().active()) return null;
        return SERVERS.computeIfAbsent(server, Route::new);
    }
    /** Authoring: builds the world and remembers where everything ended up. */
    public static void author(MinecraftServer server) {
        var places = Builder.build(server); RouteState s = RouteState.get(server); s.places.clear(); s.places.putAll(places); s.setDirty();
        CoreRuntime.arm(server); UnallocatedMod.LOGGER.info("UNALLOCATED map authored places={}", places.size());
    }
    /** One line for tests and for the log. */
    public static String report(MinecraftServer server) {
        Route r = of(server); if (r == null) return "no story here"; var out = new StringBuilder("fight=" + r.state.fight + " ticks=" + r.state.ticks + " countdown=" + r.state.countdown + " captures=" + r.state.captures + " stops=" + r.state.stops + " known=" + r.state.known);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) { Traveler t = r.traveler(p); out.append(" | ").append(r.step(p, t)).append(" deaths=").append(t.deaths).append(" dead=").append(t.dead).append(" wraps=").append(t.wraps); }
        return out.toString();
    }
    ServerLevel pocket() { return server.getLevel(Builder.POCKET); }
    Traveler traveler(ServerPlayer p) { return state.traveler(p.getUUID()); }
    List<ServerPlayer> dead() { return server.getPlayerList().getPlayers().stream().filter(p -> traveler(p).dead).toList(); }
    public static boolean dead(ServerPlayer p) { Route r = of(p.level().getServer()); return r != null && r.traveler(p).dead; }

    // ------------------------------------------------------------------ the step
    Step step(ServerPlayer p, Traveler t) {
        if (state.fight.ordinal() >= Fight.COMPLETE.ordinal() || t.falling > 0 || t.heard >= 0 && t.heard <= HEARD || t.taken >= 0 || !p.isAlive()) return Step.NONE;
        if (t.heard > HEARD) return Step.COMING;
        if (t.dead) {
            if (state.fight == Fight.HELD) return state.awake ? Step.STOP : Step.DECIDE;
            if (state.fight != Fight.NONE) return state.knows(RouteState.PID) ? Step.STOP : Step.PROCESS;
            Step next = missing(); return next.depth() > t.depth() ? Step.DEEPER : next;
        }
        if (t.deaths > 0) return Step.RETURN;
        if (t.fell) return t.out ? Step.WHO : Step.OUT;
        // In the gallery the goal is its end; once it is, only walking out of the mouth gives the earlier goal back, not turning round.
        BlockPos mouth = state.place("mine.mouth"); boolean deep = p.getX() > 66 && p.getY() < mouth.getY() - 2, still = Step.END.name().equals(t.step) && p.getX() > mouth.getX() + 2;
        if (t.mine && p.level() == server.overworld() && (deep || still) && Math.abs(p.getZ() - 844) < 44) return Step.END;
        if (t.diary || t.mine) return Step.MINE;
        // Once at the house the goal is the diary, whichever way round the house its reader goes; only a real walk away gives the road back.
        double near = Step.DIARY.name().equals(t.step) ? 48 : 14;
        return p.level() == server.overworld() && state.place("noor.house").closerToCenterThan(p.position(), near) ? Step.DIARY : Step.ROAD;
    }
    private Step missing() {
        return !state.knows(RouteState.LIMIT, RouteState.CONTRACT) ? Step.PACT : !state.knows(RouteState.LOG, RouteState.NAME) ? Step.NAME : Step.PROCESS;
    }
    private boolean inStretch(ServerPlayer p, double from) {
        return p.level() == server.overworld() && p.getX() >= from && p.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 8
            && Math.abs(p.getZ() - MineShape.START_Z) < 14 && p.getY() < STRETCH_TOP && p.getY() > MineShape.START_Y - MineShape.SHAFT_DEPTH - 4;
    }

    /** The objective panel: goal, as much help as the time spent on it asks for, where it is, and what is known. */
    private void show(ServerPlayer p, Traveler t, Step step, boolean force) {
        boolean fighting = step == Step.STOP || step == Step.PROCESS && state.fight != Fight.NONE;
        int help = t.stepTicks > (fighting ? 500 : 1800) ? 2 : t.stepTicks > (fighting ? 160 : 600) ? 1 : 0;
        if (step == Step.DECIDE || step == Step.DEEPER || step == Step.RETURN) help = 2; if (step == Step.STOP) help = Math.max(1, help); if (step == Step.ROAD) help = Math.max(1, help); // how to read the arrow, from the first moment
        Loop loop = step == Step.END && inStretch(p, MineShape.START_X) ? loop(t) : Loop.NEW; BlockPos bed = step == Step.RETURN ? bed(p) : null; boolean beside = bed != null && beside(p, bed);
        String key = step.key() + (beside ? ".near" : loop == Loop.SAME ? ".same" : loop == Loop.ENDLESS ? ".back" : step == Step.END && t.early ? ".on" : "");
        if (step == Step.END && (t.early || loop == Loop.ENDLESS)) help = Math.max(1, help); if (loop == Loop.SAME || beside) help = 1;
        BlockPos at = switch (step) {
            case ROAD -> state.place("noor.house"); case DIARY -> state.place("noor.diary"); case MINE -> state.place("mine.inside");
            // Down to where the same candles come round again, then to the candles, then back to a point before they turned round.
            case END -> switch (loop) { case NEW -> MineShape.along(1.5 * MineShape.PERIOD); case SAME -> MineShape.candles(p.getX()); case ENDLESS -> MineShape.along(Math.max(1, t.best - t.wraps * MineShape.PERIOD - MineShape.START_X - 12)); };
            case OUT -> state.place("mine.mouth"); case WHO -> state.place("self"); case RETURN -> bed; default -> null; };
        String shown = key + help; force |= !shown.equals(t.shown); t.shown = shown;
        // The arrow leads to the next stretch that can be walked, so it is worked out again as the player moves.
        Way.Next next = null;
        if (at != null && (force || t.stepTicks % 5 == 0)) next = way().next(p.level(), p.position(), at, step != Step.OUT && !at.equals(state.place("plaza.bed")));
        if (t.stepTicks % 100 != 0 && !force && (next == null || next.equals(t.arrow))) return;
        t.arrow = next;
        CompoundTag tag = new CompoundTag(); tag.putString("goal", step == Step.NONE ? "" : key); tag.putInt("help", help);
        String command = t.dead ? Console.next(state, t) : ""; tag.putString("command", command);
        if (next != null) { tag.putIntArray("at", new int[] {next.at().getX(), next.at().getY(), next.at().getZ()}); tag.putInt("rest", next.rest()); }
        ListTag facts = new ListTag(); if (t.dead && state.fight == Fight.NONE) for (String fact : state.known) facts.add(StringTag.valueOf(fact)); tag.put("facts", facts);
        tag.putInt("depth", t.dead ? t.depth() : 0); tag.putBoolean("dead", t.dead); tag.putBoolean("locked", state.fight != Fight.NONE);
        Say.effect(p, "objective", tag, 0);
    }
    private Way way() { if (way == null) way = new Way(state.places); return way; }
    /** The bed under the player's eyes, whichever it is. From further away only the two that need no search: in the plaza and at Noor's. */
    private BlockPos bed(ServerPlayer p) {
        for (var e : state.places.entrySet()) if (e.getKey().startsWith("bed.") && beside(p, e.getValue())) return e.getValue();
        BlockPos plaza = state.place("plaza.bed"), noor = state.place("noor.bed"); return plaza.distToCenterSqr(p.position()) < noor.distToCenterSqr(p.position()) ? plaza : noor;
    }
    private static boolean beside(ServerPlayer p, BlockPos bed) {
        if (!bed.closerToCenterThan(p.position(), 3.2)) return false;
        var hit = p.level().clip(new ClipContext(p.getEyePosition(), Vec3.atBottomCenterOf(bed).add(0, 0.4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS || p.level().getBlockState(hit.getBlockPos()).is(BlockTags.BEDS);
    }
    private static Loop loop(Traveler t) { return Loop.of(t.best - MineShape.START_X, t.wraps, t.looped); }

    // ------------------------------------------------------------------ every tick
    private void tick() {
        var players = List.copyOf(server.getPlayerList().getPlayers()); if (players.isEmpty()) return;
        time++;
        for (ServerPlayer p : players) {
            Traveler t = traveler(p); if (!p.isAlive()) continue;
            if (t.fresh) { t.fresh = false; arrive(p, t); }
            p.setPermanentlyInvulnerable(true); if (time % 40 == 0) { p.getFoodData().setFoodLevel(20); p.getFoodData().setSaturation(5); }
            boolean ending = state.fight.ordinal() >= Fight.COMPLETE.ordinal();
            if (!ending) {
                if (p.level() == server.overworld()) above(p, t); else if (p.level() == pocket()) below(p, t);
                hear(p, t);
            }
            Step step = step(p, t); boolean changed = !step.name().equals(t.step);
            if (changed) { t.step = step.name(); t.stepTicks = 0; state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED step={} deaths={} dead={}", step, t.deaths, t.dead); } else t.stepTicks++;
            show(p, t, step, changed);
        }
        ServerLevel pocket = pocket();
        if (state.fight != Fight.POISON) bodies.souls(pocket, souls, time, state.fight == Fight.HELD && !state.awake || state.fight == Fight.COMPLETE, state.fight == Fight.COMPLETE && state.ticks > 260);
        fight.tick(players);
        CoreRuntime.get(server).act(state.fight != Fight.NONE ? Act.CLIMAX : players.stream().anyMatch(p -> traveler(p).fell) ? Act.POCKET : Act.LOBBY);
    }

    /** First tick in this body: after joining, after dying, after waking up. */
    private void arrive(ServerPlayer p, Traveler t) {
        // Vanilla drops a first-time player to the bottom of a world whose chunks are not ready yet.
        if (!t.away && !t.diary && t.deaths == 0 && !t.fell && !state.place("spawn").closerToCenterThan(p.position(), 60)) {
            BlockPos at = state.place("spawn"); Say.move(p, server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);
        }
        CompoundTag tag = new CompoundTag(); tag.putBoolean("on", t.dead); Say.effect(p, "dead", tag, 0); AudioSounds.play(p, "ambient", p.position()); t.heard = t.taken = t.crack = -1; t.settle = 0;
        org.unallocated.route.FakeRoster.frame(p); for (String name : List.of("Kai", "Zuri", "Noor")) if (state.fight != Fight.COMPLETE) org.unallocated.route.FakeRoster.add(p, name, 40 + name.length() * 23);
        Welcome.sidebar(server, p, t.dead || t.fell && t.deaths == 0);
        if (!t.away && t.deaths == 0 && !t.fell && !t.diary) Welcome.first(server, p);
        if (t.dead) {
            shears(p); if (state.fight == Fight.NONE) { Say.line(p, "route.unallocated.console.0", Say.WHITE); p.sendSystemMessage(Component.translatable("route.unallocated.console.1", Component.keybind("key.chat"), Component.literal(t.deaths == 1 ? "help" : Console.next(state, t)).withColor(Say.YELLOW)).withColor(Say.GREY)); }
            else fight.toSquare(p);
        } else if (t.deaths > 0) {
            ItemStack note = t.deaths == 1 ? Books.book("Noor I", "Noor", "book.unallocated.note1.", 2) : t.deaths == 2 ? Books.book("Noor II", "Noor", "book.unallocated.note2.", 2) : Books.book("Zuri", "Zuri", "book.unallocated.zuri.", 3);
            if (Books.give(p, note)) { t.notes++; Say.bar(p, t.deaths >= 3 ? "route.unallocated.note.zuri" : "route.unallocated.note.noor"); }
            command("time set 14500");
        }
        state.setDirty();
    }
    private void shears(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.SHEARS)) return;
        ItemStack stack = new ItemStack(Items.SHEARS); stack.set(DataComponents.ITEM_NAME, Component.translatable("item.unallocated.shears")); stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE); p.getInventory().add(stack);
    }
    void command(String text) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text); }

    // ------------------------------------------------------------------ the living world and the mine
    private void above(ServerPlayer p, Traveler t) {
        if (!t.away && t.deaths == 0 && !state.place("plaza").closerToCenterThan(p.position(), 27)) {
            t.away = true; state.setDirty(); Say.line(p, "route.unallocated.leave", Say.CYAN);
        }
        // At Noor's door, where the road leads anyway, and only when it is in the middle of what the player is looking at.
        if (!t.watched && t.away && t.deaths == 0 && !t.diary && time % 5 == 0 && SpyglassBait.stands(p, state.place("noor.house"))) { t.watched = true; state.setDirty(); Say.bar(p, "route.unallocated.someone"); }
        if (time % 20 == 0) {
            // Far from everything, or down some hole that is not the mine: the story quietly brings them back to the road.
            boolean lost = (p.getX() < -155 || p.getX() > 135 || p.getZ() < 685 || p.getZ() > 915) && !inStretch(p, MineShape.START_X) || p.getY() < 66 && !inStretch(p, MineShape.START_X - 30);
            t.lost = lost ? t.lost + 1 : 0;
            if (t.lost == 8) Say.bar(p, "route.unallocated.lost");
            if (t.lost > 14) { t.lost = 0; BlockPos back = state.place(t.diary ? "noor.house" : "spawn"); Say.cover(p, 0, 6, 12, 20); Say.move(p, server.overworld(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, -90, 0); }
        }
        if (!t.mine && p.getY() < state.place("mine.mouth").getY() - 2 && state.place("mine.inside").closerToCenterThan(p.position(), 9)) {
            t.mine = true; read(p, t); SpyglassBait.clear(p, "mine"); Say.sound(p.level(), p.blockPosition().below(12), UnallocatedContent.RECLAIMER_WHISPER, 0.8F, 0.6F); state.setDirty();
        }
        if (t.deaths > 0 && !t.dead && t.taken < 0 && p.isSleeping()) { t.taken = 0; }
        if (t.falling > 0) { falling(p, t); return; }
        if (time % 5 == 0) early(p, t);
        if (!inStretch(p, MineShape.START_X)) { t.best = -1e9; t.looped = t.gazed = 0; if (t.crack >= 0) t.crack = -1; return; }
        if (state.hole != null && p.getY() < MineShape.START_Y - 1.5) { t.falling = 1; return; }
        if (p.getX() >= MineShape.WRAP_X) {
            t.wraps++; state.setDirty(); p.teleportRelative(-MineShape.PERIOD, 0, 0);
            UnallocatedMod.LOGGER.info("UNALLOCATED mine wrap={}", t.wraps); return;
        }
        // Whoever runs clear of it the first time does not get away: the floor keeps going under them.
        if (state.hole != null && !t.fell && t.deaths == 0 && p.onGround() && time % 9 == 0) {
            Vec3 ahead = p.position().add(p.getKnownMovement().multiply(6, 0, 6)); int u = Math.floorMod((int) Math.floor(ahead.x) - MineShape.START_X, MineShape.PERIOD);
            for (int copy = 0; copy < MineShape.COPIES; copy++) dig(server.overworld(), new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD, MineShape.START_Y, (int) Math.floor(ahead.z)), -MineShape.SHAFT_DEPTH, 1);
            p.level().playSound(null, p.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.6F, 0.5F); return;
        }
        // Having recognised the candles is what opens it: turning back, or stopping beside them. Someone who only ever walks on gets there too, later.
        double along = p.getX() + t.wraps * MineShape.PERIOD, before = t.best - MineShape.START_X; t.best = Math.max(t.best, along); double now = t.best - MineShape.START_X;
        if (t.deaths == 0 && state.hole == null && before > 0) {
            if (before < Loop.SECOND && now >= Loop.SECOND) Say.bar(p, "route.unallocated.loop.again");
            if (before < Loop.THIRD && now >= Loop.THIRD) Say.bar(p, "route.unallocated.loop.same");
        }
        if (state.hole == null && loop(t) != Loop.NEW) {
            BlockPos candles = MineShape.candles(p.getX()); Vec3 flame = Vec3.atCenterOf(candles), to = flame.subtract(p.getEyePosition());
            // They call: a blue fire over them and a whisper from them. No block changes, so every copy stays the same.
            if (time % 2 == 0) p.level().sendParticles(p, ParticleTypes.SOUL_FIRE_FLAME, false, false, flame.x, flame.y + 0.35, flame.z, 2, 0.12, 0.25, 0.12, 0.02);
            if (t.looped++ % 100 == 0) Say.sound(p.level(), candles, UnallocatedContent.RECLAIMER_WHISPER, 1.2F, 0.7F);
            t.gazed = to.length() < 3 || to.length() < 6 && to.normalize().dot(p.getLookAngle()) > 0.93 ? t.gazed + 1 : 0; // walking past takes a second and a half
            if (t.crack < 0 && p.onGround() && (t.best - along > 5 || t.gazed >= 40 || now >= Loop.OPENS)) t.crack = 0;
        }
        if (t.crack >= 0 && state.hole == null) {
            BlockPos under = p.blockPosition().below();
            if (t.crack % 4 == 0) { p.level().playSound(null, under, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.4F, 0.5F + t.crack * 0.02F); p.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), p.getX(), p.getY(), p.getZ(), 16, 0.8, 0.1, 0.8, 0.05); }
            if (++t.crack > 14) { breakFloor(p); t.crack = -1; }
        }
    }
    /** Turning back before anything has repeated opens nothing. The mine answers, and the objective says to go on, until they do. */
    private void early(ServerPlayer p, Traveler t) {
        boolean down = step(p, t) == Step.END && t.wraps == 0 && !(inStretch(p, MineShape.START_X) && loop(t) != Loop.NEW); int here = down ? way().underground(p.position()) : -1;
        if (!down) t.deepest = 0; else if (here < 0) return;
        t.deepest = Math.max(t.deepest, here); boolean early = down && here < t.deepest - (t.early ? 2 : 12);
        if (early != t.early) { t.early = early; if (early) { t.knock = time; Say.bar(p, "route.unallocated.early"); } if (down) show(p, t, Step.END, true); }
        // Three knocks on the rock, once, from the side the way goes on.
        if (early && time - t.knock < 30 && (time - t.knock) % 10 == 0 && t.arrow != null) p.level().playSound(null, t.arrow.at(), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 1.6F, 0.5F);
    }
    /** Opens the same shaft in every copy of the stretch, so it is still there whichever way anyone comes back. */
    private void breakFloor(ServerPlayer p) {
        Vec3 ahead = p.position().add(p.getKnownMovement().multiply(6, 0, 6)); ServerLevel level = server.overworld();
        double u = Math.floorMod((int) Math.floor(ahead.x) - MineShape.START_X, MineShape.PERIOD) + 0.5; int z = (int) Math.floor(ahead.z);
        state.hole = new BlockPos(MineShape.START_X + (int) u, MineShape.START_Y, z); state.setDirty();
        for (int copy = 0; copy < MineShape.COPIES; copy++) dig(level, state.hole.offset(copy * MineShape.PERIOD, 0, 0), -MineShape.SHAFT_DEPTH, 1);
        // The same shaft continues above the corrupted gallery, ready before anyone gets there.
        ServerLevel pocket = pocket(); for (int x = -2; x <= 2; x++) for (int c = -2; c <= 2; c++) pocket.getChunk((state.hole.getX() >> 4) + x, (z >> 4) + c);
        for (int y = 3; y < 34; y++) for (int x = -4; x <= 4; x++) for (int c = -4; c <= 4; c++) if (Math.hypot(x, c) < 4.2 && (y > 5 || pocket.isEmptyBlock(state.hole.offset(x, y, c)) && Math.hypot(x, c) > 3)) pocket.setBlock(state.hole.offset(x, y, c), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        dig(pocket, state.hole, 1, 32);
        level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1, 0.5F); AudioSounds.play(p, "muffle", p.position());
        UnallocatedMod.LOGGER.info("UNALLOCATED mine floor breaks at {}", state.hole.toShortString());
    }
    private static void dig(ServerLevel level, BlockPos hole, int from, int to) {
        for (int y = from; y <= to; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) < 2.9) level.setBlock(hole.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    /** The two worlds meet in the dark of the shaft: same place, same speed, same look. */
    private void falling(ServerPlayer p, Traveler t) {
        t.falling++; p.fallDistance = 0;
        if (p.level() == server.overworld()) {
            if (p.getY() > MineShape.START_Y - 17 && t.falling < 100) { if (p.onGround() && p.getY() > MineShape.START_Y - 2) t.falling = 0; return; }
            double x = MineShape.START_X + (((p.getX() - MineShape.START_X) % MineShape.PERIOD) + MineShape.PERIOD) % MineShape.PERIOD;
            x = Math.clamp(x, state.hole.getX() - 1.2, state.hole.getX() + 2.2); double z = Math.clamp(p.getZ(), state.hole.getZ() - 1.2, state.hole.getZ() + 2.2);
            Vec3 speed = new Vec3(0, Math.min(-1.1, p.getDeltaMovement().y), 0); t.settle = 0;
            p.teleport(new TeleportTransition(pocket(), new Vec3(x, MineShape.START_Y + 27, z), speed, p.getYRot(), p.getXRot(), Set.of(), TeleportTransition.DO_NOTHING));
            return;
        }
        t.settle = p.onGround() ? t.settle + 1 : 0;
        if (t.settle < 3 && t.falling < 400) return;
        t.falling = 0; boolean first = !t.fell; t.fell = true; state.setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F); Say.cover(p, 0, 1, 4, 24);
        if (!first || t.deaths > 0) t.taken = 0; else { AudioSounds.play(p, "ambient", p.position()); Welcome.sidebar(server, p, true); }
    }

    // ------------------------------------------------------------------ the corrupted world
    private void below(ServerPlayer p, Traveler t) {
        if (t.falling > 0) { falling(p, t); return; }
        BlockPos mouth = state.place("mine.mouth");
        if (!t.out && p.getX() < mouth.getX() + 3 && p.getY() > mouth.getY() - 5) { t.out = true; state.setDirty(); Say.bar(p, "route.unallocated.same"); }
        if (p.getY() < 44 && state.fight == Fight.NONE) {
            // A second fall right after the first means the last firm ground was an island: go back to the road itself.
            boolean again = time - t.fallen < 1200; t.fallen = time;
            BlockPos back = t.safe != null && !again ? t.safe : t.out ? state.place("self.road") : state.place("mine.end");
            Say.cover(p, 0, 2, 8, 14); Say.move(p, pocket(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, p.getYRot(), 0); Say.bar(p, "route.unallocated.void");
        }
        if (time % 10 == 0 && p.onGround() && firm(p)) t.safe = p.blockPosition();
        if (t.dead) { if (time % 30 == 0 && state.fight.ordinal() < Fight.COMPLETE.ordinal()) Bodies.threads(pocket(), p, t.depth()); return; }
        if (t.deaths == 0 && t.fell && t.taken < 0) {
            // It stands in the road with your skin, turned away. Coming close is the first death.
            BlockPos at = state.place("self"); if (!at.closerToCenterThan(p.position(), 90)) return;
            var self = bodies.self(pocket(), p, at, 90); double near = self.distanceTo(p);
            if (near < 14 && time % 50 == 0) Say.sound(pocket(), at, UnallocatedContent.RECLAIMER_BREATH, 0.7F, 1.2F);
            if (near < 4.2) { bodies.turnSelf(p); Say.scare(p); t.taken = 34; }
        }
    }
    private boolean firm(ServerPlayer p) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!pocket().getBlockState(p.blockPosition().offset(x, -1, z)).isSolidRender()) return false;
        return true;
    }

    // ------------------------------------------------------------------ going deeper
    /** Something new was read. When nothing is left to read this deep, that is what it hears. */
    void learn(ServerPlayer p, String fact) {
        if (state.known.add(fact)) { state.setDirty(); p.level().playSound(null, p.blockPosition(), UnallocatedContent.TERMINAL, SoundSource.MASTER, 0.8F, 1.2F); Traveler t = traveler(p); t.stepTicks = 0; show(p, t, step(p, t), true); }
        Traveler t = traveler(p); if (t.dead && t.depth() < 3 && state.fight == Fight.NONE && t.heard < 0 && t.taken < 0 && missing().depth() > t.depth()) {
            Say.line(p, "route.unallocated.heard", Say.RED); reads(t, "route.unallocated.heard"); t.heard = Math.max(HEARD, t.reading - time); t.stood = p.position();
        }
    }
    /** Ticks from the first sounds until it arrives. */
    private static final int HEARD = 200;
    /** What was put on the console and still has to be read. It waits for that, up in the sky. */
    void reads(Traveler t, String... keys) {
        t.reading = Math.max(t.reading, time) + ReadingTime.ticks(java.util.Arrays.stream(keys).map(key -> Component.translatable(key).getString()).toArray(String[]::new));
        if (t.heard > HEARD) t.heard = Math.max(t.heard, t.reading - time);
    }
    private void hear(ServerPlayer p, Traveler t) {
        if (t.heard > HEARD) { // still reading, and whoever walks away has finished
            if (t.heard % 160 == 0) Say.sound(p.level(), p.blockPosition().above(31), UnallocatedContent.THREAD_VIBRATE, 2, 0.6F);
            t.heard = p.position().distanceTo(t.stood) > 5 ? HEARD : t.heard - 1; return;
        }
        if (t.heard >= 0) {
            if (t.heard % 40 == 0) Say.sound(p.level(), p.blockPosition().above(6 + t.heard / 8), UnallocatedContent.THREAD_VIBRATE, 2, 1.4F - t.heard / 250F);
            if (t.heard == 80) { p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, true, false)); Say.sound(p.level(), p.blockPosition().above(24), UnallocatedContent.RECLAIMER_ROAR, 3, 0.45F); }
            if (--t.heard < 0) t.taken = 24;
        }
        if (t.taken < 0) return;
        // Whoever lay down closes their eyes, so that it is plain that the bed worked.
        if (t.taken == 1 && p.isSleeping()) { Say.cover(p, 0, 16, 8, 0); Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.RECLAIMER_BREATH, 1.2F, 0.8F); }
        if (t.taken == 34 - 10) Say.scare(p);
        if (++t.taken == 56) { t.taken = -1; die(p, t); }
    }
    /** Cutting a thread is the way down that is always open. */
    public static void cut(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p);
        if (!t.dead || t.heard >= 0 || t.taken >= 0 || r.state.fight != Fight.NONE) return;
        if (t.depth() >= 3) { Say.bar(p, "route.unallocated.cut.bottom"); return; }
        t.heard = 90; Say.line(p, "route.unallocated.cut", Say.RED);
    }
    private void die(ServerPlayer p, Traveler t) {
        t.deaths++; t.out = t.fell = true; t.staying = false;
        t.grave = p.level() == pocket() && p.onGround() ? p.blockPosition() : t.safe != null ? t.safe : state.place("self.road");
        if (p.isSleeping()) p.stopSleeping();
        bodies.clearSelf(); state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED death={} depth={}", t.deaths, t.depth()); p.setPermanentlyInvulnerable(false); p.kill(p.level());
    }

    // ------------------------------------------------------------------ what the screen and the keys ask for
    /** "Not yet" on the death screen: stay dead, where you fell. */
    public static void stay(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || p.isAlive()) return;
        if (r.traveler(p).deaths > 0) { r.traveler(p).staying = true; r.state.setDirty(); }
        // Asked for here and not by the client: two messages may be handled in the other order, and the player would wake up alive.
        p.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
    }
    /** "I'm stuck" in the pause menu: open ground on the same side, with the same goal. Never skips anything. */
    public static void stuck(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || !p.isAlive()) return; Traveler t = r.traveler(p);
        if (t.taken >= 0 || t.crack >= 0 || t.falling > 0 || r.state.fight.ordinal() >= Fight.COMPLETE.ordinal()) return;
        if (r.state.fight != Fight.NONE) { r.fight.toSquare(p); return; }
        boolean below = p.level() == r.pocket(); if (below && !t.dead) t.out = true;
        BlockPos at = r.state.place(below ? "self.road" : t.diary ? "noor.house" : "spawn"); Say.cover(p, 0, 1, 8, 14);
        Say.move(p, below ? r.pocket() : r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, below ? 90 : -90, 0); r.state.setDirty();
    }
    /** Where the next body appears. Decided before it exists, so nobody ever sees the wrong place first. */
    public static @Nullable TeleportTransition respawn(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return null; Traveler t = r.traveler(p); if (p.isAlive()) return null;
        t.dead = t.staying || r.state.fight != Fight.NONE && t.deaths > 0; t.staying = false; t.fresh = true; r.state.setDirty();
        BlockPos at = t.dead ? t.grave : r.state.place("spawn"); ServerLevel level = t.dead ? r.pocket() : r.server.overworld();
        return new TeleportTransition(level, Vec3.atBottomCenterOf(at), Vec3.ZERO, t.dead ? p.getYRot() : -90, 0, TeleportTransition.DO_NOTHING);
    }
    /** A dead player agrees again and is alive at the hub. */
    public static boolean revive(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (!t.dead || r.state.fight != Fight.NONE || t.taken >= 0) return false;
        t.dead = false; t.heard = -1; t.fresh = true; BlockPos at = r.state.place("spawn"); Say.cover(p, 0, 1, 10, 16); p.removeEffect(MobEffects.DARKNESS);
        Say.move(p, r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0); r.state.setDirty(); return true;
    }
    void wake(ServerPlayer p) { Traveler t = traveler(p); t.dead = false; CompoundTag tag = new CompoundTag(); tag.putBoolean("on", false); Say.effect(p, "dead", tag, 0); p.removeAllEffects(); state.setDirty(); }

    /** Returns true when the line belongs to the console and nobody else should see it. */
    public static boolean chat(ServerPlayer p, String text) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (r.state.fight.ordinal() >= Fight.COMPLETE.ordinal()) return true;
        if (t.dead) {
            Say.sound(p.level(), p.blockPosition().above(8), UnallocatedContent.THREAD_VIBRATE, 0.4F + 0.25F * t.depth(), 0.6F + 0.15F * t.depth());
            Console.read(r, p, t, text); return true;
        }
        if (!Console.known(text)) return false;
        Say.raw(p, "> " + text.strip(), Say.WHITE); Say.line(p, "shell.unallocated.alive", Say.RED); return true;
    }
    /** Right click on a block. */
    public static void used(ServerPlayer p, BlockPos pos) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p);
        if (p.level() == r.server.overworld() && pos.equals(r.state.place("noor.diary"))) r.read(p, t);
        if (t.deaths > 0 && !t.dead && t.taken < 0 && p.level() == r.server.overworld() && p.level().getBlockState(pos).is(BlockTags.BEDS)) t.taken = 0;
        // Reaching for the candles is as good as looking at them.
        if (r.state.hole == null && t.crack < 0 && r.inStretch(p, MineShape.START_X) && p.level().getBlockState(pos).is(Blocks.CANDLE) && loop(t) != Loop.NEW) t.crack = 0;
    }
    private void read(ServerPlayer p, Traveler t) {
        if (t.diary) return;
        t.diary = true; Books.give(p, Books.diary()); state.setDirty(); if (t.deaths == 0) command("time set 13400");
    }
    public static boolean compass(ServerPlayer p, ItemStack stack) { Route r = of(p.level().getServer()); if (r == null || !stack.is(Items.NETHER_STAR)) return false; Welcome.selector(p); return true; }

    // ------------------------------------------------------------------ the end
    void finish(List<ServerPlayer> players, String ending) {
        for (ServerPlayer p : players) { CompoundTag tag = new CompoundTag(); tag.putString("id", ending); Say.effect(p, "ending", tag, 0); }
        bodies.clear(); fight.closeBar(); SERVERS.remove(server); org.unallocated.ending.EndingController.close(server, ending);
    }
}
