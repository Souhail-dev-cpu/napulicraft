package dev.napuli;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

/** The server side of the photo tour: puts people and things in place and reads the results. */
public final class DailyLifeStage {
    public static volatile boolean flashed, bites, landed;
    private static PetrolStations.Station station;
    private static Motorino bike;
    private static int cash;
    private static void time(ServerLevel city, int ticks) { city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack().withSuppressedOutput(), "time set " + ticks); }
    private static void go(ServerPlayer p, double x, double y, double z, float yaw, float pitch) { p.stopRiding(); p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), x, y, z, Set.of(), yaw, pitch, true); }
    private static void look(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y - 1.62, dz = tz - z;
        go(p, x, y, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }
    private static void ok(boolean ok, String what) { Napuli.LOGGER.info("[REALTEST] {}: {}", ok ? "ok" : "FAILED", what); if (!ok) throw new AssertionError(what); }

    public static void station(ServerPlayer p, int view) {
        var here = new BlockPos(-2706, 66, 1145);
        if (view == 0) { station = PetrolStations.all().stream().filter(s -> s.wide() > 7).min(Comparator.comparingDouble(s -> s.at().distSqr(here))).orElseThrow(); p.setGameMode(GameType.CREATIVE); time(p.level(), 3000); }
        var m = station.pumps(); double y = station.at().getY();
        if (view < 2) {
            var from = station.cell(view == 0 ? 9 : -4, view == 0 ? -9 : -4);
            p.getAbilities().flying = true; p.onUpdateAbilities();
            look(p, from.getX() + .5, y + (view == 0 ? 3.2 : .6), from.getZ() + .5, m.getX() + .5, y + 2, m.getZ() + .5);
            return;
        }
        ok(PetrolStations.open(station.id()), "The station stands");
        p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities();
        NapoliStreet.credit(p, 500 - NapoliStreet.cash(p)); cash = 500;
        bike = Napuli.MOTORINO.create(p.level(), EntitySpawnReason.EVENT);
        var spot = station.cell(-1, 0);
        bike.snapTo(spot.getX() + .5, y, spot.getZ() + .5, station.out().toYRot() + 90, 0);
        bike.setAttached(ScooterGarage.OWNER, p.getUUID()); bike.mechanics().fuel(.1f);
        p.level().addFreshEntity(bike); ScooterGarage.placed(p, bike);
        var from = station.cell(1, 0);
        look(p, from.getX() + .5, y, from.getZ() + .5, station.cell(1, 2).getX() + .5, y + 1.4, station.cell(1, 2).getZ() + .5);
    }
    public static void fill(ServerPlayer p) { PetrolStations.fill(p, station, bike, 3); }
    public static void filled(ServerPlayer p) { ok(bike.mechanics().fuel() > .25f && NapoliStreet.cash(p) < cash, "Tank " + bike.mechanics().fuel() + ", wallet " + NapoliStreet.cash(p)); }
    public static void away(ServerPlayer p) { time(p.level(), 13600); var from = station.cell(2, -12); look(p, from.getX() + .5, station.at().getY(), from.getZ() + .5, bike.getX(), bike.getY() + .5, bike.getZ()); }
    public static void rang(ServerPlayer p) { ok(p.level().getGameTime() - bike.mechanics().lastHornTick() < 60, "The key makes it beep"); }

    private static SpeedCameras.Camera camera() { return SpeedCameras.all().stream().filter(c -> c.place().equals("Via Caracciolo")).findFirst().orElseThrow(); }
    public static void camera(ServerPlayer p, int view) {
        var c = camera(); double x = c.at().getX() + .5, y = c.at().getY(), z = c.at().getZ() + .5;
        time(p.level(), 4000);
        if (view == 0) { look(p, x + c.sx() * 5 + c.nx() * 4, y, z + c.sz() * 5 + c.nz() * 4, x, y + 1.3, z); return; }
        if (view == 1) { look(p, x + c.sx() * -47 + c.nx() * 3, y, z + c.sz() * -47 + c.nz() * 3, x + c.sx() * -40, y + 2.2, z + c.sz() * -40); return; }
        ok(SpeedCameras.open(SpeedCameras.all().indexOf(c)), "The camera stands");
        var car = Napuli.CITY_VEHICLE.create(p.level(), EntitySpawnReason.EVENT);
        car.configurePersonal(p.getUUID());
        float yaw = (float) Math.toDegrees(Math.atan2(-c.sx(), c.sz()));
        car.snapTo(x + c.sx() * -62 + c.nx() * 4, y, z + c.sz() * -62 + c.nz() * 4, yaw, 0);
        p.level().addFreshEntity(car);
        p.snapTo(car.getX(), car.getY(), car.getZ(), yaw, 0);
        go(p, car.getX(), car.getY(), car.getZ(), yaw, 4);
        ok(p.startRiding(car), "The owner drives");
    }
    public static volatile double shown;
    private static boolean fine;
    public static void watchFine(ServerPlayer p) { if (p.getVehicle() != null) p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(45, 6, 45), m -> VehicleMechanics.supported(m) && m != p.getVehicle()).forEach(Entity::discard);
       if (!fine && !p.getAttachedOrElse(SpeedCameras.FINES, List.of()).isEmpty()) { fine = true; flashed = true; } }
    public static void fined(ServerPlayer p) { var f = p.getAttachedOrElse(SpeedCameras.FINES, List.of()); ok(f.size() == 1 && Math.abs(f.getFirst().speed() - shown) <= 3, "The fine tells the speed of the dashboard, " + shown + ": " + f); }
    public static void phone(ServerPlayer p) { p.stopRiding(); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Phones.ITEMS.values().iterator().next())); p.setXRot(-60); go(p, p.getX(), p.getY() + 1, p.getZ() + 4, 0, -60); }

    private static ShopHours.Front shop;
    public static void tobacconist(ServerPlayer p) {
        time(p.level(), 5000);
        for (int r = 0; r < 40 && shop == null; r++) for (int cx = -30 - r; cx <= -30 + r; cx++) for (int cz = -30 - r; cz <= -30 + r; cz++) for (var i : RealMap.get().shops(cx, cz)) if (i.kind().equals("tabacchi") && shop == null) shop = ShopHours.front(i);
        look(p, shop.street().getX() + .5, shop.street().getY(), shop.street().getZ() + .5, shop.door().getX(), shop.door().getY() + 1.6, shop.door().getZ());
    }
    public static void inside(ServerPlayer p) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ok(SalesRooms.enter(p, shop), "Inside " + shop.name());
        var o = SalesRooms.origin(shop.street());
        p.teleportTo(p.level(), o.getX() + 7.5, o.getY(), o.getZ() + 8.4, Set.of(), 0, 4, true);
        p.setAttached(Lotto.DREAM, 48);
    }
    /** eyes on the counter again, whatever the real mouse did meanwhile */
    public static void counter(ServerPlayer p) {
        var o = SalesRooms.origin(shop.street());
        ok(ShopKeepers.of(shop.street()) != null, "Somebody behind the counter");
        p.teleportTo(p.level(), o.getX() + 7.5, o.getY(), o.getZ() + 8.4, Set.of(), 0, 32, true);
    }
    private static final List<Integer> CHOSEN = List.of(5, 48, 77);
    /** the wheels are told beforehand: the ticket must win an ambo */
    public static void fix(ServerPlayer p) { ok(Lotto.tickets(p.level(), p.getUUID()).getFirst().numbers().equals(CHOSEN), "The ticket is on the books"); }
    public static void evening(ServerPlayer p) {
        var numbers = new ArrayList<>(Lotto.draw(0, p.getRandom()).numbers());
        for (int i = 0; i < 5; i++) numbers.set(25 + i, List.of(48, 12, 77, 90, 33).get(i));
        long day = Lotto.tickets(p.level(), p.getUUID()).getFirst().day();
        var d = new Lotto.Draw(day, numbers);
        p.level().getServer().overworld().setAttached(Lotto.DRAWS, List.of(Lotto.draw(day - 1, p.getRandom()), d));
        Lotto.pay(p.level().getServer().getLevel(RealNaples.LEVEL), d);
    }
    /** every kind of shop has somebody at the counter */
    public static void everyShop(ServerPlayer p) {
        var city = p.level().getServer().getLevel(RealNaples.LEVEL); time(city, 5000);
        var kinds = new TreeMap<String, ShopHours.Front>();
        for (int cx = -120; cx < 120; cx++) for (int cz = -120; cz < 120; cz++) for (var i : RealMap.get().shops(cx, cz)) kinds.putIfAbsent(i.kind(), ShopHours.front(i));
        var seen = new ArrayList<String>();
        for (var e : kinds.entrySet()) {
            var f = e.getValue();
            if (CafeService.dining(f)) continue;
            go(p, f.street().getX() + .5, f.street().getY(), f.street().getZ() + .5, 0, 0);
            if (!SalesRooms.enter(p, f)) { seen.add(e.getKey() + ": closed"); continue; }
            var n = ShopKeepers.of(f.street());
            ok(n != null, e.getKey() + ": " + (n == null ? "nobody" : n.getName().getString() + " at " + n.blockPosition().subtract(SalesRooms.origin(f.street()))));
            seen.add(e.getKey());
        }
        ok(seen.size() > 5, "Shops with staff: " + seen);
    }
    public static void hold(ServerPlayer p) {
        var inv = p.getInventory(); cash = NapoliStreet.cash(p);
        for (int i = 0; i < 36; i++) if (inv.getItem(i).getItem() instanceof ScratchCard) { var s = inv.getItem(i); inv.setItem(i, ItemStack.EMPTY); p.setItemInHand(InteractionHand.MAIN_HAND, s); return; }
        throw new AssertionError("No scratch card in the pocket");
    }
    public static void scratched(ServerPlayer p) { ok(p.getMainHandItem().isEmpty(), "The card is used up, wallet " + cash + " -> " + NapoliStreet.cash(p)); }

    public static void shore(ServerPlayer p) {
        var c = camera(); var map = RealMap.get();
        time(p.level().getServer().getLevel(RealNaples.LEVEL), 12200);
        for (int z = c.at().getZ(); z < c.at().getZ() + 200; z++) if (map.surface(c.at().getX(), z) == RealMap.SEA) {
            int x = c.at().getX(); var at = DailyLife.ground(x, z - 2);
            go(p, x + .5, at.getY() + 1, z - 1.5, 0, 12); break;
        }
        var rod = new ItemStack(Items.FISHING_ROD);
        p.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Napuli.LOGGER.info("[REALTEST] fishing at {}", p.position());
    }
    public static void watchHook(ServerPlayer p) {
        if (p.fishing == null) return;
        try {
            var f = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredField("nibble"); f.setAccessible(true);
            var w = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredField("timeUntilLured"); w.setAccessible(true);
            if (w.getInt(p.fishing) > 40) w.setInt(p.fishing, 40);
            if (f.getInt(p.fishing) > 0) bites = true;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    public static void catchOf(ServerPlayer p) {
        var found = new ArrayList<String>();
        for (int i = 0; i < 36; i++) { var s = p.getInventory().getItem(i); if (!s.isEmpty() && !s.is(Items.FISHING_ROD)) found.add(s.toString()); }
        Napuli.LOGGER.info("[REALTEST] caught {}", found);
    }
    public static void basket(ServerPlayer p) {
        p.getInventory().clearContent(); int slot = 9;
        for (var f : GulfFishing.Fish.values()) p.getInventory().setItem(slot++, GulfFishing.stack(f, (f.light + f.heavy) / 2));
        p.getInventory().setItem(slot++, new ItemStack(Fuel.CAN_ITEM, 2));
        for (var s : ScratchCard.Series.values()) p.getInventory().setItem(slot++, ScratchCard.print(s, p.getRandom()));
        for (var f : List.of(GulfFishing.Fish.SPIGOLA, GulfFishing.Fish.TRIGLIA, GulfFishing.Fish.POLPO)) GulfFishing.land(p, f, f.heavy / 2);
    }
    private DailyLifeStage() {}
}
