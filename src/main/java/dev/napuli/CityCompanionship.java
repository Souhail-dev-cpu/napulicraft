package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

/** Promises and hospitality belong to one citizen/visitor pair and settle exactly once. */
final class CityCompanionship {
    record Contact(String promise,long opened,long due,int outcome,String memory,long at,String home,long visitUntil,long rewarded){
        static final Codec<Contact> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("promise").forGetter(Contact::promise),Codec.LONG.fieldOf("opened").forGetter(Contact::opened),Codec.LONG.fieldOf("due").forGetter(Contact::due),Codec.INT.fieldOf("outcome").forGetter(Contact::outcome),Codec.STRING.fieldOf("memory").forGetter(Contact::memory),Codec.LONG.fieldOf("at").forGetter(Contact::at),Codec.STRING.fieldOf("home").forGetter(Contact::home),Codec.LONG.fieldOf("visit_until").forGetter(Contact::visitUntil),Codec.LONG.fieldOf("rewarded").forGetter(Contact::rewarded)).apply(i,Contact::new));
        static Contact fresh(){return new Contact("",-1,-1,1,"",0,"",0,-1);}
    }
    static final AttachmentType<Map<String,Contact>> CONTACTS=AttachmentRegistry.<Map<String,Contact>>builder().persistent(Codec.unboundedMap(Codec.STRING,Contact.CODEC)).buildAndRegister(Napuli.id("visitor_friendships"));
    static String key(UUID npc,UUID player){return npc+"/"+player;}
    static Contact get(ServerLevel city,UUID npc,UUID player){return city.getAttachedOrElse(CONTACTS,Map.of()).getOrDefault(key(npc,player),Contact.fresh());}
    static void put(ServerLevel city,UUID npc,UUID player,Contact contact){var all=new HashMap<>(city.getAttachedOrElse(CONTACTS,Map.of()));all.put(key(npc,player),contact);if(all.size()>8192)all.entrySet().stream().filter(e->e.getValue().outcome()!=0&&e.getValue().home().isEmpty()&&!e.getKey().equals(key(npc,player))).min(Comparator.comparingLong(e->e.getValue().at())).ifPresent(e->all.remove(e.getKey()));city.setAttached(CONTACTS,Map.copyOf(all));}
    static String relation(CitySocial.Bond b){return b.trust()<=25||b.grievances()>=2?"Rivalità":b.trust()>=85&&b.favors()>=2?"Amicizia stretta":b.trust()>=65&&b.meetings()>=2?"Amicizia":b.trust()>=55?"Conoscenza fidata":"Conoscenza";}
    static void change(ServerLevel city,UUID npc,UUID player,int amount,String memory){
        var b=CitySocial.bond(city,npc,player);CitySocial.put(city,npc,player,new CitySocial.Bond(Math.clamp(b.trust()+amount,0,100),b.meetings(),b.purchases(),b.favors(),b.grievances(),b.met(),b.helped(),b.apologized()));var c=get(city,npc,player);
        put(city,npc,player,new Contact(c.promise(),c.opened(),c.due(),c.outcome(),memory,city.getGameTime(),c.home(),c.visitUntil(),c.rewarded()));
    }
    static String memory(ServerPlayer p,UUID npc){var c=get(p.level(),npc,p.getUUID());if(c.outcome()==0)return "Ricordo la tua promessa: due pani entro il giorno "+c.due()+".";return c.memory();}
    static int menu(ServerPlayer p,UUID id){
        var c=CitySocial.nearby(p,id);if(c==null)return 0;CitySocial.meet(p.level(),id,p.getUUID(),NapoliBroadcast.day(p.level()));var b=CitySocial.bond(p.level(),id,p.getUUID());var contact=get(p.level(),id,p.getUUID());String prefix="amicizia "+id+" ";var rows=new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry(Component.literal(relation(b)+" · fiducia "+b.trust()+"/100"),Component.literal(memory(p,id)),""));
        rows.add(row("Prometti un aiuto","Porta due pani entro domani; una promessa mancata lascia un ricordo.",prefix+"prometti"));
        if(contact.outcome()==0)rows.add(row("Mantieni la promessa","Consegna due pani a questa persona.",prefix+"mantieni"));
        rows.add(row("Chiedi un invito a casa","Gli amici ti invitano per una visita; gli oggetti personali restano privati.",prefix+"visita"));
        rows.add(row("Invita a casa tua","Serve una tua abitazione e una relazione di fiducia.",prefix+"invita"));
        rows.add(row("Offri un passaggio","Sali prima al volante di un'auto o motorino con un posto libero.",prefix+"passaggio"));
        rows.add(row("Richieste del quartiere","Aiuti legati a scorte, salute e oggetti smarriti.","incarichi"));
        rows.add(row("Chiedi cosa ha visto","Solo testimonianze e ricordi realmente posseduti.",prefix+"testimone"));
        rows.add(row("Restituisci un oggetto","Riporta al proprietario un suo oggetto riconoscibile.",prefix+"restituisci"));
        return CityCompanion.show(p,"relazioni",c.name(),rows);
    }
    static CompanionBoard.Entry row(String name,String detail,String command){return new CompanionBoard.Entry(Component.literal(name),Component.literal(detail),command);}
    static int menu(ServerPlayer p,String id){try{return menu(p,UUID.fromString(id));}catch(IllegalArgumentException invalid){return 0;}}
    static boolean promise(ServerPlayer p,UUID id){
        var city=p.level();var c=get(city,id,p.getUUID());long day=NapoliBroadcast.day(city);if(c.outcome()==0||c.opened()>=day)return false;
        put(city,id,p.getUUID(),new Contact("pane",day,day+1,0,"Mi hai promesso un aiuto per domani.",city.getGameTime(),c.home(),c.visitUntil(),c.rewarded()));return true;
    }
    static boolean fulfill(ServerPlayer p,UUID id){
        var city=p.level();var c=get(city,id,p.getUUID());if(c.outcome()!=0||NapoliBroadcast.day(city)>c.due()||!CityEconomy.take(p,Items.BREAD,2))return false;
        put(city,id,p.getUUID(),new Contact(c.promise(),c.opened(),c.due(),1,"Hai mantenuto la promessa: mi hai portato il pane.",city.getGameTime(),c.home(),c.visitUntil(),c.rewarded()));CitySocial.helped(city,id,p.getUUID(),NapoliBroadcast.day(city));
        var life=CitySimulation.life(city,id);CitySimulation.put(city,id,life.withNeeds(life.needs(),life.food()+2,life.last(),life.water(),life.energy()));return true;
    }
    static boolean trusted(ServerLevel city,UUID id,UUID visitor){var b=CitySocial.bond(city,id,visitor);return b.trust()>=65&&b.meetings()>=2&&b.grievances()==0;}
    static boolean visit(ServerPlayer p,NapoliCivicLife.Citizen c){
        if(!trusted(p.level(),c.id(),p.getUUID())||CityLivingHomes.find(c.property())==null||!HouseGuests.host(p.level(),c.property(),c.id()))return false;
        long until=p.level().getGameTime()+4000;var old=get(p.level(),c.id(),p.getUUID());closeVisit(p.level(),c.id(),p.getUUID(),old);if(!HouseGuests.grantForEvent(p.level(),c.property(),c.id(),p.getUUID(),p.getName().getString(),"friendship"))return false;
        put(p.level(),c.id(),p.getUUID(),new Contact(old.promise(),old.opened(),old.due(),old.outcome(),"Ti ho invitato a casa mia: torna a trovarmi.",p.level().getGameTime(),c.property(),until,old.rewarded()));var home=CityLivingHomes.find(c.property());CityCompanion.pin(p,new CityCompanion.Goal("visita",home.entrance(),Component.literal("Visita a "+c.name())));return true;
    }
    static boolean invite(ServerPlayer p,NapoliCivicLife.Citizen c){
        if(!trusted(p.level(),c.id(),p.getUUID()))return false;var home=CityLivingHomes.all().stream().filter(h->HouseGuests.host(p.level(),h.id(),p.getUUID())).min(Comparator.comparingDouble(h->h.entrance().distSqr(p.blockPosition()))).orElse(null);
        if(home==null)return false;var old=get(p.level(),c.id(),p.getUUID());closeVisit(p.level(),c.id(),p.getUUID(),old);if(!HouseGuests.grantForEvent(p.level(),home.id(),p.getUUID(),c.id(),c.name(),"friendship"))return false;put(p.level(),c.id(),p.getUUID(),new Contact(old.promise(),old.opened(),old.due(),old.outcome(),"Mi hai invitato a casa tua: verrò durante l'orario delle visite.",p.level().getGameTime(),"guest:"+home.id(),p.level().getGameTime()+visitDuration(p.level()),old.rewarded()));return true;
    }
    static void closeVisit(ServerLevel city,UUID npc,UUID player,Contact c){if(c.home().isEmpty())return;boolean guest=c.home().startsWith("guest:");HouseGuests.revokeEvent(city,guest?c.home().substring(6):c.home(),guest?player:npc,guest?npc:player,"friendship");}
    static long visitDuration(ServerLevel city){long time=NapoliBroadcast.time(city);return 5500+(time<10500?10500-time:time<16000?0:24000-time+10500);}
    static void tick(ServerLevel city){
        long day=NapoliBroadcast.day(city),now=city.getGameTime();
        for(var entry:List.copyOf(city.getAttachedOrElse(CONTACTS,Map.of()).entrySet())){
            var pair=entry.getKey().split("/");UUID npc=UUID.fromString(pair[0]),player=UUID.fromString(pair[1]);var c=entry.getValue();
            if(c.outcome()==0&&day>c.due()){put(city,npc,player,new Contact(c.promise(),c.opened(),c.due(),2,"Mi avevi promesso un aiuto, ma non sei tornato in tempo.",now,c.home(),c.visitUntil(),c.rewarded()));change(city,npc,player,-10,"Mi avevi promesso un aiuto, ma non sei tornato in tempo.");CityReputation.record(city,player,npc,"broken_promise","una promessa di aiuto non è stata mantenuta.",-6);c=get(city,npc,player);}
            if(!c.home().isEmpty()&&(now>=c.visitUntil()||CitySocial.bond(city,npc,player).trust()<35)){closeVisit(city,npc,player,c);put(city,npc,player,new Contact(c.promise(),c.opened(),c.due(),c.outcome(),c.memory(),c.at(),"",0,c.rewarded()));}
        }
    }
    static int act(ServerPlayer p,UUID id,String action){var c=CitySocial.nearby(p,id);if(c==null)return 0;boolean result=switch(action){case "prometti"->promise(p,id);case "mantieni"->fulfill(p,id);case "visita"->visit(p,c);case "invita"->invite(p,c);case "passaggio"->CityPassengers.invite(p,(NapoliResident)p.level().getEntity(id));case "restituisci"->{boolean returned=CityCrimeEvidence.returnItem(p,(NapoliResident)p.level().getEntity(id),"");if(returned)CityCompanionship.change(p.level(),id,p.getUUID(),3,"Mi hai restituito un mio oggetto.");yield returned;}case "testimone"->{CityCrimeEvidence.tell(p,id);yield true;}default->false;};p.sendOverlayMessage(Component.literal(result?"D'accordo. Il vicino ricorderà questa scelta.":"Non è possibile adesso: controlla fiducia, promessa, abitazione e posti disponibili."));return result?1:0;}
    static void register(){CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("amicizia").then(Commands.argument("persona",StringArgumentType.word()).executes(c->menu(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"persona"))).then(Commands.argument("azione",StringArgumentType.word()).executes(c->{try{return act(c.getSource().getPlayerOrException(),UUID.fromString(StringArgumentType.getString(c,"persona")),StringArgumentType.getString(c,"azione"));}catch(IllegalArgumentException invalid){return 0;}})))));ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});}
    private CityCompanionship(){}
}
