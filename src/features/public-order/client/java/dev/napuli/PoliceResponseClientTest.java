package dev.napuli;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** End-to-end test of the game events, temporary movement modifiers and hand-off to regular custody. */
final class PoliceResponseClientTest {
    private static boolean alert,shield,reacted,stun,custody,ride,assisted,ambulance,ward,treated;
    private static int wardTicks;
    private static BlockPos ambulanceStart,patrolStart;

    static boolean tick(MinecraftServer server,ServerPlayer p,int tick) {
        var city=server.getLevel(NapoliMap.LEVEL);
        if (tick==40) {
            p.setGameMode(GameType.SURVIVAL);
            var at=PrisonWalkClientTest.scene();
            p.teleportTo(city,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),90,0,true);
        }
        if (tick<90) return false;
        if (tick%20==0) {
            float rate=p.getVehicle() instanceof CityVehicle ? 50 : 20;
            if (server.tickRateManager().tickrate()!=rate) server.tickRateManager().setTickRate(rate);
        }
        if (tick==90) {
            p.setHealth(20);
            p.getFoodData().setFoodLevel(12);
            var officer=NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,spot(city,p,9),-90);
            NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,spot(city,p,8),-90);
            NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,spot(city,p,10),-90);
            // Emit the same pair of gameplay events as the damage and offence callbacks.
            if (!officer.hurtServer(city,city.damageSources().playerAttack(p),1)) throw new AssertionError("Fixture hit blocked");
            Carabinieri.crime(p,Carabinieri.Crime.SHOOTING);
        }
        var booking=p.getAttached(PhoneServices.TAXI);
        var car=booking==null ? null : city.getEntity(booking.id());
        var medic=PoliceRescue.paramedic(p);
        if (tick%200==0 && car!=null && RoadDriving.stoppedFor(car,city.getGameTime(),60))
            Napuli.LOGGER.info("[RESPONSE] stopped near {}",city.getEntities(car,car.getBoundingBox().inflate(5),RoadTraffic::obstacle)
                    .stream().map(n->n.getName().getString()+" "+n.position()).toList());
        if (tick%100==0) Napuli.LOGGER.info("[RESPONSE] tick={} position={} health={} medic={} car={} ambulance={} ward={} treated={} patrol={}",
                tick,p.position(),p.getHealth(),medic==null?null:medic.position(),car==null?null:car.position(),ambulance,ward,treated,ride);
        if (tick>9000 || !p.isAlive()) throw new AssertionError("Encounter stalled at "+p.position());
        if (Carabinieri.isWanted(p)) {
            for (var n:PoliceDispatch.team(p)) {
                alert |= Napuli.id("pistola").equals(n.getMainHandItem().get(net.minecraft.core.component.DataComponents.ITEM_MODEL));
                shield |= n.getOffhandItem().is(Items.SHIELD) && n.getMainHandItem().is(Napuli.BATON);
            }
            if (!reacted && p.getHealth()<20) {
                if (p.getHealth()<6) throw new AssertionError("Health floor not respected");
                reacted=true;
                p.setHealth(6);
            }
            if (PoliceResponse.stunned(p)) {
                if (p.getAttributeValue(Attributes.MOVEMENT_SPEED)!=0 || p.getHealth()<6)
                    throw new AssertionError("Inconsistent nonlethal freeze");
                stun=true;
            }
        }
        if (Carabinieri.restrained(p)) {
            if (!custody) {
                if (!alert || !shield || !reacted || !stun || PoliceResponse.stunned(p)
                        || !PoliceRescue.active(p))
                    throw new AssertionError("Incomplete response at hand-off "+alert+" "+shield+" "+reacted+" "+stun);
                p.setAttached(PrisonEscort.CELL,NapoliPrison.CELLS.getFirst());
                custody=true;
            }
            if (PoliceRescue.active(p)) {
                if (Carabinieri.jailSecondsLeft(p)!=0 || booking!=null && !booking.label().equals(PhoneServices.MEDICAL))
                    throw new AssertionError("Premature prison transport");
                if (PoliceRescue.inHospital(p)) {
                    if (!ambulance || p.isPassenger() || PhoneServices.clinicEntrance().distSqr(p.blockPosition())>20*20)
                        throw new AssertionError("Did not arrive by ambulance at the hospital");
                    if (medic!=null && medic.distanceToSqr(p)<9 && CityServices.place("doctor").closerThan(p.blockPosition(),8) && ++wardTicks>40) ward=true;
                } else if (p.getVehicle() instanceof CityVehicle van) {
                    if (!assisted || !van.ambulance() || van.serviceDriver()==null || medic==null || medic.getVehicle()!=van
                            || van.isDriverSeat(p) || van.passengerLocation(p).equals(van.passengerLocation(medic)))
                        throw new AssertionError("Ambulance crew or aid missing");
                    if (ambulanceStart==null) ambulanceStart=van.blockPosition();
                    ambulance |= ambulanceStart.distSqr(van.blockPosition())>100;
                } else if (medic!=null && !medic.isPassenger() && medic.distanceToSqr(p)<4) assisted=true;
            } else {
                if (!treated && (!ward || p.getHealth()<p.getMaxHealth() || medic!=null || p.getAttributeValue(Attributes.MOVEMENT_SPEED)<=0))
                    throw new AssertionError("Discharge before ward treatment or leftover rescue state");
                treated=true;
                if (p.getVehicle() instanceof CityVehicle patrol && patrol.serviceKind()==2) {
                    if (patrolStart==null) patrolStart=patrol.blockPosition();
                    ride |= patrolStart.distSqr(patrol.blockPosition())>100;
                }
            }
        }
        if (Carabinieri.isJailed(p)) {
            if (!ride || !custody || !treated || Carabinieri.jailSecondsLeft(p)<175 || !PrisonCampus.inside(p.level()) || !NapoliPrison.inCell(NapoliPrison.CELLS.getFirst(),p.blockPosition()))
                throw new AssertionError("Regular transport or cell missing");
            Napuli.LOGGER.info("[ESCORT] PASS: rescue on foot, full ambulance crew, hospital ward, treatment, patrol pickup and full sentence in cell");
            return true;
        }
        return false;
    }

    /** a place to stand at about that distance, with a way to the player */
    private static BlockPos spot(net.minecraft.server.level.ServerLevel city,ServerPlayer p,int distance) {
        var here=PrisonWalk.floor(city,p);
        for (int dy=-3;dy<=3;dy++) for (int dx=-distance;dx<=distance;dx++) for (int side:new int[]{-1,1}) {
            var at=here.offset(dx,dy,side*(distance-Math.abs(dx)));
            if (PlayerNavigator.free(city,at) && PlayerNavigator.walking(city,at,here,1024).reached()) return at;
        }
        throw new AssertionError("No room for the patrol at "+here);
    }

    private PoliceResponseClientTest() {}
}
