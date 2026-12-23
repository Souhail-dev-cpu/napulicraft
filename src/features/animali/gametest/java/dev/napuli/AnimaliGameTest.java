package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

/** The strays of the streets, the trust that food buys, and what a pet asks in return. */
public final class AnimaliGameTest {
    @GameTest public void everyStreetHasItsOwn(GameTestHelper h) {
        int dogs = 0, cats = 0, cells = 0; for (int x = -16; x < 12; x++) for (int z = -24; z < 5; z++) { cells++; for (var s : Animali.cell(x, z)) { if (s.dog()) dogs++; else cats++; h.assertTrue(RealMap.get().buildingId(s.at().getX(), s.at().getZ()) == 0, "outdoors " + s); } }
        Napuli.LOGGER.info("[ANIMALI] {} cells: {} dogs, {} cats", cells, dogs, cats); h.assertTrue(dogs > cells / 8 && cats > cells / 5, "enough of them " + dogs + " " + cats); h.assertTrue(Animali.cell(-3, -9).equals(Animali.cell(-3, -9)), "always the same"); h.succeed();
    }
    @GameTest public void foodThenTrustThenHome(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Amico"); p.setGameMode(GameType.SURVIVAL); var at = h.absolutePos(new BlockPos(2, 2, 2)); p.snapTo(at.getX(), at.getY(), at.getZ()); int before = Animali.pets(p).size();
        var a = Animali.spawn(p.level(), new Animali.Stray("999_" + at.getX() + "_d", true, 2, "Pezza", at)); h.assertTrue(a != null && Animali.stray(a) && !a.shouldBeSaved(), "a stray");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 9)); Animali.touch(a, p, InteractionHand.MAIN_HAND); h.assertTrue(Animali.trust(p, "999_" + at.getX() + "_d") == 1 && p.getMainHandItem().getCount() == 8, "one meal, one step"); Animali.touch(a, p, InteractionHand.MAIN_HAND); h.assertTrue(p.getMainHandItem().getCount() == 8, "not twice in a row");
        h.assertTrue(Animali.adopt(p, "999_" + at.getX() + "_d") == null, "not yet his"); var x = Animali.own(p, a, true, 2, "Pezza"); h.assertTrue(a.isTame() && a.isOwnedBy(p) && !Animali.stray(a) && a.shouldBeSaved() && Animali.pets(p).size() == before + 1, "at home");
        h.assertTrue(x.hunger(Animali.now(p.level())) == 0 && x.hunger(Animali.now(p.level()) + 60000) == 2.5, "hungry after a while"); h.assertTrue(!a.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 9), "nobody hurts him");
        var chipped = x.cared(true, 3, false).moved("elsewhere", BlockPos.ZERO); Animali.put(p, chipped); a.discard(); var back = Animali.whistle(p, chipped); h.assertTrue(back != null && back.distanceTo(p) < 1 && Animali.pet(p, x.id()).life() == 1, "brought back with the chip"); back.discard(); var lost = Animali.pet(p, x.id()).cared(false, 3, false).moved("elsewhere", BlockPos.ZERO); h.assertTrue(Animali.whistle(p, lost) == null, "without it he is far"); h.succeed();
    }
}
