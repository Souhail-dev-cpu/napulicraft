package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

/** How a shock fades with the distance, how often it is a strong one, and where one is safe. */
public final class BradisismoGameTest {
    @GameTest public void strength(GameTestHelper h) {
        double near = Bradisismo.felt(4.4, 800, 2500), centre = Bradisismo.felt(4.4, 8600, 2500), small = Bradisismo.felt(1.8, 8600, 2500); h.assertTrue(near > 6 && near < 7.5 && centre > 4 && centre < 5.4 && small < Bradisismo.FELT, near + " " + centre + " " + small);
        var dice = RandomSource.create(5); int n = 20000, felt = 0, strong = 0, most = 0; for (int i = 0; i < n; i++) { int t = Bradisismo.tenths(dice); most = Math.max(most, t); if (Bradisismo.felt(t / 10., 8600, 2500) >= Bradisismo.FELT) felt++; if (t >= 40) strong++; }
        h.assertTrue(most <= 46 && felt > n / 12 && felt < n / 3 && strong > n / 200 && strong < n / 20, "felt " + felt + " strong " + strong + " most " + most); h.succeed();
    }
    @GameTest public void shelter(GameTestHelper h) {
        var l = h.getLevel(); var open = h.absolutePos(new BlockPos(4, 1, 4)); for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 13; y++) l.setBlockAndUpdate(open.offset(x, y, z), Blocks.AIR.defaultBlockState());
        h.assertTrue(!Bradisismo.indoors(l, open) && Bradisismo.shelter(l, open, false), "in the open"); for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) l.setBlockAndUpdate(open.offset(x, 3, z), Blocks.STONE.defaultBlockState()); h.assertTrue(Bradisismo.indoors(l, open) && !Bradisismo.shelter(l, open, false), "in the middle of a room");
        for (int y = 0; y < 2; y++) for (int s = -1; s <= 1; s += 2) l.setBlockAndUpdate(open.offset(s, y, 0), Blocks.STONE.defaultBlockState()); h.assertTrue(Bradisismo.shelter(l, open, false), "between the jambs"); for (int y = 0; y < 2; y++) for (int s = -1; s <= 1; s += 2) l.setBlockAndUpdate(open.offset(s, y, 0), Blocks.AIR.defaultBlockState());
        l.setBlockAndUpdate(open.above(), Blocks.OAK_SLAB.defaultBlockState()); h.assertTrue(Bradisismo.shelter(l, open, true) && !Bradisismo.shelter(l, open, false), "under the table"); h.succeed();
    }
    @GameTest public void street(GameTestHelper h) {
        for (int[] at : new int[][] {{0, 0}, {-384, -434}, {-5200, 900}, {698, -1428}}) { var s = Bradisismo.People.spot(at[0], at[1]); h.assertTrue(s != null && RealMap.get().buildingId(s.getX(), s.getZ()) == 0, "nobody can get down at " + at[0]); } h.assertTrue(Bradisismo.area(0, 0).id().equals("plebiscito") || Bradisismo.area(0, 0).id().equals("municipio"), "area " + Bradisismo.area(0, 0).id()); h.succeed();
    }
}
