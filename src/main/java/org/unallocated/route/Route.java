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
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignTextSlot;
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
    private final java.util.Set<java.util.UUID> here = new java.util.HashSet<>();
    private final List<BlockPos> souls = new ArrayList<>(); private int time, due, summoned; private @Nullable Way way;

    private Route(MinecraftServer server) {
        this.server = server; state = RouteState.get(server); fight = new Showdown(this);
        for (int i = 0; state.places.containsKey("soul." + i); i++) souls.add(state.places.get("soul." + i));
    }
    public static void initialize() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { SERVERS.remove(server); WARMED.remove(server); });
        // The arrow's maps take seconds to read: that happens while the world opens, before anybody is in it to feel it.
        ServerLifecycleEvents.SERVER_STARTED.register(Route::warm);
        ServerTickEvents.END_SERVER_TICK.register(server -> { Route r = of(server); if (r != null) r.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> { Route r = SERVERS.get(server); if (r != null) { r.traveler(handler.getPlayer()).fresh = true; r.fight.leave(handler.getPlayer()); } });
    }
    private static final Map<MinecraftServer, Way> WARMED = new IdentityHashMap<>();
    private static void warm(MinecraftServer server) {
        var places = RouteState.get(server).places; ServerLevel pocket = server.getLevel(Builder.POCKET);
        if (!places.containsKey("spawn") || pocket == null) return;
        long start = System.nanoTime(); Way ready = new Way(places); ready.warm(server.overworld()); ready.warm(pocket); WARMED.put(server, ready);
        UnallocatedMod.LOGGER.info("UNALLOCATED arrow maps read in {} ms", (System.nanoTime() - start) / 1_000_000);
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
        for (ServerPlayer p : server.getPlayerList().getPlayers()) { Traveler t = r.traveler(p); out.append(" | ").append(r.step(p, t)).append(" suspicion=").append(r.state.suspicion).append(" deaths=").append(t.deaths).append(" dead=").append(t.dead).append(" wraps=").append(t.wraps); }
        return out.toString();
    }
    ServerLevel pocket() { return server.getLevel(Builder.POCKET); }
    Traveler traveler(ServerPlayer p) { return state.traveler(p.getUUID()); }
    List<ServerPlayer> dead() { return server.getPlayerList().getPlayers().stream().filter(p -> traveler(p).dead).toList(); }
    public static boolean dead(ServerPlayer p) { Route r = of(p.level().getServer()); return r != null && r.traveler(p).dead; }

    // ------------------------------------------------------------------ the step
    Step step(ServerPlayer p, Traveler t) {
        if (state.fight.ordinal() >= Fight.COMPLETE.ordinal() || t.falling > 0 || t.taken >= 0 || !p.isAlive()) return Step.NONE;
        if (t.dead) {
            if (state.fight == Fight.HELD) return state.awake ? Step.STOP : Step.DECIDE;
            if (state.fight != Fight.NONE) return state.knows(RouteState.PID) ? Step.STOP : Step.PROCESS;
            return state.knows(RouteState.FICHA, RouteState.ORDERS, RouteState.LOG, RouteState.NOOR) ? Step.PROCESS : Step.FILES;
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
    /** It has been read what it is and what it was told: only then can it come down. */
    boolean ready() { return state.knows(RouteState.FICHA, RouteState.ORDERS, RouteState.LOG, RouteState.NOOR); }
    private boolean inStretch(ServerPlayer p, double from) {
        return p.level() == server.overworld() && p.getX() >= from && p.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 8
            && Math.abs(p.getZ() - MineShape.START_Z) < 14 && p.getY() < STRETCH_TOP && p.getY() > MineShape.START_Y - MineShape.SHAFT_DEPTH - 4;
    }

    /** Ticks without progress until the goal is said, then where it is, then exactly what to do. */
    private static int[] patience(Step step) {
        return switch (step) {
            case FILES, PROCESS -> new int[] {1800, 3000, 4200};
            case STOP -> new int[] {200, 600, 1200};
            case DECIDE -> new int[] {60, 240, 600};
            case END -> new int[] {1200, 2400, 3600};
            // Before her house and between it and the mine there is one way on: a minute without finding it is being lost.
            case ROAD, MINE -> new int[] {1200, 2400, 3600};
            default -> new int[] {2400, 4200, 6000};
        };
    }
    /** How much is on screen: what the time spent in this step has earned, or what was asked for if that is more. */
    private static int help(Traveler t, Step step) {
        int[] wait = patience(step); return Math.max(t.level, t.stepTicks >= wait[2] ? 3 : t.stepTicks >= wait[1] ? 2 : t.stepTicks >= wait[0] ? 1 : 0);
    }
    /**
     * The objective panel. Nothing of it is on screen while the player is getting somewhere; a lost player gets the goal,
     * later where it is, and only at the end what to type.
     */
    private void show(ServerPlayer p, Traveler t, Step step, boolean force) {
        int help = help(t, step);
        Loop loop = step == Step.END && inStretch(p, MineShape.START_X) ? loop(t) : Loop.NEW; BlockPos bed = step == Step.RETURN ? bed(p) : null; boolean beside = bed != null && beside(p, bed);
        String key = step.key() + (beside ? ".near" : loop == Loop.SAME ? ".same" : loop == Loop.ENDLESS ? ".back" : step == Step.END && t.early ? ".on" : "");
        BlockPos at = help < 2 ? null : switch (step) {
            case ROAD -> state.place("noor.house"); case DIARY -> state.place("noor.diary"); case MINE -> state.place("mine.inside");
            // Down to where the same candles come round again, then to the candles, then back to a point before they turned round.
            case END -> switch (loop) { case NEW -> MineShape.along(1.5 * MineShape.PERIOD); case SAME -> MineShape.candles(p.getX()); case ENDLESS -> MineShape.along(Math.max(1, t.best - t.wraps * MineShape.PERIOD - MineShape.START_X - 12)); };
            case OUT -> state.place("mine.mouth"); case WHO -> state.place("self"); case RETURN -> bed; default -> null; };
        String shown = key + help; force |= !shown.equals(t.shown); t.shown = shown;
        // The arrow leads to the next stretch that can be walked, so it is worked out again as the player moves.
        Way.Next next = null;
        if (at != null && (force || t.stepTicks % 5 == 0)) next = way().next(p.level(), p.position(), at, step != Step.OUT);
        if (t.stepTicks % 100 != 0 && !force && (next == null || next.equals(t.arrow))) return;
        t.arrow = next;
        CompoundTag tag = new CompoundTag(); tag.putString("goal", step == Step.NONE ? "" : key); tag.putInt("help", help);
        tag.putString("command", t.dead && help >= 3 ? Console.next(state) : "");
        if (next != null) { tag.putIntArray("at", new int[] {next.at().getX(), next.at().getY(), next.at().getZ()}); tag.putInt("rest", next.rest()); }
        tag.putBoolean("dead", t.dead); tag.putBoolean("locked", state.fight != Fight.NONE);
        Say.effect(p, "objective", tag, 0);
    }
    private Way way() { if (way == null) way = WARMED.containsKey(server) ? WARMED.remove(server) : new Way(state.places); return way; }
    /** The bed under the player's eyes, whichever it is. From further away the one that needs no search: Noor's. */
    private BlockPos bed(ServerPlayer p) {
        for (var e : state.places.entrySet()) if (e.getKey().startsWith("bed.") && beside(p, e.getValue())) return e.getValue();
        return state.place("noor.bed");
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
            if (t.welcome == time) Say.line(p, "route.unallocated.welcome", Say.GREY);
            p.setPermanentlyInvulnerable(true); if (time % 40 == 0) { p.getFoodData().setFoodLevel(20); p.getFoodData().setSaturation(5); }
            boolean ending = state.fight.ordinal() >= Fight.COMPLETE.ordinal();
            if (!ending) {
                if (p.level() == server.overworld()) above(p, t); else if (p.level() == pocket()) below(p, t);
                taken(p, t);
            }
            Step step = step(p, t); boolean changed = !step.name().equals(t.step);
            if (changed) { t.step = step.name(); t.stepTicks = 0; t.level = 0; state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED step={} deaths={} dead={}", step, t.deaths, t.dead); } else t.stepTicks++;
            show(p, t, step, changed);
        }
        ServerLevel pocket = pocket();
        if (state.fight != Fight.POISON) bodies.souls(pocket, souls, time, state.fight == Fight.HELD && !state.awake || state.fight == Fight.COMPLETE, state.fight == Fight.COMPLETE && state.ticks > 260);
        bodies.friends(pocket, state.places, time, state.fight != Fight.NONE);
        disturb(players);
        if (time % 100 == 50) tables(players);
        fight.tick(players);
        CoreRuntime.get(server).act(state.fight != Fight.NONE ? Act.CLIMAX : players.stream().anyMatch(p -> traveler(p).fell) ? Act.POCKET : Act.LOBBY);
    }

    /** First tick in this body: after joining, after dying, after waking up. */
    private void arrive(ServerPlayer p, Traveler t) {
        // Vanilla drops a first-time player to the bottom of a world whose chunks are not ready yet.
        if (!t.away && !t.diary && t.deaths == 0 && !t.fell && !state.place("spawn").closerToCenterThan(p.position(), 60)) {
            BlockPos at = state.place("spawn"); Say.move(p, server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);
        }
        CompoundTag tag = new CompoundTag(); tag.putBoolean("on", t.dead); Say.effect(p, "dead", tag, 0); AudioSounds.play(p, "ambient", p.position()); t.taken = t.crack = -1; t.settle = 0; t.stalked = false;
        org.unallocated.route.FakeRoster.frame(p); for (String name : List.of("Kai", "Zuri", "Noor")) if (state.fight != Fight.COMPLETE) org.unallocated.route.FakeRoster.add(p, name, 40 + name.length() * 23);
        name(state.places.get("you.sign"), p.getGameProfile().name());
        // Coming back to an unfinished visit: the program knows who this is.
        if (here.add(p.getUUID()) && (t.diary || t.deaths > 0) && state.fight == Fight.NONE) Say.line(p, "route.unallocated.again", Say.RED);
        if (!t.away && t.deaths == 0 && !t.fell && !t.diary) { Welcome.first(p); t.welcome = time + 160; }
        if (t.dead) {
            shears(p); if (state.fight == Fight.NONE) Say.line(p, "route.unallocated.console", Say.WHITE); else fight.toSquare(p);
        } else if (t.deaths > 0) command("time set 14500");
        if (t.deaths > 0 && Books.give(p, Books.book("Noor I", "Noor", "book.unallocated.note1.", 3))) Say.line(p, "route.unallocated.note", Say.CYAN);
        // Caught a second time: someone else left word about what comes at the end.
        if (t.deaths > 1 && Books.give(p, Books.book("Kai", "Kai", "book.unallocated.note2.", 1))) Say.line(p, "route.unallocated.note2", Say.CYAN);
        state.setDirty();
    }
    /** The third house of the friends' street has this player's name on its sign. */
    private void name(@Nullable BlockPos sign, String who) {
        if (sign == null || !(server.overworld().getBlockEntity(sign) instanceof SignBlockEntity board)) return;
        List<Component> lines = List.of(Component.translatable("map.unallocated.claim"), Component.literal(who), Component.empty(), Component.empty());
        board.setText(new SignText(lines, lines, DyeColor.BLACK, false), SignTextSlot.FRONT);
    }
    private void shears(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.SHEARS)) return;
        ItemStack stack = new ItemStack(Items.SHEARS); stack.set(DataComponents.ITEM_NAME, Component.translatable("item.unallocated.shears")); stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE); p.getInventory().add(stack);
    }
    void command(String text) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text); }

    // ------------------------------------------------------------------ the living world and the mine
    private void above(ServerPlayer p, Traveler t) {
        if (!t.away && t.deaths == 0 && !state.place("plaza").closerToCenterThan(p.position(), 27)) { t.away = true; state.setDirty(); }
        watch(p, t);
        window(p, t);
        if (time % 10 == 0) ritual(p, t);
        glass(p, t);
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
        if (t.away && t.deaths == 0 && !t.fell && !t.dead && !inStretch(p, MineShape.START_X - 30)) passing(p, t);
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
            // Only after a couple of laps: whoever is paying attention has seen it for themselves by then.
            if (before < Loop.THIRD && now >= Loop.THIRD) Say.bar(p, "route.unallocated.loop.again");
            if (before < Loop.OPENS - 14 && now >= Loop.OPENS - 14) Say.bar(p, "route.unallocated.loop.same");
        }
        if (state.hole == null && loop(t) != Loop.NEW) {
            BlockPos candles = MineShape.candles(p.getX()); Vec3 flame = Vec3.atCenterOf(candles), to = flame.subtract(p.getEyePosition());
            // They call: a blue fire over them and a whisper from them. No block changes, so every copy stays the same.
            if (time % 2 == 0) p.level().sendParticles(p, ParticleTypes.SOUL_FIRE_FLAME, false, false, flame.x, flame.y + 0.35, flame.z, 2, 0.12, 0.25, 0.12, 0.02);
            // The voice comes from further on in the dark, not from the flames.
            if (t.looped % 100 == 0) Say.sound(p.level(), p.blockPosition().offset(18, -2, 0), UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.7F);
            // Once, a candle appears where they have just been, and nobody put it there.
            if (++t.looped == 80) strayCandle(p);
            t.gazed = to.length() < 3 || to.length() < 6 && to.normalize().dot(p.getLookAngle()) > 0.93 ? t.gazed + 1 : 0; // walking past takes a second and a half
            if (t.crack < 0 && p.onGround() && (t.best - along > 5 || t.gazed >= 50 || now >= Loop.OPENS)) t.crack = 0;
        }
        if (t.crack >= 0 && state.hole == null) {
            BlockPos under = p.blockPosition().below();
            if (t.crack % 4 == 0) { p.level().playSound(null, under, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.4F, 0.5F + t.crack * 0.02F); p.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), p.getX(), p.getY(), p.getZ(), 16, 0.8, 0.1, 0.8, 0.05); }
            if (++t.crack > 14) { breakFloor(p); t.crack = -1; }
        }
    }
    /**
     * The one who wears your face. Only for somebody who has read about it, far off among trees, never by Noor's house,
     * each time somewhere else and minutes apart. Nothing says it is there: it is for whoever is looking.
     */
    private void watch(ServerPlayer p, Traveler t) {
        if (!t.diary || t.sights >= 3 || t.dead || t.falling > 0 || state.fight != Fight.NONE || time % 10 != 0 || time < t.sighted + 3600) return;
        BlockPos house = state.place("noor.house"); if (house.closerToCenterThan(p.position(), 32) || p.getY() < house.getY() - 3 || inStretch(p, MineShape.START_X - 30)) return;
        ServerLevel level = p.level();
        for (int i = 0; i < 24; i++) {
            Vec3 way = Vec3.directionFromRotation(0, p.getYRot() + p.getRandom().nextInt(31) - 15).scale(28 + p.getRandom().nextInt(17));
            int x = (int) Math.floor(p.getX() + way.x), z = (int) Math.floor(p.getZ() + way.z); if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos at = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (house.closerThan(at, 36) || !level.getBlockState(at.below()).is(BlockTags.DIRT) && !level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) || !trees(level, at)) continue;
            if (SpyglassBait.stands(p, at)) { t.sights++; t.sighted = time; state.setDirty(); return; }
        }
    }
    private static boolean trees(ServerLevel level, BlockPos at) {
        for (BlockPos near : BlockPos.betweenClosed(at.offset(-4, 1, -4), at.offset(4, 2, 4))) if (level.getBlockState(near).is(BlockTags.LOGS)) return true;
        return false;
    }
    /** What lies on a table is picked up into the hand; a book opens there and then. */
    public static void pickUp(ServerPlayer p, ItemFrame frame) {
        Route r = of(p.level().getServer()); if (r == null || frame.getItem().isEmpty() || !p.isAlive()) return;
        ItemStack thing = frame.getItem().copy(); hold(p, thing);
        if (p.getMainHandItem().is(Items.WRITTEN_BOOK)) p.openItemGui(p.getMainHandItem(), InteractionHand.MAIN_HAND);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
        if (frame.entityTags().contains(Books.TABLE_ID + "diary")) r.read(p, r.traveler(p));
        // Once everybody here has it, the table is empty.
        if (r.server.getPlayerList().getPlayers().stream().allMatch(other -> slot(other, thing) >= 0)) frame.discard();
    }
    private static int slot(ServerPlayer p, ItemStack thing) {
        var inventory = p.getInventory(); var written = thing.get(DataComponents.WRITTEN_BOOK_CONTENT);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack held = inventory.getItem(i); var other = held.get(DataComponents.WRITTEN_BOOK_CONTENT);
            if (written != null ? other != null && other.title().raw().equals(written.title().raw()) : held.is(thing.getItem()) && held.getHoverName().equals(thing.getHoverName())) return i;
        }
        return -1;
    }
    private static void hold(ServerPlayer p, ItemStack thing) {
        var inventory = p.getInventory(); int at = slot(p, thing);
        if (at < 0) {
            at = inventory.getSelectedItem().isEmpty() ? inventory.getSelectedSlot() : 0;
            while (at < 9 && !inventory.getItem(at).isEmpty()) at++;
            if (at == 9) { inventory.add(thing); return; }
            inventory.setItem(at, thing);
        }
        if (at >= 9) return;
        inventory.setSelectedSlot(at); p.connection.send(new ClientboundSetHeldSlotPacket(at)); p.inventoryMenu.broadcastChanges();
    }
    /** A book somebody here has not got yet is back on its table. */
    private void tables(List<ServerPlayer> players) {
        ServerLevel level = server.overworld();
        for (var book : List.of(Map.entry("diary", Books.diary()), Map.entry("kai", Books.kai()), Map.entry("zuri", Books.zuri()), Map.entry("home", Books.home()))) {
            BlockPos at = state.places.get("table." + book.getKey()); if (at == null || !level.isPositionEntityTicking(at) || players.stream().allMatch(p -> slot(p, book.getValue()) >= 0)) continue;
            if (level.getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(at), f -> f.entityTags().contains(Books.TABLE_TAG)).isEmpty()) Books.lay(level, at, book.getValue(), book.getKey());
        }
    }
    /** Three candles on the three stones: they go out together, and something says a name. */
    private void ritual(ServerPlayer p, Traveler t) {
        BlockPos first = state.places.get("ritual.0"); if (t.rite || first == null || !first.closerToCenterThan(p.position(), 14)) return;
        ServerLevel level = p.level();
        for (int i = 0; i < 3; i++) { var top = level.getBlockState(state.place("ritual." + i).above()); if (!top.is(Blocks.CANDLE) || !top.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) return; }
        t.rite = true;
        for (int i = 0; i < 3; i++) { BlockPos at = state.place("ritual." + i).above(); level.setBlock(at, level.getBlockState(at).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false), Block.UPDATE_ALL); level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.1, 0.3, 0.1, 0.01); }
        Say.sound(level, p.blockPosition(), UnallocatedContent.RECLAIMER_WHISPER, 2, 0.5F); p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false));
        Say.line(p, "route.unallocated.ritual", Say.RED); Say.raw(p, "<?> " + p.getGameProfile().name(), Say.GREY);
    }
    /** What the spyglass rests on is told: who it is, and what they are doing. */
    private void glass(ServerPlayer p, Traveler t) {
        if (!p.isScoping() || time % 5 != 0) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (var body : p.level().getEntities(net.minecraft.world.entity.EntityTypes.MANNEQUIN, p.getBoundingBox().inflate(64), e -> e.entityTags().contains(Bodies.TAG))) {
            Vec3 to = body.getEyePosition().subtract(0, 0.4, 0).subtract(eye); if (to.normalize().dot(look) < 0.995 || !p.hasLineOfSight(body)) continue; // anywhere on them, not one point
            String name = body.getCustomName() == null ? "soul" : body.getCustomName().getString().toLowerCase(java.util.Locale.ROOT);
            if (!List.of("kai", "zuri", "noor", "soul").contains(name)) continue;
            if (!name.equals(t.spied)) { t.spied = name; Say.bar(p, "spy.unallocated." + name); }
            return;
        }
        t.spied = "";
    }
    /** Behind their back a patch of ground stops being what it was. It stays just as solid. */
    private void miscopy(ServerPlayer p, Traveler t) {
        // Seldom, never on a beat, and only a few times: enough to be noticed, not enough to turn the place into a board.
        boolean first = t.miscopyAt == 0; t.miscopyAt = time + 400 + p.getRandom().nextInt(900);
        if (first || t.miscopied >= 6) return;
        ServerLevel level = pocket(); Vec3 back = Vec3.directionFromRotation(0, p.getYRot() + p.getRandom().nextInt(101) - 50).scale(-(6 + p.getRandom().nextInt(10)));
        BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.position().add(back))).below();
        if (Math.abs(at.getY() - p.getY()) > 6) return;
        for (BlockPos each : BlockPos.betweenClosed(at, at.offset(1, 0, 1))) if (level.getBlockState(each).isSolidRender() && level.getBlockEntity(each) == null)
            level.setBlock(each, Blocks.CONCRETE.pick((each.getX() + each.getZ() & 1) == 0 ? DyeColor.MAGENTA : DyeColor.BLACK).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        t.miscopied++; // without a sound: it is found on turning round, never watched being swapped
    }
    /** A candle a few steps back, in every copy of the stretch, with the sound of being set down. */
    private void strayCandle(ServerPlayer p) {
        ServerLevel level = p.level(); Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-4);
        for (int drop = 2; drop >= -2; drop--) {
            BlockPos at = BlockPos.containing(p.position().add(back)).above(drop);
            var lit = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true);
            if (!level.getBlockState(at).isAir() || !lit.canSurvive(level, at)) continue;
            light(level, at, lit); level.playSound(null, at, SoundEvents.CANDLE_PLACE, SoundSource.BLOCKS, 2, 0.8F); Say.bar(p, "route.unallocated.loop.candle"); return;
        }
    }
    /** In the repeating stretch whatever is set down is in every copy. */
    private void light(ServerLevel level, BlockPos at, net.minecraft.world.level.block.state.BlockState lit) {
        if (level == server.overworld() && at.getX() >= MineShape.START_X && at.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES && Math.abs(at.getZ() - MineShape.START_Z) < 14 && at.getY() < STRETCH_TOP) {
            int u = Math.floorMod(at.getX() - MineShape.START_X, MineShape.PERIOD);
            for (int copy = 0; copy < MineShape.COPIES; copy++) level.setBlock(new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD, at.getY(), at.getZ()), lit, Block.UPDATE_ALL);
        } else level.setBlock(at, lit, Block.UPDATE_ALL);
    }
    /** Steps of nobody: now and then someone walks past behind the player, and there is nobody there. */
    private void passing(ServerPlayer p, Traveler t) {
        if (t.steps == 0) t.steps = time + 700 + p.getRandom().nextInt(500);
        int k = time - t.steps; if (k < 0) return;
        if (k >= 42) { t.steps = time + 1800 + p.getRandom().nextInt(900); return; }
        if (k % 6 != 0) return;
        Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-4), side = new Vec3(-back.z, 0, back.x).scale(0.25);
        BlockPos at = BlockPos.containing(p.position().add(back).add(side.scale(k / 6 - 3)));
        var below = p.level().getBlockState(at.below()); if (below.isAir()) below = p.level().getBlockState(p.blockPosition().below());
        p.level().playSound(null, at, below.getSoundType().getStepSound(), SoundSource.PLAYERS, 0.9F, 0.85F);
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
        // No tunnel is left to look back up.
        for (int y = 6; y <= 32; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) < 2.9) pocket().setBlock(state.hole.offset(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F); Say.cover(p, 0, 1, 4, 24);
        if (!first || t.deaths > 0) t.taken = 0; else AudioSounds.play(p, "ambient", p.position());
    }

    // ------------------------------------------------------------------ the corrupted world
    private void below(ServerPlayer p, Traveler t) {
        if (t.falling > 0) { falling(p, t); return; }
        BlockPos mouth = state.place("mine.mouth");
        if (!t.out && t.fell && !t.dead && p.getY() < mouth.getY() - 3 && time % 140 == 0)
            Say.sound(pocket(), p.blockPosition().offset(8, 0, 0), time % 280 == 0 ? UnallocatedContent.RECLAIMER_CLICK : UnallocatedContent.RECLAIMER_BREATH, 1.2F, 0.6F);
        if (!t.out && t.fell && !t.dead) passing(p, t);
        if (t.fell && !t.dead && state.fight == Fight.NONE && time >= t.miscopyAt) miscopy(p, t);
        glass(p, t);
        if (!t.dead && !t.seen) { BlockPos kai = state.places.get("kai.spot"); if (kai != null && kai.closerToCenterThan(p.position(), 16)) { t.seen = true; Say.line(p, "route.unallocated.seen", Say.WHITE); } }
        if (!t.out && p.getX() < mouth.getX() + 3 && p.getY() > mouth.getY() - 5) { t.out = true; state.setDirty(); Say.bar(p, "route.unallocated.same"); }
        if (p.getY() < 44 && state.fight == Fight.NONE) {
            // A second fall right after the first means the last firm ground was an island: go back to the road itself.
            boolean again = time - t.fallen < 1200; t.fallen = time;
            BlockPos back = t.safe != null && !again ? t.safe : t.out ? state.place("self.road") : state.place("mine.end");
            Say.cover(p, 0, 2, 8, 14); Say.move(p, pocket(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, p.getYRot(), 0); Say.bar(p, "route.unallocated.void");
        }
        if (time % 10 == 0 && p.onGround() && firm(p)) t.safe = p.blockPosition();
        if (t.dead) {
            if (time % 30 == 0 && state.fight.ordinal() < Fight.COMPLETE.ordinal()) Bodies.threads(pocket(), p, state.places);
            if (!t.told && t.stepTicks > 60) { t.told = true; Say.line(p, "route.unallocated.threads", Say.RED); }
            return;
        }
        echo(p, "kai.spot", "Kai", "route.unallocated.kai", 120); echo(p, "zuri.spot", "Zuri", "route.unallocated.zuri", 170); echo(p, "noor.spot", "Noor", "route.unallocated.noor", 150);
        if (t.deaths == 0 && t.fell && t.taken < 0) {
            // It stands in the road with your skin, turned away. Coming close, it turns, and it comes.
            BlockPos at = state.place("self"); if (!at.closerToCenterThan(p.position(), 90)) return;
            var self = bodies.self(pocket(), p, at, 90); double near = self.distanceTo(p);
            if (near < 20 && time % 50 == 0) Say.sound(pocket(), self.blockPosition(), UnallocatedContent.RECLAIMER_BREATH, 0.8F, 1.2F);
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
        var heard = traveler(p).echoes;
        if (!at.closerToCenterThan(p.position(), 18)) heard.remove(name);
        else if (time % every == 0 && at.closerToCenterThan(p.position(), 12) && heard.merge(name, 1, Integer::sum) <= 3)
            p.sendSystemMessage(Component.literal("<" + name + "> ").append(Component.translatable(key)).withColor(Say.GREY));
    }
    private boolean firm(ServerPlayer p) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!pocket().getBlockState(p.blockPosition().offset(x, -1, z)).isSolidRender()) return false;
        return true;
    }

    // ------------------------------------------------------------------ what it notices, and what takes you
    /** Something new was read. It notices, and whoever reads is making progress. */
    void learn(ServerPlayer p, String fact) {
        boolean knew = ready(); if (!state.known.add(fact)) return;
        state.setDirty(); p.level().playSound(null, p.blockPosition(), UnallocatedContent.TERMINAL, SoundSource.MASTER, 0.8F, 1.2F);
        if (state.fight == Fight.NONE) notice(p);
        Traveler t = traveler(p); t.stepTicks = 0; t.level = 0; show(p, t, step(p, t), true);
        if (!knew && ready()) Say.line(p, "shell.unallocated.more", Say.YELLOW);
    }
    private void notice(ServerPlayer p) {
        state.suspicion++; state.setDirty(); due = 0; int how = Math.min(2, state.suspicion / 2);
        Say.line(p, "route.unallocated.noticed." + how, Say.RED);
        Say.sound(p.level(), p.blockPosition().above(20 - how * 6), UnallocatedContent.THREAD_VIBRATE, 1 + how, 0.5F + how * 0.2F);
        if (how == 2) { p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, true, false)); Say.sound(p.level(), p.blockPosition().above(24), UnallocatedContent.RECLAIMER_ROAR, 2, 0.45F); }
    }
    /** Bothered enough, it comes on its own, once what it is has been read and there has been time to read it. */
    private void disturb(List<ServerPlayer> players) {
        if (state.fight != Fight.NONE) { summoned = 0; return; }
        var dead = players.stream().filter(p -> traveler(p).dead).findFirst();
        if (summoned > 0 && dead.isPresent() && --summoned == 0) { fight.call(dead.get()); return; }
        if (state.suspicion < 5 || !ready()) return;
        if (dead.isPresent() && ++due > 500) fight.call(dead.get());
    }
    /** Looked at, it answers by coming down, ten seconds later. */
    void summon() { if (summoned == 0) summoned = 200; }
    /** Cutting a thread is a way of calling it. */
    public static void cut(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p);
        if (!t.dead || t.taken >= 0 || r.state.fight != Fight.NONE) return;
        Say.line(p, "route.unallocated.cut", Say.RED); r.notice(p);
        // Every thread around answers at once: up into the sky, and the dark closes for a moment.
        ServerLevel level = p.level();
        for (var thread : level.getEntities(UnallocatedContent.THREAD_ENTITY, p.getBoundingBox().inflate(48), e -> true))
            for (int y = 0; y < 40; y += 4) level.sendParticles(p, new net.minecraft.core.particles.DustParticleOptions(0xFF1020, 1.4F), false, false, thread.getX(), thread.getY() + y, thread.getZ(), 1, 0.05, 1, 0.05, 0);
        Say.sound(level, p.blockPosition().above(20), UnallocatedContent.RECLAIMER_ROAR, 3, 0.5F); Say.sound(level, p.blockPosition(), UnallocatedContent.HEARTBEAT, 1.5F, 1.3F);
        Say.cover(p, 0x550000, 1, 4, 30); p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, true, false)); Say.screen(p, "FOV", 30, 1);
    }
    /** The last moments of a life. There is always someone to see: in bed, it is there when the eyes close. */
    private void taken(ServerPlayer p, Traveler t) {
        if (t.taken < 0) return;
        // Beside the bed for a sleeper, right in front for anyone else. A scare that has already happened starts later than this.
        if (t.taken == 8) {
            BlockPos at = p.isSleeping() ? p.getSleepingPos().orElse(p.blockPosition()).offset(1, 0, 1) : inFront(p);
            var self = bodies.self(p.level(), p, at, 0);
            Bodies.face(self, p); Say.sound(p.level(), at, UnallocatedContent.RECLAIMER_BREATH, 1.4F, 0.9F);
        }
        if (t.taken == 30) Say.scare(p);
        if (++t.taken >= 56) { t.taken = -1; die(p, t); }
    }
    /** Where someone standing sees it: a couple of steps ahead, or nearer when a wall is in the way. */
    private static BlockPos inFront(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), ahead = Vec3.directionFromRotation(0, p.getYRot());
        var hit = p.level().clip(new ClipContext(eye, eye.add(ahead.scale(2.8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double far = hit.getType() == HitResult.Type.MISS ? 2.2 : Math.max(0.8, hit.getLocation().distanceTo(eye) - 0.6);
        return BlockPos.containing(p.position().add(ahead.scale(far)));
    }
    private void die(ServerPlayer p, Traveler t) {
        t.deaths++; t.out = t.fell = true; t.staying = false; t.stalked = false;
        t.grave = p.level() == pocket() && p.onGround() ? p.blockPosition() : t.safe != null ? t.safe : state.place("self.road");
        if (p.isSleeping()) p.stopSleeping();
        state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED death={}", t.deaths); p.setPermanentlyInvulnerable(false);
        // The death screen names who did it: you.
        var self = bodies.self(p.level(), p, p.blockPosition(), 0);
        p.hurtServer(p.level(), p.level().damageSources().mobAttack(self), Float.MAX_VALUE);
        if (p.isAlive()) p.kill(p.level());
        bodies.clearSelf();
    }

    // ------------------------------------------------------------------ what the screen and the keys ask for
    /** "Not yet" on the death screen: stay dead, where you fell. */
    public static void stay(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || p.isAlive()) return;
        if (r.traveler(p).deaths > 0) { r.traveler(p).staying = true; r.state.setDirty(); }
        // Asked for here and not by the client: two messages may be handled in the other order, and the player would wake up alive.
        p.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
    }
    /** Inside one of the four's houses, once for each: a face at the window, for as long as it takes to turn. */
    private void window(ServerPlayer p, Traveler t) {
        bodies.peeking(p);
        if (!t.diary || t.dead || time % 5 != 0 || state.fight != Fight.NONE) return;
        for (String who : new String[] {"kai", "zuri", "you"}) {
            BlockPos house = state.places.get("house." + who), window = state.places.get("window." + who);
            if (house == null || window == null || p.entityTags().contains("faced." + who)) continue;
            if (Math.abs(p.getX() - house.getX() - 0.5) > 3 || Math.abs(p.getZ() - house.getZ() - 0.5) > 3 || Math.abs(p.getY() - house.getY()) > 1.5) continue;
            Vec3 there = Vec3.atBottomCenterOf(window).add(0, 1.6, 0).subtract(p.getEyePosition()).normalize(); if (p.getLookAngle().dot(there) < 0.75) continue;
            p.addTag("faced." + who); bodies.peek(p.level(), window, house, p); p.level().playSound(null, window, SoundEvents.WOOD_STEP, SoundSource.HOSTILE, 1.2F, 0.6F);
        }
    }
    /** "I'm stuck" in the pause menu: open ground on the same side, with the same goal. Never skips anything. */
    public static void stuck(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || !p.isAlive()) return; Traveler t = r.traveler(p);
        if (t.taken >= 0 || t.crack >= 0 || t.falling > 0 || r.state.fight.ordinal() >= Fight.COMPLETE.ordinal()) return;
        // Asking says one thing more than was on screen.
        Step step = r.step(p, t); t.level = Math.min(3, help(t, step) + 1); r.show(p, t, step, true);
        if (r.state.fight != Fight.NONE) { r.fight.toSquare(p); return; }
        boolean below = p.level() == r.pocket(); if (below && !t.dead) t.out = true;
        // Whoever is wedged in the gallery goes back to its mouth, not all the way to her house.
        BlockPos at = r.state.place(below ? "self.road" : step == Step.END ? "mine.inside" : t.diary ? "noor.house" : "spawn"); Say.cover(p, 0, 1, 8, 14);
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
        t.dead = false; t.fresh = true; BlockPos at = r.state.place("spawn"); Say.cover(p, 0, 1, 10, 16); p.removeEffect(MobEffects.DARKNESS);
        Say.move(p, r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0); r.state.setDirty(); return true;
    }
    void wake(ServerPlayer p) { Traveler t = traveler(p); t.dead = false; CompoundTag tag = new CompoundTag(); tag.putBoolean("on", false); Say.effect(p, "dead", tag, 0); p.removeAllEffects(); state.setDirty(); }

    /** Returns true when the line belongs to the console and nobody else should see it. */
    public static boolean chat(ServerPlayer p, String text) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (r.state.fight.ordinal() >= Fight.COMPLETE.ordinal()) return true;
        if (t.dead) {
            Say.sound(p.level(), p.blockPosition().above(8), UnallocatedContent.THREAD_VIBRATE, 0.7F, 0.8F);
            Console.read(r, p, text); return true;
        }
        if (!Console.known(text)) return false;
        Say.raw(p, "> " + text.strip(), Say.WHITE); Say.line(p, "shell.unallocated.alive", Say.RED); return true;
    }
    /** Right click on a block. */
    public static void used(ServerPlayer p, BlockPos pos) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p);
        if (t.deaths > 0 && !t.dead && t.taken < 0 && p.level() == r.server.overworld() && p.level().getBlockState(pos).is(BlockTags.BEDS)) t.taken = 0;
        // What lies on a table is a thin target: reaching for the table, or past the thing into what is behind it, takes it too.
        if (p.level().getBlockEntity(pos) instanceof net.minecraft.world.Container) return;
        for (var frame : p.level().getEntitiesOfClass(ItemFrame.class, p.getBoundingBox().inflate(4), f -> f.entityTags().contains(Books.TABLE_TAG))) {
            Vec3 to = frame.position().add(0, 0.1, 0).subtract(p.getEyePosition());
            if (frame.blockPosition().equals(pos.above()) || to.length() < 4.5 && to.normalize().dot(p.getLookAngle()) > 0.985) { pickUp(p, frame); break; }
        }
        // Reaching for the candles is as good as looking at them.
        if (r.state.hole == null && t.crack < 0 && r.inStretch(p, MineShape.START_X) && p.level().getBlockState(pos).is(Blocks.CANDLE) && loop(t) != Loop.NEW) t.crack = 0;
    }
    private void read(ServerPlayer p, Traveler t) {
        if (t.diary) return;
        t.diary = true; Books.give(p, Books.diary()); state.setDirty(); if (t.deaths == 0) { command("time set 13400"); Say.line(p, "route.unallocated.night", Say.WHITE); }
    }
    /**
     * The one thing that can be put down on protected land: a candle, lit, to mark the way. In the repeating stretch it
     * appears in every copy, so it comes round again like everything else there.
     */
    public static boolean candle(ServerPlayer p, BlockPos clicked, net.minecraft.core.Direction face, ItemStack stack) {
        Route r = of(p.level().getServer()); if (r == null || !stack.is(Items.CANDLE) || face != net.minecraft.core.Direction.UP) return false;
        ServerLevel level = p.level(); BlockPos at = clicked.above();
        var lit = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true);
        if (!level.getBlockState(at).isAir() || !lit.canSurvive(level, at)) return false; // where the game itself would let it stand
        r.light(level, at, lit);
        level.playSound(null, at, SoundEvents.CANDLE_PLACE, SoundSource.BLOCKS, 1, 1); stack.consume(1, p); return true;
    }
    /** The town, the mine and the rotten copy stay as they were built: broken or built into, the story could not be walked. */
    public static boolean protectedAt(ServerPlayer p, BlockPos at) {
        Route r = of(p.level().getServer()); if (r == null) return false;
        if (p.level() == r.pocket()) return true;
        return p.level() == r.server.overworld() && at.getX() > -170 && at.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 20 && at.getZ() > 670 && at.getZ() < 930;
    }

    // ------------------------------------------------------------------ the end
    void finish(List<ServerPlayer> players, String ending) {
        for (ServerPlayer p : players) { CompoundTag tag = new CompoundTag(); tag.putString("id", ending); Say.effect(p, "ending", tag, 0); }
        bodies.clear(); fight.closeBar(); SERVERS.remove(server); org.unallocated.ending.EndingController.close(server, ending);
    }
}
