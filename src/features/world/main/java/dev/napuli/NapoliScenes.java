package dev.napuli;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;

public final class NapoliScenes {
    private static final AttachmentType<Visits> VISITS = AttachmentRegistry.create(Napuli.id("city_visits"));
    private static final Map<ServerLevel, Long> NEXT_MOTORINO = new WeakHashMap<>();
    private static final int RIDE_RANGE = 32;
    private static final NapoliResident.Role[] RIDERS = {
            NapoliResident.Role.GENNARO, NapoliResident.Role.CIRO, NapoliResident.Role.ENZO
    };

    private static final class Visits {
        long crypt;
        long cryptWarning;
        long galleria;
        long water;
        long cafe;
        long greetings;
    }

    private NapoliScenes() {}

    static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(NapoliMap.LEVEL);
        if (level == null) return;
        boolean streetTick = server.getTickCount() % 20 == 0;
        NapoliStreetMemes.tick(level, streetTick);
        if (!streetTick) return;
        long now = level.getGameTime();
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.level() != level) NapoliStreet.resetWeightOutside(player);
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            NapoliStreet.tick(level, player, now);
            BlockPos pos = player.blockPosition();
            Visits visits = player.getAttachedOrCreate(VISITS, Visits::new);
            if (now >= NEXT_MOTORINO.getOrDefault(level, 0L) && level.canSeeSky(pos)) {
                motorino(player);
            }
            boolean inCrypt = RealGrounds.underground(pos) && pos.distSqr(NapoliMap.CRYPT) < 100;
            if (!inCrypt) visits.cryptWarning = 0;
            else if (now >= visits.crypt) {
                if (visits.cryptWarning == 0) {
                    visits.cryptWarning = now + 20;
                    player.sendOverlayMessage(Component.translatable("napuli.horror.crypt_warning"));
                    var point = NapoliMap.CRYPT;
                    CityEffects.sound(level,null, point, SoundEvents.AMETHYST_CLUSTER.hitSound().orElseThrow().value(), SoundSource.AMBIENT, 0.65f, 0.6f);
                    CityEffects.particles(level,ParticleTypes.SOUL, point.getX() + 0.5, point.getY() + 0.4, point.getZ() + 0.5,
                            12, 0.2, 0.2, 0.2, 0.025);
                } else if (now >= visits.cryptWarning) {
                    visits.cryptWarning = 0;
                    visits.crypt = now + 20 * 55;
                    folklore(player, NapoliResident.Role.ANIMA);
                }
            }
            if (now >= visits.water && pos.distSqr(NapoliMap.WATERFRONT) < 150 && !level.isBrightOutside()) {
                visits.water = now + 20 * 90;
                folklore(player, NapoliResident.Role.PARTENOPE);
            }
            if (pos.distSqr(NapoliMap.GALLERY) < 81 && now >= visits.galleria && !level.isBrightOutside()) {
                visits.galleria = now + 20 * 100;
                folklore(player, NapoliResident.Role.MBRIANA);
            }
            if (pos.distSqr(NapoliMap.CAFE) < 20 && now >= visits.cafe && level.isBrightOutside()) {
                visits.cafe = now + 20 * 110;
                player.sendSystemMessage(Component.translatable("napuli.meme.cafe"));
                CityEffects.sound(level,null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.AMBIENT, 0.55f, 1.2f);
            }
            if (now >= visits.greetings) {
                for (NapoliResident npc : level.getEntitiesOfClass(NapoliResident.class, player.getBoundingBox().inflate(4))) {
                    if (!npc.role().social()) continue;
                    var bond = NapoliDialogue.bond(player, npc.role());
                    if (bond.interest() < 35) continue;
                    NpcSpeech.say(player,npc,Component.translatable("napuli.dialog." + npc.role().id() + ".approach", player.getName()));
                    visits.greetings = now + 20 * 95;
                    break;
                }
            }
        }
    }

    private record Lane(BlockPos start, float yaw) {}
    /** a street near the player that runs past him */
    private static Lane lane(BlockPos player) {
        Lane best = null;
        double nearest = 12;
        for (var node : CityRoutes.roads(player, 34)) {
            var start = node.position();
            double away = Math.sqrt(start.distSqr(player));
            if (away < 11 || Math.abs(start.getY() - player.getY()) > 5) continue;
            for (var next : CityRoutes.neighbours(node)) {
                double dx = next.x() - node.x(), dz = next.z() - node.z(), length = Math.hypot(dx, dz);
                double along = ((player.getX() - node.x()) * dx + (player.getZ() - node.z()) * dz) / length;
                double aside = Math.abs((player.getX() - node.x()) * dz - (player.getZ() - node.z()) * dx) / length;
                if (along < 6 || aside >= nearest) continue;
                nearest = aside;
                best = new Lane(start, (float) Math.toDegrees(Math.atan2(-dx, dz)));
            }
        }
        return best;
    }

    public static int motorino(ServerPlayer observer) {
        ServerLevel level = observer.level();
        if (level.dimension() != NapoliMap.LEVEL || observer.isSpectator()) return 0;
        long now = level.getGameTime();
        if (now < NEXT_MOTORINO.getOrDefault(level, 0L) || ParadeCustody.busy(level)) return 0;
        var lane = lane(observer.blockPosition());
        if (lane == null) return 0;
        BlockPos start = lane.start();
        float yaw = lane.yaw();
        level.getChunkAt(start);
        Motorino bike = Napuli.MOTORINO.create(level, EntitySpawnReason.EVENT);
        if (bike == null) return 0;
        bike.snapTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, yaw, 0);
        bike.startParade();
        // sometimes they're good boys with helmets on; mostly not (and then the carabinieri may stop them)
        boolean helmets = level.getRandom().nextFloat() < 0.3f;
        for (NapoliResident.Role role : RIDERS) {
            NapoliResident rider = NapoliResident.create(level, role, start, yaw);
            rider.setNoAi(true);
            if (helmets) rider.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(Napuli.CASCO));
            if (!rider.startRiding(bike, true, false)) {
                Napuli.LOGGER.warn("The motorino refused rider {}", role);
                return 0;
            }
        }
        if (!level.tryAddFreshEntityWithPassengers(bike)) {
            Napuli.LOGGER.warn("Could not spawn the motorino group at {}", start);
            return 0;
        }
        NEXT_MOTORINO.put(level, now + 20 * 75L);

        List<ServerPlayer> listeners = level.getPlayers(p -> !p.isSpectator() && p.distanceToSqr(bike) <= RIDE_RANGE * RIDE_RANGE);
        // the song plays from the scooter itself (station PARADE), so it moves with the boys and stops when they vanish
        for (ServerPlayer player : listeners) {
            if (Music.current(player) != null) Music.stop(player);
            for (var passenger : bike.getPassengers()) if (passenger instanceof NapoliResident rider && (rider.role()==NapoliResident.Role.ENZO || rider.role()==NapoliResident.Role.GENNARO))
                NpcSpeech.say(player,rider,Component.translatable("napuli.meme.motorino."+rider.role().id()));
        }
        CityEffects.sound(level,null, start, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 0.95f, 0.75f);
        Napuli.LOGGER.info("Napoli motorino started: {} riders, {} listeners", bike.getPassengers().size(), listeners.size());
        return 1;
    }

    static void folklore(ServerPlayer player, NapoliResident.Role role) {
        ServerLevel level = player.level();
        boolean charm = player.getMainHandItem().is(Napuli.CORNICELLO) || player.getOffhandItem().is(Napuli.CORNICELLO);
        BlockPos point;
        switch (role) {
            case ANIMA -> point = NapoliMap.CRYPT;
            case PARTENOPE -> point = NapoliMap.WATERFRONT;
            case MBRIANA -> point = NapoliMap.GALLERY.offset(4, 0, -4);
            default -> throw new IllegalArgumentException(role.toString());
        }
        level.getChunkAt(point);
        float yaw = switch (role) {
            case ANIMA -> 0;
            case MBRIANA -> 90;
            default -> 180;
        };
        var spirit = NapoliResident.spawn(level, role, point, yaw);
        player.sendSystemMessage(Component.translatable("napuli.folklore." + role.id()));
        CityEffects.particles(level,ParticleTypes.SOUL, spirit.getX(), spirit.getY() + 1, spirit.getZ(), 18, 0.45, 0.7, 0.45, 0.035);
        switch (role) {
            case MBRIANA -> {
                CityEffects.sound(level,null, point, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1, 0.75f);
                player.removeEffect(MobEffects.DARKNESS);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
            }
            case PARTENOPE -> {
                CityEffects.sound(level,null, point, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.AMBIENT, 1.1f, 0.55f);
                Music.play(player, Music.Situation.NOTTE);
                if (!charm) player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0));
            }
            case ANIMA -> {
                CityEffects.sound(level,null, point, SoundEvents.SOUL_ESCAPE.value(), SoundSource.AMBIENT, 1.2f, 0.75f);
                if (!charm) {
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 0));
                }
            }
            default -> throw new IllegalArgumentException(role.toString());
        }
        if (charm && role != NapoliResident.Role.MBRIANA)
            NapoliNotice.show(player, Component.translatable("napuli.folklore.charm"));
    }

    static void answerSpirit(ServerPlayer player, NapoliResident spirit) {
        var level = player.level();
        switch (spirit.role()) {
            case ANIMA -> {
                var hand = player.getMainHandItem().is(net.minecraft.world.item.Items.CANDLE)
                        ? player.getMainHandItem() : player.getOffhandItem();
                if (!hand.is(net.minecraft.world.item.Items.CANDLE)) {
                    player.sendOverlayMessage(Component.translatable("napuli.horror.anima_offer"));
                    return;
                }
                if (!player.isCreative()) hand.shrink(1);
                player.removeEffect(MobEffects.SLOWNESS);
                player.removeEffect(MobEffects.DARKNESS);
            }
            case PARTENOPE -> {
                player.removeEffect(MobEffects.SLOWNESS);
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 20 * 25, 0));
            }
            case MBRIANA -> {
                player.removeEffect(MobEffects.DARKNESS);
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 30, 0));
            }
            default -> { return; }
        }
        CityEffects.particles(level,ParticleTypes.SOUL, spirit.getX(), spirit.getY() + 1, spirit.getZ(),
                24, 0.32, 0.5, 0.32, 0.03);
        CityEffects.sound(level,null, spirit.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.8f, 1.1f);
        NapoliNotice.show(player, Component.translatable("napuli.horror.answer_" + spirit.role().id()));
        spirit.discard();
    }

    static void removeRiders(Motorino bike) {
        for (Entity rider : List.copyOf(bike.getPassengers())) {
            if (rider instanceof NapoliResident) rider.discard();
        }
    }
}
