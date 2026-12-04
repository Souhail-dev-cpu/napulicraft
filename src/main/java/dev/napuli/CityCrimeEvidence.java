package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

/** Provenance remains on the actual item; a testimony contains only a named observer's dated observation. */
final class CityCrimeEvidence {
    private static final String OWNER="napuli_property_owner",TOKEN="napuli_property_token",OFFENDER="napuli_property_offender",LORE="napuli_property_original_lore",LINE="napuli_property_lore_index";
    record Testimony(UUID witness,UUID subject,String name,String crime,BlockPos position,String vehicle,long at){
        static final Codec<Testimony> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("witness").forGetter(Testimony::witness),UUIDUtil.CODEC.fieldOf("subject").forGetter(Testimony::subject),Codec.STRING.fieldOf("name").forGetter(Testimony::name),Codec.STRING.fieldOf("crime").forGetter(Testimony::crime),BlockPos.CODEC.fieldOf("position").forGetter(Testimony::position),Codec.STRING.fieldOf("vehicle").forGetter(Testimony::vehicle),Codec.LONG.fieldOf("at").forGetter(Testimony::at)).apply(i,Testimony::new));
    }
    static final AttachmentType<Map<String,Testimony>> TESTIMONIES=AttachmentRegistry.<Map<String,Testimony>>builder().persistent(Codec.unboundedMap(Codec.STRING,Testimony.CODEC)).buildAndRegister(Napuli.id("crime_testimonies"));
    static ItemStack mark(ItemStack original,LivingEntity owner,UUID offender){
        var result=original.copy();var tag=result.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(!tag.contains(OWNER)){tag.putString(OWNER,owner.getUUID().toString());tag.putString(TOKEN,UUID.randomUUID().toString());tag.putBoolean(LORE,result.has(DataComponents.LORE));var lore=new ArrayList<>(result.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines());tag.putInt(LINE,lore.size());lore.add(Component.literal("Proprietà: "+owner.getName().getString()));result.set(DataComponents.LORE,new ItemLore(lore));}
        if(offender!=null)tag.putString(OFFENDER,offender.toString());result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return result;
    }
    static String owner(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getStringOr(OWNER,"");}
    static String token(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getStringOr(TOKEN,"");}
    static boolean stolen(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(OFFENDER);}
    static String crimeName(String crime){return switch(crime){case "THEFT"->"un furto";case "ROBBERY"->"una rapina";case "PIZZO"->"un'estorsione";case "SHOOTING"->"una sparatoria";case "ASSAULT"->"un'aggressione";case "CASCO"->"guida senza casco";case "VANDALISM"->"un atto di vandalismo";case "TRESPASS"->"un'intrusione in casa";case "HOMICIDE"->"un omicidio";default->"un reato";};}
    static ItemStack clean(ItemStack original){var item=original.copy();var tag=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();boolean hadLore=tag.getBooleanOr(LORE,true);var lore=new ArrayList<>(item.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines());int line=tag.getIntOr(LINE,lore.size()-1);if(line>=0&&line<lore.size()&&lore.get(line).getString().startsWith("Proprietà: "))lore.remove(line);tag.remove(OWNER);tag.remove(TOKEN);tag.remove(OFFENDER);tag.remove(LORE);tag.remove(LINE);if(tag.isEmpty())item.remove(DataComponents.CUSTOM_DATA);else item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));if(lore.isEmpty()&&!hadLore)item.remove(DataComponents.LORE);else item.set(DataComponents.LORE,new ItemLore(lore));return item;}
    static boolean returnItem(ServerPlayer p,NapoliResident npc,String required){
        for(int slot=0;slot<p.getInventory().getContainerSize();slot++){var item=p.getInventory().getItem(slot);if(!owner(item).equals(npc.getUUID().toString())||!required.isEmpty()&&!token(item).equals(required))continue;var returned=clean(item.copyWithCount(1));
            for(var target:Pickpocket.inventory(npc).subList(0,9)){var present=target.get();if(present.isEmpty()||ItemStack.isSameItemSameComponents(present,returned)&&present.getCount()<present.getMaxStackSize()){target.set(present.isEmpty()?returned:present.copyWithCount(present.getCount()+1));item.shrink(1);return true;}}
        }return false;
    }
    static void witness(NapoliResident npc,ServerPlayer offender,Carabinieri.Crime crime,BlockPos scene){
        var city=offender.level();long now=city.getGameTime();var all=new HashMap<>(city.getAttachedOrElse(TESTIMONIES,Map.of()));String key=npc.getUUID()+"/"+offender.getUUID()+"/"+crime.name()+"/"+(now/1200);
        if(all.containsKey(key))return;all.put(key,new Testimony(npc.getUUID(),offender.getUUID(),offender.getName().getString(),crime.name(),scene.immutable(),PoliceManhunt.description(offender.getVehicle()),now));
        int budget=12;for(var observer:city.getEntitiesOfClass(NapoliResident.class,npc.getBoundingBox().inflate(16),n->n!=npc&&n.isAlive()&&!n.role().spirit()&&n.hasLineOfSight(npc)&&n.hasLineOfSight(offender))){if(budget--<=0)break;String observed=observer.getUUID()+"/"+offender.getUUID()+"/"+crime.name()+"/"+(now/1200);if(all.putIfAbsent(observed,new Testimony(observer.getUUID(),offender.getUUID(),offender.getName().getString(),crime.name(),scene.immutable(),PoliceManhunt.description(offender.getVehicle()),now))==null&&NapoliCivicLife.profile(city,observer.getUUID())!=null)CityCompanionship.change(city,observer.getUUID(),offender.getUUID(),-2,"Ho visto come ti sei comportato nel quartiere.");}
        all.values().removeIf(v->now-v.at()>7L*24000);while(all.size()>256){var oldest=all.entrySet().stream().min(Comparator.comparingLong(e->e.getValue().at())).orElseThrow();all.remove(oldest.getKey());}city.setAttached(TESTIMONIES,Map.copyOf(all));
        CityReputation.record(city,offender.getUUID(),npc.getUUID(),"crime_"+crime.name(),offender.getName().getString()+" è stato coinvolto in "+crimeName(crime.name())+" "+CityDialogue.place(scene)+".",-10);
    }
    static void tell(ServerPlayer p,UUID witness){var t=p.level().getAttachedOrElse(TESTIMONIES,Map.of()).values().stream().filter(v->v.witness().equals(witness)&&p.level().getGameTime()-v.at()<7L*24000).max(Comparator.comparingLong(Testimony::at)).orElse(null);String text=t==null?"Non ho assistito a fatti recenti da poterti riferire.":"Ho visto "+t.name()+" coinvolto in "+crimeName(t.crime())+" "+CityDialogue.place(t.position())+". "+t.vehicle()+" Non so dove sia adesso.";NpcSpeech.say(p,witness,Component.literal(text));}
    static void recognized(ServerPlayer p,NapoliCivicLife.Citizen c){if(!owner(p.getMainHandItem()).equals(c.id().toString()))return;NpcSpeech.say(p,c.id(),Component.literal("Quello è un mio oggetto. Puoi restituirmelo dal menu delle relazioni."));}
    static int confiscate(ServerPlayer p){int count=0;for(int i=0;i<p.getInventory().getContainerSize();i++){var item=p.getInventory().getItem(i);if(!stolen(item))continue;count+=item.getCount();p.getInventory().setItem(i,ItemStack.EMPTY);}if(count>0)p.sendSystemMessage(Component.literal("Oggetti identificati come rubati sequestrati: "+count));return count;}
    static void register(){}
    private CityCrimeEvidence(){}
}
