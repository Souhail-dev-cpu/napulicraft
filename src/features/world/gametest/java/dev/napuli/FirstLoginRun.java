package dev.napuli;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;

public final class FirstLoginRun implements ModInitializer {
    private final GameProfile profile = new GameProfile(UUID.randomUUID(), "FirstLoginTest");
    private PrepareSpawnTask task;
    private boolean reconnect;
    private int ticks;
    private net.minecraft.server.level.ServerPlayer visiting;
    private EmbeddedChannel activeChannel;
    private NapoliMergellina.House assignedHome;

    @Override public void onInitialize() {
        if (Boolean.getBoolean("napuli.firstLoginTest"))
            ServerTickEvents.START_SERVER_TICK.register(this::checkLogin);
    }

    private void checkLogin(MinecraftServer server) {
        if (++ticks > 1200) throw new AssertionError("Login preparation timed out");
        if (visiting != null) {
            var home = StarterHomes.home(visiting);
            var city = visiting.level();
            var bounds = CityProperty.bounds(home);
            var relatives = city.getEntitiesOfClass(NapoliResident.class,
                    net.minecraft.world.phys.AABB.encapsulatingFullBlocks(bounds.min(),bounds.max()),
                    n -> n.isAlive() && home.contains(n.blockPosition()) && home.contains(n.returnPost()) && NapoliHouseholds.family(n.role()));
            for (var role : java.util.List.of(NapoliResident.Role.FAMILY_MOTHER,NapoliResident.Role.FAMILY_FATHER)) {
                var parents = relatives.stream().filter(n -> n.role()==role).toList();
                if (parents.isEmpty()) return;
                if (parents.size()!=1) throw new AssertionError("Duplicate parent at "+home.id());
            }
            var fridge = CityLivingHomes.use(home, CityLivingHomes.Furniture.FRIDGE);
            var wardrobe = CityLivingHomes.use(home, CityLivingHomes.Furniture.WARDROBE);
            if (!CityProperty.storageAllowed(visiting, fridge.block()) || !CityProperty.storageAllowed(visiting, wardrobe.block()))
                throw new AssertionError("The family's kitchen and bedroom must be accessible");
            if (!CityAccessibility.connected(city, home.entrance(), home.inside()))
                throw new AssertionError("The landing must lead inside " + home.id());
            for (var point : CityLivingHomes.points(home)) {
                if (!CityAccessibility.connected(city, home.inside(), point.stand()))
                    throw new AssertionError("Unreachable " + point.furniture() + " in " + home.id());
            }
            Napuli.LOGGER.info("[FIRSTLOGIN] Both parents, apartment access and family storage verified at {}",home.id());
            if (!visiting.teleportTo(server.overworld(),8.5,96,8.5,Set.of(),0,0,false))
                throw new AssertionError("Failed to prepare reconnect fixture");
            server.getPlayerList().remove(visiting);
            activeChannel.finishAndReleaseAll();
            visiting = null;
            reconnect = true;
            return;
        }
        if (task == null) {
            task = new PrepareSpawnTask(server, new NameAndId(profile));
            task.start(packet -> {});
        }
        if (!task.tick()) return;
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        var player = task.spawnPlayer(connection, CommonListenerCookie.createInitial(profile, false));
        try {
            if (reconnect) {
                if (player.level() != server.overworld() || player.position().distanceToSqr(8.5, 96, 8.5) > .01)
                    throw new AssertionError("Reconnect lost the saved dimension or position");
                if (!assignedHome.equals(StarterHomes.home(player)))
                    throw new AssertionError("Reconnect lost the family home");
                // This test reuses its world with a new UUID on each run. Free just that reservation.
                var city = server.getLevel(NapoliMap.LEVEL);
                var families = new java.util.HashMap<>(city.getAttached(StarterHomes.FAMILIES));
                families.remove(assignedHome.id(),player.getUUID());
                city.setAttached(StarterHomes.FAMILIES,java.util.Map.copyOf(families));
                Napuli.LOGGER.info("[FIRSTLOGIN] PASS: reconnect restored saved overworld position and family home");
                server.halt(false);
            } else {
                if (player.level().dimension() != NapoliMap.LEVEL || !StarterHomes.inside(player,player.blockPosition()))
                    throw new AssertionError("First connection did not spawn in the family home");
                var assigned = StarterHomes.home(player);
                var other = StarterHomes.choose(player.level(),UUID.randomUUID());
                if (assigned == null || !player.getUUID().equals(player.level().getAttachedOrElse(StarterHomes.FAMILIES,java.util.Map.of()).get(assigned.id()))
                        || other == null || assigned.equals(other) || NapoliProperties.owner(player.level(),other)!=null)
                    throw new AssertionError("Two co-op profiles must get separate free homes");
                Napuli.LOGGER.info("[FIRSTLOGIN] Family homes: {} and {}",assigned.id(),other.id());
                Napuli.LOGGER.info("[FIRSTLOGIN] Direct login in family home at {}", player.position());
                assignedHome = assigned;
                visiting = player;
                activeChannel = channel;
            }
        } finally {
            if (visiting==null) {
                server.getPlayerList().remove(player);
                channel.finishAndReleaseAll();
            }
            task.close();
            task = null;
        }
    }
}
