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

    @Override public void onInitialize() {
        if (Boolean.getBoolean("napuli.firstLoginTest"))
            ServerTickEvents.START_SERVER_TICK.register(this::checkLogin);
    }

    private void checkLogin(MinecraftServer server) {
        if (++ticks > 1200) throw new AssertionError("Login preparation timed out");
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
                if (!player.teleportTo(server.overworld(), 8.5, 96, 8.5, Set.of(), 0, 0, false))
                    throw new AssertionError("Failed to prepare reconnect fixture");
                reconnect = true;
            }
        } finally {
            server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
            task.close();
            task = null;
        }
    }
}
