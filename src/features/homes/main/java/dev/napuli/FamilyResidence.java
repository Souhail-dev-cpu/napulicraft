package dev.napuli;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The reservation is persistent. Reuse authored relatives, materialize missing parents while the lot is loaded. */
final class FamilyResidence {
    private static final String PARENT = "napuli_starter_parent";
    private static final AttachmentType<Set<String>> READY = AttachmentRegistry.create(Napuli.id("family_rooms_ready"));
    private static final List<NapoliResident.Role> PARENTS = List.of(
            NapoliResident.Role.FAMILY_MOTHER, NapoliResident.Role.FAMILY_FATHER);

    static boolean temporary(NapoliResident npc) { return npc.entityTags().contains(PARENT); }

    static void prepare(ServerLevel city, NapoliMergellina.House home) {
        var origin = new BlockPos(home.x(), home.ground(), home.z());
        var end = origin.offset(home.width()-1, 0, home.depth()-1);
        if (ChunkPos.rangeClosed(ChunkPos.containing(origin), ChunkPos.containing(end))
                .anyMatch(c -> !city.areEntitiesActuallyLoadedAndTicking(c))) return;
        if (city.getAttachedOrCreate(READY, HashSet::new).add(home.id())) furnish(city, origin);
        var nearby = city.getEntitiesOfClass(NapoliResident.class, new AABB(origin).inflate(24),
                npc -> npc.isAlive() && PARENTS.contains(npc.role()) && home.contains(npc.returnPost()));
        for (int member = 0; member < 2; member++) {
            var role = PARENTS.get(member);
            if (nearby.stream().anyMatch(n -> n.role() == role)) continue;
            var id = UUID.nameUUIDFromBytes(("napuli:parent/" + home.id() + "/" + role.id()).getBytes(StandardCharsets.UTF_8));
            if (city.getEntity(id) != null) continue;
            var post = origin.offset(4 + member, 0, 9);
            var place = List.of(post, post.north(), post.south(), origin.offset(4 + member,0,6)).stream()
                    .filter(pos -> PlayerNavigator.free(city,pos) && HousingCapacity.canEnter(city,pos,id))
                    .filter(pos -> city.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(pos)).isEmpty())
                    .findFirst().orElse(null);
            if (place == null) continue;
            var parent = NapoliResident.create(city,role,post,180);
            parent.setUUID(id);
            parent.addTag(PARENT);
            parent.setPos(place.getX()+.5, place.getY(), place.getZ()+.5);
            parent.setCustomName(Component.translatable(member == 0 ? "napuli.parent.mother" : "napuli.parent.father"));
            city.addFreshEntity(parent);
        }
    }

    static boolean greet(ServerPlayer player, NapoliResident npc) {
        if (!PARENTS.contains(npc.role()) || !StarterHomes.assignedAt(player.level(),player.getUUID(),npc.returnPost()))
            return false;
        String key = switch (npc.activity()) {
            case COOK, SET_TABLE, EAT -> "meal";
            case SLEEP -> "night";
            default -> npc.role() == NapoliResident.Role.FAMILY_MOTHER ? "welcome" : "keys";
        };
        NpcSpeech.say(player, npc, Component.translatable("napuli.parent." + key));
        return true;
    }

    static void furnish(ServerLevel city, BlockPos origin) {
        stairs(city, origin);
        var bench = origin.offset(7,0,2);
        boolean pantry = city.getBlockState(bench.west()).is(Blocks.BARREL);
        if (pantry && city.getBlockState(origin.offset(5,0,1)).is(Blocks.SPRUCE_STAIRS)) {
            // Older kitchens have a barrel in the approach aisle. Leave the inventory in place.
            shift(city,bench,origin.offset(4,0,2),Blocks.CRAFTING_TABLE);
            if (!city.isEmptyBlock(bench))
                shift(city,origin.offset(8,0,3),origin.offset(9,0,3),Blocks.CRAFTING_TABLE);
            shift(city,origin.offset(7,1,1),origin.offset(9,1,1),NapoliFurniture.TERMOSIFONE);
        }
        // Fill only empty bays. Never replace a stocked barrel, an appliance or player construction.
        empty(city,origin.offset(2,0,2),NapoliFurniture.FRIGORIFERO);
        empty(city,origin.offset(3,0,2),Blocks.SMOKER);
        if (!pantry) empty(city,bench,NapoliFurniture.SINK);
        empty(city,origin.offset(2,0,7),NapoliFurniture.DIVANO);
        empty(city,origin.offset(4,0,7),NapoliFurniture.COFFEE_TABLE);
        empty(city,origin.offset(2,4,8),Blocks.BARREL);
        empty(city,origin.offset(2,5,8),NapoliFurniture.LAMP);
        empty(city,origin.offset(6,4,8),Blocks.BOOKSHELF);
        empty(city,origin.offset(7,4,7),NapoliFurniture.SEDIA_IMBOTTITA);
    }

    private static void shift(ServerLevel city, BlockPos from, BlockPos to, Block expected) {
        var state=city.getBlockState(from);
        if (!state.is(expected) || city.getBlockEntity(from)!=null || !city.isEmptyBlock(to)
                || CityProperty.playerPlaced(city,from) || CityProperty.playerPlaced(city,to)) return;
        if (city.setBlock(to,state,Block.UPDATE_CLIENTS))
            city.setBlock(from,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
    }

    private static void empty(ServerLevel city, BlockPos pos, Block block) {
        if (city.isEmptyBlock(pos) && !CityProperty.playerPlaced(city,pos)
                && !city.getBlockState(pos.below()).getCollisionShape(city,pos.below()).isEmpty())
            city.setBlock(pos,NapoliFurniture.facing(block.defaultBlockState(),Direction.SOUTH),Block.UPDATE_CLIENTS);
    }

    private static void stairs(ServerLevel city, BlockPos origin) {
        var landing = origin.offset(1,0,1);
        if (!city.getBlockState(landing).is(Blocks.LADDER)) return;
        var plan = new LinkedHashMap<BlockPos,BlockState>();
        var stair = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        for (int y = 0; y <= 4; y++)
            plan.put(landing.above(y), (y == 3 ? Blocks.SPRUCE_PLANKS : Blocks.AIR).defaultBlockState());
        for (int i = 0; i < 4; i++) {
            var column = landing.east(4-i);
            for (int y = 0; y <= 5; y++) {
                plan.put(column.above(y), y == i ? stair : (y < i ? Blocks.SPRUCE_PLANKS : Blocks.AIR).defaultBlockState());
            }
        }
        for (var pos : plan.keySet()) {
            var old = city.getBlockState(pos);
            if (CityProperty.playerPlaced(city,pos) || city.getBlockEntity(pos) != null
                    || !(old.isAir() || old.is(Blocks.LADDER) || old.is(Blocks.SPRUCE_PLANKS) || old.is(Blocks.SPRUCE_STAIRS)
                    || old.is(NapoliFurniture.CAPPA) || old.is(NapoliFurniture.TENDA))) return;
        }
        plan.forEach((pos,state) -> city.setBlock(pos,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private FamilyResidence() {}
}
