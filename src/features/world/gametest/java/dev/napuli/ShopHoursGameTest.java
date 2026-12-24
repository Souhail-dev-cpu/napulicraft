package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

public final class ShopHoursGameTest {
    @GameTest public void lowShopsKeepTheirCeilingAndWorkingShutters(GameTestHelper h) {
        var city = h.getLevel();
        var map = RealMap.get();
        // A low first floor, a shop one step below the street, and a single-storey shop.
        for (int[] p : new int[][]{{-659, -25, 0}, {-243, -1237, 1}, {-210, -1248, 0}}) {
            var item = map.shops(p[0] >> 4, p[1] >> 4).stream()
                    .filter(s -> s.x() == p[0] && s.z() == p[1]).findFirst().orElseThrow();
            var f = ShopHours.front(item);
            RealCityFixture.draw(city, f.door(), 3);
            h.assertTrue(f.street().getY() - f.door().getY() == p[2], "Threshold at " + f.name());
            h.assertTrue(CityAccessibility.walkable(city, f.inside()) && CityAccessibility.walkable(city, f.door()),
                    "Two blocks of headroom at " + f.name());
            h.assertTrue(!city.getBlockState(f.inside().above(2)).isAir(), "Ceiling retained at " + f.name());
            for (boolean open : new boolean[]{false, true}) for (int i = 0; i < 3; i++)
                h.assertTrue(ShopHours.step(city, f, open), "Shutter row " + i + " at " + f.name());
        }
        h.succeed();
    }

    @GameTest public void mappedKebabCounters(GameTestHelper h) {
        for(var pos:new int[][]{{19,-888},{-1441,-1179},{-4430,1053},{384,-1292},{149,-1527},{1901,-1939},{1692,-1904},{1608,-1891}}){
            var item=RealMap.get().shops(pos[0]>>4,pos[1]>>4).stream()
                    .filter(s->s.x()==pos[0] && s.z()==pos[1]).findFirst().orElseThrow();
            var front=ShopHours.front(item);
            h.assertTrue(front.uniform()==NapoliResident.Staff.KEBAB && CafeService.dining(front),front.name());
            h.assertTrue(CafeService.cover(front)==2,"Kebab cover at "+front.name());
            h.assertTrue(front.open(6000) && !front.open(18000),"Lunch through midnight");
        }
        var uniforms=new java.util.HashSet<NapoliResident.Staff>();
        for(String kind:new String[]{"bar","ristorante","friggitoria","pizzeria"}){
            var front=new ShopHours.Front(BlockPos.ZERO,Direction.NORTH,kind,"Da Gino");
            h.assertTrue(CafeService.cover(front)==(kind.equals("pizzeria")?2:0),"Cover for "+kind);
            h.assertTrue(CafeService.dining(front) && uniforms.add(front.uniform()),"Distinct service "+kind);
        }
        h.assertTrue(NapoliKitchen.food(new net.minecraft.world.item.ItemStack(NapoliKitchen.item("kebab")))!=null,"Edible kebab");
        h.succeed();
    }

    @GameTest public void openingHoursFollowTheCityClock(GameTestHelper h) {
        h.assertTrue(!ShopHours.isOpen("bottega",1999) && ShopHours.isOpen("bottega",2000), "Opens at eight");
        h.assertTrue(ShopHours.isOpen("bottega",13999) && !ShopHours.isOpen("bottega",14000), "Closes at twenty");
        h.assertTrue(ShopHours.isOpen("bar",16999) && !ShopHours.isOpen("bar",17000), "Bar closes at 23");
        h.assertTrue(ShopHours.isOpen("pizzeria",17999) && !ShopHours.isOpen("pizzeria",18000), "Midnight");
        h.assertTrue(!ShopHours.isOpen("pizzeria",24000) && ShopHours.isOpen("pizzeria",29000), "Tomorrow");
        h.succeed();
    }

    @GameTest public void shutterMovesInThreeStagesAndRespectsChanges(GameTestHelper h) {
        var city=h.getLevel();
        var door=h.absolutePos(new BlockPos(2,1,2));
        for (var dir:Direction.Plane.HORIZONTAL) {
            var f=new ShopHours.Front(door.relative(dir),dir,"bar","Test");
            for (int i=0;i<3;i++) city.setBlock(door.above(i),RealFacadeBlock.WAY,2);
            for (int i=2;i>=0;i--) {
                h.assertTrue(ShopHours.step(city,f,false),"One stage down");
                var at=door.above(i);
                h.assertTrue(!city.getBlockState(at).getCollisionShape(city,at).isEmpty(),"Solid panel");
            }
            h.assertTrue(!ShopHours.step(city,f,false),"Already closed");
            for (int i=0;i<3;i++) {
                h.assertTrue(ShopHours.step(city,f,true),"One stage up");
                var at=door.above(i);
                h.assertTrue(city.getBlockState(at).getCollisionShape(city,at).isEmpty(),"Open passage");
            }
            city.setBlock(door.above(),Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(!ShopHours.step(city,f,false) && city.getBlockState(door.above()).is(Blocks.STONE),"Custom wall retained");
        }
        h.succeed();
    }

    @GameTest public void customerUnderTheShutterPreventsClosing(GameTestHelper h) {
        var city=h.getLevel();
        var door=h.absolutePos(new BlockPos(2,1,2));
        var f=new ShopHours.Front(door.north(),Direction.NORTH,"bar","Test");
        var customer=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,door,0);
        h.assertTrue(ShopHours.occupied(city,f),"Wait until the doorway clears");
        customer.discard();
        h.succeed();
    }
}
