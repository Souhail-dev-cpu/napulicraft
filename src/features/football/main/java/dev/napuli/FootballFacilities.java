package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

final class FootballFacilities {
    static final String RECEPTION_TAG = "napuli_football_reception", TRAINER_TAG = "napuli_football_trainer";
    private static final BlockPos CLERK = FootballGround.at(365, 64, 0), COACH = FootballGround.at(354, 64, 14);

    private FootballFacilities() {}

    static BlockPos reception() { return CLERK; }

    /** the clerk and the coach stand at their posts whenever somebody comes near */
    static void tend(ServerLevel city) {
        staff(city, CLERK, RECEPTION_TAG, NapoliResident.Role.FOOTBALL_CLERK, "napuli.football.clerk");
        staff(city, COACH, TRAINER_TAG, NapoliResident.Role.FOOTBALL_COACH, "napuli.football.trainer");
    }

    static void updateStaffAppearance(NapoliResident npc) {
        if (npc.entityTags().contains(RECEPTION_TAG)) npc.setEmploymentAppearance(NapoliResident.Role.FOOTBALL_CLERK, 0);
        else if (npc.entityTags().contains(TRAINER_TAG)) npc.setEmploymentAppearance(NapoliResident.Role.FOOTBALL_COACH, 0);
    }

    private static void staff(ServerLevel city, BlockPos post, String tag, NapoliResident.Role role, String name) {
        if (!city.isPositionEntityTicking(post) || !city.getBlockState(post).isAir()) return;
        if (!city.getEntitiesOfClass(NapoliResident.class, new AABB(post).inflate(3), npc -> npc.entityTags().contains(tag)).isEmpty()) return;
        var npc = NapoliResident.spawn(city, role, post, 0);
        npc.addTag(tag);
        npc.setNoAi(true);
        npc.setCustomName(Component.translatable(name));
        npc.setCustomNameVisible(true);
    }
}
