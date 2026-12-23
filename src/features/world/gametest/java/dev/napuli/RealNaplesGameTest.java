package dev.napuli;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** The 1:1 map: its data and arrival points. The test server has no extra dimensions, so RealNaplesClientTest measures the built dome. */
public final class RealNaplesGameTest {
    @GameTest public void realMapIsComplete(GameTestHelper h) {
        var map = RealMap.get();
        h.assertTrue(map.width == 15 * 1024 && map.depth == 13 * 1024, "One column for each metre of the mapped area");
        h.assertTrue(map.buildingCount() > 60000, "Every building outline is present");
        var kinds = new HashSet<String>();
        for (int cx = -64; cx < 64; cx++)
            for (int cz = -64; cz < 64; cz++)
                for (var item : map.items(cx, cz)) kinds.add(item.kind());
        h.assertTrue(kinds.size() >= 8, "Signs, stops and street furniture are placed: " + kinds);
        h.succeed();
    }

    /** shops stand on a façade with their real name, and the best known ones are where they are in the city */
    @GameTest public void realShopsOpenOnTheStreet(GameTestHelper h) {
        var map = RealMap.get();
        var names = new HashSet<String>();
        int shops = 0;
        for (int cx = -64; cx < 64; cx++) for (int cz = -64; cz < 0; cz++) for (var shop : map.shops(cx, cz)) {
            shops++;
            names.add(shop.text());
            var d = RealNaplesGenerator.dir(shop.facing());
            h.assertTrue(map.buildingId(shop.x(), shop.z()) == 0 && map.buildingId(shop.x() - d.getStepX(), shop.z() - d.getStepZ()) != 0, "A street in front and a building behind: " + shop);
            h.assertTrue(!shop.text().isBlank(), "Every shop has a sign");
        }
        h.assertTrue(shops > 600, "The shops of the centre are open: " + shops);
        h.assertTrue(names.contains("Gran Caffè Gambrinus") && names.contains("Brandi") && names.contains("Pintauro"), "The historic places are there");
        h.succeed();
    }

    /** a whole block of the Quartieri Spagnoli: walls, rooms, furniture, stairs and the way up to every floor */
    @GameTest public void palazziAreFurnishedAndCanBeClimbed(GameTestHelper h) {
        var map = RealMap.get();
        int ways = 0, tall = 0;
        for (int x = -1000; x < 0; x += 3) for (int z = -1000; z < 0; z += 3) {
            var b = map.building(x, z);
            if (b == null || b.kind() != 0 || b.height() < 9) continue;
            tall++;
            if (b.way() == RealMap.STAIR || b.ladder()) ways++;
        }
        h.assertTrue(ways > tall * .9, "Almost every palazzo has stairs: " + ways + " of " + tall);
        h.succeed();
    }

    /** both castles carry their measured roof: a low courtyard enclosed by walls and towers */
    @GameTest public void castlesFollowTheSurvey(GameTestHelper h) {
        var map = RealMap.get();
        h.assertTrue(Math.abs(map.roof(395, -285) - 15) <= 2, "The courtyard of Castel Nuovo is open: " + map.roof(395, -285));
        h.assertTrue(map.roof(358, -316) >= 43, "The towers rise above it: " + map.roof(358, -316));
        int ovo = 0;
        for (int x = -125; x < 30; x++) for (int z = 805; z < 1005; z++) ovo = Math.max(ovo, map.roof(x, z));
        h.assertTrue(ovo >= 28 && ovo <= 45, "Castel dell'Ovo keeps its measured height: " + ovo);
        h.succeed();
    }

    @GameTest public void neighbourhoodGames(GameTestHelper h) {
        h.assertTrue(SeniorClubs.capture(java.util.List.of(1,2,14),5)==4,"An equal card takes priority over a sum");
        h.assertTrue(SeniorClubs.capture(java.util.List.of(1,12,9),5)==3,"Two and three make five");
        h.assertTrue(SeniorClubs.capture(java.util.List.of(9,8),3)==0,"No capture above rank");
        for (var site:SeniorClubs.SITES) {
            var o=site.at();
            for(var p:net.minecraft.core.BlockPos.betweenClosed(o.offset(-4,0,-5),o.offset(4,0,5))) {
                var map=RealMap.get();
                h.assertTrue(map.buildingId(p.getX(),p.getZ())==0 &&
                        RealNaplesGenerator.SEA+map.ground(p.getX(),p.getZ())+1==o.getY()
                        && (p.getX()>>4)==(o.getX()>>4) && (p.getZ()>>4)==(o.getZ()>>4),
                        "Flat, vacant single-chunk plot for "+site.id());
            }
        }
        h.succeed();
    }

    @GameTest public void golfoNewsroom(GameTestHelper h) {
        var o=HarbourRescue.OFFICES.getFirst();
        var plan=new HarbourRescue(h.getLevel(),o).golfo();
        h.assertTrue(plan.get(o).is(net.minecraft.world.level.block.Blocks.LECTERN),"Reception");
        for(int i=0;i<4;i++){
            var step=o.offset(-3,i,2-i);
            h.assertTrue(plan.get(step).is(RealDecor.get("scala_di_marmo").getBlock()),"Marble staircase");
            for(int j=1;j<=2;j++) h.assertTrue(!plan.containsKey(step.above(j)),"Stair clearance");
        }
        for(int z=-2;z<=2;z++)
            h.assertTrue(!plan.containsKey(o.offset(-1,4,z)) && !plan.containsKey(o.offset(-1,5,z)),"Office aisle");
        for(int x:new int[]{0,2}) for(int z:new int[]{-2,2})
            h.assertTrue(plan.get(o.offset(x,5,z)).is(RealInteriors.own("computer_scrivania",net.minecraft.core.Direction.NORTH).getBlock()),"Workstation");
        h.succeed();
    }

    @GameTest public void newsroomAndRescueStaff(GameTestHelper h) {
        var o=h.absolutePos(new net.minecraft.core.BlockPos(2,1,2));
        for(var job:NapoliResident.Staff.values()){
            boolean news=job==NapoliResident.Staff.LINA || job==NapoliResident.Staff.GINO;
            var role=news?NapoliResident.Role.EMPLOYMENT_CLERK:NapoliResident.Role.SHIFT_WORKER;
            var npc=NapoliResident.create(h.getLevel(),role,o,0);
            h.assertTrue(npc.staff()==NapoliResident.Staff.NONE,"Default worker has no special outfit");
            npc.staff(job);
            h.assertTrue(npc.staff()==job && npc.role()==role,"Outfit must preserve underlying job");
            if(job!=NapoliResident.Staff.NONE) h.assertTrue(!npc.isPushable(),"Stay at desk or hose");
        }
        h.succeed();
    }

    @GameTest public void vicoloUpgrade(GameTestHelper h) {
        var world=h.getLevel();
        var o=h.absolutePos(new net.minecraft.core.BlockPos(2,42,2));
        var scene=new HarbourRescue(world,o);
        var saved=java.util.List.of(o);
        var sign=o.offset(0,3,4);
        var air=net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        try {
            scene.kiosk(1).forEach(world::setBlockAndUpdate);
            world.setBlockAndUpdate(sign,StreetFurniture.state("insegna_negozio",2));
            ((StreetFurniture.Name)world.getBlockEntity(sign)).with("Redazione Il Vicolo").setChanged();
            var ceiling=o.above(6);
            world.setBlockAndUpdate(ceiling,net.minecraft.world.level.block.Blocks.BRICKS.defaultBlockState());
            scene.office(1,saved);
            h.assertTrue(!world.isEmptyBlock(ceiling) && !world.isEmptyBlock(sign),"Protect existing edits");
            world.setBlockAndUpdate(ceiling,air);
            scene.office(1,saved);
            h.assertTrue(world.isEmptyBlock(sign) && !world.isEmptyBlock(o.above(7)),"Upgrade original kiosk");
            for(int i=0;i<4;i++){
                var step=o.offset(3,i,2-i);
                h.assertTrue(world.getBlockState(step).is(RealDecor.get("scala_di_marmo").getBlock()),"Stairs");
                h.assertTrue(world.isEmptyBlock(step.above()) && world.isEmptyBlock(step.above(2)),"Stair clearance");
            }
            for(int x=-3;x<=1;x++)
                h.assertTrue(world.isEmptyBlock(o.offset(x,4,0)) && world.isEmptyBlock(o.offset(x,5,0)),"Copy desk aisle");
        } finally {
            world.setBlockAndUpdate(sign,air);
            for(var p:net.minecraft.core.BlockPos.betweenClosed(o.offset(-4,-1,-3),o.offset(4,8,3)))
                world.setBlockAndUpdate(p,air);
        }
        h.succeed();
    }

    @GameTest public void pressAndHarbour(GameTestHelper h) {
        var map=RealMap.get();
        for (var o:HarbourRescue.OFFICES)
            for(var p:net.minecraft.core.BlockPos.betweenClosed(o.offset(-4,0,-3),o.offset(4,0,3)))
                h.assertTrue(map.buildingId(p.getX(),p.getZ())==0 &&
                        RealNaplesGenerator.SEA+map.ground(p.getX(),p.getZ())+1==o.getY(),"Level newsroom plot");
        for (var berth:HarbourRescue.BERTHS)
            h.assertTrue(map.surface(berth.getX(),berth.getZ())==RealMap.SEA,"Mooring in the sea");
        // the two ships are 70 and 80 metres long: no part of the hull may cut into a quay
        for (int[] hull:new int[][]{{HarbourRescue.FERRY.getX(),HarbourRescue.FERRY.getZ(),7,35},{HarbourRescue.CARGO.getX(),HarbourRescue.CARGO.getZ(),7,40}})
            for (int x=-hull[2];x<=hull[2];x++) for (int z=-hull[3];z<=hull[3];z++)
                h.assertTrue(map.surface(hull[0]+x,hull[1]+z)==RealMap.SEA,"Hull in the water at "+(hull[0]+x)+" "+(hull[1]+z));
        var edition=CityPress.edition(h.getLevel(),0);
        h.assertTrue(!edition.stories().isEmpty() && !edition.forecast().isBlank(),"Daily news even without incidents");
        h.succeed();
    }

    @GameTest public void arrivalsStandOnOpenGround(GameTestHelper h) {
        var map = RealMap.get();
        for (var stop : RealNaples.STOPS.entrySet()) {
            var at = RealNaples.arrival(stop.getValue());
            h.assertTrue(at.getY() == RealNaplesGenerator.SEA + map.ground(at.getX(),at.getZ()) + 1,
                    "Stand directly on the pavement at " + stop.getKey());
            h.assertTrue(map.inside(at.getX(), at.getZ()) && map.buildingId(at.getX(), at.getZ()) == 0
                    && map.surface(at.getX(), at.getZ()) != RealMap.SEA, "Street or square at " + stop.getKey());
        }
        h.succeed();
    }
}
