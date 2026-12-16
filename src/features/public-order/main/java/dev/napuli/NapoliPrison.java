package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Poggioreale's map, with shared coordinates for the building and custody. */
class NapoliPrison {
    static final int CENTER = 136, WEST = 121, EAST = 153, NORTH = 8, SOUTH = 77;
    static final int GROUND = 64, UPPER = 70;
    /** outside, in front of the gate */
    static final BlockPos GATE = new BlockPos(CENTER, GROUND, 7);
    static final BlockPos LOBBY = new BlockPos(CENTER, GROUND, 12);
    static final BlockPos OUTER_GATE = LOBBY.south();
    static final BlockPos VESTIBULE = OUTER_GATE.south();
    static final BlockPos INNER_GATE = VESTIBULE.south(2);
    static final BlockPos WING = INNER_GATE.south();
    static final BlockPos YARD = new BlockPos(CENTER, GROUND, 57);
    static final BlockPos YARD_GATE = new BlockPos(CENTER, GROUND, 49);
    static final BlockPos CANTEEN_DOOR = new BlockPos(134, GROUND, 66);
    static final BlockPos INFIRMARY_DOOR = new BlockPos(140, GROUND, 66);
    static final BlockPos ALARM = new BlockPos(145, 67, 12);
    static final List<BlockPos> POSTS = List.of(new BlockPos(142, GROUND, 12), new BlockPos(148, GROUND, 61));
    /** cells on each floor */
    private static final int FLOOR = 10;
    static final List<BlockPos> CELLS = cells();
    static final AttachmentType<Boolean> BUILT = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("poggioreale"));
    static final AttachmentType<Boolean> DOOR_FRAMES = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("poggioreale_door_frames"));
    static final AttachmentType<Boolean> GALLERIES = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("poggioreale_galleries"));
    private static final Block STONE = Blocks.TUFF_BRICKS;
    private static final Block TRIM = Blocks.POLISHED_DEEPSLATE;
    private static final Block FACADE = Blocks.SMOOTH_SANDSTONE;
    private final ServerLevel level;
    private final List<BlockPos> panes = new ArrayList<>();

    NapoliPrison(ServerLevel level) { this.level = level; }

    private static List<BlockPos> cells() {
        var cells = new ArrayList<BlockPos>();
        for (int y : new int[]{GROUND, UPPER}) for (int i = 0; i < FLOOR / 2; i++) {
            cells.add(new BlockPos(131, y, 17 + i * 5));   // west row, bars at x = 134
            cells.add(new BlockPos(141, y, 17 + i * 5));   // east row, bars at x = 138
        }
        return List.copyOf(cells);
    }

    static boolean installed(ServerLevel level) { return PrisonCampus.gatehouse(level) || level.getAttachedOrElse(BUILT, false); }

    static List<BlockPos> cells(ServerLevel level) { return installed(level) ? CELLS : CELLS.subList(0, FLOOR); }

    /** a cell of today: sentences saved while the wing stood in the city carry its old address */
    static BlockPos known(BlockPos cell) {
        if (CELLS.contains(cell)) return cell;
        var raw = PrisonCampus.drawn(cell);
        return CELLS.contains(raw) ? raw : CELLS.get(Math.floorMod(cell.hashCode(), CELLS.size()));
    }

    static BlockPos cellDoor(BlockPos cell) {
        return cell.offset(cell.getX() < CENTER ? 3 : -3, 0, 0);
    }

    static boolean inCell(BlockPos cell, BlockPos pos) {
        int side = cell.getX() < CENTER ? 1 : -1;
        int across = (pos.getX() - cell.getX()) * side;
        return across >= -4 && across <= 2 && Math.abs(pos.getZ() - cell.getZ()) <= 1
                && pos.getY() >= cell.getY() && pos.getY() <= cell.getY() + 3;
    }

    static boolean inYard(BlockPos pos) {
        return pos.getX() >= 125 && pos.getX() <= 149 && pos.getZ() >= 50 && pos.getZ() <= 62
                && pos.getY() >= GROUND && pos.getY() <= GROUND + 4;
    }

    static boolean grounds(BlockPos pos) {
        return pos.getX() >= WEST && pos.getX() <= EAST && pos.getZ() >= NORTH && pos.getZ() <= SOUTH
                && pos.getY() >= 60 && pos.getY() <= 82;
    }

    static boolean restricted(BlockPos pos) {
        return grounds(pos) && (pos.getZ() >= OUTER_GATE.getZ() || pos.getY() < GROUND || pos.getY() > 68
                || pos.getX() <= 124 || pos.getX() >= 148);
    }

    static void upgrade(ServerLevel level) {
        if (PrisonCampus.gatehouse(level)) return;
        if (installed(level)) {
            upgradeGalleries(level);
            return;
        }
        var map = new NapoliPrison(level);
        map.fill(WEST, 64, NORTH, EAST, 81, SOUTH, Blocks.AIR);
        map.fill(WEST, 62, NORTH, EAST, 63, SOUTH, STONE);
        map.perimeter();
        map.intake();
        map.wing();
        map.yard();
        map.services();
        for (var pos : map.panes) {
            var state = level.getBlockState(pos);
            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS);
        }
        level.setAttached(BUILT, true);
        upgradeDoorFrames(level);
        level.removeAttached(GALLERIES);
        upgradeGalleries(level);
    }

    static int number(BlockPos cell) {
        return (cell.getY() == GROUND ? 100 : 200) + CELLS.indexOf(cell.atY(GROUND)) + 1;
    }

    /** Upgrade only the original circulation spaces. The cell addresses and inventories stay intact. */
    static void upgradeGalleries(ServerLevel level) {
        if (PrisonCampus.gatehouse(level)) return;
        if (!installed(level) || level.getAttachedOrElse(GALLERIES,false)) return;
        var map = new NapoliPrison(level);
        map.renovating = true;
        for (int y = GROUND; y <= UPPER; y++) {
            var old = new BlockPos(135,y,40);
            if (level.getBlockState(old).is(Blocks.LADDER))
                map.put(old,y == UPPER-1 ? Blocks.SMOOTH_STONE : Blocks.AIR);
        }
        for (int x : new int[]{123,151}) for (int z : new int[]{10,75}) map.towerStairs(x,z);
        // Two independent, two-wide flights with a full-width landing on each floor.
        for (int west : new int[]{129,142}) {
            map.opening(west,44,west+1,47,69,72);
            for (int step=0; step<6; step++) {
                int z=42+step, y=GROUND+step;
                if (step>0) map.fill(west,GROUND,z,west+1,y-1,z,STONE);
                for (int x=west;x<=west+1;x++) map.facing(x,y,z,Blocks.POLISHED_ANDESITE_STAIRS,Direction.SOUTH);
                for (int side : new int[]{west-1,west+2}) {
                    map.put(side,y,z,TRIM);
                    map.put(side,y+1,z,Blocks.IRON_BARS);
                    if (step>=1) map.put(side,UPPER,z,Blocks.IRON_BARS);
                }
            }
            map.put(west,68,41,Blocks.SEA_LANTERN);
            map.put(west,75,48,Blocks.SEA_LANTERN);
        }
        for (int y : new int[]{GROUND,UPPER}) {
            map.fill(135,y+3,39,137,y+3,39,TRIM);
            for (int x : new int[]{135,137}) map.fill(x,y+4,39,x,y==GROUND ? 68 : 75,39,Blocks.IRON_BARS);
            map.sign(136,y+3,38,Direction.NORTH,y==GROUND ? "REPARTO A" : "REPARTO B",
                    y==GROUND ? "101 – 110" : "201 – 210",y==GROUND ? "← Scale B →" : "← Scale A →");
            for (int x : new int[]{133,139}) {
                map.fill(x,y-1,40,x,y-1,48,CityBlocks.vanilla("yellow_terracotta"));
                map.put(x,y+5,45,Blocks.SEA_LANTERN);
            }
        }
        for (var cell : CELLS) {
            int side = cell.getX()<CENTER ? 1 : -1;
            map.put(cell.offset(side,0,1),Blocks.SPRUCE_PLANKS);
            map.put(cell.offset(side,1,1),Blocks.FLOWER_POT);
            map.facing(cell.getX(),cell.getY(),cell.getZ()+1,Blocks.SPRUCE_STAIRS,side==1?Direction.EAST:Direction.WEST);
            map.put(cell.offset(-side,2,-1),Blocks.BOOKSHELF);
        }
        map.put(141,65,11,Blocks.LECTERN);
        map.put(143,65,11,Blocks.LANTERN);
        map.put(136,67,49,STONE);
        map.sign(136,67,50,Direction.SOUTH,"RIENTRO","Appello","Reparti A e B");
        for (var pos : map.panes) {
            var state=level.getBlockState(pos);
            level.setBlock(pos,Block.updateFromNeighbourShapes(state,level,pos),Block.UPDATE_CLIENTS);
        }
        level.setAttached(GALLERIES,true);
    }

    private void towerStairs(int x,int z) {
        int inward=x<CENTER?1:-1;
        // Quarter landings around a central pier, four blocks between successive turns.
        int[][] ring={{inward,0},{inward,1},{0,1},{-inward,1},{-inward,0},{-inward,-1},{0,-1},{inward,-1}};
        for (int[] offset:ring) opening(x+offset[0],z+offset[1],x+offset[0],z+offset[1],64,73);
        fill(x,64,z,x,73,z,TRIM);
        for (int i=0;i<18;i++) {
            var at=ring[i%8];
            var next=ring[(i+1)%8];
            int y=GROUND+i/2;
            if (i%2==0) facing(x+at[0],y,z+at[1],Blocks.POLISHED_ANDESITE_STAIRS,
                    Direction.getNearest(next[0]-at[0],0,next[1]-at[1],Direction.SOUTH));
            else put(x+at[0],y,z+at[1],TRIM);
        }
        put(x+inward,73,z+1,Blocks.AIR);
    }

    static void upgradeDoorFrames(ServerLevel level) {
        if (!installed(level) || level.getAttachedOrElse(DOOR_FRAMES, false)) return;
        for (var cell : CELLS) frameDoor(level, cellDoor(cell), Blocks.IRON_BARS);
        for (var gate : List.of(OUTER_GATE, INNER_GATE, YARD_GATE, CANTEEN_DOOR, INFIRMARY_DOOR))
            frameDoor(level, gate, STONE);
        level.setAttached(DOOR_FRAMES, true);
    }

    private static void frameDoor(ServerLevel level, BlockPos door, Block previousMaterial) {
        var lower = level.getBlockState(door);
        var upper = level.getBlockState(door.above());
        if (!lower.is(Blocks.IRON_DOOR) || !upper.is(Blocks.IRON_DOOR)
                || lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                || upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.UPPER) return;
        var across = lower.getValue(BlockStateProperties.HORIZONTAL_FACING).getClockWise();
        // Thin bars stop short of the door. Full blocks meet both edges of the closed leaf.
        for (int height = 0; height <= 2; height++) {
            var row = door.above(height);
            replaceFrameBlock(level, row.relative(across), previousMaterial);
            replaceFrameBlock(level, row.relative(across.getOpposite()), previousMaterial);
        }
        replaceFrameBlock(level, door.above(2), previousMaterial);
    }

    private static void replaceFrameBlock(ServerLevel level, BlockPos pos, Block previousMaterial) {
        var previous = level.getBlockState(pos);
        if ((previous.isAir() || previous.is(previousMaterial)) && !CityProperty.playerPlaced(level, pos))
            level.setBlock(pos, TRIM.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private void perimeter() {
        for (int x : new int[]{122, 152}) {
            fill(x, 64, 9, x, 72, 76, STONE);
            int inward = x == 122 ? 1 : -1;
            fill(x, 72, 9, x + inward, 72, 76, TRIM);
            fill(x, 73, 9, x, 73, 76, Blocks.TUFF_BRICK_WALL);
            fill(x + 2 * inward, 64, 16, x + 2 * inward, 66, 75, Blocks.IRON_BARS);
            for (int z = 20; z < 75; z += 11) {
                fill(x, 64, z, x, 68, z, TRIM);
                put(x + inward, 69, z, Blocks.SHROOMLIGHT);
            }
        }
        fill(123, 64, 76, 151, 72, 76, STONE);
        fill(123, 73, 76, 151, 73, 76, Blocks.TUFF_BRICK_WALL);
        for (int x : new int[]{123, 151}) for (int z : new int[]{10, 75}) {
            room(x - 2, z - 2, x + 2, z + 2, 73, 79, FACADE);
            for (int y : new int[]{74, 75, 76}) {
                put(x, y, z - 2, CityBlocks.vanilla("gray_stained_glass_pane"));
                put(x, y, z + 2, CityBlocks.vanilla("gray_stained_glass_pane"));
                put(x - 2, y, z, CityBlocks.vanilla("gray_stained_glass_pane"));
                put(x + 2, y, z, CityBlocks.vanilla("gray_stained_glass_pane"));
            }
            fill(x - 2, 78, z - 2, x + 2, 78, z + 2, TRIM);
            put(x, 77, z, Blocks.SEA_LANTERN);
            fill(x - 2, 64, z - 2, x + 2, 72, z + 2, STONE);
            int inward = x < CENTER ? 1 : -1;
            opening(x + inward, z, x + 2 * inward, z, 64, 65);
        }
    }

    private void intake() {
        room(124, 9, 150, 16, 63, 70, FACADE);
        fill(125, 64, 9, 147, 65, 9, STONE);
        fill(125, 69, 9, 147, 69, 9, TRIM);
        fill(125, 71, 9, 147, 74, 9, FACADE);
        fill(124, 75, 9, 148, 75, 10, TRIM);
        for (int x : new int[]{128, 132, 140, 144}) {
            fill(x - 1, 66, 9, x + 1, 67, 9, CityBlocks.vanilla("gray_stained_glass_pane"));
            fill(x - 1, 71, 9, x + 1, 73, 9, CityBlocks.vanilla("gray_stained_glass_pane"));
            put(x, 68, 8, Blocks.LANTERN);
        }
        fill(134, 64, 9, 138, 67, 9, TRIM);
        opening(135, 9, 137, 9, 64, 66);
        fill(135, 63, 7, 137, 63, 18, Blocks.POLISHED_ANDESITE);
        sign(136, 72, 8, Direction.NORTH, "CASA", "CIRCONDARIALE", "POGGIOREALE");
        for (int x : new int[]{135, 136, 137}) {
            Block banner = x == 135 ? CityBlocks.vanilla("red_wall_banner") : x == 136 ? CityBlocks.vanilla("white_wall_banner") : CityBlocks.vanilla("green_wall_banner");
            facing(x, 74, 8, banner, Direction.NORTH);
        }

        fill(125, 64, 13, 149, 68, 13, STONE);
        fill(135, 64, 14, 135, 68, 16, STONE);
        fill(137, 64, 14, 137, 68, 16, STONE);
        door(OUTER_GATE, Direction.NORTH);
        door(INNER_GATE, Direction.NORTH);
        put(VESTIBULE.above(3), Blocks.SEA_LANTERN);
        sign(136, 67, 12, Direction.NORTH, "ACCETTAZIONE", "DOPPIO VARCO");
        sign(128, 67, 12, Direction.NORTH, "COLLOQUI", "SALA VISITATORI");
        sign(143, 67, 12, Direction.NORTH, "PORTINERIA", "CONTROLLO ACCESSI");
        fill(126, 64, 11, 130, 64, 11, Blocks.POLISHED_ANDESITE_SLAB);
        fill(126, 65, 11, 130, 67, 11, Blocks.GLASS_PANE);
        for (int x : new int[]{126, 128, 130}) facing(x, 64, 10, Blocks.SPRUCE_STAIRS, Direction.SOUTH);
        fill(140, 64, 11, 144, 64, 11, Blocks.DARK_OAK_PLANKS);
        fill(140, 63, 12, 144, 63, 12, CityBlocks.vanilla("light_gray_terracotta"));
        fill(125, 63, 14, 134, 63, 15, CityBlocks.vanilla("light_gray_terracotta"));
        for (int x : new int[]{126, 128, 130}) put(x, 64, 14, Blocks.BARREL);
        put(132, 64, 14, Blocks.LECTERN);
        put(ALARM, Blocks.REDSTONE_LAMP);
        put(142, 67, 14, Blocks.SEA_LANTERN);
        put(128, 67, 14, Blocks.SEA_LANTERN);
    }

    private void wing() {
        room(126, 16, 146, 49, 63, 76, STONE);
        fill(127, 69, 17, 145, 69, 48, Blocks.POLISHED_ANDESITE);
        door(INNER_GATE, Direction.NORTH);
        for (int y : new int[]{GROUND, UPPER}) {
            Block stripe = y == GROUND ? CityBlocks.vanilla("cyan_terracotta") : CityBlocks.vanilla("blue_terracotta");
            fill(135, y - 1, 17, 137, y - 1, 48, Blocks.SMOOTH_STONE);
            fill(136, y - 1, 17, 136, y - 1, 48, stripe);
            for (int z = 18; z <= 47; z += 4) put(136, y + 4, z, Blocks.SEA_LANTERN);
            for (int i = 0; i < FLOOR; i++) {
                var cell = CELLS.get(i).atY(y);
                cell(cell, i + 1, stripe);
            }
        }
        sign(136, 67, 48, Direction.NORTH, "CORTILE", "ORA D'ARIA");
        door(YARD_GATE, Direction.NORTH);

        fill(126, 77, 16, 146, 77, 16, TRIM);
        fill(126, 77, 49, 146, 77, 49, TRIM);
        fill(134, 76, 18, 138, 76, 46, CityBlocks.vanilla("gray_stained_glass"));
        fill(134, 77, 18, 138, 77, 18, TRIM);
        fill(134, 77, 46, 138, 77, 46, TRIM);
    }

    private void cell(BlockPos cell, int number, Block stripe) {
        int x = cell.getX(), y = cell.getY(), z = cell.getZ();
        int side = x < CENTER ? 1 : -1;
        int outer = side == 1 ? 126 : 146;
        int frame = cellDoor(cell).getX();
        int min = Math.min(outer, frame), max = Math.max(outer, frame);
        fill(min, y - 1, z - 1, max, y - 1, z + 1, Blocks.SMOOTH_STONE);
        fill(min, y, z - 2, max, y + 4, z - 2, STONE);
        fill(min, y, z + 2, max, y + 4, z + 2, STONE);
        fill(frame, y, z - 1, frame, y + 2, z + 1, TRIM);
        fill(frame, y + 3, z - 1, frame, y + 4, z + 1, stripe);
        door(cellDoor(cell), side == 1 ? Direction.EAST : Direction.WEST);
        put(outer, y + 2, z, Blocks.IRON_BARS);
        put(outer, y + 3, z, Blocks.IRON_BARS);
        var bed = CityBlocks.vanilla("white_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        set(new BlockPos(x - 2 * side, y, z + 1), bed.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
        set(new BlockPos(x - 2 * side, y, z), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        put(x - 2 * side, y, z - 1, Blocks.WATER_CAULDRON);
        put(x - 3 * side, y, z + 1, Blocks.SMOOTH_QUARTZ_STAIRS);
        put(x + side, y + 2, z - 1, Blocks.POLISHED_ANDESITE_SLAB);
        put(x, y + 4, z, Blocks.SEA_LANTERN);
        sign(frame + side, y + 3, z, side == 1 ? Direction.EAST : Direction.WEST,
                "CELLA " + ((y == GROUND ? 100 : 200) + number));
    }

    private void yard() {
        fill(125, 63, 50, 149, 63, 62, Blocks.SMOOTH_STONE);
        fill(128, 63, 52, 144, 63, 60, CityBlocks.vanilla("green_terracotta"));
        for (int x : new int[]{128, 136, 144}) fill(x, 63, 52, x, 63, 60, Blocks.CALCITE);
        for (int z : new int[]{52, 60}) fill(128, 63, z, 144, 63, z, Blocks.CALCITE);
        for (int x : new int[]{127, 145}) {
            for (int z : new int[]{55, 57}) fill(x, 64, z, x, 65, z, Blocks.IRON_BARS);
            fill(x, 66, 55, x, 66, 57, Blocks.QUARTZ_SLAB);
        }
        fill(125, 68, 53, 127, 68, 61, TRIM);
        for (int z : new int[]{53, 61}) fill(125, 64, z, 125, 67, z, Blocks.POLISHED_ANDESITE);
        for (int z = 55; z <= 59; z++) facing(125, 64, z, Blocks.SPRUCE_STAIRS, Direction.EAST);
        for (int z : new int[]{54, 60}) {
            fill(147, 64, z, 147, 66, z, Blocks.IRON_BARS);
            fill(149, 64, z, 149, 66, z, Blocks.IRON_BARS);
            fill(147, 67, z, 149, 67, z, Blocks.IRON_BARS);
        }
        for (int x : new int[]{126, 148}) put(x, 64, 62, Blocks.LANTERN);
    }

    private void services() {
        room(125, 63, 149, 74, 63, 70, FACADE);
        fill(134, 64, 64, 134, 69, 73, STONE);
        fill(140, 64, 64, 140, 69, 73, STONE);
        opening(135, 63, 137, 63, 64, 66);
        door(CANTEEN_DOOR, Direction.EAST);
        door(INFIRMARY_DOOR, Direction.WEST);
        sign(135, 67, 66, Direction.EAST, "MENSA");
        sign(139, 67, 66, Direction.WEST, "INFERMERIA");
        sign(136, 67, 62, Direction.NORTH, "SERVIZI", "MENSA  ·  CURE");
        sign(136, 67, 72, Direction.NORTH, "LAVANDERIA");
        for (int z : new int[]{67, 70}) {
            fill(128, 64, z, 132, 64, z, Blocks.POLISHED_ANDESITE_SLAB);
            for (int x : new int[]{128, 130, 132}) facing(x, 64, z + 1, Blocks.SPRUCE_STAIRS, Direction.NORTH);
        }
        for (int x = 127; x <= 132; x++) put(x, 64, 65, x % 2 == 0 ? Blocks.SMOKER : Blocks.BARREL);
        for (int z : new int[]{68, 71}) {
            var bed = CityBlocks.vanilla("cyan_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
            set(new BlockPos(143, 64, z), bed.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
            set(new BlockPos(144, 64, z), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
            put(145, 64, z, Blocks.SMOOTH_QUARTZ);
        }
        for (int x : new int[]{135, 137, 139}) {
            put(x, 64, 73, Blocks.WATER_CAULDRON);
            put(x, 64, 71, Blocks.BARREL);
        }
        for (int x : new int[]{129, 136, 143}) {
            for (int z : new int[]{67, 71}) put(x, 69, z, Blocks.SEA_LANTERN);
            fill(x - 1, 66, 63, x + 1, 67, 63, Blocks.GLASS_PANE);
        }
    }

    void room(int x1, int z1, int x2, int z2, int floor, int roof, Block material) {
        fill(x1, floor, z1, x2, floor, z2, TRIM);
        fill(x1, roof, z1, x2, roof, z2, material);
        fill(x1, floor + 1, z1, x2, roof - 1, z1, material);
        fill(x1, floor + 1, z2, x2, roof - 1, z2, material);
        fill(x1, floor + 1, z1 + 1, x1, roof - 1, z2 - 1, material);
        fill(x2, floor + 1, z1 + 1, x2, roof - 1, z2 - 1, material);
    }

    void opening(int x1, int z1, int x2, int z2, int y1, int y2) {
        fill(x1, y1, z1, x2, y2, z2, Blocks.AIR);
    }

    void door(BlockPos pos, Direction direction) {
        var state = Blocks.IRON_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
        set(pos, state);
        set(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    void sign(int x, int y, int z, Direction direction, String... lines) {
        if (renovating && level.getBlockEntity(new BlockPos(x,y,z)) != null) return;
        facing(x, y, z, Blocks.SPRUCE_WALL_SIGN, direction);
        if (level.getBlockEntity(new BlockPos(x, y, z)) instanceof SignBlockEntity sign) {
            var text = SignText.EMPTY.asMutable();
            for (int i = 0; i < lines.length; i++) text.setLine(i, Component.literal(lines[i]));
            sign.setText(text.asImmutable(), SignTextSlot.FRONT);
            sign.setWaxed(true);
            sign.setChanged();
        }
    }

    void facing(int x, int y, int z, Block block, Direction direction) {
        set(new BlockPos(x, y, z), block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        var state = block.defaultBlockState();
        for (var pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) set(pos, state);
    }

    void put(int x, int y, int z, Block block) { put(new BlockPos(x, y, z), block); }
    void put(BlockPos pos, Block block) { set(pos, block.defaultBlockState()); }

    private boolean renovating;
    void set(BlockPos pos, BlockState state) {
        if (renovating) {
            var old = level.getBlockState(pos);
            if (CityProperty.playerPlaced(level,pos) || level.getBlockEntity(pos)!=null
                    || !(old.isAir() || old.is(STONE) || old.is(TRIM) || old.is(Blocks.LADDER)
                    || old.is(Blocks.POLISHED_ANDESITE) || old.is(Blocks.SMOOTH_STONE)
                    || old.is(Blocks.IRON_BARS) || old.is(Blocks.POLISHED_ANDESITE_STAIRS))) return;
        }
        if (state.getBlock() instanceof IronBarsBlock) panes.add(pos.immutable());
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
