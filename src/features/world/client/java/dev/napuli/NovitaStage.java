package dev.napuli;

import net.minecraft.server.level.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The server side of the photo tour of what came with the feasts, the sea, the animals and the rest. */
public final class NovitaStage {
    public static ServerLevel city(ServerPlayer p) { return p.level().getServer().getLevel(RealNaples.LEVEL); }
    public static double ground(double x, double z) { return DailyLife.ground((int) Math.floor(x), (int) Math.floor(z)).getY(); }
    /** heights are over the ground of each point */
    public static void look(ServerPlayer p, double x, double up, double z, double tx, double tup, double tz) { ViaggiStage.look(p, x, ground(x, z) + up, z, tx, ground(tx, tz) + tup, tz); }
    /** on his own feet, survival, no flying */
    public static void stand(ServerPlayer p, double x, double z, double tx, double tz) {
        ViaggiStage.look(p, x, ground(x, z), z, tx, ground(x, z) + 1.4, tz); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); p.setHealth(20); p.getFoodData().setFoodLevel(16);
    }
    public static void time(ServerPlayer p, int time) { ViaggiStage.command(p, "gamerule advance_time false"); ViaggiStage.command(p, "time set " + time); }
    public static void run(ServerPlayer p, boolean on) { ViaggiStage.command(p, "gamerule advance_time " + on); }
    public static void feast(ServerPlayer p, String what) { if (what.isEmpty()) city(p).removeAttached(Feste.TRIAL); else city(p).setAttached(Feste.TRIAL, what); }
    public static Vec3 stage() { return Vec3.atBottomCenterOf(Capodanno.STAGE); }
    public static Vec3 tree() { return Vec3.atBottomCenterOf(Natale.TREE); }
    public static Vec3 table(int i) { return Vec3.atBottomCenterOf(Tavolata.TABLES.get(i).at()); }
    public static double[] stall(int i) { var a = Feste.read("bancarelle").get(i).getAsJsonArray(); return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(), a.get(3).getAsDouble()}; }
    public static double[] light(ServerPlayer p, double x, double z) { double[] best = null; double d = 1e9; for (var e : Feste.read("luminarie")) { var a = e.getAsJsonArray(); double q = Math.hypot(a.get(0).getAsDouble() - x, a.get(1).getAsDouble() - z); if (q < d) { d = q; best = new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()}; } } return best; }
    public static void money(ServerPlayer p, int n) { NapoliStreet.credit(p, n - NapoliStreet.cash(p), "prova", "Prova"); }
    public static void battery(ServerPlayer p, Vec3 at) { Capodanno.light(city(p), at); }
    public static void tell(ServerPlayer p, String name) { var b = new StringBuilder(); for (var s : CityScenes.all()) if (CityScenes.open(s.id()) != null) b.append(s.id()).append(' ').append(CityScenes.open(s.id()).people.size()).append("; "); Napuli.LOGGER.info("[REALTEST] {} at {} time {} lights {} thrown {} bursts {} open {}", name, p.position(), NapoliBroadcast.time(city(p)), Natale.lit(), Capodanno.thrown(), Capodanno.bursts, b); }
    /** noon, wind and season of the given day of the year */
    public static void date(ServerPlayer p, int day, int time) { ViaggiStage.command(p, "gamerule advance_time false"); ViaggiStage.command(p, "time set " + (day * 24000L + time)); ViaggiStage.command(p, "weather clear"); }
    /** at, look, tower, desk */
    public static double[] beach(String id) { var b = Mare.beaches().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow(); return new double[] {b.at().x, b.at().z, b.look().x, b.look().z, b.tower().x, b.tower().z, b.desk().x, b.desk().z}; }
    public static boolean shop(ServerPlayer p, int x, int z) {
        var at = DailyLife.ground(x, z); p.setGameMode(GameType.SURVIVAL); p.teleportTo(city(p), x + .5, at.getY(), z + .5, java.util.Set.of(), 0, 0, true); for (var s : RealMap.get().shops(x >> 4, z >> 4)) if (s.x() == x && s.z() == z) { boolean in = SalesRooms.enter(p, ShopHours.front(s)); Napuli.LOGGER.info("[REALTEST] shop {} {}", s.text(), in); return in; } return false;
    }
    public static void serve(ServerPlayer p) { var a = SalesRooms.address(p); var n = a == null ? null : ShopKeepers.of(a); if (n != null) { p.connection.teleport(n.getX(), n.getY(), n.getZ() - 3.2, 0, 4); var s = SalesRooms.find(a, null); boolean ok = s.kind().equals("barbiere") ? Aspetto.open(p) > 0 : s.kind().equals("farmacia") ? Salute.pharmacy(p) > 0 : Uffici.open(p, s); Napuli.LOGGER.info("[REALTEST] served {}", ok); } }
    public static void style(ServerPlayer p, int style, float tan, float burn) { Aspetto.set(p, style); for (int i = 0; i < tan * 7; i++) Aspetto.sun(p, .3f); for (int i = 0; i < burn * 4; i++) Aspetto.sun(p, 1); }
    public static void ill(ServerPlayer p, int which) { Salute.catches(p, Salute.Ill.values()[which]); }
    /** the nearest stray of a kind to a point: where it lives */
    public static double[] stray(double x, double z, boolean dog, int nth) { var l = new java.util.ArrayList<Animali.Stray>(); int cx = Math.floorDiv((int) x, Animali.CELL), cz = Math.floorDiv((int) z, Animali.CELL); for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) for (var s : Animali.cell(cx + a, cz + b)) if (s.dog() == dog) l.add(s); l.sort(java.util.Comparator.comparingDouble(s -> Math.hypot(s.at().getX() - x, s.at().getZ() - z))); var s = l.get(nth); return new double[] {s.at().getX() + .5, s.at().getZ() + .5}; }
    /** the six dogs in a row in front of the camera */
    public static void kennel(ServerPlayer p, double x, double z) { var c = city(p); for (int i = 0; i < 12; i++) { var d = Animali.make(c, i < 6 || i > 8, i < 9 ? i : i - 9 + 1); d.snapTo(x + (i % 6) * 1.25, ground(x, z), z + (i / 6) * 2.2, 200, 0); d.setYBodyRot(200); d.setYHeadRot(200); d.setNoAi(true); if (i > 8) { d.setInSittingPose(true); } if (i < 3 || i > 9) d.setTame(true, false); c.addFreshEntity(d); } }
    public static void pet(ServerPlayer p, boolean dog, int kind, String name) { var a = Animali.make(city(p), dog, kind); a.snapTo(p.getX() + 1.5, p.getY(), p.getZ(), 0, 0); Animali.own(p, a, dog, kind, name); city(p).addFreshEntity(a); }
    public static void stick(ServerPlayer p) { var i = p.drop(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), true, net.minecraft.util.Prediction.SERVER_ONLY); var l = p.getLookAngle(); if (i != null) i.setDeltaMovement(l.x * .75, .32, l.z * .75); }
    public static void scooterCat(ServerPlayer p, double x, double z) { var c = city(p); var m = Napuli.MOTORINO.create(c, net.minecraft.world.entity.EntitySpawnReason.EVENT); m.snapTo(x, ground(x, z), z, 60, 0); c.addFreshEntity(m); var g = (Gatto) Animali.spawn(c, new Animali.Stray("0_0_prova", false, 3, "Romeo", DailyLife.ground((int) Math.floor(x), (int) Math.floor(z)))); g.perch(m); }
    /** a place in the open air looking at a point along a direction, as far as nothing stands in between */
    public static double[] view(double x, double z, double dx, double dz, double far) { double[] best = {x, z, 0}; for (int s = -1; s <= 1; s += 2) { double d = 0; while (d < far && RealMap.get().buildingId((int) Math.floor(x + dx * s * (d + 1.5)), (int) Math.floor(z + dz * s * (d + 1.5))) == 0) d += .5; if (d > best[2]) best = new double[] {x + dx * s * d, z + dz * s * d, d}; } return best; }
    public static double[] rack(int i) { var r = Biciclette.RACKS.get(i); double a = Math.toRadians(r.yaw()); return new double[] {r.x() + .5, r.z() + .5, Math.cos(a), Math.sin(a), r.yaw()}; }
    /** a bicycle of our own on the street, unlocked and mounted */
    public static void ride(ServerPlayer p, int kind, double x, double z, float yaw) { var c = city(p); p.stopRiding(); if (Biciclette.riding(p)) Biciclette.finish(p, false); p.teleportTo(c, x, ground(x, z), z, java.util.Set.of(), yaw, 0, true); p.setGameMode(GameType.SURVIVAL); var b = Napuli.BICI.create(c, net.minecraft.world.entity.EntitySpawnReason.EVENT); b.kind(kind); b.snapTo(x, ground(x, z), z, yaw, 0); c.addFreshEntity(b); var got = Biciclette.touch(p, b); Napuli.LOGGER.info("[REALTEST] bike {} {}", got, p.getVehicle()); }
    public static void quiz(ServerPlayer p) { Quiz.start(p); }
    /** the right or the wrong answer to the statement on the sheet */
    public static void answer(ServerPlayer p, boolean right) { var s = Quiz.OPEN.get(p.getUUID()); if (s != null) Quiz.answer(p, s.asked.get(s.at).yes() == right); }
    public static double[] exam(ServerPlayer p, int x, int z) { var way = Esame.way(DailyLife.ground(x, z), 5); boolean ok = Esame.start(p, city(p), way, DailyLife.ground(x, z)); Napuli.LOGGER.info("[REALTEST] exam {} length {} from {} to {}", ok, way.length(), way.start(), way.end()); return new double[] {way.end().at().x, way.end().at().z, way.end().yaw()}; }
    /** puts the car of the exam in the slot, as a good driver would */
    public static void slot(ServerPlayer p) { var t = Esame.test(p); if (t == null) return; var a = t.slot.at(); p.stopRiding(); t.examiner.stopRiding(); t.car.snapTo(a.x, a.y + .05, a.z, t.slot.yaw(), 0); t.car.setDeltaMovement(Vec3.ZERO); t.car.setYBodyRot(t.slot.yaw()); t.car.setYHeadRot(t.slot.yaw()); p.teleportTo(city(p), a.x, a.y + .2, a.z, java.util.Set.of(), t.slot.yaw(), 0, true); t.examiner.snapTo(a.x, a.y, a.z); p.startRiding(t.car, true, true); t.examiner.startRiding(t.car, true, true); Napuli.LOGGER.info("[REALTEST] exam car riders {}", t.car.getPassengers()); }
    public static void papers(ServerPlayer p) { Napuli.LOGGER.info("[REALTEST] papers {}", Patente.of(p)); }
    /** a private car left in the middle of the road, and the truck that takes it away */
    public static double[] tow(ServerPlayer p, int x, int z) { var way = Esame.way(DailyLife.ground(x, z), 9); var a = way.start(); var c = city(p); var f = Vec3.directionFromRotation(0, a.yaw()); var car = Napuli.CITY_VEHICLE.create(c, net.minecraft.world.entity.EntitySpawnReason.EVENT); car.configurePersonal(p.getUUID()); car.snapTo(a.at().x + f.z * -0, a.at().y, a.at().z, a.yaw(), 0); c.addFreshEntity(car); Patente.tow(car, c, p); return new double[] {a.at().x, a.at().z, f.x, f.z}; }
    // ---------------------------------------------------------------- love and marriage
    public static double[] gold() { return Amore.GOLD; }
    public static void love(ServerPlayer p, int stage) { NapoliDialogue.together(p, NapoliResident.Role.TERESA, 90); Amore.set(p, new Amore.Love("teresa", stage, 3, -1, 80, -1, 0, 0, -1, -1, Amore.today(p))); NapoliKitchen.give(p, new net.minecraft.world.item.ItemStack(Amore.ANELLO)); }
    /** goes to the place, calls her, and looks at her with the view behind */
    public static void meet(ServerPlayer p, String id) { var a = Amore.PLACES.stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow(); var at = a.at(); var f = Vec3.directionFromRotation(0, a.yaw()); look(p, at.x - f.x * 3 + f.z * 1.6, 1.9, at.z - f.z * 3 - f.x * 1.6, at.x + f.x * 3, 1.5, at.z + f.z * 3); Amore.set(p, Amore.of(p).out(-1, false)); Napuli.LOGGER.info("[REALTEST] meeting {} {} ground {}", id, Amore.invite(p, id), at.y); }
    /** 0 from the square, 1 near the arch, 2 in his place */
    public static void church(ServerPlayer p, int c, int how) {
        var l = Amore.of(p); var k = Nozze.CHURCHES.get(c); if (how == 0) { Nozze.cancel(p); date(p, 164, 4400); Amore.set(p, l.book(164, 1, c)); var a = k.at(15, 8); var b = k.at(2, -1); look(p, a.x, 4.5, a.z, b.x, 1.5, b.z); return; } if (how == 1) { var a = k.at(5, 0); var b = k.at(0, 0); look(p, a.x, 1.9, a.z, b.x, 1.6, b.z); return; } Nozze.cancel(p); Amore.set(p, l.book(164, 1, c)); var a = k.at(1, .5); var b = k.at(12, 0); stand(p, a.x, a.z, b.x, b.z);
    }
    public static void villa(ServerPlayer p, int how) { double x = Nozze.VILLA.x, z = Nozze.VILLA.z; if (how == 0) look(p, x + 13, 7, z + 11, x, 1, z - 1); else if (how == 1) look(p, x + 2.6, 2.2, z - 1, x, 1.2, z - 6); else if (how == 2) look(p, x - 4, 2.2, z + 7, x, 1, z + 1); else { stand(p, x + 2.6, z - 2.2, x + 2.9, z - 4); Nozze.feast(p); } }
    public static void married(ServerPlayer p, int time) {
        var c = city(p); time(p, 170 * 24000 + time); Amore.set(p, Amore.of(p).stage(Amore.MARRIED).mood(100).saw(170)); var h = NapoliMergellina.allHouses().get(3); NapoliProperties.claimForResident(c, h, p.getUUID()); var in = h.inside(); p.setGameMode(GameType.SURVIVAL); p.teleportTo(c, in.getX() + .5, in.getY(), in.getZ() + .5, java.util.Set.of(), 0, 0, true); Coniuge.gone(p); Napuli.LOGGER.info("[REALTEST] house {} mine {} at {}", h.id(), Coniuge.mine(p, h), in);
    }
    public static void atHome(ServerPlayer p) { var h = Coniuge.home(p); if (h == null) { Napuli.LOGGER.info("[REALTEST] nobody at home"); return; } var at = h.who.position(); Vec3 best = null; var c = city(p); for (int i = 0; i < 16 && best == null; i++) { double a = i * Math.PI / 8; for (double r = 3; r > 1.2 && best == null; r -= .6) { var v = at.add(Math.cos(a) * r, 0, Math.sin(a) * r); var b = net.minecraft.core.BlockPos.containing(v); if (h.house.contains(b) && c.getBlockState(b).isAir() && c.getBlockState(b.above()).isAir()) best = v; } } if (best == null) best = at.add(0, 0, 2); Napuli.LOGGER.info("[REALTEST] home {} at {} asleep {}", h.doing, at, h.who.isSleeping()); ViaggiStage.look(p, best.x, best.y + .2, best.z, at.x, at.y + 1.2, at.z); p.setGameMode(GameType.SPECTATOR); }
    public static void spouse(ServerPlayer p) { Coniuge.menu(p); }
    /** under a chandelier of the third house of the list */
    public static void chandelier(ServerPlayer p) {
        var c = city(p); var in = NapoliMergellina.allHouses().get(3).inside(); net.minecraft.core.BlockPos best = null; for (var b : net.minecraft.core.BlockPos.betweenClosed(in.offset(-12, 0, -12), in.offset(12, 4, 12))) if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(c.getBlockState(b).getBlock()).getPath().equals("lampadario") && (best == null || b.distSqr(in) < best.distSqr(in))) best = b.immutable();
        Napuli.LOGGER.info("[REALTEST] chandelier {} near {}", best, in); if (best == null) return; Vec3 eye = null; for (int i = 0; i < 16 && eye == null; i++) for (double r = 3.4; r > 1.6 && eye == null; r -= .4) { var v = Vec3.atBottomCenterOf(best).add(Math.cos(i * .3927) * r, 0, Math.sin(i * .3927) * r); var b = net.minecraft.core.BlockPos.containing(v); if (c.getBlockState(b).isAir() && c.getBlockState(b.below()).isAir() && c.clip(new net.minecraft.world.level.ClipContext(v.subtract(0, .1, 0), Vec3.atBottomCenterOf(best), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getBlockPos().equals(best)) eye = v; } if (eye == null) eye = Vec3.atBottomCenterOf(best).add(2, 0, 0); ViaggiStage.look(p, eye.x, eye.y - 1.7, eye.z, best.getX() + .5, best.getY() + .3, best.getZ() + .5);
    }
    public static void quake(ServerPlayer p, int tenths) { Bradisismo.strike(city(p), new Bradisismo.Shock(NapoliBroadcast.day(city(p)), (int) NapoliBroadcast.time(city(p)), tenths, (int) p.getX() - 700, (int) p.getZ(), 2300)); }
    public static void down(ServerPlayer p) { for (var g : Bradisismo.out()) { var at = Vec3.atBottomCenterOf(g.at); var c = free(p, at, 11, 4); look(p, c.x, 3.4, c.z, at.x, 1, at.z); Napuli.LOGGER.info("[REALTEST] people out {} at {}", g.people.size(), at); return; } Napuli.LOGGER.info("[REALTEST] nobody came out"); }
    /** a point so far from there that no wall stands between */
    public static Vec3 free(ServerPlayer p, Vec3 at, double far, double least) { var map = RealMap.get(); for (double r = far; r >= least; r -= 1) for (int i = 0; i < 24; i++) { double a = i * Math.PI / 12; boolean ok = true; for (double q = 0; q <= r + 1 && ok; q += .5) ok = map.buildingId((int) Math.floor(at.x + Math.cos(a) * q), (int) Math.floor(at.z + Math.sin(a) * q)) == 0; if (ok) return new Vec3(at.x + Math.cos(a) * r, 0, at.z + Math.sin(a) * r); } return at.add(3, 0, 3); }
    /** the bins from the street: so far out and so much to the side */
    public static void bins(ServerPlayer p, int i, double out, double side, double up) { var b = Rifiuti.chosen(i); var f = Vec3.directionFromRotation(0, b.yaw()); var c = b.at(); double x = 0, z = 0; outer: for (double o : new double[] {1, .8, .6}) for (double s : new double[] {1, -1, .5, -.5, 0}) { x = c.x + f.x * out * o + f.z * side * s; z = c.z + f.z * out * o - f.x * side * s; var eye = new Vec3(x, ground(x, z) + up + 1.6, z); if (RealMap.get().buildingId((int) Math.floor(x), (int) Math.floor(z)) == 0 && city(p).clip(new net.minecraft.world.level.ClipContext(eye, c.add(f.x, .8, f.z), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) break outer; } look(p, x, up, z, c.x, .8, c.z); }
    public static int near(double x, double z) { return java.util.stream.IntStream.range(0, Rifiuti.PLACES.size()).filter(i -> Math.hypot(Rifiuti.PLACES.get(i).getFirst().x() - x, Rifiuti.PLACES.get(i).getFirst().z() - z) < 900).mapToObj(Rifiuti::chosen).filter(b -> b != null && Raccolta.way(b).points().size() > 40).min(java.util.Comparator.comparingDouble(b -> Math.hypot(b.x() - x, b.z() - z))).orElseThrow().i(); }
    public static void dirty(ServerPlayer p, double x, double z, int d) { Rifiuti.dirt(city(p), (int) x, (int) z, d - Rifiuti.dirt(city(p), (int) x, (int) z)); }
    /** in front of the nearest thing on the ground with the broom in his hand */
    public static void litter(ServerPlayer p) { var l = Netturbino.lying().stream().min(java.util.Comparator.comparingDouble(q -> q.spot.distanceTo(p.position()))).orElse(null); Napuli.LOGGER.info("[REALTEST] litter {} nearest {} swept {} cash {}", Netturbino.lying().size(), l == null ? null : l.spot, Netturbino.swept(p), NapoliStreet.cash(p)); if (l == null) return; var c = free(p, l.spot, 1.2, 1.1); ViaggiStage.look(p, c.x, l.spot.y, c.z, l.spot.x, l.spot.y + .3, l.spot.z); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(Rifiuti.BROOM)) p.getInventory().setSelectedSlot(i); }
    public static void sweep(ServerPlayer p) { Netturbino.sweep(p); }
    public static void where(ServerPlayer p) { Napuli.LOGGER.info("[REALTEST] lorries {}", Raccolta.out().stream().map(l -> l.truck.position() + " gone " + l.gone + " work " + l.work + " over " + l.over + " age " + l.age + " way " + l.way.getFirst() + l.way.getLast() + " bin " + l.bin.at() + " men " + l.people.getFirst().position()).toList()); }
    public static void see(ServerPlayer p, boolean on) { ViaggiStage.command(p, on ? "effect give @a minecraft:night_vision infinite 0 true" : "effect clear @a"); }
    public static void lorry(ServerPlayer p, int i) { var l = Raccolta.send(city(p), Rifiuti.chosen(i)); Napuli.LOGGER.info("[REALTEST] lorry {} length {} halt {}", l != null, l == null ? 0 : l.length, l == null ? 0 : l.halt); }
    // ---------------------------------------------------------------- the way out of the courtyards
    private static Androni.Passage passage(String unit) { var last = Androni.out(RealPlaces.unit(unit).street()).getLast(); return Androni.all().stream().filter(a -> a.at(a.length()).equals(last)).findFirst().orElseThrow(); }
    public static void androne(ServerPlayer p, String unit, int how) { androne(p, passage(unit), how); }
    public static void androne(ServerPlayer p, int i, int how) { androne(p, Androni.all().get(i), how); }
    /** 0 the arch from the courtyard, 1 standing inside, 2 the arch from the street */
    private static void androne(ServerPlayer p, Androni.Passage a, int how) {
        int n = a.length(); var mouth = Vec3.atBottomCenterOf(a.at(how == 2 ? n : -1)); var next = Vec3.atBottomCenterOf(a.at(how == 2 ? n - 2 : 1));
        if (how == 1) { var q = Vec3.atBottomCenterOf(a.at(1)); var r = Vec3.atBottomCenterOf(a.at(Math.min(n - 1, 6))); ViaggiStage.look(p, q.x, q.y + 1.6, q.z, r.x, r.y + 1.4, r.z); return; }
        var out = mouth.subtract(next).multiply(1, 0, 1).normalize(); var map = RealMap.get(); double far = 1; while (far < 9 && map.buildingId((int) Math.floor(mouth.x + out.x * (far + 1.5)), (int) Math.floor(mouth.z + out.z * (far + 1.5))) == 0) far += .5;
        double side = far > 4 ? 1.6 : 0; ViaggiStage.look(p, mouth.x + out.x * far - out.z * side, mouth.y + 2, mouth.z + out.z * far + out.x * side, next.x, next.y + 1.9, next.z);
    }
    public static volatile Vec3 next; public static volatile boolean there; private static long since;
    /** in survival behind the front door of a home, or in the office where a player was shut in */
    public static void leave(ServerPlayer p, String from) {
        var at = from.equals("ufficio") ? new net.minecraft.core.BlockPos(73, 84, -530) : RealPlaces.unit(from).door().relative(RealRooms.out(RealPlaces.unit(from)).getOpposite());
        there = false; next = null; since = city(p).getGameTime(); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); p.setHealth(20); p.teleportTo(city(p), at.getX() + .5, at.getY(), at.getZ() + .5, java.util.Set.of(), 0, 0, true);
    }
    public static void guide(ServerPlayer p) {
        if (there) return; var goal = NapoliEmployment.office(p).target(); if (p.position().distanceTo(Vec3.atBottomCenterOf(goal)) < 3) { there = true; return; } // the clerk himself, where the screen leads
        var g = PlayerNavigator.guide(p, goal); var step = PlayerNavigator.step(p, goal); next = g.target() == null || step == null ? null : Vec3.atBottomCenterOf(step); p.sendOverlayMessage(g.text()); if (g.target() == null && city(p).getGameTime() % 40 == 0) Napuli.LOGGER.info("[REALTEST] the navigator is lost at {}: {}", p.position(), PlayerNavigator.trouble(p, goal));
        if ((city(p).getGameTime() - since) % 80 == 0) Napuli.LOGGER.info("[REALTEST] way at {} to {}: {}", p.blockPosition().toShortString(), next, PlayerNavigator.trouble(p, goal));
        for (var q : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-1, 0, -1), p.blockPosition().offset(1, 0, 1))) if (city(p).getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.DoorBlock door && !door.isOpen(city(p).getBlockState(q))) door.setOpen(p, city(p), city(p).getBlockState(q), q.immutable(), true);
    }
    public static void arrived(ServerPlayer p, String from) { Napuli.LOGGER.info("[REALTEST] {} from {} to the employment centre: at {} after {} s", there ? "WALKED" : "WRONG stuck,", from, p.blockPosition(), (city(p).getGameTime() - since) / 20); if (!there) throw new IllegalStateException("Stuck on the way from " + from); }
    private NovitaStage() {}
}
