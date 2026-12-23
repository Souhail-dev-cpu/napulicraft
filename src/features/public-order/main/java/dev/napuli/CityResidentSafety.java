package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** A killed resident keeps their identity and estate; complaints use the observed assault location. */
final class CityResidentSafety {
    record Return(long day,BlockPos at,CompoundTag actor,boolean citizen,boolean patrol){
        static final Codec<Return> CODEC=RecordCodecBuilder.create(i->i.group(Codec.LONG.fieldOf("day").forGetter(Return::day),BlockPos.CODEC.fieldOf("at").forGetter(Return::at),CompoundTag.CODEC.fieldOf("actor").forGetter(Return::actor),Codec.BOOL.fieldOf("citizen").forGetter(Return::citizen),Codec.BOOL.fieldOf("patrol").forGetter(Return::patrol)).apply(i,Return::new));
    }
    record Complaint(UUID attacker,BlockPos seen,long callAt,long until,boolean reported,String crime){
        Complaint(UUID attacker,BlockPos seen,long callAt,long until,boolean reported){this(attacker,seen,callAt,until,reported,"ASSAULT");}
        static final Codec<Complaint> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("attacker").forGetter(Complaint::attacker),BlockPos.CODEC.fieldOf("seen").forGetter(Complaint::seen),Codec.LONG.fieldOf("callAt").forGetter(Complaint::callAt),Codec.LONG.fieldOf("until").forGetter(Complaint::until),Codec.BOOL.fieldOf("reported").forGetter(Complaint::reported),Codec.STRING.optionalFieldOf("crime","ASSAULT").forGetter(Complaint::crime)).apply(i,Complaint::new));
    }
    private record Retaliation(UUID target, long until, long nextStrike, ItemStack previousTool, boolean witnessed) {
        static final Codec<Retaliation> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("target").forGetter(Retaliation::target),
                Codec.LONG.fieldOf("until").forGetter(Retaliation::until),
                Codec.LONG.fieldOf("next_strike").forGetter(Retaliation::nextStrike),
                ItemStack.OPTIONAL_CODEC.fieldOf("previous_tool").forGetter(Retaliation::previousTool),
                Codec.BOOL.fieldOf("witnessed").forGetter(Retaliation::witnessed)).apply(i, Retaliation::new));
    }
    private static final AttachmentType<Retaliation> RETALIATION = AttachmentRegistry.<Retaliation>builder()
            .persistent(Retaliation.CODEC).buildAndRegister(Napuli.id("civilian_retaliation"));
    static final AttachmentType<Map<String,Return>> RETURNS=AttachmentRegistry.<Map<String,Return>>builder().persistent(Codec.unboundedMap(Codec.STRING,Return.CODEC)).buildAndRegister(Napuli.id("resident_returns"));
    static final AttachmentType<Map<String,Complaint>> CALLS=AttachmentRegistry.<Map<String,Complaint>>builder().persistent(Codec.unboundedMap(Codec.STRING,Complaint.CODEC)).buildAndRegister(Napuli.id("resident_complaints"));
    static boolean human(NapoliResident npc){return !npc.role().spirit()&&!npc.entityTags().contains("napuli_practice_actor");}
    /** in hospital after an attack, not yet back */
    static boolean returning(ServerLevel city,UUID id){return city.getAttachedOrElse(RETURNS,Map.of()).containsKey(id.toString());}
    static boolean absent(ServerLevel city,UUID id){return returning(city,id)||Holidays.away(city,id);}
    static void attacked(NapoliResident npc,ServerPlayer attacker){
        var city = attacker.level();
        long now = city.getGameTime();
        var prior = city.getAttachedOrElse(CALLS, Map.of()).get(npc.getStringUUID());
        complain(npc,attacker,Carabinieri.Crime.ASSAULT,attacker.blockPosition(),false);
        if (city.dimension() != NapoliMap.LEVEL || !npc.isAlive() || !human(npc) || npc.role().fighter()
                || npc.role() == NapoliResident.Role.CARABINIERE || npc.isBaby() || npc.isNoAi()
                || PhoneServices.temporary(npc) || ParadeCustody.detainee(npc) || CityPublicOrder.jailed(city, npc.getUUID())
                || attacker.isCreative() || attacker.isSpectator() || npc.hasAttached(RETALIATION)) return;
        var citizen = NapoliCivicLife.profile(city, npc.getUUID());
        if (citizen != null && citizen.age(NapoliBroadcast.day(city)) < NapoliCivicLife.ADULT_AGE) return;
        boolean repeated = prior != null && prior.attacker().equals(attacker.getUUID()) && prior.until() > now
                && offence(prior) == Carabinieri.Crime.ASSAULT;
        if (!repeated && (npc.getHealth() > npc.getMaxHealth() * .65f || npc.getRandom().nextInt(4) != 0)) return;
        npc.setAttached(RETALIATION, new Retaliation(attacker.getUUID(), now + 240, now + 18,
                npc.getMainHandItem().copy(), false));
        npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Napuli.KNIFE));
        NpcSpeech.reply(attacker, npc, CityText.t("safety.angry"));
    }

    static void endRetaliation(NapoliResident npc) {
        var anger = npc.removeAttached(RETALIATION);
        if (anger == null) return;
        if (npc.getMainHandItem().is(Napuli.KNIFE)) npc.setItemSlot(EquipmentSlot.MAINHAND, anger.previousTool());
        npc.getNavigation().stop();
        npc.setTarget(null);
    }

    static boolean threatening(NapoliResident npc, ServerPlayer player) {
        var anger = npc.getAttached(RETALIATION);
        return anger != null && anger.target().equals(player.getUUID()) && anger.until() > player.level().getGameTime();
    }

    private static boolean retaliate(NapoliResident npc, ServerLevel city, Retaliation anger) {
        long now = city.getGameTime();
        var attacker = city.getServer().getPlayerList().getPlayer(anger.target());
        if (now >= anger.until() || npc.isNoAi() || attacker == null || attacker.level() != city || !attacker.isAlive()
                || attacker.isSpectator() || attacker.isCreative() || Carabinieri.isJailed(attacker)
                || npc.distanceToSqr(attacker) > 32 * 32 || npc.isPassenger() || CityPublicOrder.jailed(city, npc.getUUID())) {
            endRetaliation(npc);
            return false;
        }
        if ((npc.tickCount + npc.getId()) % 6 != 0) return true;
        npc.getLookControl().setLookAt(attacker, 30, 30);
        double distance = npc.distanceToSqr(attacker);
        boolean witnessed = anger.witnessed();
        if (!witnessed && Carabinieri.carabinieri(city, npc.blockPosition(), 22).stream()
                .anyMatch(officer -> officer.hasLineOfSight(npc) && officer.hasLineOfSight(attacker))) {
            CityPublicOrder.report(city, npc.getUUID(), CityPublicOrder.Offence.ASSAULT);
            witnessed = true;
        }
        long next = anger.nextStrike();
        if (distance <= 2.45 * 2.45 && npc.hasLineOfSight(attacker)) {
            npc.getNavigation().stop();
            if (now >= next) {
                npc.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                attacker.hurtServer(city, city.damageSources().mobAttack(npc), 3.5f);
                next = now + 28;
            }
        } else if ((npc.tickCount + npc.getId()) % 12 == 0) {
            npc.getNavigation().moveTo(attacker, 1.28);
        }
        if (next != anger.nextStrike() || witnessed != anger.witnessed())
            npc.setAttached(RETALIATION, new Retaliation(anger.target(), anger.until(), next, anger.previousTool(), witnessed));
        return true;
    }
    static void complain(NapoliResident npc,ServerPlayer attacker,Carabinieri.Crime crime,BlockPos seen,boolean theft){
        var city=(ServerLevel)npc.level();if(!human(npc)||!npc.isAlive()||city.dimension()!=NapoliMap.LEVEL)return;
        long now=city.getGameTime();var all=new HashMap<>(city.getAttachedOrElse(CALLS,Map.of()));var old=all.get(npc.getUUID().toString());
        boolean same=old!=null&&old.until()>now&&old.attacker().equals(attacker.getUUID());
        if(same&&offence(old).gravity>=crime.gravity&&(!old.reported()||Carabinieri.isWanted(attacker)))return;
        long due=now+(npc.role()==NapoliResident.Role.CARABINIERE?0:60);if(same&&!old.reported())due=Math.min(due,old.callAt());
        all.put(npc.getUUID().toString(),new Complaint(attacker.getUUID(),seen.immutable(),due,now+600,false,crime.name()));city.setAttached(CALLS,Map.copyOf(all));
        CityCrimeEvidence.witness(npc,attacker,crime,seen);
        CityNeighborhood.leave(city,npc.getUUID());CityMovement.stand(npc);if(npc.isSleeping())npc.stopSleeping();
        for(var viewer:city.players())if(viewer.distanceToSqr(npc)<24*24)NpcSpeech.reply(viewer,npc,CityText.t(theft?"vehicle.theft.calling":"safety.calling"));
    }
    private static Carabinieri.Crime offence(Complaint c){try{return Carabinieri.Crime.valueOf(c.crime());}catch(IllegalArgumentException invalid){return Carabinieri.Crime.ASSAULT;}}
    static boolean react(NapoliResident npc,ServerLevel city){
        var anger = npc.getAttached(RETALIATION);
        if (anger != null && retaliate(npc, city, anger)) return true;
        var call=city.getAttachedOrElse(CALLS,Map.of()).get(npc.getUUID().toString());if(call==null||city.getGameTime()>=call.until()||npc.role()==NapoliResident.Role.CARABINIERE||npc.role().fighter())return false;
        if(npc.isNoAi()||npc.isPassenger())return false;
        var attacker=city.getServer().getPlayerList().getPlayer(call.attacker());if(attacker==null||attacker.level()!=city||attacker.distanceToSqr(npc)>24*24)return false;
        npc.setTarget(null);npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
        if((npc.tickCount+npc.getId())%10!=0)return true;
        Vec3 away=npc.position().subtract(attacker.position()).multiply(1,0,1).normalize();if(away.lengthSqr()<.01)away=new Vec3(1,0,0);
        for(int turn:new int[]{0,1,-1,2,-2}){double angle=Math.atan2(away.z,away.x)+turn*Math.PI/4;var target=npc.blockPosition().offset((int)Math.round(Math.cos(angle)*8),0,(int)Math.round(Math.sin(angle)*8));
            for(int dy:new int[]{0,1,-1}){var at=target.offset(0,dy,0);if(!city.hasChunkAt(at)||!NapoliResidentHomes.walkable(city,at))continue;var path=npc.getNavigation().createPath(at,0);if(path!=null&&path.canReach()&&CityMovement.beforeMove(npc,at)){npc.getNavigation().moveTo(path,1.35);return true;}}
        }return true;
    }
    static void killed(NapoliResident npc,ServerLevel city){
        endRetaliation(npc);
        if(!human(npc)||PhoneServices.temporary(npc)||VirtualPopulation.managed(npc))return;String key=npc.getUUID().toString();if(returning(city,npc.getUUID()))return;
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,city.registryAccess());npc.saveWithoutId(out);
        var all=new HashMap<>(city.getAttachedOrElse(RETURNS,Map.of()));all.put(key,new Return(Pickpocket.day(npc)+1,npc.returnPost(),out.buildResult(),NapoliCivicLife.profile(city,npc.getUUID())!=null,PolicePatrols.managed(npc)));city.setAttached(RETURNS,Map.copyOf(all));
        CityMovement.release(city,npc.getUUID());CityNeighborhood.leave(city,npc.getUUID());CityNetwork.npcTicket(city,npc.getUUID(),null);CityMobility.cancel(city,npc.getUUID());CityJourneys.unmaterialized(city,npc.getUUID());
        var calls=new HashMap<>(city.getAttachedOrElse(CALLS,Map.of()));calls.remove(key);city.setAttached(CALLS,Map.copyOf(calls));
    }
    static void tick(ServerLevel city){
        long now=city.getGameTime(),day=Math.floorDiv(city.getOverworldClockTime(),24000);
        var calls=new HashMap<>(city.getAttachedOrElse(CALLS,Map.of()));boolean changed=false;
        for(var e:List.copyOf(calls.entrySet())){
            var c=e.getValue();if(c.until()<=now||absent(city,UUID.fromString(e.getKey()))){calls.remove(e.getKey());changed=true;continue;}
            if(c.reported()||now<c.callAt())continue;var player=city.getServer().getPlayerList().getPlayer(c.attacker());
            if(player==null||player.level()!=city||player.isSpectator()||Carabinieri.isJailed(player))continue;
            Carabinieri.denounce(player,offence(c),c.seen());calls.put(e.getKey(),new Complaint(c.attacker(),c.seen(),c.callAt(),c.until(),true,c.crime()));changed=true;
            if(city.getEntity(UUID.fromString(e.getKey())) instanceof NapoliResident npc)for(var viewer:city.players())if(viewer.distanceToSqr(npc)<24*24)NpcSpeech.reply(viewer,npc,CityText.t(offence(c)==Carabinieri.Crime.ASSAULT?"safety.reported":"vehicle.theft.reported"));
        }if(changed)city.setAttached(CALLS,Map.copyOf(calls));
        var pending=new HashMap<>(city.getAttachedOrElse(RETURNS,Map.of()));changed=false;int restored=0;
        for(var e:List.copyOf(pending.entrySet())){
            var r=e.getValue();UUID id=UUID.fromString(e.getKey());if(day<r.day()||city.getEntity(id)!=null||CityJourneys.known(city,id))continue;
            if(r.patrol()){pending.remove(e.getKey());changed=true;continue;} // The bounded patrol manager recreates the same identity.
            if(r.citizen()){
                var citizen=NapoliCivicLife.profile(city,id);if(citizen!=null){var l=CitySimulation.life(city,id);CitySimulation.put(city,id,new CitySimulation.Life(l.needs(),100,l.reputation(),l.experience(),l.rank(),l.absences(),l.food(),now,l.personality(),l.relations(),CitySimulation.memory(l,"Ritorno dopo le cure"),l.water(),l.energy(),l.lastBirth()));CityJourneys.put(city,id,CityJourneys.plan(NapoliCivicLife.home(citizen),NapoliCivicLife.home(citizen),now,80));CityJourneys.unmaterialized(city,id);}
                pending.remove(e.getKey());changed=true;continue;
            }
            if(restored>=4||!city.hasChunkAt(r.at())||city.players().stream().noneMatch(p->p.isAlive()&&!p.isSpectator()&&r.at().distToCenterSqr(p.position())<96*96))continue;
            var at=CityJourneys.spawn(city,r.at());if(at==null||!ResidentArrival.unobserved(city,at))continue;
            var npc=NapoliResident.create(city,NapoliResident.Role.GENNARO,at,0);npc.load(TagValueInput.create(ProblemReporter.DISCARDING,city.registryAccess(),r.actor()));npc.setUUID(id);npc.setHealth(npc.getMaxHealth());npc.deathTime=0;npc.hurtTime=0;npc.setInvulnerableTime(0);npc.setDeltaMovement(Vec3.ZERO);npc.setTarget(null);npc.clearFire();npc.stopSleeping();npc.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,npc.getYRot(),0);
            if(city.addFreshEntity(npc)){pending.remove(e.getKey());changed=true;restored++;}
        }if(changed)city.setAttached(RETURNS,Map.copyOf(pending));
    }
    static void register(){
        ServerLivingEntityEvents.AFTER_DEATH.register((victim,source)->{if(victim instanceof NapoliResident npc&&npc.level() instanceof ServerLevel city)killed(npc,city);});
        ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%20==0)for(var city:s.getAllLevels())tick(city);});
    }
    private CityResidentSafety(){}
}
