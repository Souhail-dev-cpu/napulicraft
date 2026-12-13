package dev.napuli;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** Cast for the opt-in speech test. The regular scene controller supplies the movement and packets. */
public record StreetConversationFixture(UUID first, UUID second, UUID guest, UUID runner) {
    public static StreetConversationFixture start(ServerLevel city) {
        var a = actor(city, 99, -81, 115, 16, "Chiara");
        var b = actor(city, 102, -81, 207, 17, "Fatou");
        var c = actor(city, 94, -83, 13, 16, "Sara");
        var d = actor(city, 108, -79, 10, 19, "Luca");
        c.setNoAi(true);
        d.setNoAi(true);
        NeighbourScenes.schedule(city, new NeighbourScenes.Conversation(a, b,
                StreetDialogue.Topic.PHONE.scripts.getFirst(), true, true, true));
        return new StreetConversationFixture(a.getUUID(), b.getUUID(), c.getUUID(), d.getUUID());
    }

    private static NapoliResident actor(ServerLevel city, int x, int z, int look, int age, String name) {
        var npc = NapoliResident.create(city, NapoliResident.Role.PASSERBY, new BlockPos(x, 140, z), 0);
        npc.setUUID(new UUID(look, look + 1));
        npc.setRosterLook(RosterAppearance.look(0,look));
        npc.setEmploymentAppearance(NapoliResident.Role.PASSERBY, look % 24);
        npc.setCivicAge(age);
        npc.setCustomName(Component.literal(name));
        city.addFreshEntity(npc);
        return npc;
    }
}
