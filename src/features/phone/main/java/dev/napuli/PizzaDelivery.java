package dev.napuli;

import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import static dev.napuli.CityText.t;

/** The order is persistent. The driver, scooter and cargo are recreated together after restart. */
final class PizzaDelivery {
    private enum Phase { OUTBOUND, UNPACK, HANDOVER, REBOARD, RETURN }

    private static final BlockPos TOTONNO = RealPlaces.shop("totonno").street();
    private static final BlockPos MEGARIDE = RealPlaces.shop("megaride").street();
    private static final AttachmentType<Run> RUN = AttachmentRegistry.create(Napuli.id("pizza_scooter_trip"));
    private static final AttachmentType<UUID> BIKE = AttachmentRegistry.create(Napuli.id("pizza_courier_scooter"));
    private static final AttachmentType<Long> RETRY = AttachmentRegistry.create(Napuli.id("pizza_dispatch_retry"));

    private static final class Run {
        final UUID owner, courier;
        final BlockPos depot, pickup;
        final long expires;
        ItemStack cargo = new ItemStack(Napuli.PIZZA);
        Phase phase = Phase.OUTBOUND;
        long openedAt = -1;
        boolean announced;

        Run(UUID owner, UUID courier, BlockPos depot, BlockPos pickup, long expires) {
            this.owner = owner;
            this.courier = courier;
            this.depot = depot;
            this.pickup = pickup;
            this.expires = expires;
        }
    }

    static BlockPos nearest(ServerPlayer player) {
        var city = player.level();
        var at = player.blockPosition();
        var best = RealPlaces.shop("pizzeria").street();
        if (TOTONNO.distSqr(at) < best.distSqr(at)) best = TOTONNO;
        if (MEGARIDE.distSqr(at) < best.distSqr(at)) best = MEGARIDE;
        var registered = CityVenues.nearest(city, at, "pizzeria", 8192);
        if (registered != null && registered.distSqr(at) < best.distSqr(at)) best = registered;
        for (var district : DistrictLife.districts()) {
            var entrance = district.business().entrance();
            if (entrance.distSqr(at) < best.distSqr(at)) best = entrance;
        }
        return best;
    }

    static void dispatch(ServerPlayer player) {
        var order = player.getAttached(PhoneServices.PIZZA);
        if (order == null) return;
        var city = player.level();
        long now = city.getGameTime();
        if (now < player.getAttachedOrElse(RETRY, 0L) || city.getEntity(order.id()) != null) return;
        long clock = city.getOverworldClockTime();
        if (clock < order.due() - PhoneServices.PIZZA_DELAY / 2) return;
        if (clock > order.due() + 6000) {
            player.removeAttached(PhoneServices.PIZZA);
            Phones.feedback(player, t("phone.service.no_access"));
            return;
        }
        player.setAttached(RETRY, now + 60);
        var pizzeria = order.pizzeria().equals(BlockPos.ZERO) ? nearest(player) : order.pizzeria();
        RoadDriving.keepServiceArea(city, pizzeria);
        if (!city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(pizzeria))) return;
        var pickup = PhoneServices.roadStop(city, player.blockPosition(), pizzeria, VehicleCabin.SCOOTER);
        if (pickup == null) return;
        var depot = PhoneServices.roadStop(city, pizzeria, pickup.position(), VehicleCabin.SCOOTER);
        if (depot == null) return;
        RoadDriving.keepServiceArea(city, depot.position());
        if (!city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(depot.position()))) return;
        var bike = Napuli.MOTORINO.create(city, EntitySpawnReason.EVENT);
        if (bike == null) return;
        var at = Vec3.atBottomCenterOf(depot.position());
        bike.configureDelivery();
        bike.setCustomName(t("phone.service.pizza_scooter"));
        bike.setCustomNameVisible(true);
        bike.snapTo(at.x, at.y, at.z, depot.facing().toYRot(), 0);
        var courier = NapoliResident.create(city, NapoliResident.Role.SHIFT_WORKER, depot.position(), depot.facing().toYRot());
        courier.setUUID(order.id());
        courier.addTag(PhoneServices.COURIER);
        courier.addTag(PhoneServices.OWNER + player.getUUID());
        courier.setCustomName(t("phone.service.courier"));
        courier.setDropChance(EquipmentSlot.MAINHAND, 0);
        bike.setAttached(RUN, new Run(player.getUUID(), courier.getUUID(), depot.position(), pickup.position(), now + 7200));
        courier.setAttached(BIKE, bike.getUUID());
        if (!city.addFreshEntity(bike) || !city.addFreshEntity(courier) || !courier.startRiding(bike, true, false)) {
            courier.discard();
            bike.discard();
        }
    }

    static boolean mayRide(Motorino bike, Entity rider) {
        var run = bike.getAttached(RUN);
        return run != null && rider.getUUID().equals(run.courier) && bike.getPassengers().isEmpty();
    }

    static boolean tick(Motorino bike, ServerLevel city) {
        if (!bike.deliveryScooter()) return false;
        var run = bike.getAttached(RUN);
        if (run == null || !(city.getEntity(run.courier) instanceof NapoliResident courier) || !courier.isAlive()) {
            bike.discard();
            return true;
        }
        long now = city.getGameTime();
        var owner = city.getServer().getPlayerList().getPlayer(run.owner);
        var order = owner == null ? null : owner.getAttached(PhoneServices.PIZZA);
        boolean waiting = run.phase.ordinal() <= Phase.HANDOVER.ordinal();
        if (now >= run.expires) {
            if (waiting && order != null && order.id().equals(run.courier)) {
                owner.removeAttached(PhoneServices.PIZZA);
                Phones.feedback(owner, t("phone.service.no_access"));
            }
            finish(bike, courier);
            return true;
        }
        if (waiting && (owner == null || owner.level() != city || !owner.isAlive() || owner.isSpectator()
                || order == null || !order.id().equals(run.courier))) {
            bike.deliveryBoxOpen(false);
            courier.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            run.phase = Phase.REBOARD;
        }
        switch (run.phase) {
            case OUTBOUND -> {
                if (courier.getVehicle() != bike) { finish(bike, courier); break; }
                var result = RoadDriving.serviceTrip(bike, city, run.pickup, RoadDriving.DELIVERY_SPEED, 1.4);
                boolean blocked = result == RoadDriving.Result.WAITING && RoadDriving.stoppedFor(bike, now, 480);
                if (result == RoadDriving.Result.ARRIVED || blocked && bike.distanceToSqr(owner) < 12 * 12) {
                    var rear = besideBike(city, bike);
                    if (rear != null) {
                        courier.stopRiding();
                        // Set the dismount position next to the scooter, outside its collision box.
                        var feet = Vec3.atBottomCenterOf(rear);
                        courier.snapTo(feet.x, feet.y, feet.z, bike.getYRot(), 0);
                        run.phase = Phase.UNPACK;
                        break;
                    }
                }
                if (blocked) {
                    owner.removeAttached(PhoneServices.PIZZA);
                    Phones.feedback(owner, t("phone.service.no_access"));
                    run.phase = Phase.RETURN;
                }
            }
            case UNPACK -> {
                RoadDriving.stop(bike);
                if (run.openedAt < 0) {
                    run.openedAt = now;
                    bike.deliveryBoxOpen(true);
                    courier.getLookControl().setLookAt(bike, 30, 30);
                    courier.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                } else if (now - run.openedAt >= 16) {
                    courier.setItemSlot(EquipmentSlot.MAINHAND, run.cargo);
                    run.cargo = ItemStack.EMPTY;
                    bike.deliveryBoxOpen(false);
                    run.phase = Phase.HANDOVER;
                }
            }
            case HANDOVER -> {
                if (courier.distanceToSqr(owner) > 9 || !courier.hasLineOfSight(owner)) {
                    if (now % 10 == 0) CityDomestic.move(courier, CityRoutines.localGoal(city, courier, owner.blockPosition()));
                } else {
                    courier.getNavigation().stop();
                    courier.getLookControl().setLookAt(owner, 30, 30);
                    if (city.getOverworldClockTime() >= order.due() && !run.announced) {
                        run.announced = true;
                        NpcSpeech.say(owner, courier, t("phone.service.pizza_pay", PhoneServices.PIZZA_PRICE));
                        Phones.feedback(owner, t("phone.service.pizza_arrived", PhoneServices.PIZZA_PRICE));
                    }
                }
            }
            case REBOARD -> {
                if (courier.getVehicle() == bike || courier.distanceToSqr(bike) <= 6.25
                        && courier.hasLineOfSight(bike) && courier.startRiding(bike, false, false)) {
                    courier.getNavigation().stop();
                    run.phase = Phase.RETURN;
                } else if (now % 10 == 0) {
                    var goal = besideBike(city, bike);
                    if (goal != null) CityDomestic.move(courier, CityRoutines.localGoal(city, courier, goal));
                }
            }
            case RETURN -> {
                if (RoadDriving.serviceTrip(bike, city, run.depot, RoadDriving.DELIVERY_SPEED, 1.4) == RoadDriving.Result.ARRIVED)
                    finish(bike, courier);
            }
        }
        return true;
    }

    private static BlockPos besideBike(ServerLevel city, Motorino bike) {
        var rear = bike.getDirection().getOpposite();
        for (Direction side : new Direction[]{rear, rear.getClockWise(), rear.getCounterClockWise()}) {
            var at = bike.blockPosition().relative(side, 2);
            for (int dy : new int[]{0, 1, -1}) {
                var feet = at.above(dy);
                if (city.hasChunkAt(feet) && NapoliResidentHomes.walkable(city, feet)
                        && city.getEntities(bike, new net.minecraft.world.phys.AABB(feet), RoadTraffic::obstacle).isEmpty()) return feet;
            }
        }
        return null;
    }

    static void tickCourier(NapoliResident courier, ServerLevel city) {
        var id = courier.getAttached(BIKE);
        if (id == null || !(city.getEntity(id) instanceof Motorino bike) || !bike.isAlive()) courier.discard();
    }

    private static Run run(NapoliResident courier) {
        var id = courier.getAttached(BIKE);
        if (id != null && courier.level() instanceof ServerLevel city && city.getEntity(id) instanceof Motorino bike)
            return bike.getAttached(RUN);
        return null;
    }

    static boolean ready(NapoliResident courier) {
        var run = run(courier);
        return (run == null ? !courier.hasAttached(BIKE) : run.phase == Phase.HANDOVER)
                && courier.getMainHandItem().is(Napuli.PIZZA);
    }

    static void delivered(NapoliResident courier) {
        courier.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        courier.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        var run = run(courier);
        if (run == null) courier.discard();
        else run.phase = Phase.REBOARD;
    }

    private static void finish(Motorino bike, NapoliResident courier) {
        courier.discard();
        bike.discard();
    }

    private PizzaDelivery() {}
}
