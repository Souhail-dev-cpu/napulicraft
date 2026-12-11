package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** Small persistent NPC incidents; existing player crime and police tactics remain authoritative for players. */
final class CityPublicOrder {
    enum Offence { THEFT, ROBBERY, VANDALISM, FRAUD, SMUGGLING, BRAWL, HARASSMENT, SEXUAL_ASSAULT, ASSAULT }
    record Incident(String offence,long wantedUntil,long release,BlockPos cell) {
        static final Codec<Incident> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.STRING.fieldOf("offence").forGetter(Incident::offence),Codec.LONG.fieldOf("wantedUntil").forGetter(Incident::wantedUntil),
                Codec.LONG.fieldOf("release").forGetter(Incident::release),BlockPos.CODEC.fieldOf("cell").forGetter(Incident::cell)).apply(i,Incident::new));
    }
    static final AttachmentType<Map<String,Incident>> INCIDENTS=AttachmentRegistry.<Map<String,Incident>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING,Incident.CODEC)).buildAndRegister(Napuli.id("citizen_incidents"));
    private static final AttachmentType<UUID> NPC_TARGET=AttachmentRegistry.create(Napuli.id("police_citizen_target"));
    static boolean jailed(ServerLevel city,UUID id){var state=city.getAttachedOrElse(INCIDENTS,Map.of()).get(id.toString());return state!=null&&state.release()!=0;}
    static void report(ServerLevel city,UUID id,Offence offence){
        var saved = city.getAttachedOrElse(INCIDENTS, Map.of());
        var existing = saved.get(id.toString());
        if (existing != null && (existing.release() != 0 || existing.wantedUntil() > city.getGameTime())) return;
        var cases = new HashMap<>(saved);
        var cells = NapoliPrison.cells(city);
        cases.put(id.toString(),new Incident(offence.name(),city.getGameTime()+1200,0,cells.get(Math.floorMod(id.hashCode(),cells.size()))));
        city.setAttached(INCIDENTS,Map.copyOf(cases));
        var l=CitySimulation.life(city,id);CitySimulation.put(city,id,l.career(l.health(),Math.max(0,l.reputation()-20),l.experience(),l.rank(),l.absences(),CitySimulation.memory(l,"Segnalazione: "+offence.name())));
    }
    static boolean tickEntity(NapoliResident npc,ServerLevel city){
        var cases=city.getAttachedOrElse(INCIDENTS,Map.of());
        if (cases.isEmpty() && !npc.hasAttached(NPC_TARGET)) return false;
        var incident=cases.get(npc.getStringUUID());long now=city.getGameTime();
        if(incident!=null&&incident.release()!=0){
            if(incident.release()<0){
                if(PrisonResidentWalk.enter(city,npc,incident.cell())){
                    long duration=incident.offence().equals("CASCO")?3600:1800;
                    updateCustody(city,npc.getUUID(),new Incident(incident.offence(),incident.wantedUntil(),now+duration,incident.cell()));
                }else if(now+incident.release()>6000){
                    PrisonSecurity.endTransfer(city,npc);
                    updateCustody(city,npc.getUUID(),null);
                }
            }else if(incident.release()<=now){
                if(PrisonResidentWalk.leave(city,npc,incident.cell()))updateCustody(city,npc.getUUID(),null);
            }else if(NapoliPrison.installed(city)&&!NapoliPrison.inCell(incident.cell(),npc.blockPosition())){
                PrisonResidentWalk.enter(city,npc,incident.cell());
            }else npc.getNavigation().stop();
            return true;
        }
        if(npc.role()!=NapoliResident.Role.CARABINIERE)return false;
        UUID target=npc.getAttached(NPC_TARGET);
        var current=target==null?null:cases.get(target.toString());
        var actor=target==null?null:city.getEntity(target);
        boolean active=current!=null&&current.release()==0&&current.wantedUntil()>now&&actor instanceof NapoliResident suspect
                &&suspect.isAlive()&&!ParadeCustody.detainee(suspect)&&suspect.distanceToSqr(npc)<=48*48;
        if(!active&&target!=null){npc.removeAttached(NPC_TARGET);npc.getNavigation().stop();}
        if((npc.tickCount+npc.getId())%20!=0)return active;
        NapoliResident closest=active&&npc.hasLineOfSight(actor)?(NapoliResident)actor:null;
        if(closest==null){
            double distance=48*48;
            for(var suspect:city.getEntitiesOfClass(NapoliResident.class,npc.getBoundingBox().inflate(48))){
                var state=cases.get(suspect.getStringUUID());
                if(state==null||state.release()!=0||state.wantedUntil()<=now
                        ||!suspect.isAlive()||ParadeCustody.detainee(suspect))continue;
                double next=suspect.distanceToSqr(npc);
                if(next<distance&&npc.hasLineOfSight(suspect)){closest=suspect;distance=next;}
            }
        }
        if(closest!=null){
            var suspect=closest;var state=cases.get(suspect.getUUID().toString());npc.setAttached(NPC_TARGET,suspect.getUUID());
            npc.getNavigation().moveTo(suspect,1.3);
            if(PoliceTactics.canGrab(npc,suspect)){
                if (!ParadeCustody.requestArrest(city, suspect, state.offence())) {
                    if (city.dimension() == NapoliMap.LEVEL && NapoliPrison.installed(city)) return true;
                    detain(city,suspect,state.offence(),state.cell());
                }
                npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                suspect.animate(CityGestures.Gesture.SAD, 45);
                CityThieves.recover(city,suspect.getUUID());
                for(var p:city.players())if(p.distanceToSqr(npc)<40*40)NpcSpeech.say(p,npc,Component.literal("Fermato "+suspect.getDisplayName().getString()+" per "+state.offence().toLowerCase(Locale.ROOT)+"."));
                npc.removeAttached(NPC_TARGET);npc.getNavigation().stop();
            }
            return true;
        }
        if(active&&!npc.getNavigation().isDone())return true;
        if(active)npc.removeAttached(NPC_TARGET);
        return false;
    }

    static void detain(ServerLevel city,NapoliResident npc,String offence,BlockPos cell){
        if(npc.isPassenger())npc.stopRiding();
        if(npc.isSleeping())npc.stopSleeping();
        CityMovement.stand(npc);
        CityResidentSafety.endRetaliation(npc);
        npc.getNavigation().stop();
        updateCustody(city,npc.getUUID(),new Incident(offence,city.getGameTime(),-city.getGameTime()-1,cell));
    }

    private static void updateCustody(ServerLevel city,UUID id,Incident incident){
        var records=new HashMap<>(city.getAttachedOrElse(INCIDENTS,Map.of()));
        if(incident==null)records.remove(id.toString());else records.put(id.toString(),incident);
        city.setAttached(INCIDENTS,Map.copyOf(records));
    }
    private static final AttachmentType<java.util.UUID> REPORTED_PERSON = AttachmentRegistry.create(Napuli.id("street_report_person"));
    private static final AttachmentType<String> REPORT_KIND = AttachmentRegistry.create(Napuli.id("street_report_kind"));

    private static void streetReport(ServerLevel city) {
        if (!CityNightlife.night(NapoliBroadcast.time(city)) || city.getRandom().nextInt(4)!=0) return;
        for (var player:city.players()) {
            if (player.isSpectator() || player.hasAttached(REPORTED_PERSON)) continue;
            var adults=city.getEntitiesOfClass(NapoliResident.class,player.getBoundingBox().inflate(18),npc->{
                var profile=NapoliCivicLife.profile(city,npc.getUUID());
                return profile!=null && CityThieves.candidate(profile,NapoliBroadcast.day(city))
                    && CityThieves.street(city,npc) && !jailed(city,npc.getUUID()) && npc.hasLineOfSight(player);
            });
            if (adults.size()<2) continue;
            var witness=adults.getFirst();
            var suspect=adults.getLast();
            var offence=city.getRandom().nextBoolean()?Offence.HARASSMENT:Offence.SEXUAL_ASSAULT;
            player.setAttached(REPORTED_PERSON,suspect.getUUID());
            player.setAttached(REPORT_KIND,offence.name());
            NpcSpeech.say(player,witness,Component.literal(offence==Offence.HARASSMENT
                ? "Un ragazzo del gruppo mi ha minacciato. Puoi chiamare il 112?"
                : "Devo denunciare una violenza sessuale. Puoi chiamare il 112 e aspettare qui con me?"));
            break;
        }
    }
    static void forwardReport(net.minecraft.server.level.ServerPlayer player) {
        var id=player.getAttached(REPORTED_PERSON);
        var city = player.level();
        boolean reported = false;
        if (id != null) {
            var kind = player.removeAttached(REPORT_KIND);
            player.removeAttached(REPORTED_PERSON);
            if (kind != null) {
                report(city, id, Offence.valueOf(kind));
                reported = true;
            }
        }
        for (var suspect : city.getEntitiesOfClass(NapoliResident.class, player.getBoundingBox().inflate(40),
                n -> n.isAlive() && !ParadeCustody.detainee(n) && CityResidentSafety.threatening(n, player))) {
            report(city, suspect.getUUID(), Offence.ASSAULT);
            reported = true;
        }
        for (var loot : city.getAttachedOrElse(CityThieves.LOOT, Map.of()).values()) {
            if (!loot.recovered() && loot.player() && loot.victim().equals(player.getUUID())
                    && city.getEntity(loot.thief()) instanceof NapoliResident thief && thief.distanceToSqr(player) <= 64 * 64) {
                report(city, loot.thief(), Offence.THEFT);
                reported = true;
            }
        }
        if (reported) player.sendSystemMessage(CityText.t("phone.service.police_reported"));
    }
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%100!=0)return;var city=server.getLevel(NapoliMap.LEVEL);if(city==null)return;
            if (city.getGameTime()%1200==0) streetReport(city);
            var saved = city.getAttachedOrElse(INCIDENTS, Map.of());
            long now = city.getGameTime();
            if (saved.values().stream().anyMatch(state -> state.release() == 0 && state.wantedUntil() <= now)) {
                var cases = new HashMap<>(saved);
                cases.values().removeIf(state -> state.release() == 0 && state.wantedUntil() <= now);
                city.setAttached(INCIDENTS, Map.copyOf(cases));
            }
        });
    }
    private CityPublicOrder(){}
}
