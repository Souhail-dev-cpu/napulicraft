package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Replace generated finishes only. Keep the two staff passages, seating and door coordinates stable. */
record ShopInteriors(ServerLevel level, BlockPos origin, NapoliResident.Staff role) {
    private static final Direction FRONT=Direction.NORTH;

    static void fit(ServerLevel level,BlockPos origin,ShopHours.Front shop) {
        var marker=origin.offset(6,-2,7);
        if (level.getBlockState(marker).is(Blocks.SMOOTH_QUARTZ)) return;
        var room=new ShopInteriors(level,origin,shop.uniform());
        room.finish(shop.kind());
        level.setBlock(marker,Blocks.SMOOTH_QUARTZ.defaultBlockState(),2);
    }

    private void replace(int x,int y,int z,BlockState next,BlockState... original) {
        var p=origin.offset(x,y,z);
        var state=level.getBlockState(p);
        for (var allowed:original) if (state==allowed) {
            if (next!=state) level.setBlock(p,next,2);
            return;
        }
    }

    private void finish(String kind) {
        var floor=switch(role) {
            case KEBAB -> RealGround.GRES;
            case PIZZAIOLO -> RealGround.COTTO;
            case CUOCO -> RealGround.PARQUET_DARK;
            case FRIGGITORE -> RealGround.CEMENTINE;
            default -> switch(kind) {
                case "farmacia","elettronica" -> RealGround.MARMO;
                case "fiori","bottega" -> RealGround.COTTO;
                case "alimentari","barbiere" -> RealGround.GRANIGLIA;
                case "abbigliamento" -> RealGround.PARQUET_DARK;
                default -> null;
            };
        };
        if (floor==null) return;
        for(int x=1;x<=13;x++) for(int z=1;z<=13;z++)
            replace(x,-1,z,floor,RealGround.SCACCHI,RealGround.PARQUET);
        if (role==NapoliResident.Staff.NONE) return;
        boolean fast=role==NapoliResident.Staff.KEBAB || role==NapoliResident.Staff.FRIGGITORE;
        var accent=RealNaplesGenerator.s(switch(role) {
            case CUOCO -> "green_terracotta";
            case FRIGGITORE -> "blue_terracotta";
            default -> "red_terracotta";
        });
        for(int x:new int[]{0,14}) for(int z=1;z<=13;z++) {
            for(int y=0;y<4;y++) {
                var surface=y==0||y==3?accent:fast?RealGround.GRES:RealGround.PARETE;
                if(role==NapoliResident.Staff.PIZZAIOLO && z%4==0) surface=Blocks.BRICKS.defaultBlockState();
                replace(x,y,z,surface,RealGround.PARETE,RealNaplesGenerator.s("red_terracotta"),RealNaplesGenerator.s("cyan_terracotta"));
            }
        }
        for(int x=1;x<=13;x++) for(int y=0;y<=3;y++) {
            if(Math.abs(x-7)<=1 && y==2) continue;
            replace(x,y,13,back(x,y,accent),Blocks.DARK_OAK_PLANKS.defaultBlockState(),
                    RealDecor.get("scaffale_bottiglie",FRONT),Blocks.AIR.defaultBlockState());
        }
        for(int z:new int[]{5,7,9})
            replace(1,0,z,z==7?RealDecor.get("pianta_in_vaso"):Blocks.AIR.defaultBlockState(),RealDecor.get("scaffale_bottiglie",Direction.EAST));
        if(fast) {
            for(int x:new int[]{3,11}) for(int z:new int[]{3,7,11})
                replace(x,3,z,RealDecor.get("plafoniera",FRONT),RealDecor.get("lampadario",FRONT));
            for(int x=6;x<=8;x++) replace(x,0,3,Blocks.AIR.defaultBlockState(),RealDecor.get("tappeto_rosso"));
            for(int x:new int[]{4,7,12})
                replace(x,0,10,RealDecor.get(x==7||x==4?"bancone_vetrina":"scaffale_frutta",FRONT),RealDecor.get("bancone",FRONT));
            replace(10,1,10,Blocks.AIR.defaultBlockState(),RealInteriors.own("kit_tavola",FRONT));
        }
        if(role==NapoliResident.Staff.CUOCO)
            replace(8,0,10,RealDecor.get("fornelli",FRONT),RealInteriors.own("banca_caffe",FRONT));
        if(role==NapoliResident.Staff.PIZZAIOLO)
            replace(12,0,12,Blocks.AIR.defaultBlockState(),RealInteriors.own("forno_legna_portatile",FRONT));
    }

    private BlockState back(int x,int y,BlockState accent) {
        if(role==NapoliResident.Staff.PIZZAIOLO) {
            if(x<=5) {
                if(y==0) return Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,Direction.Axis.Z);
                if(y==1 && x==3) return RealInteriors.own("forno_legna_portatile",FRONT);
                if(y==1 && (x==2||x==4)) return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
                if(y<3 || x==3) return Blocks.BRICKS.defaultBlockState();
            }
            if(x>=10 && y<2) return RealDecor.get(y==0?"scaffale_frutta":"scaffale_cibo",FRONT);
            return y==0?RealGround.MARMO:y==3?accent:RealGround.PARETE;
        }
        if(role==NapoliResident.Staff.CUOCO) {
            if(x<=3 || x>=11) return y==3?Blocks.DARK_OAK_PLANKS.defaultBlockState():RealDecor.get("scaffale_bottiglie",FRONT);
            if(y==0) return RealDecor.get(x%2==0?"fornelli":"bancone",FRONT);
            return y==3?accent:RealGround.MARMO;
        }
        boolean hot=role==NapoliResident.Staff.KEBAB?x>=9 && x<=11:x>=2 && x<=5;
        if(hot) {
            if(y==0) return RealDecor.get("fornelli",FRONT);
            if(y==2 || y==3 && (x==10||x==3)) return Blocks.IRON_BLOCK.defaultBlockState();
        }
        if(x==1 || x==13 || y==3) return accent;
        if(y==0) return RealDecor.get("bancone",FRONT);
        if((x==3 || x==4 || x==10 || x==11) && y==1) return RealDecor.get("scaffale_cibo",FRONT);
        if(y==2 && (x==3||x==10)) return Blocks.SEA_LANTERN.defaultBlockState();
        return RealGround.GRES;
    }
}
