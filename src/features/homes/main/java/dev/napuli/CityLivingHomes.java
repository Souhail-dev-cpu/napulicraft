package dev.napuli;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;

/** Modular houses have actual rooms and stable use points, shared by players and the simulation. */
final class CityLivingHomes {
    static final List<NapoliMergellina.House> PUBLIC_HOMES = java.util.stream.IntStream.range(0,28)
            .mapToObj(i->new NapoliMergellina.House("public_"+i,"Corte dei residenti "+(i+1),-534+i%7*27,70+i/7*35,0,Blocks.SMOOTH_SANDSTONE,17,18,2,100+i)).toList();
    private static final class Catalogue {
        static final List<NapoliMergellina.House> ALL=java.util.stream.Stream.concat(java.util.stream.Stream.concat(NapoliMergellina.PROPERTIES.stream(),PUBLIC_HOMES.stream()),DistrictLife.homes().stream()).toList();
        static final java.util.Map<String,NapoliMergellina.House> IDS=ALL.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(NapoliMergellina.House::id,h->h));
    }
    static List<NapoliMergellina.House> all() { return Catalogue.ALL; }
    private static final java.util.Map<NapoliMergellina.House,List<UsePoint>> POINTS=new java.util.concurrent.ConcurrentHashMap<>();
    private static final class Index {
        static final java.util.Map<Long,List<NapoliMergellina.House>> CHUNKS=index();
        private static java.util.Map<Long,List<NapoliMergellina.House>> index(){
            var result=new java.util.HashMap<Long,java.util.ArrayList<NapoliMergellina.House>>();
            for(var h:all())for(int x=(h.x()-1)>>4;x<=(h.x()+h.width())>>4;x++)for(int z=(h.z()-1)>>4;z<=(h.z()+h.depth()+1)>>4;z++)
                result.computeIfAbsent(new net.minecraft.world.level.ChunkPos(x,z).pack(),k->new java.util.ArrayList<>()).add(h);
            var immutable=new java.util.HashMap<Long,List<NapoliMergellina.House>>();result.forEach((key,value)->immutable.put(key,List.copyOf(value)));return java.util.Map.copyOf(immutable);
        }
    }
    static List<NapoliMergellina.House> inChunk(net.minecraft.world.level.ChunkPos chunk){return Index.CHUNKS.getOrDefault(chunk.pack(),List.of());}
    static NapoliMergellina.House at(BlockPos position){for(var house:inChunk(net.minecraft.world.level.ChunkPos.containing(position)))if(house.contains(position))return house;return null;}
    enum Room { KITCHEN, BATHROOM, LIVING, DOUBLE_BEDROOM, CHILD_BEDROOM, STUDY, LAUNDRY, BALCONY }
    enum Furniture { STOVE, FRIDGE, SINK, SHOWER, TOILET, SOFA, TV, BED, WARDROBE, DESK, WASHER, TABLE }
    record UsePoint(Room room, Furniture furniture, BlockPos block, BlockPos stand) {}
    static List<UsePoint> points(NapoliMergellina.House h) {
        return POINTS.computeIfAbsent(h,CityLivingHomes::createPoints);
    }
    private static List<UsePoint> createPoints(NapoliMergellina.House h) {
        boolean expanded=h.id().startsWith("atlas_");int x = h.x(), z = h.z(), upstairs = expanded?64:h.style() >= 0 ? 69 : 68;
        var points=List.of(point(Room.KITCHEN, Furniture.STOVE, x+3,64,z+2, x+3,64,z+3),
                point(Room.KITCHEN,Furniture.FRIDGE,x+2,64,z+2,x+3,64,z+3),
                point(Room.BATHROOM,Furniture.SINK,x+7,64,z+2,x+7,64,z+3),
                point(Room.BATHROOM,Furniture.SHOWER,x+8,64,z+9,x+8,64,z+9),
                point(Room.BATHROOM,Furniture.TOILET,x+8,64,z+5,x+7,64,z+5),
                point(Room.LIVING,Furniture.SOFA,x+2,64,z+7,x+3,64,z+7),
                point(Room.LIVING,Furniture.TV,x+2,65,z+9,x+2,64,z+8),
                point(Room.DOUBLE_BEDROOM,Furniture.BED,x+3,upstairs,z+4,x+3,upstairs,z+5),
                point(Room.DOUBLE_BEDROOM,Furniture.WARDROBE,x+2,upstairs,z+2,x+2,upstairs,z+3),
                point(Room.CHILD_BEDROOM,Furniture.BED,x+7,upstairs,z+4,x+7,upstairs,z+5),
                point(Room.STUDY,Furniture.DESK,x+7,upstairs,z+8,x+7,upstairs,z+7),
                point(Room.LAUNDRY,Furniture.WASHER,x+7,64,z+8,x+7,64,z+7));
        if(!expanded)return points.stream().map(p->new UsePoint(p.room(),p.furniture(),p.block().offset(0,h.ground()-64,0),p.stand().offset(0,h.ground()-64,0))).toList();return points.stream().map(p->{int dx=p.furniture()==Furniture.BED?9:p.furniture()==Furniture.WARDROBE?10:p.furniture()==Furniture.DESK?5:0,dz=p.furniture()==Furniture.BED?3:p.furniture()==Furniture.DESK?5:0;return new UsePoint(p.room(),p.furniture(),p.block().offset(dx,h.ground()-64,dz),p.stand().offset(dx,h.ground()-64,dz+(p.furniture()==Furniture.SHOWER?1:0)));}).toList();
    }
    private static UsePoint point(Room r,Furniture f,int x,int y,int z,int sx,int sy,int sz) {
        return new UsePoint(r,f,new BlockPos(x,y,z),new BlockPos(sx,sy,sz));
    }
    static UsePoint use(NapoliMergellina.House h, Furniture f) {
        return points(h).stream().filter(p -> p.furniture()==f).findFirst().orElseThrow();
    }
    static NapoliMergellina.House find(String id) {
        return Catalogue.IDS.get(id);
    }
    static void build(ServerLevel city) {
        // New lots do not overlap any existing home, landmark or player property.
        fill(city,-540,63,-204,-343,63,-56,Blocks.STONE_BRICKS);
        for (int z=-200; z<=-56; z+=35) fill(city,-540,63,z,-343,63,z+4,Blocks.POLISHED_DEEPSLATE);
        fill(city,-343,63,-200,-335,63,51,Blocks.POLISHED_DEEPSLATE);
        fill(city,-343,63,47,-315,63,51,Blocks.POLISHED_DEEPSLATE);
        fill(city,-343,63,51,-335,63,207,Blocks.POLISHED_DEEPSLATE);
        fill(city,-347,63,-196,-344,63,206,Blocks.STONE_BRICKS);
        for(int z=-196;z<=206;z++)put(city,new BlockPos(-345,64,z),Blocks.RAIL);
        for(var h:PUBLIC_HOMES) {
            fill(city,h.x()-2,63,h.z()-2,h.x()+24,63,h.z()+23,Blocks.STONE_BRICKS);
            buildHouse(city,h);
        }
        for (var h : NapoliMergellina.PROPERTIES) {
            if (h.style()>=0) buildHouse(city,h);
            else furnish(city,h);
        }
        NapoliEmploymentMap.sign(city,new BlockPos(-337,64,44),"RIONE PARTENOPE","35 case / famiglie","Segui la strada");
    }
    static void buildHouse(ServerLevel city, NapoliMergellina.House h) {
        int x=h.x(), z=h.z(), w=h.width(), d=h.depth(), g=h.ground(), roof=g+h.floors()*5;
        fill(city,x,(g-1),z,x+w-1,(g-1),z+d-1,Blocks.SPRUCE_PLANKS);
        for (int y=g;y<=roof;y++) for (int bx=x;bx<x+w;bx++) for (int bz=z;bz<z+d;bz++) {
            boolean wall=bx==x||bx==x+w-1||bz==z||bz==z+d-1;
            Block b=y==roof? (h.style()%2==0?Blocks.BRICK_SLAB:Blocks.SMOOTH_STONE_SLAB)
                    : (y-g)%5==4?Blocks.SPRUCE_PLANKS:wall?h.wall():Blocks.AIR;
            if (wall && y<roof && (y-g)%5>=1 && (y-g)%5<=2 && (bx-x+bz-z+h.style())%4==1) b=Blocks.GLASS;
            put(city,new BlockPos(bx,y,bz),b);
        }
        put(city,new BlockPos(x+w/2,(g+2),z+d-1),h.wall());
        var door=Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING,Direction.SOUTH);
        city.setBlock(new BlockPos(x+w/2,g,z+d-1),door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER),2);
        city.setBlock(new BlockPos(x+w/2,(g+1),z+d-1),door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),2);
        for (int y=g;y<roof;y++) city.setBlock(new BlockPos(x+1,y,z+1),Blocks.LADDER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH),Block.UPDATE_CLIENTS);
        // Partition bathroom, the two bedrooms and a study without blocking the hall.
        fill(city,x+6,g,z+1,x+6,(g+3),z+5,Blocks.CALCITE);
        put(city,new BlockPos(x+6,g,z+4),Blocks.AIR); put(city,new BlockPos(x+6,(g+1),z+4),Blocks.AIR);
        fill(city,x+6,g,z+6,x+6,(g+3),z+11,Blocks.CALCITE);
        put(city,new BlockPos(x+6,g,z+7),Blocks.AIR);put(city,new BlockPos(x+6,(g+1),z+7),Blocks.AIR);
        fill(city,x+5,(g+5),z+2,x+5,(g+8),z+6,Blocks.SPRUCE_PLANKS);
        for (int bx = 2; bx < w - 1; bx += 4) {
            var hook = new BlockPos(x + bx, g + 3, z + d - 3);
            if (city.isEmptyBlock(hook))
                city.setBlock(hook, Blocks.LANTERN.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), Block.UPDATE_CLIENTS);
        }
        // Each of the 28 lots varies its footprint, height, partition, garden, roof and balcony.
        int partition=10+h.style()%Math.max(1,w-11);
        int end = 5 + h.style()%3;
        if (partition == w-4) end = Math.min(end, d-10);
        fill(city,x+partition,g,z+2,x+partition,g+2,z+end,Blocks.BOOKSHELF);
        // Keep the passage to the stair clear of raised flooring.
        if(h.style()%7==2) fill(city,x+w-4,g-1,z+d-4,x+w-2,g-1,z+d-2,Blocks.MOSS_BLOCK);
        if(h.style()%7==3) fill(city,x+10,g,z+10,x+w-2,g,z+d-2,Blocks.AIR);
        if(h.style()%7==4) fill(city,x+10,g-1,z+8,x+w-2,g-1,z+10,Blocks.SMOOTH_STONE);
        for(int bit=0;bit<5;bit++)if((h.style()&(1<<bit))!=0)put(city,new BlockPos(x+w-2,(g+5),z+2+bit*2),Blocks.BOOKSHELF);
        fill(city,x+2,(g+4),z+d,x+w-3,(g+4),z+d+1,Blocks.SMOOTH_SANDSTONE_SLAB);
        for(int bx=x+2;bx<x+w-2;bx++) put(city,new BlockPos(bx,(g+5),z+d+1),Blocks.SPRUCE_FENCE);

        furnish(city,h);
        if (ApartmentRooms.applies(h)) new ApartmentRooms(city,h).build();
        interiorStairs(city, h);
        if (h.floors() == 3 && h.width() >= 15 && h.depth() >= 16) attic(city, h);
        CityProperty.recordHome(city,new BlockPos(x,(g-1),z),new BlockPos(x+w-1,roof,z+d+1));
        NapoliEmploymentMap.sign(city,h.sign(),h.name(),"€ "+h.price(),"Acquisto / affitto");
        CityArchitecture.finishNew(city,h);
    }
    /** New construction only. Keep the north-west ladder and the entire stair landing clear. */
    private static void attic(ServerLevel city, NapoliMergellina.House home) {
        var origin = new BlockPos(home.x(), home.ground() + 10, home.z());
        var wood = home.style() % 2 == 0 ? Blocks.STRIPPED_OAK_WOOD : Blocks.STRIPPED_SPRUCE_WOOD;
        int split = home.width() - 6;
        // A utility room opens onto the landing, separated from the reading room.
        for (int z = 1; z <= 6; z++) {
            for (int y = 0; y < 4; y++)
                put(city, origin.offset(split,y,z), y == 0 ? wood : Blocks.CALCITE);
        }
        for (int x = split + 1; x < home.width() - 1; x++) {
            for (int y = 0; y < 4; y++)
                if (y >= 2 || x != split + 2 && x != split + 3)
                    put(city, origin.offset(x,y,6), y == 0 ? wood : Blocks.CALCITE);
        }
        var laundry = origin.offset(split+1,0,1);
        fixture(city,laundry,NapoliFurniture.LAVATRICE,Direction.SOUTH);
        fixture(city,laundry.east(),NapoliFurniture.ASCIUGATRICE,Direction.SOUTH);
        fixture(city,laundry.east(2),NapoliFurniture.SINK,Direction.SOUTH);
        put(city,laundry.east(3),NapoliFurniture.LAUNDRY_BASKET);
        fixture(city,laundry.south(3),NapoliFurniture.ASSE_STIRO,Direction.EAST);
        // Fix storage to the partition, away from the back windows.
        for (int i = 1; i <= 2; i++)
            fixture(city,laundry.south(i).above(2),Blocks.BARREL,Direction.EAST);

        var reading = origin.offset(4,0,3);
        for (int x = 0; x < 3; x++)
            fixture(city,reading.east(x),NapoliFurniture.DIVANO,Direction.SOUTH);
        for (int x : new int[]{-1,3}) {
            put(city,reading.east(x),wood);
            put(city,reading.east(x).above(),x < 0 ? NapoliFurniture.LAMP : Blocks.POTTED_RED_TULIP);
        }
        var border = block(home.style()%2 == 0 ? "red_carpet" : "cyan_carpet");
        for (int x = -1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                boolean edge = x == -1 || x == 3 || z != 2;
                put(city,reading.offset(x,0,z),edge ? border : x == 1 ? NapoliFurniture.COFFEE_TABLE : block("white_carpet"));
            }
        }
        fixture(city,reading.offset(-2,0,2),NapoliFurniture.POLTRONA,Direction.EAST);
        for (int z = 2; z <= 5; z++) {
            var shelf = origin.offset(split-1,0,z);
            for (int y = 0; y < 3; y++) put(city,shelf.above(y),y == 0 ? wood : Blocks.BOOKSHELF);
        }
        for (int x : new int[]{5,split+2}) {
            var light = origin.offset(x,3,4);
            city.setBlock(light,Blocks.LANTERN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LanternBlock.HANGING,true),Block.UPDATE_CLIENTS);
        }
    }

    private static void fixture(ServerLevel city, BlockPos pos, Block block, Direction front) {
        city.setBlock(pos,NapoliFurniture.facing(block.defaultBlockState(),front),Block.UPDATE_CLIENTS);
    }

    // Two parallel flights in taller houses share a landing at the south end.
    static void interiorStairs(ServerLevel city, NapoliMergellina.House home) {
        if (home.style() < 0 || home.id().startsWith("atlas_") || home.width() < 15 || home.depth() < 16) return;
        for (int level = 0; level < home.floors() - 1; level++) {
            boolean reverse = level % 2 == 1;
            var direction = reverse ? Direction.NORTH : Direction.SOUTH;
            var start = new BlockPos(home.x() + home.width() - 4 + level % 2,
                    home.ground() + 5 * level, home.z() + home.depth() - (reverse ? 4 : 8));
            if (!clearFlight(city, start, direction)) continue;
            var stairs = Blocks.SPRUCE_STAIRS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.StairBlock.FACING, direction);
            for (int step = 0; step < 5; step++) {
                var column = start.relative(direction, step);
                if (step >= 2) put(city, column.above(4), Blocks.AIR);
                for (int y = 0; y < step; y++) {
                    boolean shelf = step >= 3 && y > 0 && y < step - 1;
                    put(city, column.above(y), shelf ? Blocks.BOOKSHELF : Blocks.SPRUCE_PLANKS);
                }
                put(city, column.above(step), stairs);
            }
        }
    }

    private static boolean clearFlight(ServerLevel city, BlockPos start, Direction direction) {
        for (int step = -1; step <= 5; step++) {
            var column = start.relative(direction, step);
            for (int y = 0; y <= 6; y++) {
                var pos = column.above(y);
                if (CityProperty.playerPlaced(city, pos) || city.getBlockEntity(pos) != null) return false;
                var state = city.getBlockState(pos);
                if (y == 4) {
                    if (!state.is(Blocks.SPRUCE_PLANKS)) return false;
                } else if (!state.isAir()) return false;
            }
        }
        return true;
    }

    private static void furnish(ServerLevel city,NapoliMergellina.House h) {
        if(h.style()<0) {
            for(int dx:new int[]{3,4,6,7})for(int dz:new int[]{4,5}) {
                var p=new BlockPos(h.x()+dx,h.ground()+4,h.z()+dz);
                if(city.getBlockState(p).getBlock() instanceof BedBlock)put(city,p,Blocks.AIR);
            }
            int design=NapoliMergellina.PROPERTIES.indexOf(h);
            for(int bit=0;bit<3;bit++)put(city,new BlockPos(h.x()+9,h.ground()+4,h.z()+2+bit*4),(design&(1<<bit))!=0?Blocks.BOOKSHELF:Blocks.AIR);
        }
        for(var p:points(h)) {
            Block block=switch(p.furniture()) {
                case STOVE -> Blocks.SMOKER;
                case FRIDGE -> NapoliFurniture.FRIGORIFERO;
                case WARDROBE -> Blocks.BARREL;
                case SINK -> NapoliFurniture.SINK;
                case TOILET -> NapoliFurniture.WC;
                case SOFA -> NapoliFurniture.DIVANO;
                case TV -> block("black_concrete");
                case DESK -> NapoliFurniture.WORKTOP;
                case TABLE -> Blocks.OAK_FENCE;
                case WASHER -> NapoliFurniture.LAVATRICE;
                case SHOWER,BED -> Blocks.AIR;
            };
            if(p.furniture()==Furniture.SHOWER) NapoliShower.place(city,p.block());
            else if(p.furniture()==Furniture.BED) bed(city,p.block());
            else put(city,p.block(),facing(p, block.defaultBlockState()));
        }
        BlockPos stove=use(h,Furniture.STOVE).block();
        put(city,stove.east(),facing(use(h,Furniture.STOVE),Blocks.FURNACE.defaultBlockState()));
        put(city,stove.above(2),NapoliFurniture.CAPPA);
        put(city,stove.east(2),facing(use(h,Furniture.STOVE),NapoliKitchen.BLOCKS.get("forno_legna_portatile").defaultBlockState()));
        if (!ApartmentRooms.applies(h)) {
        put(city,new BlockPos(h.x()+4,h.ground(),h.z()+5),NapoliFurniture.WORKTOP);
        put(city,new BlockPos(h.x()+4,h.ground(),h.z()+7),Blocks.OAK_FENCE);
        put(city,new BlockPos(h.x()+4,h.ground()+1,h.z()+7),block("blue_carpet"));
        }
        bed(city,use(h,Furniture.BED).block().east());
        bed(city,points(h).stream().filter(p->p.room()==Room.CHILD_BEDROOM&&p.furniture()==Furniture.BED).findFirst().orElseThrow().block().east());
        for(int dx=-1;dx<=1;dx++) put(city,use(h,Furniture.TV).block().east(dx),block("black_concrete"));
    }
    private static void bed(ServerLevel city,BlockPos foot) {
        var state=block("blue_bed").defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
        city.setBlock(foot,state.setValue(BedBlock.PART,BedPart.FOOT),Block.UPDATE_CLIENTS);
        city.setBlock(foot.north(),state.setValue(BedBlock.PART,BedPart.HEAD),Block.UPDATE_CLIENTS);
    }
    static void register() {
        UseBlockCallback.EVENT.register((player,level,hand,hit)-> {
            if(level.dimension()!=NapoliMap.LEVEL||hand!=InteractionHand.MAIN_HAND||player.isSpectator()) return InteractionResult.PASS;
            var h=at(hit.getBlockPos());
            if(h==null||!NapoliMergellina.PROPERTIES.contains(h))return InteractionResult.PASS;
            var block=level.getBlockState(hit.getBlockPos()).getBlock();
            if(block==NapoliFurniture.SINK||block instanceof HomeFixtureBlock)return InteractionResult.PASS;
            for(var p:points(h)) {
                if(!hit.getBlockPos().equals(p.block())) continue;
                boolean legacyFixture=switch(p.furniture()){
                    case TOILET -> block==Blocks.CAULDRON||block==Blocks.QUARTZ_STAIRS;
                    case SINK -> block==Blocks.WATER_CAULDRON;
                    case WASHER -> block==Blocks.IRON_BLOCK||block==Blocks.DISPENSER;
                    case SOFA -> CityHomeStations.seat(block);
                    default -> false;
                };
                if(!legacyFixture)continue;
                if(player instanceof ServerPlayer sp && (p.furniture()==Furniture.SOFA?NapoliProperties.hasAccess(sp,h):HomePermissions.allows(sp,h,HomePermissions.Capability.APPLIANCES))) {
                    boolean sofa=p.furniture()==Furniture.SOFA;
                    if(!sofa) NapoliHygiene.wash(sp,p.block(),Math.min(100,NapoliHygiene.value(sp)+35));
                    else sp.sendOverlayMessage(Component.literal("Ti rilassi sul divano. Shift + clic sulla TV cambia canale."));
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }
    private static void put(ServerLevel city,BlockPos p,Block b) {
        put(city,p,b.defaultBlockState());
    }

    private static void put(ServerLevel city, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        var old = city.getBlockState(pos);
        if (old == state || CityProperty.playerPlaced(city, pos)) return;
        if (city.getBlockEntity(pos) instanceof net.minecraft.world.Container storage
                && !storage.isEmpty() && old.getBlock() != state.getBlock()) return;
        city.setBlock(pos,state,Block.UPDATE_CLIENTS);
    }

    static net.minecraft.world.level.block.state.BlockState facing(UsePoint point,
            net.minecraft.world.level.block.state.BlockState state) {
        if (point.furniture() == Furniture.SOFA) return NapoliFurniture.facing(state, Direction.SOUTH);
        int dx = point.stand().getX() - point.block().getX();
        int dz = point.stand().getZ() - point.block().getZ();
        if (dx == 0 && dz == 0) return state;
        var front = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        return NapoliFurniture.facing(state, front);
    }
    private static Block block(String id) { return CityBlocks.vanilla(id); }
    private static void fill(ServerLevel city,int x,int y,int z,int ex,int ey,int ez,Block b) {
        for(BlockPos p:BlockPos.betweenClosed(x,y,z,ex,ey,ez)) put(city,p,b);
    }
    private CityLivingHomes() {}
}
