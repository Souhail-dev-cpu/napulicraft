package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.serialization.Codec;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.dimension.LevelStem;

/** The dimension of the city: the real map at 1:1, see {@link RealNaplesGenerator}. */
public final class NapoliMap {
    public static final ResourceKey<Level> LEVEL = RealNaples.LEVEL;
    public static final ResourceKey<LevelStem> STEM = ResourceKey.create(Registries.LEVEL_STEM, LEVEL.identifier());
    public static final String PRIMARY_WORLD_MARKER = "napulicraft-primary-world";
    static final BlockPos CAFE = RealPlaces.shop("caffe").counter();
    static final BlockPos GALLERY = RealPlaces.point("galleria");
    static final BlockPos CRYPT = RealGrounds.Ground.SOTTERRANEA.at(20, 42, -119);
    static final BlockPos WATERFRONT = RealPlaces.point("lungomare");
    private static final AttachmentType<GlobalPos> RETURN = AttachmentRegistry.<GlobalPos>builder()
            .persistent(GlobalPos.CODEC).copyOnDeath().buildAndRegister(Napuli.id("napoli_return"));
    private static final AttachmentType<Boolean> TRACK_UNDERGROUND = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("track_underground"));
    public static final BlockPos ENTRANCE = RealPlaces.point("ingresso");
    private NapoliMap() {}

    static void register(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> d) {
        PrisonVisitorDesk.register(d);
        d.register(net.minecraft.commands.Commands.literal("napoli")
                .executes(c -> visit(c.getSource().getPlayerOrException()))
                .then(net.minecraft.commands.Commands.literal("sotterranea").executes(c -> trackUnderground(c.getSource().getPlayerOrException())))
                .then(Commands.literal("euro").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("soldi", IntegerArgument.integer(1, NapoliStreet.MAX_CASH))
                                .executes(c -> grantEuros(c.getSource().getPlayerOrException(), IntegerArgument.getInteger(c, "soldi")))))
                .then(net.minecraft.commands.Commands.literal("esci").executes(c -> leave(c.getSource().getPlayerOrException()))));
    }

    private static int grantEuros(ServerPlayer player, int amount) {
        if (!NapoliStreet.canCredit(player, amount)) {
            player.sendSystemMessage(Component.translatable("napuli.city.euro_limit", NapoliStreet.MAX_CASH));
            return 0;
        }
        NapoliStreet.credit(player, amount, "income", "/napoli euro");
        player.sendSystemMessage(Component.translatable("napuli.city.euro_granted", amount, NapoliStreet.cash(player)));
        return amount;
    }

    private static int trackUnderground(ServerPlayer player) {
        boolean active = !player.getAttachedOrElse(TRACK_UNDERGROUND, false);
        player.setAttached(TRACK_UNDERGROUND, active);
        NapoliNotice.show(player, Component.translatable("napuli.hud.obj." + (active ? "underground_entry" : "underground_off")));
        return 1;
    }

    static NapoliFactions.Objective undergroundObjective(ServerPlayer player) {
        if (player.level().dimension() != LEVEL || !player.getAttachedOrElse(TRACK_UNDERGROUND, false)) return null;
        boolean below = RealGrounds.underground(player.blockPosition()) && player.blockPosition().distSqr(CRYPT) < 70 * 70;
        return below ? new NapoliFactions.Objective("underground_crypt", CRYPT)
                : new NapoliFactions.Objective("underground_entry", RealPlaces.point("sotterranea"));
    }

    public static int visit(ServerPlayer player) {
        if (Carabinieri.isJailed(player) || Carabinieri.restrained(player)) return 0;
        if (player.level().dimension()==SalesRooms.LEVEL) return SalesRooms.exit(player,false)?1:0;
        if (PrisonCampus.inside(player.level())) return PrisonCampus.exitVisitor(player) ? 1 : 0;
        ServerLevel city = player.level().getServer().getLevel(LEVEL);
        if (city == null) {
            NapoliNotice.show(player, Component.translatable("napuli.city.unavailable"));
            return 0;
        }
        if (player.level().dimension() == LEVEL) {
            guide(player);
            return 1;
        }
        var origin = GlobalPos.of(player.level().dimension(), player.blockPosition());
        var entrance = safeNearby(city, ENTRANCE);
        if (entrance == null) {
            NapoliNotice.show(player, Component.translatable("napuli.city.unavailable"));
            return 0;
        }
        Music.stop(player);
        if (!player.teleportTo(city, entrance.getX() + 0.5, entrance.getY(), entrance.getZ() + 0.5,
                Set.of(), 0, 0, true)) return 0;
        rememberOrigin(player, origin);
        NapoliScenes.motorino(player);
        guide(player);
        return 1;
    }

    private static void guide(ServerPlayer player) {
        var key = player.level().getServer().overworld() == player.level() ? "napuli.city.guide_primary" : "napuli.city.guide";
        NapoliNotice.show(player, Component.translatable(key));
    }

    private static final AttachmentType<Boolean> WELCOMED = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("napoli_welcomed"));

    private static final java.util.Map<java.util.UUID, Integer> SEND_TO_NAPOLI = new java.util.HashMap<>();
    public static ServerPlayer.SavedPosition firstLoginPosition(net.minecraft.server.MinecraftServer server, java.util.UUID person) {
        if (!server.isSameThread()) return server.submit(() -> firstLoginPosition(server,person)).join();
        var city = server.getLevel(LEVEL);
        if (city == null) return ServerPlayer.SavedPosition.EMPTY;
        var home = StarterHomes.choose(city,person);
        var position = home == null ? NapoliMergellina.familyHome().street() : safeHomeSpawn(city,home);
        if (home == null) position = safeNearby(city, position);
        if (position == null) return ServerPlayer.SavedPosition.EMPTY;
        return new ServerPlayer.SavedPosition(java.util.Optional.of(LEVEL),
                java.util.Optional.of(net.minecraft.world.phys.Vec3.atBottomCenterOf(position)),
                java.util.Optional.of(new net.minecraft.world.phys.Vec2(180, 0)));
    }

    static void registerSpawn() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SEND_TO_NAPOLI.clear();
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.player;
            if (player.getAttachedOrElse(WELCOMED, false) || player.level().dimension() != LEVEL) return;
            StarterHomes.arrived(player);
            player.setAttached(WELCOMED, true);
            var home = StarterHomes.home(player);
            if (home == null) NapoliNotice.show(player,Component.translatable("napuli.mamma.waiting"));
            else if (home.contains(player.blockPosition()))
                NapoliNotice.show(player, Component.translatable("napuli.mamma.welcome",home.address()));
            guide(player);
        });
        // after a death without a bed you wake up in Napoli. Wait a moment: teleporting while the respawn
        // is still being set up makes the server add the player twice ("UUID already exists").
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
            if (alive || player.getRespawnConfig() != null || player.level().dimension() == LEVEL) return;
            SEND_TO_NAPOLI.put(player.getUUID(), player.level().getServer().getTickCount() + 10);
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (SEND_TO_NAPOLI.isEmpty()) return;
            var it = SEND_TO_NAPOLI.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                if (server.getTickCount() < e.getValue()) continue;
                it.remove();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null && p.isAlive() && (p.level().dimension() != LEVEL || !p.getAttachedOrElse(WELCOMED, false))) spawnAtHome(p);
            }
        });
    }

    static void spawnAtHome(ServerPlayer player) {
        var city = player.level().getServer().getLevel(LEVEL);
        if (city == null || player.isSpectator()) return;
        var owners = city.getAttachedOrElse(NapoliProperties.OWNERS, java.util.Map.of());
        var home = NapoliMergellina.PROPERTIES.stream()
                .filter(house -> player.getUUID().equals(owners.get(house.id()))).findFirst().orElse(null);
        if (home == null && !player.getAttachedOrElse(Situazioni.FIRST_HOME_BOUGHT, false))
            home = StarterHomes.home(player);
        BlockPos at = home == null ? safeNearby(city, ENTRANCE) : safeHomeSpawn(city, home);
        if (at == null) return;
        var origin = GlobalPos.of(player.level().dimension(), player.blockPosition());
        Music.stop(player);
        if (!player.teleportTo(city, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 180, 0, true)) return;
        rememberOrigin(player, origin);
        boolean first = !player.getAttachedOrElse(WELCOMED, false);
        player.setAttached(WELCOMED, true);
        if (first && home != null && home.equals(StarterHomes.home(player)))
            NapoliNotice.show(player, Component.translatable("napuli.mamma.welcome",home.address()));
    }

    static void rememberOrigin(ServerPlayer player, GlobalPos origin) {
        if (origin.dimension() == LEVEL) return;
        player.setAttached(RETURN, origin);
        player.removeAttached(RealNaples.BACK);
    }

    static boolean safeStanding(ServerLevel city, BlockPos pos) {
        var floor = pos.below();
        return city.getWorldBorder().isWithinBounds(pos)
                && city.getFluidState(pos).isEmpty() && city.getFluidState(pos.above()).isEmpty()
                && city.getFluidState(floor).isEmpty()
                && city.getBlockState(pos).getCollisionShape(city,pos).isEmpty()
                && city.getBlockState(pos.above()).getCollisionShape(city,pos.above()).isEmpty()
                && city.getBlockState(floor).isFaceSturdy(city,floor,net.minecraft.core.Direction.UP)
                && !city.getBlockState(floor).is(Blocks.MAGMA_BLOCK)
                && !city.getBlockState(pos).is(net.minecraft.tags.BlockTags.FIRE)
                && !city.getBlockState(pos.above()).is(net.minecraft.tags.BlockTags.FIRE);
    }

    static BlockPos safeNearby(ServerLevel level, BlockPos center) {
        for (var candidate : BlockPos.withinManhattan(center, 5)) {
            if (Math.abs(candidate.getY() - center.getY()) <= 2 && safeStanding(level, candidate)) return candidate.immutable();
        }
        return null;
    }

    private static BlockPos safeHomeSpawn(ServerLevel city, NapoliMergellina.House house) {
        BlockPos foyer = house.inside();
        for (int radius = 0; radius <= 6; radius++) {
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                var pos = foyer.offset(dx, 0, dz);
                if (!house.contains(pos)) continue;
                if (safeStanding(city,pos)) return pos;
            }
        }
        return safeNearby(city, house.street());
    }

    static int leave(ServerPlayer player) {
        if (player.level().dimension()==SalesRooms.LEVEL) return SalesRooms.exit(player,false)?1:0;
        if (PrisonCampus.inside(player.level())) return PrisonCampus.exitVisitor(player) ? 1 : 0;
        if (player.level().dimension() != LEVEL) return 0;
        if (Carabinieri.isJailed(player) || Carabinieri.restrained(player)) {
            player.sendOverlayMessage(Component.translatable("napuli.prison.custody"));
            return 0;
        }
        var server = player.level().getServer();
        if (server.overworld() == player.level()) {
            player.sendSystemMessage(Component.translatable("napuli.city.primary_no_exit"));
            return 0;
        }
        var origin = player.getAttached(RETURN);
        if (origin == null) origin = player.getAttached(RealNaples.BACK);
        ServerLevel destination = origin == null ? null : server.getLevel(origin.dimension());
        BlockPos spawn = destination == null || destination == player.level() ? null : safeNearby(destination, origin.pos());
        if (spawn == null) {
            destination = server.overworld();
            spawn = safeNearby(destination, returnSpawn(destination));
            if (spawn == null) {
                NapoliNotice.show(player, Component.translatable("napuli.city.unavailable"));
                return 0;
            }
        }
        Music.stop(player);
        if (!player.teleportTo(destination, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                Set.of(), 0, 0, true)) return 0;
        player.removeAttached(RETURN);
        player.removeAttached(RealNaples.BACK);
        return 1;
    }

    private static BlockPos returnSpawn(ServerLevel level) {
        var data = level.getRespawnData();
        if (data.globalPos().dimension() == level.dimension()) return data.pos();
        return level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.ZERO);
    }

}
