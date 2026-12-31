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
import org.unallocated.content.ReclaimerPose;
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
    static final double STRETCH_TOP = MineShape.START_Y + 9;
    final MinecraftServer server; final RouteState state; final Bodies bodies = new Bodies(); final Showdown fight;
    final TownScene town; final MineScene mine; final CopyScene copy; final Fall fall; final ReadingScene reading; final ProgramsScene programs;
    private final java.util.Set<java.util.UUID> here = new java.util.HashSet<>();
    int time; private @Nullable Way way;
    /** Things that happen a moment after others. Only what may be lost if the game is closed in between. */
    private record Later(int when, Runnable what) {}
    private final List<Later> later = new ArrayList<>();

    private Route(MinecraftServer server) {
        this.server = server; state = RouteState.get(server); fight = new Showdown(this);
        town = new TownScene(this); mine = new MineScene(this); copy = new CopyScene(this); fall = new Fall(this); reading = new ReadingScene(this); programs = new ProgramsScene(this);
    }
    public static void initialize() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { SERVERS.remove(server); WARMED.remove(server); });
        // The arrow's maps take seconds to read: that happens while the world opens, before anybody is in it to feel it.
        ServerLifecycleEvents.SERVER_STARTED.register(Route::warm);
        ServerTickEvents.END_SERVER_TICK.register(server -> { Route r = of(server); if (r != null) r.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> { Route r = SERVERS.get(server); if (r != null) { r.traveler(handler.getPlayer()).fresh = true; r.fight.leave(handler.getPlayer()); Say.hush(handler.getPlayer()); } });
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
        Route r = of(server); if (r == null) return "no story here"; var out = new StringBuilder("visit=" + r.state.visit + " fight=" + r.state.fight + " ticks=" + r.state.ticks + " count=" + r.state.count + " countdown=" + r.state.countdown + " captures=" + r.state.captures + " wakes=" + r.state.wakes + " off=" + r.state.off + " known=" + r.state.known);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) { Traveler t = r.traveler(p); out.append(" | ").append(r.step(p, t)).append(" deaths=").append(t.deaths).append(" dead=").append(t.dead).append(" wraps=").append(t.wraps); }
        return out.toString();
    }
    void later(int ticks, Runnable what) { later.add(new Later(time + ticks, what)); }
    boolean anyIn(double fromX) { return server.getPlayerList().getPlayers().stream().anyMatch(p -> inStretch(p, fromX)); }
    /** What plays under everything on this screen; an empty name lets it fade into silence. */
    void music(ServerPlayer p, String bed) { Traveler t = traveler(p); if (t.music.equals(bed)) return; t.music = bed; AudioSounds.play(p, bed.isEmpty() ? "quiet" : bed, p.position()); }
    ServerLevel pocket() { return server.getLevel(Builder.POCKET); }
    Traveler traveler(ServerPlayer p) { return state.traveler(p.getUUID()); }
    List<ServerPlayer> dead() { return server.getPlayerList().getPlayers().stream().filter(p -> traveler(p).dead).toList(); }
    public static boolean dead(ServerPlayer p) { Route r = of(p.level().getServer()); return r != null && r.traveler(p).dead; }

    boolean ending() { return state.fight.ordinal() >= Fight.COMPLETE.ordinal(); }

    // ------------------------------------------------------------------ the step
    Step step(ServerPlayer p, Traveler t) {
        if (ending() || t.falling > 0 || t.taken >= 0 || !p.isAlive()) return Step.NONE;
        if (state.fight != Fight.NONE) return Step.valueOf(state.fight.name());
        if (p.level() == pocket()) {
            if (state.visit > 2) return Step.SQUARE;
            if (state.visit > 1) return state.off.contains(Console.PID) ? Step.OPTIONS : Step.PROGRAMS;
            return !t.dead ? t.out ? Step.WHO : Step.OUT : state.knows(RouteState.NOTICED) ? Step.NOTICED : Step.FILES;
        }
        if (state.visit == 2) return t.camp ? Step.SHAFT : Step.GALLERY;
        if (state.visit == 3) return t.last && t.shears ? Step.DOWN : Step.CABIN;
        // In the gallery the goal is its end; once it is, only walking out of the mouth gives the earlier goal back, not turning round.
        BlockPos mouth = state.place("mine.mouth"); boolean deep = p.getX() > 66 && p.getY() < mouth.getY() - 2, still = Step.END.name().equals(t.step) && p.getX() > mouth.getX() + 2;
        if (t.mine && (deep || still) && Math.abs(p.getZ() - 844) < 44) return Step.END;
        if (t.diary || t.mine) return Step.MINE;
        // Once at the house the goal is the diary, whichever way round the house its reader goes; only a real walk away gives the road back.
        double near = Step.DIARY.name().equals(t.step) ? 48 : 14;
        return state.place("noor.house").closerToCenterThan(p.position(), near) ? Step.DIARY : Step.ROAD;
    }
    private BlockPos nearestKai(ServerPlayer p) {
        BlockPos best = null; for (int copy = 0; copy < MineShape.COPIES; copy++) { BlockPos at = MineShape.kai(copy); if (bodies.kaiIn(copy) && (best == null || at.distToCenterSqr(p.position()) < best.distToCenterSqr(p.position()))) best = at; }
        return best != null ? best : MineShape.kai(p.getX() > MineShape.START_X + 80 ? 2 : 1);
    }
    boolean inStretch(ServerPlayer p, double from) {
        return p.level() == server.overworld() && p.getX() >= from && p.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 8
            && Math.abs(p.getZ() - MineShape.START_Z) < 14 && p.getY() < STRETCH_TOP && p.getY() > MineShape.START_Y - 34;
    }
    /** Ticks without progress until the goal is said, then where it is, then exactly what to do. */
    private static int[] patience(Step step) {
        return switch (step) {
            case FILES, PROGRAMS, TALK -> new int[] {1200, 2400, 3600};
            case OPTIONS, NOTICED -> new int[] {200, 400, 800};
            case MEASURE, PUPPETS, BLIND -> new int[] {200, 600, 1200};
            case SILENCE -> new int[] {60, 240, 600};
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
    void show(ServerPlayer p, Traveler t, Step step, boolean force) {
        int help = help(t, step);
        Loop loop = step != Step.END ? Loop.NEW : loop(p, t); if (t.kai == 2) loop = Loop.NEW;
        // He is gone: what is left to do is to pick up what he left, and after that nothing, because the floor gives way.
        boolean gone = step == Step.END && t.kai == 2;
        String key = gone ? t.note ? "" : step.key() + ".note" : step.key() + (loop == Loop.SAME ? ".same" : loop == Loop.KAI ? ".kai" : "");
        BlockPos at = help < 2 ? null : switch (step) {
            case ROAD -> state.place("noor.house"); case DIARY -> state.place("noor.diary"); case MINE -> state.place("mine.inside");
            // Always on: round the next bend, and to whoever digs there once somebody does.
            case END -> gone ? null : loop == Loop.KAI && inStretch(p, MineShape.START_X) ? nearestKai(p) : MineShape.along(loop == Loop.NEW ? 1.5 * MineShape.PERIOD : 2.4 * MineShape.PERIOD);
            case OUT -> state.place("mine.mouth"); case SQUARE -> state.place("plaza.gate"); case WHO -> state.place("self"); case GALLERY -> state.place("drift.front").closerToCenterThan(p.position(), 5) || p.getX() > state.place("drift.boards").getX() ? null : state.place("drift.front");
            case CABIN -> state.place("cabin.inside").closerToCenterThan(p.position(), 6) ? null : state.place("cabin.front"); default -> null; };
        String shown = key + help; force |= !shown.equals(t.shown); t.shown = shown;
        // The arrow leads to the next stretch that can be walked, so it is worked out again as the player moves.
        Way.Next next = null;
        if (at != null && (force || t.stepTicks % 5 == 0)) next = way().next(p.level(), p.position(), at, step != Step.OUT);
        if (t.stepTicks % 100 != 0 && !force && (next == null || next.equals(t.arrow))) return;
        t.arrow = next;
        CompoundTag tag = new CompoundTag(); tag.putString("goal", step == Step.NONE ? "" : key); tag.putInt("help", help);
        tag.putString("command", t.dead && help >= 3 ? Console.next(state) : "");
        if (next != null) { tag.putIntArray("at", new int[] {next.at().getX(), next.at().getY(), next.at().getZ()}); tag.putInt("rest", next.rest()); }
        tag.putBoolean("dead", t.dead); tag.putBoolean("fighting", state.fight != Fight.NONE);
        tag.putBoolean("locked", state.visit > 1 || state.knows(RouteState.NOTICED));
        Say.effect(p, "objective", tag, 0);
    }
    Way way() { if (way == null) way = WARMED.containsKey(server) ? WARMED.remove(server) : new Way(state.places); return way; }
    /** The furthest anybody has got counts, whichever way they are walking now. */
    Loop loop(ServerPlayer p, Traveler t) { if (inStretch(p, MineShape.START_X)) t.best = Math.max(t.best, MineScene.along(p, t)); return Loop.of(Math.max(t.best, t.wraps * MineShape.PERIOD)); }

    // ------------------------------------------------------------------ every tick
    private void tick() {
        var players = List.copyOf(server.getPlayerList().getPlayers()); if (players.isEmpty()) return;
        time++;
        for (Later each : List.copyOf(later)) if (time >= each.when) { later.remove(each); each.what.run(); }
        for (ServerPlayer p : players) {
            Traveler t = traveler(p); if (!p.isAlive()) continue;
            if (t.fresh) { t.fresh = false; arrive(p, t); }
            if (t.welcome == time) Say.tell(p, "route.unallocated.welcome", Say.LEAK);
            Say.turns(p); fall.hauling(p); if (time % 10 == 0) score(p, t);
            p.setPermanentlyInvulnerable(true); if (time % 40 == 0) { p.getFoodData().setFoodLevel(20); p.getFoodData().setSaturation(5); }
            if (!ending()) { play(p, t); taken(p, t); }
            Step step = step(p, t); boolean changed = !step.name().equals(t.step);
            if (changed) { t.step = step.name(); t.stepTicks = 0; t.level = 0; state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED step={} visit={} deaths={} dead={}", step, state.visit, t.deaths, t.dead); } else t.stepTicks++;
            show(p, t, step, changed);
        }
        ServerLevel pocket = pocket(); boolean off = state.off.contains(Console.PID);
        // Switched off, they stop where they are; with each of its programs gone they notice who is there for a little longer.
        if (!off) bodies.tapes(pocket, state.places, time, state.fight.compareTo(Fight.PUPPETS) <= 0, time < stare ? players.stream().filter(p -> p.level() == pocket).findFirst().orElse(null) : null);
        if (time % 100 == 50) papers(players);
        fight.tick(players);
        CoreRuntime.get(server).act(state.fight != Fight.NONE ? Act.CLIMAX : players.stream().anyMatch(p -> p.level() == pocket) ? Act.POCKET : Act.LOBBY);
    }
    /** Until this tick the recordings have turned to look. */
    int stare;
    /** What plays where. Underground there is nothing: whoever digs has to be heard. */
    private void score(ServerPlayer p, Traveler t) {
        if (ending() || t.taken >= 0 || t.falling > 0) return;
        boolean off = state.off.contains(Console.PID) || state.fight == Fight.SILENCE;
        music(p, p.level() == pocket() ? !t.out || off ? "" : switch (state.fight) { case NONE -> "copy"; case TALK -> "talk"; case MEASURE -> "fight1"; case PUPPETS -> "fight2"; case BLIND -> "fight3"; default -> ""; }
            : p.getY() < state.place("mine.mouth").getY() - 3 && p.getX() > 60 ? "" : state.visit == 3 && state.place("cabin.inside").closerToCenterThan(p.position(), 14) ? "cabin" : "town");
    }
    /** Hands the player to the scene they are in. */
    private void play(ServerPlayer p, Traveler t) {
        if (p.level() == server.overworld()) { town.tick(p, t); mine.tick(p, t); return; }
        if (p.level() != pocket()) return;
        if (t.falling > 0) { fall.tick(p, t); return; }
        if (t.taken < 0 || !t.caught) copy.tick(p, t);
        if (state.fight != Fight.NONE || !t.dead) return;
        if (state.visit == 1) reading.tick(p, t); else if (state.visit == 2) programs.tick(p, t); else fight.approach(p);
    }

    /** First tick in this body: after joining or after dying. */
    private void arrive(ServerPlayer p, Traveler t) {
        // Vanilla drops a first-time player to the bottom of a world whose chunks are not ready yet.
        if (!t.away && !t.diary && t.deaths == 0 && !t.fell && !state.place("spawn").closerToCenterThan(p.position(), 60)) {
            BlockPos at = state.place("spawn"); Say.move(p, server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);
        }
        connected(p, t.dead); t.music = ""; t.taken = t.crack = -1; t.falling = t.rumble = t.trap = t.steps = t.stepped = 0; t.stalked = t.caught = false; Say.hush(p); fall.forget(p);
        FakeRoster.frame(p); for (String name : List.of("Kai", "Zuri", "Noor")) if (state.fight != Fight.COMPLETE) FakeRoster.add(p, name, 40 + name.length() * 23);
        name(state.places.get("you.sign"), Component.translatable("map.unallocated.claim"), p); name(state.places.get("ritual.sign"), Component.empty(), p);
        if (state.off.contains(Console.DOOR)) town.openCabin();
        // Coming back to an unfinished visit: the program knows who this is.
        if (here.add(p.getUUID()) && (t.diary || t.deaths > 0) && state.fight == Fight.NONE) Say.tell(p, "route.unallocated.again", Say.LEAK);
        if (!t.away && t.deaths == 0 && !t.fell && !t.diary) { Welcome.first(p); t.welcome = time + 160; }
        if (t.diary && t.deaths == 0) command("time set " + NIGHT);
        if (t.dead) { if (state.fight != Fight.NONE) { if (p.getY() < state.place("plaza").getY() - 6) fight.toSquare(p); } else if (state.visit < 3) Say.line(p, state.visit == 1 ? "route.unallocated.console" : "route.unallocated.connected", Say.WHITE); }
        else if (t.deaths > 0 && p.level() == server.overworld()) command(state.visit > 2 ? "time set 17500" : "time set 14500");
        if (state.visit > state.told) { state.told = state.visit; Say.tell(p, "route.unallocated.try", Say.LEAK, p.getGameProfile().name(), state.visit); }
        state.setDirty();
    }
    /** Whether what this player types reaches the console, and the screen that goes with it. */
    private void connected(ServerPlayer p, boolean on) { CompoundTag tag = new CompoundTag(); tag.putBoolean("on", on); Say.effect(p, "dead", tag, 0); }
    /** The end of the fall. Whoever has died here once stays connected: from the second visit on the chat is the console on arrival. */
    void landed(ServerPlayer p, Traveler t) {
        if (state.visit == 1) return;
        connected(p, true); int visit = state.visit; // First they look round, then it is said.
        later(70, () -> { Say.bar(p, visit == 2 ? "route.unallocated.shaft.landed" : "route.unallocated.trap.landed"); if (visit == 2) Say.tell(p, "route.unallocated.connected", Say.WHITE); });
    }
    private static final int NIGHT = 13400;
    /** The third house of the friends' street has this player's name on its sign, on both sides, and so does its copy. */
    private void name(@Nullable BlockPos sign, Component over, ServerPlayer who) {
        if (sign == null) return;
        List<Component> lines = List.of(over, Component.literal(who.getGameProfile().name()), Component.empty(), Component.empty());
        SignText text = new SignText(lines, lines, DyeColor.BLACK, false);
        if (server.overworld().getBlockEntity(sign) instanceof SignBlockEntity board) for (SignTextSlot side : SignTextSlot.values()) board.setText(text, side);
        // In the copy a square of ground may have moved up or down.
        for (int y = -9; y <= 9; y++) if (pocket().getBlockEntity(sign.above(y)) instanceof SignBlockEntity copy) for (SignTextSlot side : SignTextSlot.values()) copy.setText(text, side);
    }
    /** The other world is on that player's screen. */
    public static void arrived(ServerPlayer p) { Route r = of(p.level().getServer()); if (r != null) r.fall.arrived(p); }
    void shears(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.SHEARS)) return;
        p.getInventory().add(Books.shears());
    }
    void command(String text) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text); }

    /** What lies on a table is picked up into the hand; a book opens there and then. */
    public static void pickUp(ServerPlayer p, ItemFrame frame) {
        Route r = of(p.level().getServer()); if (r == null || frame.getItem().isEmpty() || !p.isAlive()) return;
        ItemStack thing = frame.getItem().copy(); hold(p, thing);
        if (p.getMainHandItem().is(Items.WRITTEN_BOOK)) p.openItemGui(p.getMainHandItem(), InteractionHand.MAIN_HAND);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
        Traveler t = r.traveler(p);
        for (String tag : List.copyOf(frame.entityTags())) switch (tag.startsWith(Books.TABLE_ID) ? tag.substring(Books.TABLE_ID.length()) : "") {
            case "diary" -> r.read(p, t); case "programs" -> t.camp = true; case "last" -> t.last = true; case "shears" -> { t.shears = true; Say.bar(p, "route.unallocated.shears"); }
            // The same note lies in every copy of the stretch, so it is taken from all of them.
            case "recording" -> { t.note = true; for (var other : r.server.overworld().getEntitiesOfClass(ItemFrame.class, frame.getBoundingBox().inflate(130, 4, 20), f -> f != frame && f.entityTags().contains(tag))) other.discard(); }
            default -> { }
        }
        r.state.setDirty();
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
    /** Something to read that lies in the world for as long as somebody here does not carry it. */
    private record Paper(String id, ItemStack book, ServerLevel level, @Nullable BlockPos at) {}
    void papers(List<ServerPlayer> players) {
        ServerLevel town = server.overworld(); var all = new ArrayList<Paper>();
        for (var book : List.of(Map.entry("diary", Books.diary()), Map.entry("kai", Books.kai()), Map.entry("home", Books.home())))
            all.add(new Paper(book.getKey(), book.getValue(), town, state.places.get("table." + book.getKey())));
        if (state.visit == 1) all.add(new Paper("page", Books.page(), pocket(), state.page));
        if (state.visit == 1 && players.stream().anyMatch(p -> traveler(p).kai == 2)) for (int copy = 0; copy < MineShape.COPIES; copy++) all.add(new Paper("recording", Books.recording(), town, MineShape.kai(copy)));
        if (state.visit == 2) all.add(new Paper("programs", Books.programs(), town, state.place("table.programs")));
        if (state.visit == 3) { Bodies.scraps(town, state.place("cabin.inside")); all.add(new Paper("last", Books.last(), town, state.place("table.last"))); all.add(new Paper("shears", Books.shears(), town, state.place("table.shears"))); }
        for (Paper paper : all) {
            if (paper.at == null || !paper.level.isPositionEntityTicking(paper.at) || players.stream().allMatch(p -> slot(p, paper.book) >= 0)) continue;
            if (paper.level.getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(paper.at), f -> f.entityTags().contains(Books.TABLE_TAG)).isEmpty()) Books.lay(paper.level, paper.at, paper.book, paper.id);
        }
    }
    /** The nearest place around a point where something can lie on the ground in sight of it, or null while that ground is not there yet. */
    static @Nullable BlockPos floor(ServerLevel level, BlockPos near) {
        if (!level.isPositionEntityTicking(near)) return null;
        for (BlockPos at : BlockPos.betweenClosed(near.offset(-3, -2, -3), near.offset(3, 2, 3))) {
            if (at.getX() == near.getX() && at.getZ() == near.getZ() || !level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) continue;
            return at.immutable();
        }
        return null;
    }

    // ------------------------------------------------------------------ what it notices, and what takes you
    /** Something new was read. Whoever reads is making progress. */
    void learn(ServerPlayer p, String fact) {
        if (!state.known.add(fact)) return;
        state.setDirty(); p.level().playSound(null, p.blockPosition(), UnallocatedContent.TERMINAL, SoundSource.MASTER, 0.8F, 1.2F);
        Traveler t = traveler(p); t.stepTicks = 0; t.level = 0; show(p, t, step(p, t), true);
    }
    /** Every thread around answers at once, up into the sky. */
    void tremble(ServerPlayer p) {
        ServerLevel level = p.level();
        for (var thread : level.getEntities(UnallocatedContent.THREAD_ENTITY, p.getBoundingBox().inflate(48), e -> true))
            for (int y = 0; y < 40; y += 4) level.sendParticles(p, new net.minecraft.core.particles.DustParticleOptions(0xFF1020, 1.4F), false, false, thread.getX(), thread.getY() + y, thread.getZ(), 1, 0.05, 1, 0.05, 0);
        Say.sound(level, p.blockPosition().above(20), UnallocatedContent.THREAD_VIBRATE, 3, 0.5F);
    }
    public static void cut(ServerPlayer p, @Nullable net.minecraft.world.entity.Entity thread) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p);
        if (!t.dead || t.taken >= 0 || r.ending()) return;
        r.fight.cut(p, thread);
    }
    /** A thread was brushed against. Somewhere up there it is felt; found out, that is enough. */
    public static void touched(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return; Traveler t = r.traveler(p); if (!t.dead || t.taken >= 0 || r.state.fight != Fight.NONE) return;
        r.tremble(p); if (r.state.visit == 1 && r.state.knows(RouteState.NOTICED)) r.caught(p); else Say.bar(p, "route.unallocated.thread");
    }
    /** A hand, with something in it or not, on somebody or something of the story. Nothing of the game's own happens then. */
    public static boolean touch(ServerPlayer p, net.minecraft.world.entity.Entity body) {
        if (!body.entityTags().contains(Bodies.TAG)) return false; Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (body instanceof org.unallocated.content.ThreadEntity) return false;
        for (String tag : List.copyOf(body.entityTags())) if (tag.startsWith("unallocated.tape.")) { String id = tag.substring("unallocated.tape.".length()); if (id.equals("mine")) r.mine.touched(p, t); else if (r.state.fight == Fight.PUPPETS) r.fight.cut(p, body); else r.copy.touched(p, id); }
        return true;
    }
    /** It has found this player: seen for a moment, and then nothing. */
    void caught(ServerPlayer p) {
        Traveler t = traveler(p); if (t.taken >= 0 || !p.isAlive()) return;
        t.caught = true; t.taken = 0; Say.hush(p); if (state.visit == 1) Say.effect(p, "wipe", new CompoundTag(), 0); tremble(p); music(p, ""); AudioSounds.stop(p); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.FOUND, 2, 1); AudioSounds.play(p, "threads", p.position()); p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, true, false));
        Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(8)); state.x = at.x; state.z = at.z; state.y = p.getY() + 26;
        Say.sound(p.level(), p.blockPosition().above(20), UnallocatedContent.RECLAIMER_ROAR, 4, 0.5F);
    }
    /** How big it is where it comes down in front of somebody: its face at the height of theirs. */
    private static final double FOUND = 0.5;
    /** The last moments of a life. There is always someone to see. */
    private void taken(ServerPlayer p, Traveler t) {
        if (t.taken < 0) return;
        if (t.caught && t.taken < 50) {
            state.y = Math.max(Bodies.ground(p.level(), state.x, state.z, p.getY()), state.y - 1.3);
            Bodies.face(bodies.giant(p.level(), state.x, state.y, state.z, FOUND, t.taken > 30 ? ReclaimerPose.Mode.LUNGE : ReclaimerPose.Mode.HANG), p);
        } else if (!t.caught && t.taken == 8) {
            BlockPos at = inFront(p); Bodies.face(bodies.self(p.level(), p, at, 0), p); Say.sound(p.level(), at, UnallocatedContent.RECLAIMER_BREATH, 1.4F, 0.9F);
        }
        if (t.taken == (t.caught ? 42 : 30)) Say.scare(p); // the scare of your own recording has already happened when it reaches you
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
        // Your recording kills on the first visit, and the program every time it finds you out; only the second ends the visit.
        Say.hush(p); p.sendOverlayMessage(Component.empty()); boolean caught = t.caught; t.caught = t.stalked = t.staying = false; t.deaths++;
        t.grave = p.level() == pocket() && p.onGround() ? p.blockPosition() : t.safe != null ? t.safe : state.place("self.road");
        if (caught) { if (state.visit < 3) state.visit++; state.off.remove(Console.PID); }
        else if (state.page == null) state.page = floor(pocket(), t.grave);
        state.setDirty(); UnallocatedMod.LOGGER.info("UNALLOCATED death={} visit={}", t.deaths, state.visit); p.setPermanentlyInvulnerable(false);
        CompoundTag tag = new CompoundTag(); tag.putBoolean("on", !caught); Say.effect(p, "consent", tag, 0);
        // The death screen names who did it.
        var killer = caught ? bodies.giant(p.level(), state.x, state.y, state.z, FOUND, ReclaimerPose.Mode.LUNGE) : bodies.self(p.level(), p, p.blockPosition(), 0);
        p.hurtServer(p.level(), p.level().damageSources().mobAttack(killer), Float.MAX_VALUE);
        if (p.isAlive()) p.kill(p.level());
        bodies.clearSelf(); if (caught) bodies.clearGiant();
    }

    // ------------------------------------------------------------------ what the screen and the keys ask for
    /** "I agree" on the death screen: stay dead, where you fell. Only the recording's death offers it. */
    public static void stay(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || p.isAlive()) return;
        if (r.traveler(p).deaths > 0 && r.state.visit == 1) { r.traveler(p).staying = true; r.state.setDirty(); }
        // Asked for here and not by the client: two messages may be handled in the other order, and the player would wake up alive.
        p.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
    }
    /** "I'm stuck" in the pause menu: open ground on the same side, with the same goal. Never skips anything. */
    public static void stuck(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null || !p.isAlive()) return; Traveler t = r.traveler(p);
        if (t.taken >= 0 || t.crack >= 0 || t.falling > 0 || r.state.fight.ordinal() >= Fight.COMPLETE.ordinal()) return;
        // Asking says one thing more than was on screen.
        Step step = r.step(p, t); if (step == Step.NONE) return; t.level = Math.min(3, help(t, step) + 1); r.show(p, t, step, true);
        if (r.state.fight != Fight.NONE) { r.fight.toSquare(p); return; }
        boolean below = p.level() == r.pocket(); if (below && !t.dead) t.out = true;
        // Whoever is wedged in the mine goes back to its mouth, not all the way to her house.
        BlockPos at = r.state.place(below ? "self.road" : step == Step.END || step == Step.GALLERY && p.getX() > 60 ? "mine.inside" : step == Step.SHAFT ? "drift.room" : step == Step.DOWN || step == Step.CABIN && r.state.place("cabin.front").closerToCenterThan(p.position(), 20) ? "cabin.front" : t.diary ? "noor.house" : "spawn"); Say.cover(p, 0, 1, 8, 14);
        Say.move(p, below ? r.pocket() : r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, below ? 90 : -90, 0); r.state.setDirty();
    }
    /** Where the next body appears. Decided before it exists, so nobody ever sees the wrong place first. */
    public static @Nullable TeleportTransition respawn(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return null; Traveler t = r.traveler(p); if (p.isAlive()) return null;
        t.dead = t.staying || r.state.fight != Fight.NONE; t.staying = false; t.fresh = true; if (!t.dead) t.fell = t.out = false; r.state.setDirty();
        BlockPos at = t.dead ? t.grave != null ? t.grave : r.state.place("self.road") : r.state.place("spawn"); ServerLevel level = t.dead ? r.pocket() : r.server.overworld();
        return new TeleportTransition(level, Vec3.atBottomCenterOf(at), Vec3.ZERO, t.dead ? p.getYRot() : -90, 0, TeleportTransition.DO_NOTHING);
    }
    /** Before it has noticed anybody, a dead player may still go back to the town; the mine then leads straight here again. */
    public static boolean revive(ServerPlayer p) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (!t.dead || r.state.visit > 1 || r.state.knows(RouteState.NOTICED) || t.taken >= 0) return false;
        t.dead = t.fell = t.out = false; t.fresh = true; BlockPos at = r.state.place("spawn"); Say.cover(p, 0, 1, 10, 16); p.removeEffect(MobEffects.DARKNESS);
        Say.move(p, r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0); r.state.setDirty(); return true;
    }
    void wake(ServerPlayer p) { traveler(p).dead = false; connected(p, false); p.removeAllEffects(); state.setDirty(); }

    /** Returns true when the line belongs to the console and nobody else should see it. */
    public static boolean chat(ServerPlayer p, String text) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        if (r.ending() || t.taken >= 0 || !p.isAlive()) return true;
        if (t.dead) { Say.sound(p.level(), p.blockPosition().above(8), UnallocatedContent.THREAD_VIBRATE, 0.7F, 0.8F); Console.read(r, p, text); return true; }
        if (!Console.known(text)) return false;
        Say.raw(p, "> " + text.strip(), Say.WHITE); Say.line(p, "shell.unallocated.alive", Say.GREY); return true;
    }
    /** Tests and building: the start of any beat, with everything before it already done. */
    public static boolean go(ServerPlayer p, String beat) {
        Route r = of(p.level().getServer()); if (r == null || !p.isAlive() || !BEATS.contains(beat)) return false; RouteState s = r.state;
        s.known.clear(); s.off.clear(); s.fight = Fight.NONE; s.visit = s.told = 1; s.captures = s.count = s.wakes = s.ticks = 0; s.page = null; s.travelers.remove(p.getUUID()); r.bodies.clear(); r.fight.clearPuppets(); for (String who : List.of("kai", "zuri", "noor", "stranger")) { BlockPos home = s.places.remove(who + ".home"); if (home != null) s.places.put(who + ".spot", home); } s.places.remove("you.spot"); r.fight.closeBar(); r.later.clear(); Say.hush(p); Bodies.clearThreads(r.pocket());
        for (String tag : List.copyOf(p.entityTags())) if (tag.startsWith("cut.")) p.removeTag(tag);
        Traveler t = r.traveler(p); int n = BEATS.indexOf(beat); t.away = n > 0; t.diary = t.mine = n > 0; t.sights = 3;
        boolean below = n >= 2 && n != 4 && n != 6; t.fell = below; t.out = below && n > 2; t.dead = below && n > 2; t.deaths = n < 3 ? 0 : n < 4 ? 1 : n < 6 ? 2 : 3;
        t.kai = n < 2 ? 0 : 2; t.note = n >= 2; t.camp = n >= 5; t.last = t.shears = n >= 7;
        s.visit = s.told = n < 4 ? 1 : n < 6 ? 2 : 3;
        if (n >= 4) s.known.addAll(List.of(RouteState.README, RouteState.ORDERS, RouteState.LOG, RouteState.NOTICED));
        if (n >= 5) r.mine.collapse();
        if (n >= 6) { s.known.addAll(List.of(RouteState.TAPE, RouteState.PID, RouteState.OPTIONS)); s.off.add(Console.DOOR); }
        BlockPos at = n >= 7 ? s.place("plaza").offset(11, 1, 0) : n == 1 ? s.place("mine.inside") : n == 2 ? MineShape.along(8) : s.place(below ? "self.road" : "spawn");
        Say.move(p, below ? r.pocket() : r.server.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, below ? 90 : -90, 0);
        if (n == 3) s.page = at.west(2);
        r.arrive(p, t); t.fresh = false; if (n >= 7) { r.fight.approach(p); if (s.fight == Fight.NONE) r.fight.begin(p); r.fight.jump(p, Fight.values()[n - 6]); }
        s.setDirty(); return true;
    }
    public static final List<String> BEATS = List.of("town1", "mine", "copy1", "console", "town2", "copy2", "town3", "talk", "measure", "puppets", "blind", "silence");
    /** Right click on a block. Returns true when the game must do nothing more with it. */
    public static boolean used(ServerPlayer p, BlockPos pos) {
        Route r = of(p.level().getServer()); if (r == null) return false; Traveler t = r.traveler(p);
        // What lies on a table is a thin target: reaching for the table, or past the thing into what is behind it, takes it too.
        for (var frame : p.level().getEntitiesOfClass(ItemFrame.class, p.getBoundingBox().inflate(4), f -> f.entityTags().contains(Books.TABLE_TAG))) {
            Vec3 to = frame.position().add(0, 0.1, 0).subtract(p.getEyePosition());
            if (frame.blockPosition().equals(pos.above()) || to.length() < 4.5 && !(p.level().getBlockEntity(pos) instanceof net.minecraft.world.Container) && to.normalize().dot(p.getLookAngle()) > 0.985) { pickUp(p, frame); return true; }
        }
        if (p.level() != r.server.overworld()) return false;
        BlockPos door = r.state.places.get("cabin.door");
        if (door != null && (pos.equals(door) || pos.equals(door.above()))) {
            if (r.state.off.contains(Console.DOOR)) return false;
            p.level().playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.4F, 0.6F); for (BlockPos half : new BlockPos[] {door, door.above()}) p.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(p.level(), half));
            Say.sound(p.level(), pos, UnallocatedContent.THREAD_VIBRATE, 0.5F, 0.5F); Say.bar(p, "route.unallocated.door"); return true;
        }
        return r.state.visit == 1 && r.town.ritual(p, t, pos);
    }
    void read(ServerPlayer p, Traveler t) {
        if (t.diary) return;
        t.diary = true; Books.give(p, Books.diary()); state.setDirty(); // The sky changes when the notebook is closed, in front of the eyes, and not behind the page.
        if (t.deaths == 0) later(20, () -> Say.tell(p, Say.text("route.unallocated.night", Say.WHITE), () -> command("time set " + NIGHT)));
    }
    /**
     * The one thing that can be put down on protected land: a torch, to mark the way. In the repeating stretch it appears in every copy, so it comes round
     * again like everything else there.
     */
    public static boolean torch(ServerPlayer p, BlockPos clicked, net.minecraft.core.Direction face, ItemStack stack) {
        Route r = of(p.level().getServer()); if (r == null || !stack.is(Items.TORCH) || face == net.minecraft.core.Direction.DOWN) return false;
        ServerLevel level = p.level(); BlockPos at = clicked.relative(face);
        var lit = face == net.minecraft.core.Direction.UP ? Blocks.TORCH.defaultBlockState() : Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, face);
        if (!level.getBlockState(at).isAir() || !lit.canSurvive(level, at)) return false; // where the game itself would let it stand
        if (level == r.server.overworld() && at.getX() >= MineShape.START_X && at.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES && Math.abs(at.getZ() - MineShape.START_Z) < 14 && at.getY() < STRETCH_TOP) {
            int u = Math.floorMod(at.getX() - MineShape.START_X, MineShape.PERIOD);
            for (int copy = 0; copy < MineShape.COPIES; copy++) level.setBlock(new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD, at.getY(), at.getZ()), lit, Block.UPDATE_ALL);
        } else level.setBlock(at, lit, Block.UPDATE_ALL);
        level.playSound(null, at, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, 1); stack.consume(1, p); return true;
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
        Say.hush(players.getFirst()); bodies.clear(); fight.clearPuppets(); fight.closeBar(); SERVERS.remove(server); org.unallocated.ending.EndingController.close(server, ending);
    }
}
