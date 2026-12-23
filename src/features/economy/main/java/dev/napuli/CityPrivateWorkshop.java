package dev.napuli;

import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;

/** A home-based enterprise belongs to its founder. Selling the premises disables its storefront. */
final class CityPrivateWorkshop {
    record Accounts(String house,Map<String,Integer> stock,int till) {
        static final Codec<Accounts> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.STRING.fieldOf("house").forGetter(Accounts::house),
                Codec.unboundedMap(Codec.STRING,Codec.intRange(0,512)).fieldOf("stock").forGetter(Accounts::stock),
                Codec.intRange(0,1000000).fieldOf("till").forGetter(Accounts::till)).apply(i,Accounts::new));
        Accounts trade(String good,int count,int income) {
            var next=new HashMap<>(stock);
            int balance=next.getOrDefault(good,0)+count;
            if(balance<0||balance>512||till+income>1000000)throw new IllegalArgumentException("Invalid shop transfer");
            if(balance==0)next.remove(good);else next.put(good,balance);
            return new Accounts(house,Map.copyOf(next),till+income);
        }
    }
    private record Good(String id,Item item,int price){}
    private static final List<Good> GOODS=List.of(new Good("pane",Items.BREAD,NapoliStreet.BREAD_PRICE),new Good("pizza",Napuli.PIZZA,NapoliStreet.PIZZA_PRICE),
            new Good("caffe",Napuli.CAFE,NapoliStreet.COFFEE_PRICE),new Good("pesce",Items.COD,4),new Good("assi",Items.OAK_PLANKS,3),
            new Good("fiori",Items.POPPY,2),new Good("carote",Items.CARROT,1),new Good("filo",Items.STRING,2));
    private static final AttachmentType<Map<String,Accounts>> BOOKS=AttachmentRegistry.<Map<String,Accounts>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING,Accounts.CODEC)).buildAndRegister(Napuli.id("private_workshops"));
    private static void put(ServerLevel city,String id,Accounts account){
        var all=new HashMap<>(city.getAttachedOrElse(BOOKS,Map.of()));all.put(id,account);
        city.setAttached(BOOKS,Map.copyOf(all));
    }
    private static Accounts account(ServerLevel city,String id){return city.getAttachedOrElse(BOOKS,Map.of()).get(id);}
    private static NapoliMergellina.House premises(ServerLevel city,String id,Accounts account){
        if(account==null)return null;
        if(!UUID.fromString(id).equals(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()).get(account.house())))return null;
        return CityLivingHomes.find(account.house());
    }
    static BlockPos worksite(ServerLevel city,NapoliCivicLife.Citizen c) {
        var contract=CityJobCatalogue.activeContract(city,c.id());
        if(contract==null||CityJobCatalogue.product(c.profession())==null)return null;
        var house=premises(city,contract.employer(),account(city,contract.employer()));
        return house==null?null:house.approach(1);
    }
    // Each batch covers a shift's wage at retail, with a modest margin if it all sells.
    static int batchSize(Item item,int wage) {
        return GOODS.stream().filter(g->g.item()==item).findFirst().map(g->Math.clamp((wage+g.price()-1)/g.price()+1,1,96)).orElse(0);
    }
    static boolean production(ServerLevel city,CityJobCatalogue.Contract contract,Item item) {
        var account=account(city,contract.employer());
        if(item==null||premises(city,contract.employer(),account)==null)return false;
        var good=GOODS.stream().filter(g->g.item()==item).findFirst().orElse(null);
        int quantity=batchSize(item,contract.wage());
        if(good==null||account.stock().getOrDefault(good.id(),0)+quantity>512)return false;
        put(city,contract.employer(),account.trade(good.id(),quantity,0));return true;
    }
    private static ServerLevel city(ServerPlayer p){return p.level();}
    private static int reply(ServerPlayer p,String text){p.sendSystemMessage(Component.literal(text));return 1;}
    private static int fail(ServerPlayer p,String text){p.sendSystemMessage(Component.literal(text));return 0;}
    static int open(ServerPlayer p){
        var city=city(p);
        if(city.dimension()!=NapoliMap.LEVEL)return fail(p,"Apri la tua attività a Napoli.");
        var holdings=city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of());
        var home=holdings.entrySet().stream().filter(e->p.getUUID().equals(e.getValue())).map(e->CityLivingHomes.find(e.getKey()))
                .filter(Objects::nonNull).filter(h->h.entrance().distToCenterSqr(p.position())<=36).findFirst().orElse(null);
        if(home==null)return fail(p,"Avvicinati all'ingresso di un immobile di tua proprietà.");
        String id=p.getUUID().toString();var older=account(city,id);
        put(city,id,new Accounts(home.id(),older==null?Map.of():older.stock(),older==null?0:older.till()));
        return reply(p,"Bottega aperta presso "+home.name()+". I dipendenti di produzione riforniscono il banco a fine turno.");
    }
    private static String nearby(ServerPlayer p) {
        var city=city(p);
        return city.getAttachedOrElse(BOOKS,Map.of()).entrySet().stream().filter(e->{
            var h=premises(city,e.getKey(),e.getValue());return h!=null&&h.entrance().distToCenterSqr(p.position())<=36;
        }).min(Comparator.comparingDouble(e->CityLivingHomes.find(e.getValue().house()).entrance().distToCenterSqr(p.position())))
                .map(Map.Entry::getKey).orElse(null);
    }
    private static int stock(ServerPlayer p){
        String owner=nearby(p);if(owner==null)return fail(p,"Nessuna bottega privata a questa distanza.");
        var a=account(city(p),owner);
        for(var g:GOODS)if(a.stock().getOrDefault(g.id(),0)>0)reply(p,g.id()+" · "+a.stock().get(g.id())+" disponibili · €"+g.price());
        if(a.stock().isEmpty())return reply(p,"Banco vuoto. Il prossimo turno di produzione rifornirà la bottega.");
        return 1;
    }
    private static int buy(ServerPlayer p,String id) {
        String owner=nearby(p);if(owner==null)return fail(p,"Avvicinati al banco della bottega.");
        var city=city(p);var a=account(city,owner);var good=GOODS.stream().filter(g->g.id().equals(id)).findFirst().orElse(null);
        if(good==null||a.stock().getOrDefault(id,0)<1)return fail(p,"Articolo esaurito o inesistente.");
        if(a.till()>1000000-good.price())return fail(p,"Cassa piena. Avvisa il titolare.");
        if(NapoliStreet.cash(p)<good.price())return fail(p,"Saldo insufficiente.");
        var stack=new ItemStack(good.item());if(!p.getInventory().add(stack))return fail(p,"Libera uno spazio in inventario.");
        NapoliStreet.credit(p,-good.price(),"expense","Bottega privata");
        put(city,owner,a.trade(id,-1,good.price()));return reply(p,"Acquistato "+id+" per €"+good.price()+".");
    }
    private static int collect(ServerPlayer p){
        String owner=p.getUUID().toString();var a=account(city(p),owner);
        if(a==null||a.till()==0)return fail(p,"La tua cassa è vuota.");
        if(!NapoliStreet.canCredit(p,a.till()))return fail(p,"Il portafoglio non può contenere l'incasso.");
        put(city(p),owner,new Accounts(a.house(),a.stock(),0));NapoliStreet.credit(p,a.till(),"income","Incasso bottega");
        return reply(p,"Incassati €"+a.till()+".");
    }
    static void commands(LiteralArgumentBuilder<CommandSourceStack> root){
        root.then(Commands.literal("business").then(Commands.literal("open").executes(c->open(c.getSource().getPlayerOrException())))
                .then(Commands.literal("stock").executes(c->stock(c.getSource().getPlayerOrException())))
                .then(Commands.literal("buy").then(Commands.argument("articolo",StringArgument.word()).executes(c->buy(c.getSource().getPlayerOrException(),StringArgument.getString(c,"articolo")))))
                .then(Commands.literal("collect").executes(c->collect(c.getSource().getPlayerOrException()))));
    }
    private CityPrivateWorkshop(){}
}
