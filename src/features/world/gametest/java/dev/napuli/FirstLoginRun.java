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

    @Override public void onInitialize() {
        if (Boolean.getBoolean("napuli.firstLoginTest"))
            ServerTickEvents.START_SERVER_TICK.register(this::checkLogin);
    }

    private void checkLogin(MinecraftServer server) {
        if (++ticks > 1200) throw new AssertionError("Login preparation timed out");
        if (visiting != null) {
            var home = StarterHomes.home(visiting);
            var city = visiting.level();
            var relatives = city.getEntitiesOfClass(NapoliResident.class,
                    new net.minecraft.world.phys.AABB(home.inside()).inflate(13),
                    n -> home.contains(n.returnPost()) && NapoliHouseholds.family(n.role()));
            for (var role : java.util.List.of(NapoliResident.Role.FAMILY_MOTHER,NapoliResident.Role.FAMILY_FATHER)) {
                var parents = relatives.stream().filter(n -> n.role()==role).toList();
                if (parents.isEmpty()) return;
                if (parents.size()!=1) throw new AssertionError("Duplicate parent at "+home.id());
            }
            if (!CityProperty.storageAllowed(visiting,home.inside()) || !CityProperty.storageAllowed(visiting,home.inside().above(4)))
                throw new AssertionError("Both floors must be part of the player's household");
            var origin = new net.minecraft.core.BlockPos(home.x(),home.ground(),home.z());
            var route = PlayerNavigator.walking(city,origin.offset(6,0,3),origin.offset(5,4,5),1024);
            if (!route.reached()) throw new AssertionError("Inaccessible bedroom at "+home.id());
            var base = origin.offset(5,0,1);
            for (int step=0;step<4;step++) if (!city.getBlockState(base.west(step).above(step)).is(net.minecraft.world.level.block.Blocks.SPRUCE_STAIRS))
                throw new AssertionError("Missing family stairs at "+home.id()+" step "+step);
            Napuli.LOGGER.info("[FIRSTLOGIN] Both parents, stairs and family storage verified at {}",home.id());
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
                Napuli.LOGGER.info("[FIRSTLOGIN] PASS: reconnect restored saved overworld position");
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
