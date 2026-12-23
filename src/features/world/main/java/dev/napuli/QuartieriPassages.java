package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LadderBlock;

/** Ground-floor androni between adjoining buildings. Heights are relative to sea level. */
final class QuartieriPassages {
    private QuartieriPassages() {}

    static void build(RealNaplesGenerator.Canvas c) {
        if (c.x1 > -32 || c.x1 < -320 || c.z1 > -340 || c.z1 < -528) return;
        // From the public landing towards each stair, never through its supporting wall.
        passage(c,-188,-448,35,"EE");
        passage(c,-294,-493,50,"sSS");
        passage(c,-199,-449,35,"SSSSsSSSSEE");
        passage(c,-194,-411,37,"NNNNNNNNW");
        passage(c,-45,-366,23,"SSS-SS");
        passage(c,-218,-423,41,"SSSSW");
        passage(c,-135,-417,31,"SSS");
        passage(c,-279,-483,47,"ssSSS");
        passage(c,-243,-424,48,"ESSSSWW");
        passage(c,-169,-503,34,"E<EE");
        passage(c,-215,-448,41,"E<<");
        passage(c,-243,-408,46,"Nn");
    }

    private static void passage(RealNaplesGenerator.Canvas c, int x, int z, int elevation, String route) {
        int y = RealNaplesGenerator.SEA + elevation;
        int previous = y;
        for (char step : route.toCharArray()) {
            switch (step) {
                case 'E' -> x++;
                case 'W' -> x--;
                case 'N' -> z--;
                case 'S' -> z++;
                case 's' -> {z++; y++;}
                case 'n' -> {z--; y++;}
                case '<' -> {x++; y--;}
                case '-' -> {z++; y--;}
                default -> throw new IllegalArgumentException(route);
            }
            if (c.has(x,z)) {
                var feet = new BlockPos(x,y+1,z);
                boolean reserved = RealPlaces.near(feet).stream().anyMatch(unit -> unit.contains(feet));
                if (!reserved && !(c.get(x,y+1,z).getBlock() instanceof LadderBlock)) {
                    c.set(x,y,z,RealGround.MARMO);
                    int high = Math.max(y,previous) + 2;
                    if (y>=previous) high++;
                    for (int h=y+1;h<=high;h++) {
                        var old=c.get(x,h,z);
                        if (!old.hasBlockEntity() && !(old.getBlock() instanceof LadderBlock))
                            c.set(x,h,z,old.getBlock()==RealFacadeBlock.WALL.getBlock() ? RealFacadeBlock.WAY : RealInteriors.AIR);
                    }
                }
            }
            previous=y;
        }
    }
}
