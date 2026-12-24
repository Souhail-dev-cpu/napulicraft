package dev.napuli;

import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

/** The driver stays at the wheel. The responder can leave the vehicle, return or accompany a ward admission. */
final class AmbulanceCrew {
    private static final AttachmentType<AmbulanceCrew> CREW = AttachmentRegistry.create(Napuli.id("ambulance_crew"));
    private static final AttachmentType<UUID> PATIENT = AttachmentRegistry.create(Napuli.id("rescue_patient"));
    private static final int AID_TICKS = 50;
    private final NapoliResident medic;
    private int aidTicks;
    private boolean assistedBoarding;
    private BlockPos alternateEntrance;
    private long reviewEntrance;

    private AmbulanceCrew(NapoliResident medic) { this.medic = medic; }

    static boolean medic(NapoliResident npc) { return npc.hasAttached(PATIENT); }

    static void tickMedic(NapoliResident npc, ServerLevel city) {
        if (npc.getVehicle() instanceof CityVehicle car && responder(car) == npc) return;
        var patient = city.getServer().getPlayerList().getPlayer(npc.getAttached(PATIENT));
        if (patient == null || !patient.isAlive() || patient.level() != city || PoliceRescue.paramedic(patient) != npc)
            npc.discard();
    }

    static NapoliResident responder(CityVehicle car) {
        var crew = car.getAttached(CREW);
        return crew == null ? null : crew.medic;
    }

    private static void uniform(NapoliResident npc) {
        if (npc.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE)) return;
        var jacket = new ItemStack(Items.LEATHER_CHESTPLATE);
        jacket.set(DataComponents.DYED_COLOR, new DyedItemColor(0xff5d1a));
        npc.setItemSlot(EquipmentSlot.CHEST, jacket);
        npc.setDropChance(EquipmentSlot.CHEST, 0);
        var trousers = new ItemStack(Items.LEATHER_LEGGINGS);
        trousers.set(DataComponents.DYED_COLOR, new DyedItemColor(0x192f54));
        npc.setItemSlot(EquipmentSlot.LEGS, trousers);
        npc.setDropChance(EquipmentSlot.LEGS, 0);
    }

    static NapoliResident create(ServerLevel city, UUID patient, BlockPos at) {
        var npc = NapoliResident.create(city, NapoliResident.Role.SHIFT_WORKER, at, 0);
        npc.setAttached(PATIENT, patient);
        npc.setCustomName(Component.translatable("napuli.cc.rescue.medic"));
        npc.setCustomNameVisible(true);
        npc.setNoAi(true);
        uniform(npc);
        var bag = new ItemStack(Items.WOOL.white());
        bag.set(DataComponents.ITEM_MODEL, Napuli.id("rescue_bag"));
        npc.setItemSlot(EquipmentSlot.MAINHAND, bag);
        npc.setDropChance(EquipmentSlot.MAINHAND, 0);
        if (city.addFreshEntity(npc)) return npc;
        npc.discard();
        return null;
    }

    static boolean ensure(CityVehicle car, ServerLevel city) {
        uniform(car.serviceDriver());
        var npc = responder(car);
        if (npc == null || !npc.isAlive()) {
            PatrolPickup.clear(car);
            npc = create(city, car.taxiOwner(), car.blockPosition());
            if (npc == null) return false;
            car.setAttached(CREW, new AmbulanceCrew(npc));
            return npc.startRiding(car, true, false);
        }
        if (PatrolPickup.collecting(car) || VehicleAccess.board(npc,car,true)) return true;
        if (city.getGameTime()%10 == 0) VehicleAccess.approach(npc,car);
        return false;
    }

    static void reassign(CityVehicle car, ServerPlayer next) {
        var npc = responder(car);
        if (npc == null) return;
        npc.setAttached(PATIENT, next.getUUID());
        npc.setGesture(CityGestures.Gesture.NONE);
        car.setAttached(CREW, new AmbulanceCrew(npc));
    }

    static NapoliResident release(CityVehicle car) {
        var crew = car.removeAttached(CREW);
        return crew == null ? null : crew.medic;
    }

    static boolean aided(CityVehicle car) {
        var crew = car.getAttached(CREW);
        return crew != null && crew.aidTicks >= AID_TICKS;
    }

    static boolean escort(CityVehicle car) {
        var crew = car.getAttached(CREW);
        return crew != null && crew.assistedBoarding;
    }

    static boolean assist(CityVehicle car, ServerPlayer patient) {
        var crew = car.getAttached(CREW);
        if (crew == null) return false;
        if (aided(car)) return true;
        var medic = crew.medic;
        crew.assistedBoarding |= PoliceRescue.active(patient) || PoliceResponse.critical(patient);
        if (crew.aidTicks++ == 0) {
            NpcSpeech.reply(patient, medic, Component.translatable("napuli.cc.rescue.attend"));
            medic.setGesture(CityGestures.Gesture.EXAMINE);
        }
        medic.getLookControl().setLookAt(patient, 30, 30);
        if (crew.aidTicks % 12 == 0)
            CityEffects.particles(patient.level(), ParticleTypes.HEART, patient.getX(), patient.getY()+1.4, patient.getZ(), 2,.3,.2,.3,.05);
        if (crew.aidTicks < AID_TICKS) return false;
        patient.heal(4);
        medic.setGesture(CityGestures.Gesture.CARRY);
        NpcSpeech.reply(patient, medic, CityText.t(crew.assistedBoarding
                ? "phone.service.ambulance_escort" : "phone.service.ambulance_follow"));
        return true;
    }

    /** A blocked hospital driveway is usable only if the crew can also walk from the alternative stop. */
    static boolean transport(CityVehicle car, ServerLevel city, BlockPos entrance, double tolerance) {
        var crew = car.getAttached(CREW);
        long now = city.getGameTime();
        var alternative = crew.alternateEntrance;
        var goal = alternative == null ? entrance : alternative;
        var result = RoadDriving.serviceTrip(car, city, goal, RoadDriving.AMBULANCE_SPEED * car.mechanics().speedFactor(),
                alternative == null ? tolerance : 1.4);
        boolean arrived = result == RoadDriving.Result.ARRIVED;
        if (arrived && (alternative == null || PlayerNavigator.walking(city,car.blockPosition(),entrance,1024).reached()))
            return true;
        // The real hospital stands back from the street: its forecourt is as near as a vehicle gets.
        if (LaneDriving.CITIES.contains(city.dimension()) && entrance.distToCenterSqr(car.position()) < 16*16
                && (RoadDriving.noRoute(car,goal) || RoadDriving.stoppedFor(car,now,40))
                && PlayerNavigator.walking(city,car.blockPosition(),entrance,1024).reached()) return true;
        // A temporary closure on the way to hospital must not become a new destination.
        // Only change the drop-off if the street planner has run out of road near the entrance.
        if (now < crew.reviewEntrance || entrance.distToCenterSqr(car.position()) > 32*32
                || !arrived && !RoadDriving.noRoute(car,goal) && !RoadDriving.stoppedFor(car,now,100)) return false;
        crew.reviewEntrance = now+20;
        if (alternative != null) {
            crew.alternateEntrance = null;
            if (RoadDriving.departure(city,entrance,car.blockPosition(),car.cabin()) != null) return false;
        }
        var stop = RoadDriving.findStop(city, entrance, car.blockPosition(), car.cabin(), 10, 4,
                (at, direction) -> (alternative == null || !at.closerThan(alternative,3))
                        && PhoneServices.vacant(city, at, direction, car.cabin(), car));
        if (stop != null && PlayerNavigator.walking(city,stop.position(),entrance,1024).reached())
            crew.alternateEntrance = stop.position();
        return false;
    }
}
