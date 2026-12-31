package org.unallocated.route;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.unallocated.content.UnallocatedContent;

/**
 * Everything the story has to remember, saved with the world, so closing the game at any moment loses nothing. What is
 * found out and how far the fight got belongs to the group; deaths and position belong to each player.
 */
public final class RouteState extends SavedData {
    static final SavedDataType<RouteState> TYPE = new SavedDataType<>(UnallocatedContent.id("route"), RouteState::new,
        CompoundTag.CODEC.xmap(RouteState::read, RouteState::write), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    /** The third visit, in order; the last four play an ending. */
    enum Fight { NONE, TALK, MEASURE, PUPPETS, BLIND, SILENCE, COMPLETE, KILLED, POISON, CONSUMED }
    /** What has been read or found out. NOTICED: it knows that somebody is reading. OPTIONS: what can be ordered while it is off. */
    static final String README = "readme", ORDERS = "orders", LOG = "log", NOTICED = "noticed", TAPE = "tape", PID = "pid", OPTIONS = "options";

    final Map<String, BlockPos> places = new LinkedHashMap<>();
    final Set<String> known = new LinkedHashSet<>();
    final Map<UUID, Traveler> travelers = new HashMap<>();
    Fight fight = Fight.NONE;
    /** Which visit to the copy this is, or, in the town, which one comes next: 1 what it is, 2 how it works, 3 the end. */
    int visit = 1;
    /** The visit the town has already answered to, so that it is told once. */
    int told = 1;
    /** Programs switched off, by number. */
    final Set<Integer> off = new java.util.TreeSet<>();
    /** Ticks in the present stage; what the stage counts (words, blows, cuts); captures; ticks left to choose; times it was switched back on. */
    int ticks, count, captures, countdown, wakes;
    /** The limit it was given at the end. */
    int limit;
    double x, y, z;
    /** Whether the boards of the drift are down and the old way buried. */
    boolean opened;
    /** Where the mine floor gave way, or null while it holds. */
    BlockPos hole;
    /** Where Noor's page lies in the copy, or null until somebody has died there. */
    BlockPos page;

    /** One player's own way through the story. */
    static final class Traveler {
        /** What they have read or taken: her notebook, the note Kai leaves, Zuri's notebook, the last pages, the shears. */
        boolean diary, note, camp, last, shears;
        boolean mine, fell, out, dead, staying, away;
        /** Kai in the mine: 0 not met, 1 met, 2 gone. */
        int kai;
        int deaths, wraps, notes, stepTicks, sights;
        String step = "";
        BlockPos grave, safe;
        // Not saved: what is happening to this player right now.
        final Map<String, Integer> echoes = new HashMap<>();
        /** Where they have walked lately along the road, to be played back to them in the copy. Never written down. */
        final java.util.ArrayDeque<Trace> trail = new java.util.ArrayDeque<>();
        double best = -1e9;
        /** The way they are falling, to be pulled back up by; an older piece of firm ground, further off. */
        final java.util.ArrayDeque<net.minecraft.world.phys.Vec3> fallen0 = new java.util.ArrayDeque<>(); BlockPos firm;
        /** What is playing on this screen. */
        String music = "";
        /** In the mine: how often the recording was heard, ticks since it went, ticks since its note was read; the opening floor; the fall. */
        int heard, gone, noted, crack = -1, falling; boolean cart, leaving;
        /** What it does to them: ticks until somebody switches it back on, since the last file, since it found them, since their recording saw them. */
        int pending, wait, taken = -1, stalkTicks; boolean caught, stalked;
        /** Small things of the town. */
        int sighted = -9999, welcome, steps, stepped, lost, fallen = -9999, rumble, trap, level; boolean rite, seen, own, same;
        int miscopied; long miscopyAt;
        boolean fresh = true; org.unallocated.map.Way.Next arrow; String shown = "", spied = "";
    }

    /** One moment of somebody walking. */
    record Trace(double x, double y, double z, float yaw, float pitch, boolean crouched) {}

    static RouteState get(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(TYPE); }
    Traveler traveler(UUID id) { return travelers.computeIfAbsent(id, k -> new Traveler()); }
    BlockPos place(String name) {
        BlockPos pos = places.get(name);
        if (pos == null) throw new IllegalStateException("The map has no place called " + name);
        return pos;
    }
    boolean knows(String... facts) { return known.containsAll(java.util.List.of(facts)); }

    private static void put(CompoundTag tag, String key, BlockPos pos) { if (pos != null) tag.putIntArray(key, new int[] {pos.getX(), pos.getY(), pos.getZ()}); }
    private static BlockPos pos(CompoundTag tag, String key) { return tag.getIntArray(key).filter(a -> a.length == 3).map(a -> new BlockPos(a[0], a[1], a[2])).orElse(null); }

    private CompoundTag write() {
        CompoundTag tag = new CompoundTag(), where = new CompoundTag(), people = new CompoundTag();
        places.forEach((name, p) -> put(where, name, p)); tag.put("places", where);
        tag.putString("known", String.join(",", known)); tag.putString("fight", fight.name());
        tag.putInt("ticks", ticks); tag.putInt("captures", captures); tag.putInt("countdown", countdown); tag.putInt("count", count); tag.putInt("wakes", wakes); tag.putInt("limit", limit); tag.putInt("visit", visit); tag.putInt("told", told);
        tag.putIntArray("off", off.stream().mapToInt(Integer::intValue).toArray());
        tag.putDouble("x", x); tag.putDouble("y", y); tag.putDouble("z", z); put(tag, "hole", hole); put(tag, "page", page); tag.putBoolean("opened", opened);
        travelers.forEach((id, t) -> {
            CompoundTag p = new CompoundTag();
            p.putBoolean("diary", t.diary); p.putBoolean("mine", t.mine); p.putBoolean("fell", t.fell); p.putBoolean("out", t.out); p.putBoolean("dead", t.dead);
            p.putBoolean("note", t.note); p.putBoolean("camp", t.camp); p.putBoolean("last", t.last); p.putBoolean("shears", t.shears); p.putInt("kai", t.kai);
            p.putBoolean("staying", t.staying); p.putBoolean("away", t.away); p.putInt("sights", t.sights); p.putInt("deaths", t.deaths); p.putInt("wraps", t.wraps); p.putInt("notes", t.notes);
            p.putInt("stepTicks", t.stepTicks); p.putString("step", t.step); put(p, "grave", t.grave); put(p, "safe", t.safe);
            people.put(id.toString(), p);
        });
        tag.put("travelers", people); return tag;
    }
    private static RouteState read(CompoundTag tag) {
        RouteState s = new RouteState(); CompoundTag where = tag.getCompoundOrEmpty("places"), people = tag.getCompoundOrEmpty("travelers");
        for (String name : where.keySet()) s.places.put(name, pos(where, name));
        for (String fact : tag.getStringOr("known", "").split(",")) if (!fact.isEmpty()) s.known.add(fact);
        s.fight = Fight.valueOf(tag.getStringOr("fight", "NONE")); s.ticks = tag.getIntOr("ticks", 0); s.captures = tag.getIntOr("captures", 0);
        s.countdown = tag.getIntOr("countdown", 0); s.count = tag.getIntOr("count", 0); s.wakes = tag.getIntOr("wakes", 0); s.limit = tag.getIntOr("limit", 0); s.visit = tag.getIntOr("visit", 1); s.told = tag.getIntOr("told", 1);
        for (int program : tag.getIntArray("off").orElse(new int[0])) s.off.add(program);
        s.x = tag.getDoubleOr("x", 0); s.y = tag.getDoubleOr("y", 0); s.z = tag.getDoubleOr("z", 0); s.hole = pos(tag, "hole"); s.page = pos(tag, "page"); s.opened = tag.getBooleanOr("opened", false);
        for (String id : people.keySet()) {
            CompoundTag p = people.getCompoundOrEmpty(id); Traveler t = new Traveler();
            t.diary = p.getBooleanOr("diary", false); t.mine = p.getBooleanOr("mine", false); t.fell = p.getBooleanOr("fell", false); t.out = p.getBooleanOr("out", false);
            t.note = p.getBooleanOr("note", false); t.camp = p.getBooleanOr("camp", false); t.last = p.getBooleanOr("last", false); t.shears = p.getBooleanOr("shears", false); t.kai = p.getIntOr("kai", 0);
            t.dead = p.getBooleanOr("dead", false); t.staying = p.getBooleanOr("staying", false); t.away = p.getBooleanOr("away", false); t.sights = p.getIntOr("sights", 0);
            t.deaths = p.getIntOr("deaths", 0); t.wraps = p.getIntOr("wraps", 0); t.notes = p.getIntOr("notes", 0);
            t.stepTicks = p.getIntOr("stepTicks", 0); t.step = p.getStringOr("step", ""); t.grave = pos(p, "grave"); t.safe = pos(p, "safe");
            s.travelers.put(UUID.fromString(id), t);
        }
        return s;
    }
}
