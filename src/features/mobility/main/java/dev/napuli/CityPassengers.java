package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A consenting NPC remains a passenger until a safe stop, never a remote teleport or an AI driver. */
final class CityPassengers {
    record Ride(UUID driver,UUID vehicle,long joined,int stress,long spoke,boolean stop,boolean penalized){
        static final Codec<Ride> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("driver").forGetter(Ride::driver),UUIDUtil.CODEC.fieldOf("vehicle").forGetter(Ride::vehicle),Codec.LONG.fieldOf("joined").forGetter(Ride::joined),Codec.INT.fieldOf("stress").forGetter(Ride::stress),Codec.LONG.fieldOf("spoke").forGetter(Ride::spoke),Codec.BOOL.fieldOf("stop").forGetter(Ride::stop),Codec.BOOL.fieldOf("penalized").forGetter(Ride::penalized)).apply(i,Ride::new));
    }
    static final AttachmentType<Ride> RIDER=AttachmentRegistry.<Ride>builder().persistent(Ride.CODEC).buildAndRegister(Napuli.id("friend_passenger"));
    private record Motion(Vec3 at,double speed,float yaw,float condition,long stopped){}
    private static final Map<ServerLevel,Map<UUID,Motion>> MOTION=new WeakHashMap<>();
    private static final Map<ServerLevel,Set<NapoliResident>> RIDERS=new WeakHashMap<>();
    private static final AttachmentType<Long> APPROACH = AttachmentRegistry.create(Napuli.id("ride_approach"));
    static boolean hold(NapoliResident npc) {
        return npc.hasAttached(RIDER) && (npc.isPassenger() || npc.hasAttached(APPROACH));
    }
    static boolean mayBoard(Entity vehicle,Entity actor){var r=actor.getAttached(RIDER);return r!=null&&r.vehicle().equals(vehicle.getUUID())&&vehicle.getFirstPassenger() instanceof Player p&&r.driver().equals(p.getUUID())&&vehicle.getPassengers().size()<(vehicle instanceof Motorino?3:4);}
    static boolean invite(ServerPlayer p,NapoliResident npc){
        var vehicle=p.getVehicle();if(vehicle==null||!VehicleMechanics.supported(vehicle)||vehicle.getControllingPassenger()!=p||npc==null||!npc.isAlive()||npc.isPassenger()||npc.isSleeping()||npc.role()==NapoliResident.Role.CARABINIERE||npc.distanceToSqr(p)>36||!npc.hasLineOfSight(p))return false;
        var c=NapoliCivicLife.profile(p.level(),npc.getUUID());if(c==null||!CityCompanionship.trusted(p.level(),c.id(),p.getUUID()))return false;
        if (hold(npc) || !VehicleAccess.stopped(vehicle)) return false;
        long now = p.level().getGameTime();
        npc.setAttached(RIDER, new Ride(p.getUUID(),vehicle.getUUID(),now,0,now,false,false));
        if (!mayBoard(vehicle,npc)) {
            npc.removeAttached(RIDER);
            return false;
        }
        RIDERS.computeIfAbsent(p.level(),k->new HashSet<>()).add(npc);
        if (!VehicleAccess.board(npc, vehicle)) {
            npc.setAttached(APPROACH, now + 120);
            VehicleAccess.approach(npc, vehicle);
            NpcSpeech.reply(p,npc,Component.literal("Arrivo, aspetta che salga!"));
        } else NpcSpeech.reply(p,npc,Component.literal("Volentieri! Guidiamo con calma, per favore."));
        return true;
    }

    private static boolean approach(ServerLevel city,NapoliResident npc,ServerPlayer driver,Ride ride) {
        var car = driver == null ? null : driver.getVehicle();
        long now = city.getGameTime();
        if (car != null && driver.level() == city && car.getControllingPassenger() == driver
                && mayBoard(car,npc) && !npc.isPassenger() && VehicleAccess.stopped(car)
                && now < npc.getAttached(APPROACH) && npc.distanceToSqr(car) <= 64) {
            if (VehicleAccess.board(npc, car)) {
                npc.removeAttached(APPROACH);
                npc.setAttached(RIDER,new Ride(ride.driver(),ride.vehicle(),now,0,now,false,false));
                NpcSpeech.reply(driver,npc,Component.literal("Ci sono, possiamo partire."));
            } else VehicleAccess.approach(npc, car);
            return true;
        }
        npc.getNavigation().stop();
        npc.removeAttached(APPROACH);
        npc.removeAttached(RIDER);
        return false;
    }
    static int stress(int current,double previous,double speed,float turn,boolean collision){return Math.clamp(current+(collision?32:previous>.45&&previous-speed>.32?12:speed>.25&&Math.abs(turn)>35?12:-2),0,100);}
    static void tick(ServerLevel city){
        var snapshots=MOTION.computeIfAbsent(city,k->new HashMap<>());var baseline=new HashMap<>(snapshots);var seen=new HashSet<UUID>();
        var riders=RIDERS.computeIfAbsent(city,k->new HashSet<>());
        for(var npc:List.copyOf(riders)){var r=npc.getAttached(RIDER);if(r==null||!npc.isAlive()||npc.isRemoved()){riders.remove(npc);continue;}var vehicle=npc.getVehicle();var p=city.getServer().getPlayerList().getPlayer(r.driver());
            if (npc.hasAttached(APPROACH)) {
                if (!approach(city,npc,p,r)) riders.remove(npc);
                continue;
            }
            if(vehicle==null||!vehicle.getUUID().equals(r.vehicle())){npc.removeAttached(RIDER);riders.remove(npc);continue;}
            seen.add(vehicle.getUUID());var previous=baseline.get(vehicle.getUUID());double speed=previous==null?0:vehicle.position().subtract(previous.at()).horizontalDistance()/5;
            if(speed>2)speed=0;float condition=VehicleMechanics.of(vehicle).condition();long now=city.getGameTime();long stopped=speed<.03?(previous==null||previous.stopped()==0?now:previous.stopped()):0;
            int fear=previous==null?r.stress():stress(r.stress(),previous.speed(),speed,net.minecraft.util.Mth.wrapDegrees(vehicle.getYRot()-previous.yaw()),condition<previous.condition()-.005);
            boolean request=r.stop()||fear>=55,penalized=r.penalized();long spoke=r.spoke();
            if(p!=null&&p.level()==city&&(request&&!r.stop()||!request&&fear>=25&&now-spoke>=120)){NpcSpeech.reply(p,npc,Component.literal(request?"Basta, per favore! Fermati in un posto sicuro, voglio scendere.":"Piano! Questa guida mi mette in ansia."));spoke=now;}
            if(request&&!penalized){CityCompanionship.change(city,npc.getUUID(),r.driver(),-6,"Durante il passaggio mi hai spaventato. Ti ho chiesto di fermarti.");penalized=true;}
            if(p!=null&&p.level()==city&&!request&&now-spoke>=500){String topic=CityReputation.tell(p,npc.getUUID());var c=NapoliCivicLife.profile(city,npc.getUUID());if(topic.isEmpty())topic=c==null?"Mi piace vedere il quartiere da qui.":CityCharacter.describe(city,c);NpcSpeech.reply(p,npc,Component.literal(topic));spoke=now;}
            boolean leave=(p==null||p.level()!=city||p.getVehicle()!=vehicle)&&speed<.03||request&&stopped>0&&now-stopped>=25;
            if(leave&&safeExit(city,npc,vehicle)){
                npc.removeAttached(RIDER);riders.remove(npc);if(p!=null&&!penalized&&now-r.joined()>=300){var contact=CityCompanionship.get(city,npc.getUUID(),p.getUUID());if(contact.rewarded()!=NapoliBroadcast.day(city)){CityCompanionship.change(city,npc.getUUID(),p.getUUID(),2,"Mi hai accompagnato con attenzione. Grazie del passaggio.");var updated=CityCompanionship.get(city,npc.getUUID(),p.getUUID());CityCompanionship.put(city,npc.getUUID(),p.getUUID(),new CityCompanionship.Contact(updated.promise(),updated.opened(),updated.due(),updated.outcome(),updated.memory(),updated.at(),updated.home(),updated.visitUntil(),NapoliBroadcast.day(city)));}}
                if(p!=null)NpcSpeech.reply(p,npc,Component.literal(request?"Scendo qui. La prossima volta, più prudenza.":"Grazie del passaggio!"));
            }else{npc.setAttached(RIDER,new Ride(r.driver(),r.vehicle(),r.joined(),fear,spoke,request,penalized));npc.setActivity(NapoliHouseholds.Activity.COMMUTE);}
            snapshots.put(vehicle.getUUID(),new Motion(vehicle.position(),speed,vehicle.getYRot(),condition,stopped));
        }snapshots.keySet().retainAll(seen);
    }
    private static boolean safeExit(ServerLevel city,NapoliResident npc,Entity vehicle){
        if (!VehicleAccess.leave(npc,vehicle,null)) return false;
        CityMovement.release(city,npc.getUUID());
        return true;
    }
    static void register(){ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%5==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});ServerEntityEvents.ENTITY_LOAD.register((e,city)->{if(e instanceof NapoliResident npc&&npc.hasAttached(RIDER))RIDERS.computeIfAbsent(city,k->new HashSet<>()).add(npc);});ServerEntityEvents.ENTITY_UNLOAD.register((e,city)->{if(e instanceof NapoliResident npc){var riders=RIDERS.get(city);if(riders!=null)riders.remove(npc);}});ServerLifecycleEvents.SERVER_STOPPED.register(s->{RIDERS.clear();MOTION.clear();});}
    private CityPassengers(){}
}
