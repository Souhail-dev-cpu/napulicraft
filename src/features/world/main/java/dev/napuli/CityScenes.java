package dev.napuli;

import java.util.*;
import java.util.function.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** Scenery with its people that exists only while somebody is near and the moment is right. */
final class CityScenes {
    /** way: false while the player is still coming, true once it is there, so that it does not blink at the edge */
    record Spot(String id, Vec3 at, double reach, Predicate<ServerLevel> when, Function<ServerLevel, NeighbourGroup> make) {}
    private static final List<Supplier<List<Spot>>> LATER = new ArrayList<>();
    private static List<Spot> spots;
    private static final Map<String, NeighbourGroup> OPEN = new LinkedHashMap<>();

    /** the places are read from the map only when the city is running */
    static void add(Supplier<List<Spot>> more) { LATER.add(more); spots = null; }
    static List<Spot> all() {
        if (spots == null) { var all = new ArrayList<Spot>(); LATER.forEach(l -> all.addAll(l.get())); spots = all; }
        return spots;
    }
    static NeighbourGroup open(String id) { return OPEN.get(id); }
    static Collection<NeighbourGroup> open() { return OPEN.values(); }
    static Spot spot(String id) { for (var s : all()) if (s.id.equals(id)) return s; return null; }
    static void close(String id) { var g = OPEN.remove(id); if (g != null) g.close(); }

    static Vec3 on(double x, double z) { return new Vec3(x, DailyLife.ground(Mth.floor(x), Mth.floor(z)).getY(), z); }
    static float yaw(double dx, double dz) { return (float) Math.toDegrees(Math.atan2(-dx, dz)); }
    /** somebody of the city, exactly there, looking that way */
    static NapoliResident person(NeighbourGroup g, Vec3 at, float yaw, int look, String name, String line) {
        var n = g.actor(BlockPos.containing(at), yaw, NapoliResident.Role.PASSERBY, 0, name, line);
        n.setRosterLook(RosterAppearance.look(0, Math.floorMod(look, RosterAppearance.CIVILIANS)));
        n.setPos(at.x, at.y, at.z);
        return n;
    }
    /** a prop in the coordinates of the city; +z of the model looks along yaw */
    static Display.ItemDisplay prop(NeighbourGroup g, String mesh, Vec3 at, float yaw, float sx, float sy, float sz) {
        var d = g.prop(mesh, at.x - g.at.getX() - .5, at.y - g.at.getY(), at.z - g.at.getZ() - .5);
        d.setYRot(yaw + 180); d.setViewRange(2); // the fixed pose of an item shows its back
        if (sx != 1 || sy != 1 || sz != 1) scale(d, sx, sy, sz);
        return d;
    }
    static Display.ItemDisplay prop(NeighbourGroup g, String mesh, Vec3 at, float yaw) { return prop(g, mesh, at, yaw, 1, 1, 1); }
    static void scale(Display d, float x, float y, float z) { d.setTransformation(new com.mojang.math.Transformation(null, null, new org.joml.Vector3f(x, y, z), null)); }
    /** is anybody within r, looking from above? Asks nothing of the map */
    static boolean about(ServerLevel city, double x, double z, double r) { for (var p : city.players()) if (Mth.square(p.getX() - x) + Mth.square(p.getZ() - z) < r * r) return true; return false; }
    static boolean near(ServerLevel city, Vec3 p, double r) {
        if (!city.hasChunkAt(BlockPos.containing(p))) return false;
        for (var v : city.players()) if (v.isAlive() && Mth.square(v.getX() - p.x) + Mth.square(v.getZ() - p.z) < r * r) return true;
        return false;
    }
    static void update(ServerLevel city) {
        for (var s : all()) {
            var g = OPEN.get(s.id); boolean want = near(city, s.at, g == null ? s.reach : s.reach + 16) && s.when.test(city);
            if (!want && g != null) { OPEN.remove(s.id); g.close(); } else if (want && g == null) { var made = s.make.apply(city); if (made != null) OPEN.put(s.id, made); }
        }
    }
    static void closeAll() { OPEN.values().forEach(NeighbourGroup::close); OPEN.clear(); }
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL); if (city == null) return;
            if (city.players().isEmpty()) { if (!OPEN.isEmpty()) closeAll(); return; }
            if (server.getTickCount() % 20 == 11) update(city);
            for (var g : List.copyOf(OPEN.values())) g.tick();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> closeAll());
    }
    private CityScenes() {}
}
