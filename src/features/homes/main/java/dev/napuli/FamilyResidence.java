package dev.napuli;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

/** The reservation is persistent. Reuse authored relatives, materialize missing parents while the flat is loaded. */
final class FamilyResidence {
    private static final String PARENT = "napuli_starter_parent";
    private static final List<NapoliResident.Role> PARENTS = List.of(
            NapoliResident.Role.FAMILY_MOTHER, NapoliResident.Role.FAMILY_FATHER);

    static boolean temporary(NapoliResident npc) { return npc.entityTags().contains(PARENT); }

    static void prepare(ServerLevel city, NapoliMergellina.House home) {
        var corner = new BlockPos(home.x(), home.ground(), home.z());
        if (ChunkPos.rangeClosed(ChunkPos.containing(corner), ChunkPos.containing(corner.offset(home.width()-1, 0, home.depth()-1)))
                .anyMatch(c -> !city.areEntitiesActuallyLoadedAndTicking(c))) return;
        var nearby = city.getEntitiesOfClass(NapoliResident.class, new AABB(home.inside()).inflate(24),
                npc -> npc.isAlive() && PARENTS.contains(npc.role()) && home.contains(npc.returnPost()));
        for (int member = 0; member < 2; member++) {
            var role = PARENTS.get(member);
            if (nearby.stream().anyMatch(n -> n.role() == role)) continue;
            var id = UUID.nameUUIDFromBytes(("napuli:parent/" + home.id() + "/" + role.id()).getBytes(StandardCharsets.UTF_8));
            if (city.getEntity(id) != null) continue;
            var post = NapoliHouseholds.post(home, member);
            var place = List.of(post, post.north(), post.south(), post.east(), home.inside()).stream()
                    .filter(home::contains)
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

    private FamilyResidence() {}
}
