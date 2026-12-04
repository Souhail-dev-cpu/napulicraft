package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;

/** Apprentices practice at a real workbench. Commissions reserve a finite municipal payment. */
final class WorkApprenticeship {
    record Skill(int practice,long day,int daily,int step,long next){
        static final Codec<Skill> CODEC=RecordCodecBuilder.create(i->i.group(Codec.INT.fieldOf("practice").forGetter(Skill::practice),Codec.LONG.fieldOf("day").forGetter(Skill::day),Codec.INT.fieldOf("daily").forGetter(Skill::daily),Codec.INT.fieldOf("step").forGetter(Skill::step),Codec.LONG.fieldOf("next").forGetter(Skill::next)).apply(i,Skill::new));
        static final Skill NEW=new Skill(0,-1,0,0,0);
    }
    record Order(UUID player,String contract,int difficulty,int units,int reward,long opened,long due,int state){
        static final Codec<Order> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("player").forGetter(Order::player),Codec.STRING.fieldOf("contract").forGetter(Order::contract),Codec.INT.fieldOf("difficulty").forGetter(Order::difficulty),Codec.INT.fieldOf("units").forGetter(Order::units),Codec.INT.fieldOf("reward").forGetter(Order::reward),Codec.LONG.fieldOf("opened").forGetter(Order::opened),Codec.LONG.fieldOf("due").forGetter(Order::due),Codec.INT.fieldOf("state").forGetter(Order::state)).apply(i,Order::new));
        Order closed(int state){return new Order(player,contract,difficulty,units,reward,opened,due,state);}
    }
    static final AttachmentType<Map<String,Skill>> SKILLS=AttachmentRegistry.<Map<String,Skill>>builder().persistent(Codec.unboundedMap(Codec.STRING,Skill.CODEC)).copyOnDeath().buildAndRegister(Napuli.id("trade_skills"));
    static final AttachmentType<Map<String,Order>> ORDERS=AttachmentRegistry.<Map<String,Order>>builder().persistent(Codec.unboundedMap(Codec.STRING,Order.CODEC)).buildAndRegister(Napuli.id("trade_commissions"));
    static Skill skill(ServerPlayer p,NapoliEmployment.Contract c){return p.getAttachedOrElse(SKILLS,Map.of()).getOrDefault(c.id(),Skill.NEW);}
    static int level(ServerPlayer p,NapoliEmployment.Contract c){return Math.clamp(skill(p,c).practice()/4,0,3);}
    static void put(ServerPlayer p,NapoliEmployment.Contract c,Skill skill){var all=new HashMap<>(p.getAttachedOrElse(SKILLS,Map.of()));all.put(c.id(),skill);p.setAttached(SKILLS,Map.copyOf(all));}
    static Item material(NapoliEmployment.Contract c){return switch(c){case CARPENTER->Items.OAK_LOG;case BAKER,MERCHANT->Items.WHEAT;case GARDENER->Items.OAK_SAPLING;case FISHER->Items.COD;case CLEANER->Items.PAPER;case PORTER,COURIER->Items.IRON_NUGGET;};}
    static Item product(NapoliEmployment.Contract c){return c.supplies!=null?c.supplies:c==NapoliEmployment.Contract.CLEANER?Items.PAPER:Items.IRON_NUGGET;}
    static String technique(NapoliEmployment.Contract c,int step){return switch(c){case CARPENTER->new String[]{"Misura e segna il legno","Taglia seguendo la misura","Controlla e rifinisci"}[step];case BAKER->new String[]{"Pesa gli ingredienti","Lavora l'impasto","Controlla la cottura"}[step];case FISHER->new String[]{"Prepara lenza ed esca","Esegui il recupero","Seleziona il pescato"}[step];case GARDENER->new String[]{"Prepara il terreno","Cura la pianta","Controlla radici e irrigazione"}[step];default->new String[]{"Prepara materiali e percorso","Esegui il lavoro con cura","Controlla la consegna"}[step];};}
    static boolean tool(ServerPlayer p,NapoliEmployment.Contract c){int slot=WorkCareer.toolSlot(p,c);if(slot<0)return false;var tool=p.getInventory().getItem(slot);return !tool.isDamageableItem()||tool.getDamageValue()<tool.getMaxDamage()-1;}
    static boolean practice(ServerPlayer p){
        return p.level().dimension()==NapoliMap.LEVEL&&practiceAt(p);
    }
    static boolean practiceAt(ServerPlayer p){
        var c=WorkCareer.selected(p);if(c==null||!WorkCareer.nearAt(p,c)||!tool(p,c))return false;var s=skill(p,c);long now=p.level().getGameTime(),day=NapoliBroadcast.day(p.level());int daily=s.day()==day?s.daily():0;if(daily>=4||s.practice()>=12||now<s.next())return false;
        if(s.step()<2){put(p,c,new Skill(s.practice(),day,daily,s.step()+1,now+40));return true;}
        if(!CityEconomy.take(p,material(c),1))return false;put(p,c,new Skill(s.practice()+1,day,daily+1,0,now+100));int slot=WorkCareer.toolSlot(p,c);var equipment=p.getInventory().getItem(slot);if(equipment.isDamageableItem())equipment.setDamageValue(equipment.getDamageValue()+1);var a=WorkCareer.get(p,c);WorkCareer.put(p,c,new WorkCareer.Career(a.xp()+8,a.rank(),a.tier(),a.shifts(),a.earned(),a.serial(),a.issued()));return true;
    }
    static Order order(ServerLevel city,UUID p){return city.getAttachedOrElse(ORDERS,Map.of()).get(p.toString());}
    static void put(ServerLevel city,Order order){var all=new HashMap<>(city.getAttachedOrElse(ORDERS,Map.of()));all.put(order.player().toString(),order);city.setAttached(ORDERS,Map.copyOf(all));}
    static boolean accept(ServerPlayer p,int difficulty){
        return p.level().dimension()==NapoliMap.LEVEL&&acceptAt(p,difficulty);
    }
    static boolean acceptAt(ServerPlayer p,int difficulty){
        var c=WorkCareer.selected(p);if(c==null||difficulty<0||difficulty>2||!WorkCareer.nearAt(p,c)||!tool(p,c)||level(p,c)<difficulty||WorkCareer.get(p,c).tier()<Math.max(0,difficulty-1))return false;var city=p.level();expire(city);var old=order(city,p.getUUID());if(old!=null&&(old.state()==0||old.opened()/24000==city.getGameTime()/24000))return false;
        int units=(difficulty+1)*4,reward=8+units*2+WorkCareer.get(p,c).tier()*5;if(WorkEconomy.fund(city)<reward||city.getAttachedOrElse(ORDERS,Map.of()).size()>=128&&old==null)return false;
        city.setAttached(WorkEconomy.FUND,WorkEconomy.fund(city)-reward);put(city,new Order(p.getUUID(),c.id(),difficulty,units,reward,city.getGameTime(),city.getGameTime()+6000,0));return true;
    }
    static boolean deliver(ServerPlayer p){
        return p.level().dimension()==NapoliMap.LEVEL&&deliverAt(p);
    }
    static boolean deliverAt(ServerPlayer p){
        expire(p.level());var o=order(p.level(),p.getUUID());if(o==null||o.state()!=0)return false;var c=NapoliEmployment.find(o.contract());if(c==null||!WorkCareer.nearAt(p,c)||!tool(p,c)||level(p,c)<o.difficulty()||WorkCareer.get(p,c).tier()<Math.max(0,o.difficulty()-1)||!NapoliStreet.canCredit(p,o.reward())||!CityEconomy.take(p,product(c),o.units()))return false;
        put(p.level(),o.closed(1));WorkEconomy.delivery(p.level(),c,o.units());NapoliStreet.credit(p,o.reward(),"commission",c.id());var a=WorkCareer.get(p,c);WorkCareer.put(p,c,new WorkCareer.Career(a.xp()+12+o.difficulty()*8,a.rank(),a.tier(),a.shifts(),a.earned()+o.reward(),a.serial(),a.issued()));return true;
    }
    static void expire(ServerLevel city){var all=new HashMap<>(city.getAttachedOrElse(ORDERS,Map.of()));boolean changed=false;for(var entry:all.entrySet()){var o=entry.getValue();if(o.state()==0&&city.getGameTime()>o.due()){WorkEconomy.revenue(city,o.reward());entry.setValue(o.closed(2));changed=true;}}changed|=all.values().removeIf(o->o.state()!=0&&city.getGameTime()-o.opened()>7L*24000);if(changed)city.setAttached(ORDERS,Map.copyOf(all));}
    static int menu(ServerPlayer p){var c=WorkCareer.selected(p);if(c==null)return CompanionWork.menu(p);var s=skill(p,c);var rows=new ArrayList<CompanionBoard.Entry>();rows.add(CityCompanionship.row("Abilità "+level(p,c)+"/3 · esercizi "+s.practice()+"/12","Ogni livello aggiunge €2/ora al lavoro. Massimo quattro esercizi al giorno.",""));rows.add(CityCompanionship.row(technique(c,s.step()),"Tre fasi al banco, con attrezzo assegnato. Materiale finale: 1 × "+material(c).getDefaultInstance().getHoverName().getString(),"apprendistato pratica"));for(int difficulty=0;difficulty<=2;difficulty++)rows.add(CityCompanionship.row(new String[]{"Incarico semplice","Incarico qualificato","Incarico specialistico"}[difficulty],"Richiede abilità "+difficulty+", "+((difficulty+1)*4)+" × "+product(c).getDefaultInstance().getHoverName().getString()+". Compenso riservato dal fondo cittadino.","apprendistato incarico "+difficulty));var o=order(p.level(),p.getUUID());if(o!=null&&o.state()==0)rows.add(CityCompanionship.row("Consegna incarico · €"+o.reward(),o.units()+" pezzi; tempo rimasto "+Math.max(0,(o.due()-p.level().getGameTime())/20)+" secondi. Torna al banco del mestiere.","apprendistato consegna"));return CityCompanion.show(p,"apprendistato",Component.literal("Apprendistato e incarichi"),rows);}
    static int feedback(ServerPlayer p,boolean ok){p.sendOverlayMessage(Component.literal(ok?"Avanzamento registrato.":"Controlla banco, abilità, attrezzi, materiali e tempo tra le fasi."));return ok?1:0;}
    static void register(){CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("apprendistato").executes(c->menu(c.getSource().getPlayerOrException())).then(Commands.literal("pratica").executes(c->feedback(c.getSource().getPlayerOrException(),practice(c.getSource().getPlayerOrException())))).then(Commands.literal("consegna").executes(c->feedback(c.getSource().getPlayerOrException(),deliver(c.getSource().getPlayerOrException())))).then(Commands.literal("incarico").then(Commands.argument("difficolta",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,2)).executes(c->feedback(c.getSource().getPlayerOrException(),accept(c.getSource().getPlayerOrException(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c,"difficolta"))))))));ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)expire(city);}});}
    private WorkApprenticeship(){}
}
