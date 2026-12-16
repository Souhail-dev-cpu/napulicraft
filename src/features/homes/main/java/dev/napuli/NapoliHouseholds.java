package dev.napuli;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class NapoliHouseholds {
    public enum Activity { REST, COOK, MATCH, PLAY, WASH, EAT, SLEEP, WORK, SCHOOL, STUDY, SHOP, SOCIAL, CELEBRATE, CARE,
        FETCH, PREPARE, SET_TABLE, CLEAN, WAIT, COMMUTE, FRIDGE, DISHES, WAIT_TRANSIT }
    private static final List<NapoliMergellina.House> HOUSES = List.of(NapoliMergellina.residence("sole"), NapoliMergellina.residence("pergola"));
    private static final List<NapoliResident.Role> ROLES = List.of(NapoliResident.Role.FAMILY_MOTHER,
            NapoliResident.Role.FAMILY_FATHER, NapoliResident.Role.FAMILY_CHILD, NapoliResident.Role.FAMILY_CHILD_TWO);
    private NapoliHouseholds() {}

    /** the free lane across the living room, one cell per member */
    private static BlockPos post(NapoliMergellina.House house, int member) { return house.unit().at(1 + member, 2); }
    static List<NapoliCast.Spot> spots() {
        var all = new java.util.ArrayList<NapoliCast.Spot>();
        for (var house : HOUSES) for (int i = 0; i < ROLES.size(); i++) all.add(new NapoliCast.Spot(ROLES.get(i), post(house, i), 180));
        return all;
    }
    static boolean family(NapoliResident.Role role) { return ROLES.contains(role); }

    static void tick(NapoliResident npc, ServerLevel level) {
        BlockPos post = npc.getHomePosition();
        if (post == null) return;
        int member = ROLES.indexOf(npc.role());
        var house = HOUSES.stream().min(java.util.Comparator.comparingDouble(h -> h.inside().distSqr(post))).orElseThrow();
        if(!HousingCapacity.canEnter(level,house.inside(),npc.getUUID())) {npc.getNavigation().stop();return;}
        long time = Math.floorMod(level.getOverworldClockTime(), 24000);
        boolean sportsChannel = member == 1 && NapoliBroadcast.channel(level, tv(house)) == NapoliBroadcast.Channel.SPORT;
        Activity routine = activity(member, time);
        Activity activity = sportsChannel && NapoliBroadcast.live(level) ? Activity.MATCH
                : !sportsChannel && routine == Activity.MATCH ? Activity.REST : routine;
        if(member<2&&activity(0,time)==Activity.COOK){int cook=Math.floorMod((int)NapoliBroadcast.day(level)+house.hashCode(),2);activity=member==cook?Activity.COOK:Activity.SET_TABLE;}
        if (npc.activity() != activity) {
            npc.setActivity(activity);
            var item = switch (activity) {
                case COOK -> Items.WOODEN_SHOVEL;
                case PLAY -> Items.SLIME_BALL;
                case EAT -> Items.BREAD;
                case WASH -> Items.GLASS_BOTTLE;
                default -> Items.AIR;
            };
            npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        }
        if ((npc.tickCount + npc.getId()) % 20 != 0) return;
        BlockPos bed = CityLivingHomes.bed(house, member < 2 ? CityLivingHomes.Room.DOUBLE_BEDROOM : CityLivingHomes.Room.CHILD_BEDROOM).east(member % 2);
        if (activity != Activity.SLEEP && npc.isSleeping()) npc.stopSleeping();
        if (activity == Activity.SLEEP) {
            npc.getNavigation().stop();
            if(bed.distToCenterSqr(npc.position())>9){CityDomestic.move(npc,CityRoutines.localGoal(level,npc,bed.south()));return;}
            if (!npc.isSleeping() && level.getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock)
                npc.startSleeping(bed);
            return;
        }
        BlockPos spot = switch (activity) {
            case COOK -> CityLivingHomes.use(house, CityLivingHomes.Furniture.STOVE).stand();
            case MATCH -> CityLivingHomes.use(house, CityLivingHomes.Furniture.SOFA).stand();
            case PLAY -> house.unit().at(1 + member % 2 + (int) (level.getGameTime() / 80 % 3), 2);
            case WASH -> CityLivingHomes.use(house, CityLivingHomes.Furniture.SINK).stand();
            case EAT -> { var seat = RealRooms.table(house.unit()).stand(); yield member == 0 ? seat : member == 1 ? seat.east() : member == 2 ? seat.north() : seat.south(); }
            default -> post;
        };
        if (spot.distToCenterSqr(npc.position()) > 1.25) {
            var path = npc.getNavigation().createPath(spot, 0);
            if (path != null && path.canReach()) npc.getNavigation().moveTo(path, 0.75);
            else CityDomestic.move(npc,CityRoutines.localGoal(level,npc,spot));
        } else {
            npc.getNavigation().stop();
            BlockPos focus = switch (activity) {
                case COOK -> CityLivingHomes.use(house, CityLivingHomes.Furniture.STOVE).block().above();
                case MATCH -> tv(house);
                case WASH -> CityLivingHomes.use(house, CityLivingHomes.Furniture.SINK).block().above();
                case EAT -> RealRooms.table(house.unit()).block();
                default -> spot.south();
            };
            npc.getLookControl().setLookAt(focus.getX() + .5, focus.getY() + .5, focus.getZ() + .5, 35, 35);
            if (activity == Activity.COOK || activity == Activity.WASH) {
                npc.animate(CityGestures.action(activity),30);
                CityEffects.particles(level,activity == Activity.COOK ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.SPLASH,
                        focus.getX() + .5, focus.getY() + .5, focus.getZ() + .5, 2, .15, .12, .15, .015);
            }
            if (activity == Activity.PLAY && npc.getRandom().nextInt(3) == 0) npc.getJumpControl().jump();
        }
        if (member == 1) paintTelevision(level, tv(house));
    }

    static BlockPos findTelevision(BlockPos clicked) {
        for(var house:CityLivingHomes.all()) {
            var center=CityLivingHomes.use(house,CityLivingHomes.Furniture.TV).block();
            if(clicked.getY()==center.getY()&&clicked.getZ()==center.getZ()&&Math.abs(clicked.getX()-center.getX())<=1)return center;
        }
        return null;
    }

    static void paintTelevision(ServerLevel level, BlockPos screen) {
        var channel = NapoliBroadcast.channel(level, screen);
        boolean highlights = NapoliBroadcast.time(level) >= 7000 && NapoliBroadcast.time(level) < 11600;
        boolean football = channel == NapoliBroadcast.Channel.SPORT && (NapoliBroadcast.live(level) || highlights);
        String base = switch (channel) {
            case OFF -> "black_concrete";
            case SPORT -> football ? "green_concrete" : "blue_concrete";
            case EUROPA -> "cyan_concrete";
            case NEWS -> "red_concrete";
            case WEATHER -> level.isRaining() ? "gray_concrete" : "light_blue_concrete";
        };
        for (int dx = -1; dx <= 1; dx++) {
            BlockPos pixel = screen.east(dx);
            String color = football && dx == (int) (level.getGameTime() / 40 % 3) - 1 ? "white_concrete" : base;
            Block next = block(color);
            if (!level.getBlockState(pixel).is(next)) put(level, pixel, next);
        }
    }

    static Activity activity(int member, long time) {
        if (time >= 16000 || time < 1000) return Activity.SLEEP;
        if (time >= 1000 + member * 450 && time < 1350 + member * 450) return Activity.WASH;
        if (time >= 10500 && time < 11600) return Activity.EAT;
        return switch (member) {
            case 0 -> Activity.COOK;
            case 1 -> time >= 7000 ? Activity.MATCH : Activity.REST;
            default -> Activity.PLAY;
        };
    }

    private static BlockPos tv(NapoliMergellina.House house) { return CityLivingHomes.use(house, CityLivingHomes.Furniture.TV).block(); }
    private static Block block(String name) { return CityBlocks.vanilla(name); }
    private static void put(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
