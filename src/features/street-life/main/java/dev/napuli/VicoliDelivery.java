package dev.napuli;

import com.mojang.serialization.Codec;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;

/** Dispatches one existing citizen and keeps the player's parcel until a physical hand-off. */
final class VicoliDelivery {
    private static final String LEGACY_CONTACT = "napuli_market_contact";
    private static final AttachmentType<UUID> CONTACT = AttachmentRegistry.<UUID>builder()
            .persistent(UUIDUtil.CODEC).copyOnDeath().buildAndRegister(Napuli.id("market_delivery_resident"));
    private static final AttachmentType<UUID> CUSTOMER = AttachmentRegistry.<UUID>builder()
            .persistent(UUIDUtil.CODEC).buildAndRegister(Napuli.id("market_delivery_customer"));
    private static final AttachmentType<Long> MISSING_SINCE = AttachmentRegistry.create(Napuli.id("market_delivery_unavailable"));
    private static final AttachmentType<Boolean> ARRIVED = AttachmentRegistry.create(Napuli.id("market_delivery_arrived"));

    static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(city -> {
            if (city.dimension() != NapoliMap.LEVEL || city.getGameTime() % 40 != 0) return;
            for (var player : city.players()) if (available(player)) assign(player);
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(entity instanceof NapoliResident courier)) return InteractionResult.PASS;
            var owner = courier.getAttached(CUSTOMER);
            if (owner == null && !courier.entityTags().contains(LEGACY_CONTACT)) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer customer)) return InteractionResult.PASS;
            if (!customer.getUUID().equals(owner) && !courier.getUUID().equals(legacyIdentity(customer)))
                return InteractionResult.PASS;
            if (CityCompanion.inCity(customer)) receive(customer, courier);
            return InteractionResult.SUCCESS;
        });
    }

    static void status(ServerPlayer player) {
        if (!VicoliMarket.hasParcel(player)) {
            feedback(player, "no_order");
            return;
        }
        var courier = available(player) ? assign(player) : null;
        if (courier == null) feedback(player, "waiting");
        else if (courier.distanceToSqr(player) <= 16 && player.hasLineOfSight(courier)) feedback(player, "nearby");
        else feedback(player, "approaching", courier.getDisplayName(), (int)Math.ceil(courier.distanceTo(player)));
    }

    private static void feedback(ServerPlayer player, String key, Object... args) {
        Phones.feedback(player, CityText.t("phone.delivery_" + key, args));
    }

    private static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && VicoliMarket.hasParcel(player)
                && !Carabinieri.isJailed(player) && !Carabinieri.restrained(player);
    }

    private static UUID legacyIdentity(ServerPlayer player) {
        return UUID.nameUUIDFromBytes(("napuli_market/" + player.getUUID()).getBytes(StandardCharsets.UTF_8));
    }

    static NapoliResident assign(ServerPlayer player) {
        var city = player.level();
        var assigned = player.getAttached(CONTACT);
        if (assigned != null) {
            if (city.getEntity(assigned) instanceof NapoliResident existing && existing.isAlive()
                    && player.getUUID().equals(existing.getAttached(CUSTOMER)) && existing.distanceToSqr(player) < 112 * 112) {
                player.removeAttached(MISSING_SINCE);
                return existing;
            }
            long now = city.getGameTime();
            long missing = player.getAttachedOrCreate(MISSING_SINCE, () -> now);
            if (now - missing < 240) return null;
            player.removeAttached(MISSING_SINCE);
            player.removeAttached(CONTACT);
        }
        if (city.getEntity(legacyIdentity(player)) instanceof NapoliResident existing && existing.isAlive()) {
            existing.setNoAi(false);
            assign(player, existing);
            return existing;
        }
        var meeting = meeting(player);
        if (meeting == null) return null;
        var candidates = city.getEntitiesOfClass(NapoliResident.class, player.getBoundingBox().inflate(45, 10, 45),
                npc -> eligible(city, npc) && npc.distanceToSqr(player) >= 12*12);
        return candidates.stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(6)
                .filter(npc -> PlayerNavigator.search(city, npc.blockPosition(), meeting, 1800).reached())
                .findFirst().map(npc -> {
                    assign(player, npc);
                    return npc;
                }).orElse(null);
    }

    static boolean receive(ServerPlayer player, NapoliResident courier) {
        if (!available(player) || courier.level() != player.level() || player.distanceToSqr(courier)>16
                || !player.hasLineOfSight(courier)) return false;
        if (!player.getUUID().equals(courier.getAttached(CUSTOMER))
                && !(courier.entityTags().contains(LEGACY_CONTACT) && courier.getUUID().equals(legacyIdentity(player)))) return false;
        if (!VicoliMarket.handOver(player)) return false;
        player.removeAttached(CONTACT);
        clear(courier);
        return true;
    }

    private static boolean eligible(ServerLevel city, NapoliResident npc) {
        return npc.isAlive() && !npc.isNoAi() && !npc.isPassenger() && !npc.isSleeping() && !npc.isBaby()
                && npc.ageInYears(city) >= NapoliCivicLife.ADULT_AGE
                && !delivering(npc) && !RoadsideMechanic.assigned(npc) && !PhoneServices.temporary(npc)
                && !Carabinieri.npcJailed(npc)
                && switch (npc.role()) {
                    case PASSERBY, SHIFT_WORKER, CIVIC_MAN, CIVIC_WOMAN -> true;
                    default -> false;
                };
    }

    static boolean delivering(NapoliResident npc) { return npc.hasAttached(CUSTOMER); }

    private static void assign(ServerPlayer player, NapoliResident courier) {
        player.setAttached(CONTACT, courier.getUUID());
        courier.setAttached(CUSTOMER, player.getUUID());
        courier.removeAttached(ARRIVED);
        CityMovement.stand(courier);
    }

    private static BlockPos meeting(ServerPlayer player) {
        var city = player.level();
        var feet = player.blockPosition();
        var home = CityLivingHomes.at(feet);
        if (home != null && PlayerNavigator.free(city, home.approach(1))) return home.approach(1);
        if (!CityProperty.home(city,feet) && PlayerNavigator.free(city,feet)) return feet;
        return PhoneServices.streetStop(city, feet);
    }

    static boolean tick(NapoliResident courier, ServerLevel city) {
        var id = courier.getAttached(CUSTOMER);
        if (id == null) return false;
        var player = city.getServer().getPlayerList().getPlayer(id);
        if (player == null || player.level() != city) return false;
        if (!VicoliMarket.hasParcel(player) || !courier.getUUID().equals(player.getAttached(CONTACT))) {
            clear(courier);
            return false;
        }
        if (!available(player)) return false;
        if ((courier.tickCount + courier.getId()) % 12 != 0) return true;
        if (courier.distanceToSqr(player) <= 9 && courier.hasLineOfSight(player)) {
            courier.getNavigation().stop();
            courier.getLookControl().setLookAt(player, 30, 30);
            if (!courier.hasAttached(ARRIVED)) {
                courier.setAttached(ARRIVED, true);
                feedback(player, "nearby");
            }
            return true;
        }
        var goal = meeting(player);
        if (goal != null) {
            var citizen = NapoliCivicLife.profile(city, courier.getUUID());
            if (citizen == null || !CityMobility.commute(courier, city, citizen, goal))
                CityDomestic.move(courier, walkingGoal(city, courier, goal));
        }
        return true;
    }

    private static BlockPos walkingGoal(ServerLevel city, NapoliResident courier, BlockPos goal) {
        var path = courier.getNavigation().createPath(goal, 0);
        if (path != null && path.canReach()) return goal;
        var steps = PlayerNavigator.search(city, courier.blockPosition(), goal, 1500).path();
        return steps.size()>1 ? steps.get(Math.min(5,steps.size()-1)) : CityRoutines.localGoal(city,courier,goal);
    }

    private static void clear(NapoliResident courier) {
        courier.removeAttached(CUSTOMER);
        courier.removeAttached(ARRIVED);
        courier.removeTag(LEGACY_CONTACT);
        courier.getNavigation().stop();
    }

    private VicoliDelivery() {}
}
