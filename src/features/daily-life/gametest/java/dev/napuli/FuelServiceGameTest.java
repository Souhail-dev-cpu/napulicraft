package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Petrol served by an attendant and by a player on shift, every step in its order. */
public final class FuelServiceGameTest {
    private static PetrolStations.Station station(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 70, 3)); var city = h.getLevel();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) city.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) { city.setBlock(at.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2); for (int y = 0; y < 4; y++) city.setBlock(at.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2); }
        return new PetrolStations.Station(0, at, Direction.NORTH, 9);
    }
    private static Mob vehicle(GameTestHelper h, PetrolStations.Station s, boolean car, ServerPlayer owner) {
        Mob v = car ? Napuli.CITY_VEHICLE.create(h.getLevel(), EntitySpawnReason.EVENT) : Napuli.MOTORINO.create(h.getLevel(), EntitySpawnReason.EVENT);
        if (v instanceof CityVehicle c) c.configurePersonal(owner.getUUID()); else v.setAttached(ScooterGarage.OWNER, owner.getUUID());
        v.setNoAi(true); v.snapTo(s.at().getX() + .5, s.at().getY(), s.at().getZ() - .3, 90, 0);
        h.getLevel().addFreshEntity(v); VehicleMechanics.of(v).fuel(.1f);
        return v;
    }
    private static NapoliResident keeper(GameTestHelper h, PetrolStations.Station s) {
        var npc = NapoliResident.create(h.getLevel(), NapoliResident.Role.PASSERBY, s.cell(3, 2), 0); npc.setNoAi(true); h.getLevel().addFreshEntity(npc); return npc;
    }
    private static ServerPlayer player(GameTestHelper h, PetrolStations.Station s, String name, int cash) {
        var p = PhoneServicesGameTest.player(h, name); p.setGameMode(GameType.SURVIVAL); p.setPos(Vec3.atBottomCenterOf(s.cell(-3, -2)));
        NapoliStreet.credit(p, cash - NapoliStreet.cash(p)); return p;
    }
    private static int things(GameTestHelper h, PetrolStations.Station s) { return h.getLevel().getEntitiesOfClass(Display.ItemDisplay.class, new AABB(s.at()).inflate(9)).size(); }

    @GameTest public void theAttendantFillsCarsAndScooters(GameTestHelper h) {
        var s = station(h);
        for (int k = 0; k < 4; k++) {
            boolean car = k % 2 == 0; int euro = k < 2 ? 0 : 5;
            var p = player(h, s, "Cliente" + k, 200); var v = vehicle(h, s, car, p); var npc = keeper(h, s);
            var f = new FuelService(h.getLevel(), s, v, npc, p, null, euro, .9 * Fuel.tank(v)); var walk = new PumpWalker(npc, s);
            int t = 0; boolean cap = false, hose = false, inside = false; var box = PumpWalker.Box.of(v, -.1);
            while (t < 1600) {
                t++; f.work(walk); boolean on = f.tick();
                cap |= f.open; hose |= f.gun == FuelService.IN_HAND; inside |= f.gun == FuelService.IN_TANK;
                h.assertTrue(!box.crossed(npc.position(), npc.position().add(.01, 0, 0)), "Nobody walks through the car");
                if (!on) break;
            }
            f.close();
            int paid = 200 - NapoliStreet.cash(p);
            Napuli.LOGGER.info("[SPORT] served {} {} €: {} ticks, {} l, {} € paid, tank {}", car ? "car" : "scooter", euro, t, String.format("%.2f", f.litres), paid, VehicleMechanics.of(v).fuel());
            h.assertTrue(cap && hose && inside && t < 1500, "Cap, gun and filler each have their turn, in " + t + " ticks");
            h.assertTrue(paid == PetrolStations.cost(f.litres, s.milli() + FuelService.EXTRA) && (euro == 0 || paid == euro), "The price is that of the served pump: " + paid);
            h.assertTrue(euro > 0 || VehicleMechanics.of(v).fuel() > .99f, "Full is full: " + VehicleMechanics.of(v).fuel());
            h.assertTrue(things(h, s) == 0, "Hose, gun and cap are put away");
            p.discard(); v.discard(); npc.discard();
        }
        h.succeed();
    }
    @GameTest public void aPlayerOnShiftDoesEveryStepAndIsPaidForPrecision(GameTestHelper h) {
        var s = station(h);
        for (int late = 0; late < 2; late++) {
            var p = player(h, s, "Benzinaio" + late, 10); var v = vehicle(h, s, true, p);
            var driver = keeper(h, s);
            var f = new FuelService(h.getLevel(), s, v, p, null, driver, 20, 18);
            h.assertTrue(!f.take().isEmpty() && f.gun == FuelService.AT_PUMP, "The cap comes first");
            f.next(); run(f, 30); h.assertTrue(f.open, "The cap is off");
            h.assertTrue(!f.next().isEmpty(), "Without the gun nothing goes in");
            f.take(); run(f, 20); h.assertTrue(f.gun == FuelService.IN_HAND, "The gun is in the hand");
            f.next(); run(f, 16); h.assertTrue(f.flowing, "Petrol runs");
            for (int t = 0; t < 400 && f.price() < 20 + late * 4; t++) f.tick();
            f.next(); run(f, 20); h.assertTrue(!f.flowing && f.gun == FuelService.IN_HAND, "A click stops it");
            h.assertTrue(!f.next().isEmpty() && f.gun == FuelService.IN_HAND, "First the gun goes back");
            f.take(); run(f, 20); h.assertTrue(f.gun == FuelService.AT_PUMP, "The gun hangs again");
            f.wipe(); run(f, 50);
            f.next(); run(f, 60); f.close();
            int got = NapoliStreet.cash(p) - 10;
            h.assertTrue(f.finished && (late == 0 ? got == PumpJob.PAY + 3 : got < PumpJob.PAY), "Paid " + got + " for " + f.price());
            h.assertTrue(things(h, s) == 0, "Everything is put away");
            p.discard(); v.discard(); driver.discard();
        }
        h.succeed();
    }
    private static void run(FuelService f, int ticks) { for (int t = 0; t < ticks; t++) if (!f.tick()) return; }
    @GameTest public void drivingOffWithTheGunInEndsTheService(GameTestHelper h) {
        var s = station(h); var p = player(h, s, "Fuggitivo", 100); var v = vehicle(h, s, false, p); var npc = keeper(h, s);
        var f = new FuelService(h.getLevel(), s, v, npc, p, null, 0, 5); var walk = new PumpWalker(npc, s);
        for (int t = 0; t < 900 && f.litres < 1; t++) { f.work(walk); f.tick(); }
        h.assertTrue(f.flowing && f.litres >= 1, "It was running");
        v.setPos(v.getX() + 3, v.getY(), v.getZ());
        h.assertTrue(!f.tick() && things(h, s) == 0 && NapoliStreet.cash(p) < 100, "What went in is paid, and the gun is back");
        p.discard(); v.discard(); npc.discard(); h.succeed();
    }
}
