package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Local coordinates for the 56 modular lots. No writes in the stair or entry bays. */
final class ApartmentRooms {
    private final ServerLevel city;
    private final NapoliMergellina.House home;
    private final java.util.Map<BlockPos,net.minecraft.world.level.block.state.BlockState> plan = new java.util.LinkedHashMap<>();

    ApartmentRooms(ServerLevel city, NapoliMergellina.House home) {
        this.city = city;
        this.home = home;
    }

    static boolean applies(NapoliMergellina.House home) {
        return home.id().startsWith("viva_") || home.id().startsWith("public_");
    }

    private BlockPos at(int x, int y, int z) {
        return new BlockPos(home.x()+x,home.ground()+y,home.z()+z);
    }

    private void place(int x,int y,int z, Block block,Direction front) {
        plan.put(at(x,y,z),NapoliFurniture.facing(block.defaultBlockState(),front));
    }

    private void bay(int x,int y,int z,Direction door) {
        for (int dy=0;dy<4;dy++) {
            var pos=at(x,y+dy,z);
            if (door!=null && dy<2) {
                var state=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,door)
                        .setValue(DoorBlock.HALF,dy==0?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER);
                plan.put(pos,state);
            } else {
                Block material = door!=null && dy==2 ? Blocks.STRIPPED_SPRUCE_WOOD :
                        dy==0 ? Blocks.STRIPPED_OAK_WOOD : Blocks.CALCITE;
                plan.put(pos,material.defaultBlockState());
            }
        }
    }

    void build() {
        layout();
        furnishings();
        apply();
    }

    private void apply() {
        plan.forEach((pos,state) -> city.setBlock(pos,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private void clearLegacy(int x,int y,int z,Block block) {
        var pos = at(x,y,z);
        if (city.getBlockState(pos).is(block)) plan.put(pos,Blocks.AIR.defaultBlockState());
    }

    private boolean relocate(BlockPos from, BlockPos to, Block block) {
        var old = city.getBlockState(from);
        if (!old.is(block)) return true;
        if (!city.isEmptyBlock(to) || city.getBlockEntity(from)!=null) return false;
        plan.put(from,Blocks.AIR.defaultBlockState());
        plan.put(to,old);
        return true;
    }

    boolean upgrade() {
        if (!applies(home) || CityLifeConfig.settings.preserveExistingMap || NapoliProperties.owner(city,home)!=null)
            return false;
        // Only the old authored layout has this table, worktop and appliance row.
        if (!city.getBlockState(at(4,0,7)).is(Blocks.OAK_FENCE)
                || !city.getBlockState(at(4,0,5)).is(NapoliFurniture.WORKTOP)
                || !city.getBlockState(at(3,0,2)).is(Blocks.SMOKER)
                || !city.getBlockState(at(2,0,2)).is(NapoliFurniture.FRIGORIFERO)) return false;
        clearLegacy(4,0,7,Blocks.OAK_FENCE);
        clearLegacy(4,1,7,CityBlocks.vanilla("blue_carpet"));
        clearLegacy(2,0,4,NapoliKitchen.BLOCKS.get("banca_caffe"));
        clearLegacy(5,0,4,NapoliFurniture.SINK);
        clearLegacy(1,0,2,NapoliFurniture.RACCOLTA);
        clearLegacy(1,0,3,NapoliFurniture.LAVASTOVIGLIE);
        // A legacy decorative alcove could occupy the approach to the ladder.
        for (var cabinet : new Block[]{Blocks.BOOKSHELF, NapoliFurniture.LAVATRICE,
                NapoliFurniture.WORKTOP, NapoliFurniture.POLTRONA}) {
            clearLegacy(1,0,3,cabinet);
        }
        clearLegacy(1,1,5,NapoliFurniture.MICROONDE);
        clearLegacy(4,1,2,NapoliFurniture.BOLLITORE);
        clearLegacy(4,0,8,NapoliFurniture.POLTRONA);
        if (!relocate(at(7,0,4),at(9,0,3),NapoliFurniture.VASCA)
                || !relocate(at(9,0,10),at(7,0,9),NapoliFurniture.VACUUM)
                || !relocate(at(9,0,9),at(7,0,6),NapoliFurniture.LAUNDRY_BASKET)
                || !relocate(at(9,0,8),at(8,0,1),NapoliFurniture.ASCIUGATRICE)
                || !relocate(at(9,1,8),at(8,1,1),NapoliFurniture.POWER_STRIP)) return false;
        clearLegacy(4,0,10,Blocks.SPRUCE_STAIRS);
        clearLegacy(3,0,10,NapoliFurniture.COFFEE_TABLE);
        clearLegacy(3,0,10,Blocks.OAK_FENCE);
        clearLegacy(3,1,10,Blocks.OAK_PRESSURE_PLATE);
        layout();
        for (var entry : plan.entrySet()) {
            var pos=entry.getKey();
            if (CityProperty.playerPlaced(city,pos)) return false;
            var old=city.getBlockState(pos);
            if (old.isAir() || old.is(entry.getValue().getBlock())) continue;
            var entity=city.getBlockEntity(pos);
            if (entity!=null && (!(entity instanceof net.minecraft.world.Container storage) || !storage.isEmpty()))
                return false;
            if (entry.getValue().isAir()) continue;
            if (!(old.is(Blocks.SPRUCE_PLANKS) || old.is(Blocks.BOOKSHELF) || old.is(Blocks.BARREL)
                    || old.is(Blocks.POTTED_FERN) || old.is(Blocks.SPRUCE_STAIRS) || old.is(Blocks.OAK_FENCE)
                    || old.is(Blocks.OAK_PRESSURE_PLATE) || old.is(Blocks.LANTERN) || old.is(NapoliFurniture.CAPPA)
                    || old.is(CityBlocks.vanilla("light_blue_carpet"))
                    || old.is(CityBlocks.vanilla("blue_carpet")) || old.is(CityBlocks.vanilla("orange_carpet"))
                    || old.is(NapoliFurniture.LAUNDRY_BASKET) || old.is(NapoliFurniture.TOSTAPANE) || old.is(NapoliFurniture.COFFEE_TABLE))) {
                return false;
            }
        }
        apply();
        return true;
    }

    private void furnishings() {
        // Keep the entire east side of the shower clear to walk in from the hall.
        place(9,0,2,NapoliFurniture.BATH_SET,Direction.SOUTH);
        place(9,1,2,NapoliFurniture.HAIR_DRYER,Direction.SOUTH);
        place(7,1,2,NapoliFurniture.SPECCHIO,Direction.SOUTH);
        place(9,0,4,NapoliFurniture.BIDET,Direction.WEST);
        place(8,0,3,CityBlocks.vanilla("light_blue_carpet"),Direction.SOUTH);
        place(7,0,10,NapoliFurniture.ASCIUGATRICE,Direction.EAST);
        place(7,2,8,Blocks.BARREL,Direction.EAST);
        place(7,2,9,Blocks.BARREL,Direction.EAST);

        // Headboards against the rear wall, study desk backed by a bookcase.
        for(int x : new int[]{3,4,7,8}) place(x,5,2,Blocks.STRIPPED_SPRUCE_WOOD,Direction.SOUTH);
        place(2,6,2,NapoliFurniture.LAMP,Direction.SOUTH);
        for(int x : new int[]{6,9}) {
            place(x,5,3,Blocks.SPRUCE_PLANKS,Direction.SOUTH);
            place(x,6,3,NapoliFurniture.LAMP,Direction.SOUTH);
        }
        for(int x=7;x<=9;x++) {
            place(x,5,9,Blocks.BOOKSHELF,Direction.NORTH);
            place(x,6,9,Blocks.STRIPPED_OAK_WOOD,Direction.NORTH);
        }
        place(7,6,8,NapoliFurniture.COMPUTER,Direction.NORTH);
        place(8,5,8,NapoliFurniture.WORKTOP,Direction.NORTH);
        place(8,6,8,NapoliFurniture.KIT_SCRIVANIA,Direction.NORTH);
        place(9,5,8,Blocks.BARREL,Direction.NORTH);
        place(9,6,8,NapoliFurniture.LAMP,Direction.NORTH);

        int front=home.depth()-2;
        place(1,0,front,Blocks.BARREL,Direction.NORTH);
        place(1,1,front,NapoliFurniture.ENTRY_TRAY,Direction.NORTH);
        place(2,0,front,NapoliFurniture.APPENDIABITI,Direction.NORTH);
        place(home.width()/2,0,front,CityBlocks.vanilla("brown_carpet"),Direction.NORTH);
    }

    private void layout() {
        // Leave the ladder and its approach at (1,1..3) open on both floors.
        for(int x=1;x<=5;x++) bay(x,0,6,x==3?Direction.SOUTH:null);
        for(int x=1;x<=9;x++) {
            if(x!=6) bay(x,0,11,x==4 || x==8 ? Direction.SOUTH:null);
            bay(x,5,6,x==3 || x==7 ? Direction.SOUTH:null);
        }
        for(int z=1;z<=5;z++) bay(5,5,z,null);
        for(int z=1;z<=6;z++) bay(10,5,z,null);
        for(int z=1;z<=11;z++) bay(10,0,z,null);

        // Box in the pipework behind both sanitary fixtures.
        for(int x=7;x<=9;x++) {
            if (plan.containsKey(at(x,0,1)) || !city.isEmptyBlock(at(x,0,1))) continue;
            place(x,0,1,CityMaterials.MAJOLICA,Direction.SOUTH);
            if(x==7 || !city.getBlockState(at(x,1,0)).is(Blocks.GLASS))
                place(x,1,1,Blocks.CALCITE,Direction.SOUTH);
        }
        bay(9,0,5,null);
        bay(9,0,6,null);

        // A continuous splashback behind the scripted appliance row, with a window reveal.
        for(int x=2;x<=5;x++) {
            place(x,0,1,Blocks.POLISHED_ANDESITE,Direction.SOUTH);
            for(int y=1;y<=3;y++) {
                if (x != 3 && city.getBlockState(at(x,y,0)).is(Blocks.GLASS)) continue;
                place(x,y,1,y==1?CityMaterials.MAJOLICA:Blocks.CALCITE,Direction.SOUTH);
            }
        }
        place(3,2,2,NapoliFurniture.CAPPA,Direction.SOUTH);
        place(4,0,2,Blocks.FURNACE,Direction.SOUTH);
        for(int x : new int[]{2,4})
            place(x,2,2,Blocks.BARREL,Direction.SOUTH);
        place(1,0,4,NapoliFurniture.LAVASTOVIGLIE,Direction.EAST);
        place(1,0,5,NapoliKitchen.BLOCKS.get("banca_caffe"),Direction.EAST);
        place(5,0,5,NapoliFurniture.SINK,Direction.WEST);
        place(4,0,5,NapoliFurniture.WORKTOP,Direction.NORTH);
        place(4,1,5,NapoliFurniture.BOLLITORE,Direction.NORTH);
        place(2,0,5,NapoliFurniture.WORKTOP,Direction.NORTH);
        place(2,1,5,NapoliFurniture.MICROONDE,Direction.NORTH);

        // TV faces the sofa. Keep x=4 free from the entrance through the lounge.
        place(1,0,7,NapoliFurniture.DIVANO,Direction.SOUTH);
        place(1,0,9,Blocks.SPRUCE_PLANKS,Direction.NORTH);
        place(2,0,9,Blocks.SPRUCE_PLANKS,Direction.NORTH);
        place(3,0,9,Blocks.SPRUCE_PLANKS,Direction.NORTH);
        for (int x=1;x<=3;x++) {
            for (int y=0;y<=3;y++)
                place(x,y,10,y==0 ? Blocks.BOOKSHELF : Blocks.STRIPPED_SPRUCE_WOOD,Direction.NORTH);
            place(x,2,9,Blocks.SPRUCE_SLAB,Direction.NORTH);
        }
        place(5,0,9,NapoliFurniture.POLTRONA,Direction.WEST);
        place(5,0,10,Blocks.BOOKSHELF,Direction.WEST);
        place(5,1,10,NapoliFurniture.LAMP,Direction.WEST);
        for (var lamp : new BlockPos[]{at(3,3,4),at(4,3,9),at(8,3,6),at(3,8,3),at(7,8,3)})
            plan.put(lamp,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
}
