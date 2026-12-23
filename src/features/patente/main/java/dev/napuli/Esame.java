package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** The road test: from the school to a slot between four cones a few streets away, with the examiner counting. */
final class Esame {
    static final int FAULTS = 3, LIMIT = 50, TIME = 20 * 60 * 7;
    /** a point of the carriageway beside the kerb, with the direction of the traffic */
    record Slot(Vec3 at, float yaw) {}
    static final class Test {
        final ServerPlayer who; final CityVehicle car; final NeighbourGroup group; final NapoliResident examiner; final Slot slot; final BlockPos home; final double length; int age, faults, fast, side, still; long hit = -100; boolean over;
        Test(ServerPlayer p, CityVehicle c, NeighbourGroup g, NapoliResident e, Slot s, BlockPos home, double length) { who = p; car = c; group = g; examiner = e; slot = s; this.home = home; this.length = length; }
        void say(String s) { NpcSpeech.say(who, examiner, Component.literal(s)); who.sendSystemMessage(DailyLife.line("Esaminatore: " + s)); }
        void fault(String s) { faults++; say(s + " Errore " + faults + " su " + FAULTS + "."); who.level().playSound(null, who.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1, .6f); if (faults >= FAULTS) end(false, "Basta così, accostate. Ci rivediamo alla prossima."); }
        void tick() {
            if (over) return; age++; if (!who.isAlive() || who.hasDisconnected() || !car.isAlive()) { end(false, ""); return; } if (who.getVehicle() != car) { if (age > 20) end(false, "Siete sceso prima di finire: bocciato."); return; }
            if (age == 40) say("Mettete la cintura e partite con calma. Seguite il navigatore, limite cinquanta."); if (age == 170) say("In fondo ci sono quattro birilli: dovete fermarvi là in mezzo."); if (age > TIME) { end(false, "Tempo scaduto, si torna a scuola."); return; }
            int v = VehicleMechanics.of(car).speed(), s = RealMap.get().surface(car.getBlockX(), car.getBlockZ()); if (v > LIMIT + 14) { end(false, "A " + v + " all'ora in città! Scendete."); return; } fast = v > LIMIT + 3 ? fast + 1 : 0; if (fast == 30) { fast = -60; fault("State oltre i cinquanta!"); if (over) return; }
            side = s == RealMap.SIDEWALK || s == RealMap.GRASS || s == RealMap.STEPS ? side + 1 : 0; if (side == 24) { side = -80; fault("Quello è il marciapiede!"); if (over) return; }
            double d = Math.hypot(car.getX() - slot.at.x, car.getZ() - slot.at.z); still = v == 0 && car.getDeltaMovement().horizontalDistance() < .01 ? still + 1 : 0; float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(car.getYRot() - slot.yaw)); if (turn > 90) turn = 180 - turn;
            if (still == 30 && d < 14) { if (d < 1.7 && turn < 24) { end(true, faults == 0 ? "Perfetto. Nemmeno un errore: complimenti!" : "Va bene, promosso. Ma statte accorto!"); return; } say(d < 1.7 ? "Mettetevi dritto, parallelo al marciapiede." : "Ancora " + Math.max(1, Math.round(d)) + (Math.round(d) <= 1 ? " metro." : " metri.")); }
            if (age % 20 == 0) who.sendOverlayMessage(Component.literal("Esame di guida · " + v + " km/h · errori " + faults + "/" + FAULTS + " · parcheggio a " + Math.round(d) + " m"));
        }
        void end(boolean passed, String words) {
            if (over) return; over = true; if (!words.isEmpty() && who.isAlive() && !who.hasDisconnected()) say(words); who.stopRiding(); examiner.stopRiding(); car.discard(); group.close(); if (who.hasDisconnected()) return; CityCompanion.unpin(who, "esame");
            if (passed) { var x = Patente.of(who); Patente.set(who, x.passed(true, true, Math.max(x.points(), Patente.POINTS))); who.level().playSound(null, who.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, .8f, 1); NapoliNotice.show(who, DailyLife.line("Patente B! Venti punti. Ricordati l'assicurazione: /patente.")); } else NapoliNotice.show(who, DailyLife.line("Esame di guida non superato."));
        }
    }
    private static final Map<UUID, Test> OPEN = new HashMap<>();
    static boolean taking(ServerPlayer p) { return OPEN.containsKey(p.getUUID()); }
    static boolean mine(CityVehicle v) { return OPEN.values().stream().anyMatch(t -> t.car == v); }
    static Test test(ServerPlayer p) { return OPEN.get(p.getUUID()); }
    static void crash(ServerPlayer p) { var t = OPEN.get(p.getUUID()); if (t != null && p.level().getGameTime() - t.hit > 60) { t.hit = p.level().getGameTime(); t.fault("Uh! E chi l'ha visto a chillo!"); } }

    /** the kerb on the right of a stretch of road; null where the road has no straight kerb long enough for a car */
    static Slot kerb(Vec3 a, Vec3 b) {
        var map = RealMap.get(); var d = new Vec3(b.x - a.x, 0, b.z - a.z); double len = d.length(); if (len < 6) return null; d = d.scale(1 / len); double rx = -d.z, rz = d.x;
        for (double at = 5; at < len - 4; at += 2) { double[] edge = new double[3]; boolean ok = true; for (int k = -1; k <= 1 && ok; k++) { double x = a.x + d.x * (at + k * 3), z = a.z + d.z * (at + k * 3), r = 0; if (!Patente.road(map, (int) Math.floor(x), (int) Math.floor(z))) { ok = false; break; } while (r < 9 && Patente.road(map, (int) Math.floor(x + rx * r), (int) Math.floor(z + rz * r))) r += .25; edge[k + 1] = r; ok = r < 9 && r > 1.6; }
            if (!ok || Math.abs(edge[0] - edge[1]) > .8 || Math.abs(edge[2] - edge[1]) > .8) continue; double in = Math.min(edge[1], Math.min(edge[0], edge[2])) - 1.35; return new Slot(CityScenes.on(a.x + d.x * at + rx * in, a.z + d.z * at + rz * in), CityScenes.yaw(d.x, d.z)); }
        return null;
    }
    record Way(Slot start, Slot end, double length) {}
    /** a drive of three to seven hundred metres from the street of the school */
    static Way way(BlockPos school, long seed) {
        var dice = new Random(seed); Way best = null; var from = CityRoutes.nearestRoad(school).position();
        for (int n = 0; n < 24; n++) {
            double a = dice.nextDouble() * Math.PI * 2, r = 220 + dice.nextInt(200); var nodes = CityRoutes.drive(from, BlockPos.containing(from.getX() + r * Math.cos(a), from.getY(), from.getZ() + r * Math.sin(a))); if (nodes.size() < 4) continue; var pts = nodes.stream().map(Vec3::atBottomCenterOf).toList(); double len = 0; for (int i = 1; i < pts.size(); i++) len += pts.get(i).subtract(pts.get(i - 1)).horizontalDistance(); if (len < 250 || len > 900) continue;
            Slot s = null, e = null; for (int i = 1; i < pts.size() / 2 && s == null; i++) s = kerb(pts.get(i - 1), pts.get(i)); for (int i = pts.size() - 1; i > pts.size() / 2 && e == null; i--) e = kerb(pts.get(i - 1), pts.get(i)); if (s == null || e == null || Math.hypot(s.at.x - school.getX(), s.at.z - school.getZ()) > 130) continue; var w = new Way(s, e, len); if (len < 700) return w; if (best == null) best = w;
        }
        return best;
    }
    static boolean start(ServerPlayer p, Uffici.Office school) {
        var city = p.level().getServer().getLevel(RealNaples.LEVEL); var way = way(school.at(), p.getRandom().nextLong()); if (way == null) return false; return start(p, city, way, school.at());
    }
    static boolean start(ServerPlayer p, ServerLevel city, Way way, BlockPos home) {
        var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT); car.setAttached(Patente.SCHOOL, true); car.configurePersonal(p.getUUID()); var at = way.start.at; car.snapTo(at.x, at.y + .05, at.z, way.start.yaw, 0); car.setYBodyRot(way.start.yaw); car.setYHeadRot(way.start.yaw);
        var group = new NeighbourGroup(city, BlockPos.containing(at)); var e = CityScenes.person(group, at, way.start.yaw, 77, "Ing. Scognamiglio", "Guardate 'a strada, no a me."); var f = Vec3.directionFromRotation(0, way.end.yaw); var r = new Vec3(-f.z, 0, f.x); for (int i = 0; i < 4; i++) { double a = i < 2 ? 3.1 : -3.1, b = i % 2 == 0 ? 1.25 : -1.45; CityScenes.prop(group, "birillo", CityScenes.on(way.end.at.x + f.x * a + r.x * b, way.end.at.z + f.z * a + r.z * b), 0); }
        p.teleportTo(city, at.x, at.y + .2, at.z, Set.of(), way.start.yaw, 0, true); var t = new Test(p, car, group, e, way.end, home, way.length); OPEN.put(p.getUUID(), t); if (!city.addFreshEntity(car)) { OPEN.remove(p.getUUID()); group.close(); return false; } p.startRiding(car, true, true); e.startRiding(car, true, true); CityCompanion.pin(p, new CityCompanion.Goal("esame", BlockPos.containing(way.end.at), Component.literal("Parcheggio d'esame"))); return true;
    }
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> { for (var t : List.copyOf(OPEN.values())) { t.tick(); if (t.over) OPEN.remove(t.who.getUUID()); } }); ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> { var t = OPEN.remove(h.player.getUUID()); if (t != null) { t.over = true; t.examiner.stopRiding(); t.car.discard(); t.group.close(); } });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { for (var t : OPEN.values()) { t.car.discard(); t.group.close(); } OPEN.clear(); });
    }
    private Esame() {}
}
