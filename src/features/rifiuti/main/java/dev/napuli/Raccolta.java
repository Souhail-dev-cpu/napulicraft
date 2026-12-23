package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** The lorry of the night: it comes along the street, two men jump down, the bags go into the press, and it leaves for the next bins. */
public final class Raccolta {
    /** who wears the orange clothes: 1 or 2, seen by everybody */
    public static final AttachmentType<Integer> VEST = AttachmentRegistry.<Integer>builder().syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT.cast(), AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("divisa_netturbino"));
    static final int WORK = 300; private static final double SIDE = 1.9; private static final Set<String> DONE = new HashSet<>(); private static final List<Lorry> OUT = new ArrayList<>();
    static boolean done(int bin, long day) { return DONE.contains(bin + "_" + day); }
    static boolean at(int bin) { for (var l : OUT) if (l.bin.i() == bin) return true; return false; }
    static List<Lorry> out() { return OUT; }

    static final class Lorry extends NeighbourGroup {
        final Rifiuti.Bin bin; final List<Vec3> way = new ArrayList<>(); final double halt, length; final Display.ItemDisplay truck; double gone, speed; float yaw; int work = -1, press; boolean over;
        Lorry(ServerLevel city, Rifiuti.Bin b, List<Vec3> way, double halt) {
            super(city, BlockPos.containing(b.at())); bin = b; this.way.addAll(way); this.halt = halt; double n = 0; for (int i = 1; i < way.size(); i++) n += way.get(i).subtract(way.get(i - 1)).horizontalDistance(); length = n; var at = along(0); yaw = heading(0);
            truck = CityScenes.prop(this, "compattatore", at, yaw + 180); truck.setPosRotInterpolationDuration(2); truck.setViewRange(3); for (int k = 0; k < 2; k++) { var m = CityScenes.person(this, at, yaw, 40 + k * 9 + b.i(), k == 0 ? "Netturbino" : "Aiutante", k == 0 ? "Facite passà, ca chesta è munnezza fresca!" : "'O vrito cu 'o vrito, signò!"); m.setRosterLook(k == 0 ? 34 : 60); m.setAttached(VEST, k + 1); m.noPhysics = true; } place(at);
        }
        /** the point so many metres down the street, and the way it looks there */
        Vec3 along(double d) { for (int i = 1; i < way.size(); i++) { var a = way.get(i - 1); var c = way.get(i); double l = c.subtract(a).horizontalDistance(); if (d > l && i < way.size() - 1) { d -= l; continue; } double k = Math.clamp(d / Math.max(.01, l), 0, 1); return CityScenes.on(Mth.lerp(k, a.x, c.x), Mth.lerp(k, a.z, c.z)); } return way.getLast(); }
        float heading(double d) { var a = along(Math.max(0, d - 2.2)); var c = along(Math.min(length, d + 2.2)); return CityScenes.yaw(c.x - a.x, c.z - a.z); }
        private void place(Vec3 at) {
            truck.setPos(at.x, at.y, at.z); truck.setYRot(yaw); var f = Vec3.directionFromRotation(0, yaw); if (work < 0 || work >= WORK) for (int k = 0; k < 2; k++) put(people.get(k), at.add(f.x * -3.35 + f.z * (k == 0 ? .62 : -.62), .46, f.z * -3.35 - f.x * (k == 0 ? .62 : -.62)), yaw);
        }
        private static void put(NapoliResident n, Vec3 to, float y) { n.setPos(to.x, to.y, to.z); n.setYRot(y); n.setYBodyRot(y); n.setYHeadRot(y); }
        private void walk(int k, double t, boolean loaded, Vec3 from, Vec3 to) { var at = from.lerp(to, t); put(people.get(k), CityScenes.on(at.x, at.z), CityScenes.yaw(to.x - from.x, to.z - from.z)); var held = people.get(k).getMainHandItem(); if (loaded == held.isEmpty()) people.get(k).setItemInHand(InteractionHand.MAIN_HAND, loaded ? Rifiuti.bag(Rifiuti.kind(NapoliBroadcast.day(level))) : net.minecraft.world.item.ItemStack.EMPTY); }
        @Override void tick() {
            age++; if (work >= 0 && work < WORK) { labour(); return; } double left = work < 0 ? halt - gone : length - gone; speed = Math.min(work < 0 ? Math.max(.05, left * .05) : .36, speed + .008); gone += speed; if (work < 0 && left < .3) { work = 0; speed = 0; sound(SoundEvents.PISTON_CONTRACT, .8f, .6f); say(0, "Forza, ca so' n'ati quaranta!", CityGestures.Gesture.SHOUT); return; } if (work >= 0 && left <= .4) { over = true; return; }
            yaw = Mth.rotLerp(.18f, yaw, heading(gone)); place(along(gone)); if (age % 26 == 0) sound(SoundEvents.MINECART_RIDING, .35f, .55f);
        }
        private void sound(SoundEvent s, float v, float p) { var at = truck.position(); level.playSound(null, at.x, at.y + 1, at.z, s, SoundSource.BLOCKS, v, p); }
        /** there and back three times each, one behind the other */
        private void labour() {
            var f = Vec3.directionFromRotation(0, yaw); var hopper = truck.position().add(f.scale(-4)); for (int k = 0; k < 2; k++) { int t = work - k * 24; if (t < 0) continue; int trip = t / 90, u = t % 90; if (trip > 2) { walk(k, 1, false, hopper, hopper.add(f.z * (k == 0 ? .7 : -.7), 0, -f.x * (k == 0 ? .7 : -.7))); continue; } var bags = Rifiuti.lid(bin, Rifiuti.Kind.values()[k == 0 ? 1 : 3], 1.35); if (u < 36) walk(k, u / 36., false, hopper, bags); else if (u < 44) { if (u == 38) { people.get(k).animate(CityGestures.Gesture.PACK, 8); var s = Rifiuti.station(bin.i()); if (s != null) { s.take(); if (trip == 2) s.take(); } } } else if (u < 82) walk(k, (u - 44) / 38., true, bags, hopper); else if (u == 82) { people.get(k).setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY); sound(SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.wool.place")), 1, .6f); } }
            if (work == 70 || work == 180) { press++; Nozze.play(level, truck.position(), Rifiuti.PRESS, .9f); } if (++work >= WORK) { DONE.add(bin.i() + "_" + NapoliBroadcast.day(level)); Rifiuti.dirt(level, bin.x(), bin.z(), -9); var s = Rifiuti.station(bin.i()); if (s != null) while (s.take()) ; for (var n : people) n.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY); say(1, "Vaje, vaje!", CityGestures.Gesture.WAVE); }
        }
    }
    /** a street that passes in front of the bins, both ways as far as it goes: the points and how far along it one stops */
    record Way(List<Vec3> points, double halt) {}
    static Way way(Rifiuti.Bin b) {
        var stop = b.front(b.road() + SIDE); var f = Vec3.directionFromRotation(0, b.yaw()); var along = new Vec3(-f.z, 0, f.x); var in = run(stop, along.scale(-1)); var out = run(stop, along); double halt = 0; Collections.reverse(in); var all = new ArrayList<>(in); all.add(stop); for (int i = 1; i < all.size(); i++) halt += all.get(i).subtract(all.get(i - 1)).horizontalDistance(); all.addAll(out); return new Way(all, halt);
    }
    /** metre by metre along the carriageway, bending with it, until something stops it */
    private static List<Vec3> run(Vec3 from, Vec3 dir) {
        var l = new ArrayList<Vec3>(); var at = from; double a = Math.atan2(dir.z, dir.x); for (int n = 0; n < 24; n++) { double best = -1, turn = 0; for (double d = -.45; d <= .46; d += .09) { double free = 0; for (double r = .5; r < 9 && open(at.x + Math.cos(a + d) * r, at.z + Math.sin(a + d) * r, 1.15); r += .5) free = r; free -= Math.abs(d) * 2.5; if (free > best) { best = free; turn = d; } } if (best < 2.2) break; a += turn; at = CityScenes.on(at.x + Math.cos(a) * 2, at.z + Math.sin(a) * 2); l.add(at); } return l;
    }
    private static boolean open(double x, double z, double r) { var m = RealMap.get(); for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) { int bx = Mth.floor(x + i * r), bz = Mth.floor(z + j * r), s = m.surface(bx, bz); if (m.buildingId(bx, bz) != 0 || s != RealMap.ROAD && s != RealMap.BASOLI && s != RealMap.PLAZA && s != RealMap.TRAM && s != RealMap.SIDEWALK) return false; } return true; }
    static Lorry send(ServerLevel city, Rifiuti.Bin b) { var w = way(b); if (w.points.size() < 6) return null; var l = new Lorry(city, b, w.points, w.halt); OUT.add(l); return l; }
    static void register() {
        VEST.identifier();
        ServerTickEvents.END_SERVER_TICK.register(s -> { var city = s.getLevel(NapoliMap.LEVEL); if (city == null) return; for (var it = OUT.iterator(); it.hasNext(); ) { var l = it.next(); if (l.over || l.age > 1600 || !CityScenes.near(city, l.truck.position(), 150)) { it.remove(); l.close(); } else l.tick(); }
            if (s.getTickCount() % 60 != 21 || city.players().isEmpty()) return; long t = NapoliBroadcast.time(city), day = NapoliBroadcast.day(city); if (DONE.size() > 400) DONE.clear(); if (t < Rifiuti.CLOSE || t >= Rifiuti.LAST || Rifiuti.strike(day) || OUT.size() > 2) return;
            for (var g : CityScenes.open()) if (g instanceof Rifiuti.Station x && !done(x.bin.i(), day) && !at(x.bin.i()) && CityScenes.near(city, x.bin.at(), 60)) { if (send(city, x.bin) == null) DONE.add(x.bin.i() + "_" + day); break; } });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { OUT.forEach(NeighbourGroup::close); OUT.clear(); DONE.clear(); });
    }
    private Raccolta() {}
}
