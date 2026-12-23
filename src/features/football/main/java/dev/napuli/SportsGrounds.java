package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** What stands on the football pitches: goals with their nets, lines, flags, benches, boards and floodlights. */
final class SportsGrounds extends NeighbourGroup {
    private static final String[] BOARDS = {"cartellone_napoli", "cartellone_bar", "cartellone_partenope", "cartellone_pizza"};
    private final FootballPractice.Venue venue;
    private SportsGrounds(ServerLevel city, FootballPractice.Venue v, boolean stadium) {
        super(city, new BlockPos(v.midX(), v.y(), v.midZ()));
        venue = v;
        double L = (v.maxX() - v.minX()) / 2., W = (v.maxZ() - v.minZ()) / 2.;
        put(stadium ? "linee_maradona" : "linee_campo", 0, 0, 0, -1);
        for (int s = -1; s <= 1; s += 2) {
            put("porta_calcio", s * L, 0, -s, 0);
            for (int t = -1; t <= 1; t += 2) put("bandierina", s * L, t * W, 0, -1);
            // boards on both sides of each goal
            for (int t = -1; t <= 1; t += 2) for (int i = 0; i < 4; i++) put(BOARDS[(i + (s > 0 ? 1 : 0) + (t > 0 ? 2 : 0)) % 4], s * (L + (stadium ? 4 : 2.9)), t * (7 + i * 4.1), -s, 0);
        }
        // the main stand is on the side of negative z
        for (int s = -1; s <= 1; s += 2) put("panchina_campo", s * 9 + .5, -W - (stadium ? 4 : 1.8), 0, 1);
        int along = (int) ((L - 6) / 4.1);
        for (int i = -along; i <= along; i++) {
            double x = i * 4.1;
            if (!stadium && x > 23 && x < 42) continue;             // the scooters are parked there
            put(BOARDS[Math.floorMod(i, 4)], x, W + (stadium ? 4 : 2.3), 0, -1);
            if (stadium && Math.abs(x) > 14) put(BOARDS[Math.floorMod(i + 2, 4)], x, -W - 4, 0, 1);
        }
        if (stadium) return;
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 4; i++) put("rete_campo", s * (L + (s > 0 ? 4 : 3.2)), -12 + i * 8, -s, 0);
            tower(s < 0 ? -39 : 36, -30.5); tower(s * (L + 2.2), W + 3.6);
        }
    }
    private void tower(double x, double z) {
        double l = Math.hypot(x, z);
        put("torre_faro", x, z, -x / l, -z / l);
        var at = BlockPos.containing(venue.world(new Vec3(venue.midX() + .5 + x, venue.y(), venue.midZ() + .5 + z)));
        for (int y = 0; y < 3; y++) DailyLife.solid(level, at.above(y));
    }
    /** from the centre of the pitch, looking along (dx, dz) of the field */
    private Display.ItemDisplay put(String id, double x, double z, double dx, double dz) {
        var w = venue.world(new Vec3(venue.midX() + .5 + x, venue.y(), venue.midZ() + .5 + z)); var way = venue.worldWay(new Vec3(dx, 0, dz));
        var p = prop(id, w.x - at.getX() - .5, 0, w.z - at.getZ() - .5);
        p.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z))); p.setViewRange(3);
        return p;
    }

    private static SportsGrounds practice, stadium;
    private static boolean near(ServerLevel city, BlockPos c) { return city.players().stream().anyMatch(p -> Math.hypot(p.getX() - c.getX(), p.getZ() - c.getZ()) < 150); }
    private static boolean loaded(ServerLevel city, BlockPos c, int x, int z) {
        for (int a = -x; a <= x; a += 14) for (int b = -z; b <= z; b += 14) if (!city.hasChunkAt(c.offset(a, 0, b))) return false;
        return city.hasChunkAt(c.offset(x, 0, z));
    }
    static void openPractice(ServerLevel city) {
        if (practice != null) return;
        if (SportsCentre.old(city)) SportsCentre.renew(city);
        practice = new SportsGrounds(city, FootballPractice.Venue.practice(), false);
    }
    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> practice = stadium = null);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null || server.getTickCount() % 40 != 10) return;
            var here = FootballGround.CENTRE; var there = RealLandmarks.STADIUM;
            if (!near(city, here)) { if (practice != null) practice.close(); practice = null; }
            else if (practice == null && loaded(city, here, 60, 36)) openPractice(city);
            if (!near(city, there)) { if (stadium != null) stadium.close(); stadium = null; }
            else if (stadium == null && loaded(city, there, 60, 60)) {
                if (SportsCentre.oldStadium(city)) SportsCentre.renewStadium(city);
                stadium = new SportsGrounds(city, FootballPractice.Venue.stadium(), true);
            }
        });
    }
}
