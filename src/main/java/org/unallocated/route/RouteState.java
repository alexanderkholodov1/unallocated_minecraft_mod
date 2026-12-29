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
    /** NONE until it comes down; HELD while it is stopped; the last three play an ending. */
    enum Fight { NONE, LANDING, HUNT, HELD, COMPLETE, POISON, CONSUMED }
    /** What the group has read in its files. */
    static final String FICHA = "ficha", ORDERS = "orders", LOG = "log", NOOR = "noor", PID = "pid", STOP = "stop";

    final Map<String, BlockPos> places = new LinkedHashMap<>();
    final Set<String> known = new LinkedHashSet<>();
    final Map<UUID, Traveler> travelers = new HashMap<>();
    Fight fight = Fight.NONE;
    /** Ticks in the present fight state; captures so far; ticks left before it wakes for good; ticks since it last stopped; times stopped. */
    int ticks, captures, countdown, held, stops;
    /** How often something was done that it notices: a file read, a thread cut. */
    int suspicion;
    boolean awake;
    double x, y, z;
    /** Where the mine floor gave way, or null while it holds. */
    BlockPos hole;

    /** One player's own way through the story. */
    static final class Traveler {
        boolean diary, mine, fell, out, dead, staying, away;
        int deaths, wraps, notes, stepTicks, sights;
        String step = "";
        BlockPos grave, safe;
        // Not saved: what is happening to this player right now.
        final Map<String, Integer> echoes = new HashMap<>();
        double best = -1e9; int crack = -1, sighted = -9999, welcome, looped, gazed, falling, taken = -1, settle, lost, fallen = -9999, deepest, knock = -9999, level, stalkTicks, steps; boolean fresh = true, early, stalked; org.unallocated.map.Way.Next arrow; String shown = "", spied = ""; boolean rite, seen, told; int miscopied; long miscopyAt;
    }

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
        tag.putInt("ticks", ticks); tag.putInt("captures", captures); tag.putInt("countdown", countdown); tag.putInt("held", held); tag.putInt("stops", stops); tag.putInt("suspicion", suspicion); tag.putBoolean("awake", awake);
        tag.putDouble("x", x); tag.putDouble("y", y); tag.putDouble("z", z); put(tag, "hole", hole);
        travelers.forEach((id, t) -> {
            CompoundTag p = new CompoundTag();
            p.putBoolean("diary", t.diary); p.putBoolean("mine", t.mine); p.putBoolean("fell", t.fell); p.putBoolean("out", t.out); p.putBoolean("dead", t.dead);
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
        s.countdown = tag.getIntOr("countdown", 0); s.held = tag.getIntOr("held", 0); s.stops = tag.getIntOr("stops", 0); s.suspicion = tag.getIntOr("suspicion", 0); s.awake = tag.getBooleanOr("awake", false);
        s.x = tag.getDoubleOr("x", 0); s.y = tag.getDoubleOr("y", 0); s.z = tag.getDoubleOr("z", 0); s.hole = pos(tag, "hole");
        for (String id : people.keySet()) {
            CompoundTag p = people.getCompoundOrEmpty(id); Traveler t = new Traveler();
            t.diary = p.getBooleanOr("diary", false); t.mine = p.getBooleanOr("mine", false); t.fell = p.getBooleanOr("fell", false); t.out = p.getBooleanOr("out", false);
            t.dead = p.getBooleanOr("dead", false); t.staying = p.getBooleanOr("staying", false); t.away = p.getBooleanOr("away", false); t.sights = p.getIntOr("sights", 0);
            t.deaths = p.getIntOr("deaths", 0); t.wraps = p.getIntOr("wraps", 0); t.notes = p.getIntOr("notes", 0);
            t.stepTicks = p.getIntOr("stepTicks", 0); t.step = p.getStringOr("step", ""); t.grave = pos(p, "grave"); t.safe = pos(p, "safe");
            s.travelers.put(UUID.fromString(id), t);
        }
        return s;
    }
}
