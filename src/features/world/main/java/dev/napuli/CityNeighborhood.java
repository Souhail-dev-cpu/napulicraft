package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;

/** Short scenes use existing residents, with a shared cooldown for nearby listeners. */
final class CityNeighborhood {
    private record Scene(String kind,UUID partner,long until,BlockPos target,UUID basket){}
    private static final Map<ServerLevel,Map<UUID,Scene>> SCENES=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,Long>> HEARD=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,Long>> NEXT=new WeakHashMap<>();
    static boolean busy(ServerLevel city,UUID id) {
        return SCENES.getOrDefault(city, Map.of()).containsKey(id);
    }

    static boolean free(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity wanted){
        if (NeighbourScenes.participating(npc)) return false;
        var life=CitySimulation.life(city,c.id());
        return !npc.isSleeping()&&!npc.isPassenger()&&npc.getTarget()==null&&!CityPublicOrder.jailed(city,c.id())&&!CityConversation.engaged(city,c.id())
                &&life.health()>=45&&life.needs().hunger()>=30&&life.needs().sleep()>=25&&life.needs().bladder()>=25
                &&(wanted==NapoliHouseholds.Activity.SOCIAL||wanted==NapoliHouseholds.Activity.PLAY||wanted==NapoliHouseholds.Activity.REST);
    }
    private static void finish(ServerLevel city,UUID actor,Scene scene,boolean completed){
        var scenes=SCENES.get(city);scenes.remove(actor);
        if(scene.basket()!=null){var basket=city.getEntity(scene.basket());if(basket!=null)basket.discard();}
        var ids=new ArrayList<UUID>();ids.add(actor);
        if(scene.partner()!=null){var paired=scenes.get(scene.partner());if(paired!=null&&actor.equals(paired.partner())){scenes.remove(scene.partner());ids.add(scene.partner());}}
        for(var id:ids){if(city.getEntity(id) instanceof NapoliResident npc){npc.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);npc.setGesture(CityGestures.Gesture.NONE);}
            if(completed&&scene.partner()!=null) enjoyedConversation(city,id);}
    }
    static void enjoyedConversation(ServerLevel city, UUID id) {
        var life = CitySimulation.life(city,id);
        CitySimulation.put(city,id,life.withNeeds(life.needs().change(0,0,0,4,8,0),
                life.food(),life.last(),life.water(),life.energy()));
    }
    static void leave(ServerLevel city,UUID id){var scenes=SCENES.get(city);if(scenes!=null){var scene=scenes.get(id);if(scene!=null)finish(city,id,scene,false);}}
    static BlockPos cafe(BlockPos from){
        var local=CityProfessions.Category.FOOD.street();
        return from.distSqr(local)<from.distSqr(NapoliMap.CAFE)?local:NapoliMap.CAFE;
    }
    static void say(ServerLevel city,NapoliResident npc,String text,int range){
        var heard=HEARD.computeIfAbsent(city,k->new HashMap<>());long now=city.getGameTime();
        for(var p:city.players())if(!p.isSpectator()&&p.distanceToSqr(npc)<range*range&&now>=heard.getOrDefault(p.getUUID(),0L)){
            NpcSpeech.say(p,npc,Component.literal(text));heard.put(p.getUUID(),now+200);
        }
        CityEffects.sound(city,null,npc.blockPosition(),SoundEvents.VILLAGER_AMBIENT,SoundSource.NEUTRAL,.25f,1);
    }
    /** Stay together on the way to the child's own school, while both actors are nearby. */
    static boolean schoolEscort(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c) {
        long time = NapoliBroadcast.time(city), day = NapoliBroadcast.day(city);
        if (time < 2200 || time > 4000 || Math.floorMod(day,7) >= 5) return false;
        int age = c.age(day);
        if (age >= NapoliCivicLife.ADULT_AGE) {
            var child = CityRelationships.escortedChild(city,c,time);
            if (child == null) return false;
            var target = CityRelationships.school(city,child);
            var pupil = city.getEntity(child.id());
            if (pupil instanceof NapoliResident && pupil.distanceToSqr(npc) > 16 && pupil.distanceToSqr(npc) < 16*16) {
                npc.getNavigation().stop();
            } else {
                CityDomestic.move(npc,CityRoutines.localGoal(city,npc,target));
            }
            return true;
        }
        if (age < 3 || age >= 12 || c.parents().isEmpty()) return false;
        var carer = city.getEntity(CityRelationships.carer(city,c));
        if (!(carer instanceof NapoliResident adult) || adult.activity() != NapoliHouseholds.Activity.SCHOOL
                || adult.distanceToSqr(npc) <= 16 || adult.distanceToSqr(npc) >= 16*16
                || CityJourneys.at(city,c,CityRelationships.school(city,c),7)) return false;
        CityDomestic.move(npc,CityRoutines.localGoal(city,npc,adult.blockPosition()));
        return true;
    }
    static boolean tick(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity wanted){
        var scenes=SCENES.computeIfAbsent(city,k->new HashMap<>());var scene=scenes.get(c.id());long now=city.getGameTime();
        if(scene!=null){
            var partner=scene.partner()==null?null:city.getEntity(scene.partner());
            var friend=scene.partner()==null?null:NapoliCivicLife.profile(city,scene.partner());
            boolean together=partner instanceof NapoliResident other&&other.isAlive()&&friend!=null&&npc.distanceToSqr(other)<=36&&npc.hasLineOfSight(other)
                    &&free(other,city,friend,CitySimulation.activity(city,friend,CitySimulation.life(city,friend.id()),NapoliBroadcast.time(city)));
            if(now>=scene.until()||!free(npc,city,c,wanted)||scene.partner()!=null&&!together){
                finish(city,c.id(),scene,now>=scene.until()&&together&&free(npc,city,c,wanted));return false;
            }
            if(scene.kind().equals("bar")||scene.kind().equals("chat")){
                if(partner!=null)npc.getLookControl().setLookAt(partner,30,30);
                npc.setItemSlot(EquipmentSlot.MAINHAND,scene.kind().equals("bar")?new ItemStack(Napuli.CAFE):ItemStack.EMPTY);npc.setActivity(NapoliHouseholds.Activity.SOCIAL);npc.getNavigation().stop();
                if(scene.until()-now<=40&&partner instanceof NapoliResident other)say(city,other,scene.kind().equals("bar")?"Eh, certe giornate non si dimenticano. Prendiamoci un altro caffè.":"Grazie del pensiero! Ci vediamo domani.",18);
            }else{
                npc.setActivity(NapoliHouseholds.Activity.SHOP);CityDomestic.move(npc,scene.target());
                if(scene.target().distToCenterSqr(npc.position())<3&&scene.basket()!=null){
                    var basket=city.getEntity(scene.basket());if(basket!=null){double progress=Math.clamp((scene.until()-now)/160.0,0,1);double drop=4*(1-Math.abs(2*progress-1));basket.snapTo(scene.target().getX()+.5,scene.target().getY()-.2-drop,scene.target().getZ()+1.5,0,0);}
                    CityEffects.particles(city,ParticleTypes.WHITE_ASH,scene.target().getX()+.5,scene.target().getY()-1,scene.target().getZ()+1.5,3,0,.6,0,0);
                }
            }return true;
        }
        if(now<NEXT.computeIfAbsent(city,k->new HashMap<>()).getOrDefault(c.id(),0L)||!free(npc,city,c,wanted))return false;
        long time=NapoliBroadcast.time(city),day=NapoliBroadcast.day(city);
        if(c.age(day)>=60&&time>=9000&&time<12500&&cafe(npc.blockPosition()).distToCenterSqr(npc.position())<20*20){
            for(var other:city.getEntitiesOfClass(NapoliResident.class,npc.getBoundingBox().inflate(4))){
                var friend=NapoliCivicLife.profile(city,other.getUUID());if(friend==null||friend.id().equals(c.id())||friend.age(day)<60||scenes.containsKey(friend.id())||now<NEXT.get(city).getOrDefault(friend.id(),0L)||!npc.hasLineOfSight(other)||!free(other,city,friend,CitySimulation.activity(city,friend,CitySimulation.life(city,friend.id()),time)))continue;
                scenes.put(c.id(),new Scene("bar",friend.id(),now+240,null,null));scenes.put(friend.id(),new Scene("bar",c.id(),now+240,null,null));
                NEXT.get(city).put(c.id(),now+3600);NEXT.get(city).put(friend.id(),now+3600);CitySimulation.encounter(city,c.id(),friend.id(),day);
                say(city,npc,Math.floorMod(day+c.id().hashCode(),2)==0?"Ti ricordi quando qui passava il vecchio tram?":"Ieri il Napoli ci ha fatto soffrire fino alla fine!",18);return true;
            }
        }
        if(wanted==NapoliHouseholds.Activity.SOCIAL||wanted==NapoliHouseholds.Activity.PLAY){
            for(var other:city.getEntitiesOfClass(NapoliResident.class,npc.getBoundingBox().inflate(3))){
                var neighbor=NapoliCivicLife.profile(city,other.getUUID());if(neighbor==null||neighbor.id().equals(c.id())||scenes.containsKey(neighbor.id())||now<NEXT.get(city).getOrDefault(neighbor.id(),0L)||!npc.hasLineOfSight(other)||!free(other,city,neighbor,CitySimulation.activity(city,neighbor,CitySimulation.life(city,neighbor.id()),time))||(c.age(day)<18)!=(neighbor.age(day)<18))continue;
                scenes.put(c.id(),new Scene("chat",neighbor.id(),now+240,null,null));scenes.put(neighbor.id(),new Scene("chat",c.id(),now+240,null,null));NEXT.get(city).put(c.id(),now+3600);NEXT.get(city).put(neighbor.id(),now+3600);CitySimulation.encounter(city,c.id(),neighbor.id(),day);
                npc.getLookControl().setLookAt(other,30,30);other.getLookControl().setLookAt(npc,30,30);npc.animate(CityGestures.Gesture.WAVE,40);other.animate(CityGestures.Gesture.HAPPY,50);
                say(city,npc,city.isRaining()?"Vieni sotto, che ti bagni tutto!":c.age(day)<18?"Dopo i compiti ci troviamo in piazza?":CitySimulation.life(city,c.id()).relations().getOrDefault(neighbor.id().toString(),50)>=60?"Uè, "+neighbor.name()+"! Ti va di fermarti a parlare?":"Come sta la famiglia? È un po' che non ci fermiamo a parlare.",14);return true;
            }
        }
        return false;
    }
    static void register(){
        ServerEntityEvents.ENTITY_LOAD.register((entity,city)->{if(entity.entityTags().contains("napuli_panaro")&&SCENES.getOrDefault(city,Map.of()).values().stream().noneMatch(s->entity.getUUID().equals(s.basket())))entity.discard();});
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%100!=0)return;var city=server.getLevel(NapoliMap.LEVEL);if(city==null)return;long time=NapoliBroadcast.time(city);
            var scenes=SCENES.get(city);if(scenes!=null)scenes.entrySet().removeIf(entry->{var scene=entry.getValue();if(city.getEntity(entry.getKey())!=null)return false;if(scene.basket()!=null){var basket=city.getEntity(scene.basket());if(basket!=null)basket.discard();}return true;});
            if(time<16500&&time>900)return;
            for(var p:city.players())if(p.isSprinting())for(var npc:city.getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(10)))if(npc.isSleeping()){
                var next=NEXT.computeIfAbsent(city,k->new HashMap<>());if(city.getGameTime()<next.getOrDefault(npc.getUUID(),0L))continue;
                next.put(npc.getUUID(),city.getGameTime()+2400);say(city,npc,"Facite piano, qui c'è chi dorme!",12);
                var l=CitySimulation.life(city,npc.getUUID());CitySimulation.put(city,npc.getUUID(),l.career(l.health(),l.reputation(),l.experience(),l.rank(),l.absences(),CitySimulation.memory(l,"Ho chiesto a "+p.getName().getString()+" di non fare rumore durante la notte.")));break;
            }
        });
    }
    private CityNeighborhood(){}
}
