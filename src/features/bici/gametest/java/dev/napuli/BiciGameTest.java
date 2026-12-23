package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;

/** The racks stand on the street, the meter counts right, the pass opens everything. */
public final class BiciGameTest {
    @GameTest public void racksAndFares(GameTestHelper h) {
        h.assertTrue(Biciclette.RACKS.size() > 100, "racks " + Biciclette.RACKS.size()); for (var r : Biciclette.RACKS) h.assertTrue(RealMap.get().buildingId(r.x(), r.z()) == 0, "outdoors " + r);
        h.assertTrue(Biciclette.fare(3599, false) == 0 && Biciclette.fare(3600, false) == 1 && Biciclette.fare(24000, true) == 10, "fares"); h.succeed();
    }
    @GameTest public void unlockRideAndClose(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Ciclista"); p.setGameMode(GameType.SURVIVAL); var at = h.absolutePos(new BlockPos(2, 2, 2)); p.snapTo(at.getX(), at.getY(), at.getZ()); var level = p.level();
        var b = Napuli.BICI.create(level, EntitySpawnReason.EVENT); b.kind(0); b.snapTo(at.getX(), at.getY(), at.getZ(), 0, 0); level.addFreshEntity(b); NapoliStreet.credit(p, -NapoliStreet.cash(p), "prova", "Prova"); Biciclette.touch(p, b); h.assertTrue(!Biciclette.riding(p), "no money, no ride");
        NapoliStreet.credit(p, 30, "prova", "Prova"); Biciclette.touch(p, b); h.assertTrue(Biciclette.riding(p) && p.getVehicle() == b && NapoliStreet.cash(p) == 29, "a euro to unlock " + NapoliStreet.cash(p)); Biciclette.finish(p, false); h.assertTrue(!Biciclette.riding(p) && !p.isPassenger() && b.renter == null, "closed"); b.discard(); h.succeed();
    }
}
