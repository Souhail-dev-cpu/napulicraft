package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import static dev.napuli.CityText.t;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** Each neighborhood has its own finite inventory, production, till, staff and once-a-day paid delivery. */
final class DistrictShops {
    record Ledger(Map<String,Integer> goods,int till,long delivered){static final Codec<Ledger> CODEC=RecordCodecBuilder.create(i->i.group(Codec.unboundedMap(Codec.STRING,Codec.INT).fieldOf("goods").forGetter(Ledger::goods),Codec.INT.fieldOf("till").forGetter(Ledger::till),Codec.LONG.fieldOf("delivered").forGetter(Ledger::delivered)).apply(i,Ledger::new));}
    record Product(String id,String name,Item item,int price,int initial){}
    private static List<Product> makeBasics(){return List.of(new Product("pane","Pane",Items.BREAD,NapoliStreet.BREAD_PRICE,24),new Product("caffe","Caffè",Napuli.CAFE,NapoliStreet.COFFEE_PRICE,24),new Product("mele","Mela",Items.APPLE,1,32),new Product("pesce","Pesce cotto",Items.COOKED_COD,5,16),new Product("torce","Torce",Items.TORCH,2,16),new Product("attrezzi","Piccone di ferro",Items.IRON_PICKAXE,24,4));}
    private static List<Product> makeDrinks(){return List.of(
            drink("amaro_napoletano",8,8),drink("crema_limone",7,8),drink("liquore_finocchietto",6,8),
            drink("liquore_liquirizia",6,8),drink("liquore_mandorla",7,8),drink("falanghina",8,8),
            drink("aglianico",9,8),drink("prosecco",10,6),drink("spumante",10,6),drink("grappa",12,6),drink("champagne",24,4));}
    private static Product drink(String id,int price,int stock){return new Product(id,id,NapoliKitchen.item(id),price,stock);}
    private static final class Catalogue {
        static final List<Product> BASICS=makeBasics(),DRINKS=makeDrinks();
        static final List<Product> PRODUCTS=java.util.stream.Stream.concat(BASICS.stream(),DRINKS.stream()).toList();
        static final Map<String,Product> BY_ID=PRODUCTS.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Product::id,p->p));
        static final Map<String,Integer> DEFAULT_GOODS=PRODUCTS.stream().filter(p->!p.id().equals("pane"))
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Product::id,Product::initial));
        static final Ledger DEFAULT_LEDGER=new Ledger(DEFAULT_GOODS,96,-1);
    }
    static List<Product> basics(){return Catalogue.BASICS;}
    static List<Product> drinks(){return Catalogue.DRINKS;}
    static List<Product> products(){return Catalogue.PRODUCTS;}
    static final AttachmentType<Map<String,Ledger>> LEDGERS=AttachmentRegistry.<Map<String,Ledger>>builder().persistent(Codec.unboundedMap(Codec.STRING,Ledger.CODEC)).buildAndRegister(Napuli.id("district_shop_ledgers"));
    static String key(DistrictLife.District d){return "district_"+d.id();}
    static String key(NapoliCivicLife.Citizen c){var d=DistrictLife.district(c);return d==null?"forno":key(d);}
    static Ledger ledger(ServerLevel city,String id){
        var saved=city.getAttachedOrElse(LEDGERS,Map.of()).get(id);
        if(saved==null)return Catalogue.DEFAULT_LEDGER;
        if(saved.goods().keySet().containsAll(Catalogue.DEFAULT_GOODS.keySet()))return saved;
        var goods=new HashMap<>(Catalogue.DEFAULT_GOODS);
        goods.putAll(saved.goods());
        var result=new Ledger(Map.copyOf(goods),saved.till(),saved.delivered());
        put(city,id,result);
        return result;
    }
    static void put(ServerLevel city,String id,Ledger l){
        var saved=city.getAttachedOrElse(LEDGERS,Map.of());
        if(l.equals(saved.get(id)))return;
        var all=new HashMap<>(saved);
        all.put(id,l);
        city.setAttached(LEDGERS,Map.copyOf(all));
    }
    static NapoliCivicLife.Citizen staff(ServerLevel city,DistrictLife.District d){
        long time=NapoliBroadcast.time(city),day=NapoliBroadcast.day(city);
        NapoliCivicLife.Citizen fallback=null;
        for(var home:d.homes())for(var c:NapoliCivicLife.household(city,home.id())){
            if(c.profession()!=NapoliCivicLife.Job.BAKER&&!CityNightlife.vendor(c)
                    ||!CityHabits.working(c,time,day)||CitySimulation.life(city,c.id()).health()<45
                    ||!(CityJourneys.at(city,c,DistrictLife.work(c),12)||DistrictCulture.selling(city,c,d)))continue;
            if(city.getEntity(c.id())!=null)return c;
            if(fallback==null)fallback=c;
        }
        return fallback;
    }
    static int quantity(ServerLevel city,DistrictLife.District d,String product){return product.equals("pane")?CityEconomy.stock(city,key(d)).bread():ledger(city,d.id()).goods().getOrDefault(product,0);}
    static boolean reserve(ServerLevel city,DistrictLife.District d,String product,int units){
        if(units<=0)return false;
        if(product.equals("pane"))return CityEconomy.reserveBread(city,key(d),units);
        var l=ledger(city,d.id());
        int available=l.goods().getOrDefault(product,0);
        if(available<units)return false;
        var goods=new HashMap<>(l.goods());
        goods.put(product,available-units);
        put(city,d.id(),new Ledger(Map.copyOf(goods),l.till(),l.delivered()));
        return true;
    }
    static void credit(ServerLevel city,DistrictLife.District d,int amount){var l=ledger(city,d.id());put(city,d.id(),new Ledger(l.goods(),Math.clamp(l.till()+amount,0,100000),l.delivered()));}
    static int buy(ServerPlayer p,String district,String item){var d=DistrictLife.byId(district);
        if(d==null||p.level().dimension()!=NapoliMap.LEVEL)return CityCompanion.fail(p,t("error.city"));
        if(!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p))return CityCompanion.fail(p,t("shop.state"));
        if(p.blockPosition().distSqr(d.business().entrance())>14*14&&!DistrictCulture.shopHere(p,d))return CityCompanion.fail(p,t("shop.approach"));
        var seller=staff(p.level(),d);if(seller==null)return CityCompanion.fail(p,t("shop.closed"));
        var product=Catalogue.BY_ID.get(item);if(product==null)return CityCompanion.fail(p,t("shop.unknown"));
        var entity=p.level().getEntity(seller.id());if(entity==null||entity.distanceToSqr(p)>10*10||!p.hasLineOfSight(entity))return CityCompanion.fail(p,t("shop.sight"));
        if(CitySocial.bond(p.level(),seller.id(),p.getUUID()).trust()<15)return CityCompanion.fail(p,t("shop.trust"));
        int price=CityEconomy.price(p,seller.id(),product.price());
        if(NapoliStreet.cash(p)<price)return CityCompanion.fail(p,t("shop.poor",price-NapoliStreet.cash(p),product.item().getDefaultInstance().getHoverName()));
        if(quantity(p.level(),d,item)<1)return CityCompanion.fail(p,t("shop.empty"));
        // Inventory admission precedes debit; the server serializes competing purchases.
        if(!p.getInventory().add(new ItemStack(product.item())))return CityCompanion.fail(p,t("shop.inventory"));if(!reserve(p.level(),d,item,1))throw new IllegalStateException("Inventory changed during serialized shop purchase");NapoliStreet.credit(p,-price,"purchase",d.name());WorkEconomy.sale(p.level(),d,price);CitySocial.purchased(p.level(),seller.id(),p.getUUID());if(product.item().getDefaultInstance().has(net.minecraft.core.component.DataComponents.FOOD))CityOnboarding.event(p,CityOnboarding.MEAL);p.sendSystemMessage(t("shop.bought",product.item().getDefaultInstance().getHoverName(),price,quantity(p.level(),d,item)));return 1;
    }
    static void shopResident(ServerLevel city,NapoliCivicLife.Citizen c){var d=DistrictLife.district(c);if(d==null||CityTraces.cargo(city,c.id())!=null||staff(city,d)==null)return;var l=CitySimulation.life(city,c.id());int units=Math.min(6-l.food(),Math.min(quantity(city,d,"pane"),c.balance()/2));if(units<=0||!reserve(city,d,"pane",units))return;CityOccupations.money(city,c.id(),-units*2);credit(city,d,units*2);CitySimulation.put(city,c.id(),l.withNeeds(l.needs(),l.food()+units,l.last(),l.water(),l.energy()));CityTraces.shopping(city,c,units);}
    static int menu(ServerPlayer p,String id){var d=DistrictLife.byId(id);if(d==null)return 0;var worker=staff(p.level(),d);var buttons=new ArrayList<ActionButton>();var body=new ArrayList<net.minecraft.server.dialog.body.DialogBody>();body.add(new PlainMessage(t("shop.info",t(worker==null?"atlas.closed":"atlas.open"),d.business().entrance().toShortString()),300));
        buttons.add(CitySocial.button(t("atlas.near_stop",CityNetwork.nearest(d.business().entrance()).name()),"/trasporti cerca "+CityNetwork.nearest(d.business().entrance()).id()));
        buttons.add(CitySocial.button(CityResourceMarket.department(d).label,"/napuli shop open"));
        buttons.add(CitySocial.button(t("shop.drinks"),"/negozio bevande "+id+" 1"));
        for(var item:basics()){int price=worker==null?item.price():CityEconomy.price(p,worker.id(),item.price());if(worker!=null)body.add(new PlainMessage(PlayerEconomyGuide.price(p,worker.id(),item.price(),item.item().getDefaultInstance().getHoverName()),300));buttons.add(CitySocial.button(t("shop.product",item.item().getDefaultInstance().getHoverName(),price,quantity(p.level(),d,item.id())),"/negozio compra "+id+" "+item.id()));}
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(t("atlas.shop",d.name()),Optional.empty(),true,false,DialogAction.CLOSE,body,List.of()),buttons,Optional.empty(),1)));return 1;
    }
    static int drinksMenu(ServerPlayer p,String id,int requestedPage){
        var d=DistrictLife.byId(id);if(d==null)return 0;
        var worker=staff(p.level(),d);var items=drinks();int pages=(items.size()+3)/4,page=Math.clamp(requestedPage,1,pages);
        var buttons=new ArrayList<ActionButton>();var body=new ArrayList<net.minecraft.server.dialog.body.DialogBody>();
        body.add(new PlainMessage(t("shop.drinks_info",page,pages),300));
        body.add(new PlainMessage(t("shop.drinks_status",t(worker==null?"atlas.closed":"atlas.open")),300));
        for(var item:items.subList((page-1)*4,Math.min(page*4,items.size()))){
            int price=worker==null?item.price():CityEconomy.price(p,worker.id(),item.price());
            buttons.add(CitySocial.button(t("shop.product",item.item().getDefaultInstance().getHoverName(),price,quantity(p.level(),d,item.id())),"/negozio compra "+id+" "+item.id()));
        }
        if(page>1)buttons.add(CitySocial.button(t("shop.previous"),"/negozio bevande "+id+" "+(page-1)));
        if(page<pages)buttons.add(CitySocial.button(t("shop.next"),"/negozio bevande "+id+" "+(page+1)));
        buttons.add(CitySocial.button(t("shop.back"),"/negozio apri "+id));
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(t("shop.drinks"),Optional.empty(),true,false,DialogAction.CLOSE,body,List.of()),buttons,Optional.empty(),1)));return 1;
    }
    private record Fitting(BlockPos pos,Block block,DistrictLife.District district){}
    private static final class Interiors {
        static final Map<Long,List<Fitting>> BY_CHUNK=new HashMap<>();
        static {
            for(var district:DistrictLife.districts()){
                var home=district.business();
                add(new Fitting(new BlockPos(home.x()+8,home.ground(),home.z()+17),Blocks.SMOKER,district));
                add(new Fitting(new BlockPos(home.x()+11,home.ground(),home.z()+18),Blocks.BARREL,district));
                add(new Fitting(home.entrance().east(2),Blocks.OAK_SIGN,district));
            }
        }
        private static void add(Fitting fitting){
            BY_CHUNK.computeIfAbsent(ChunkPos.containing(fitting.pos()).pack(),ignored->new ArrayList<>()).add(fitting);
        }
    }
    static void fit(ServerLevel city,LevelChunk chunk){
        for(var fitting:Interiors.BY_CHUNK.getOrDefault(chunk.getPos().pack(),List.of())){
            var pos=fitting.pos();
            if(!chunk.getBlockState(pos).isAir()||CityProperty.playerPlaced(city,pos))continue;
            if(fitting.block()==Blocks.OAK_SIGN)
                NapoliEmploymentMap.sign(city,pos,"BOTTEGA",fitting.district().name(),"Alimenti e attrezzi","Tasto destro");
            else city.setBlock(pos,fitting.block().defaultBlockState(),Block.UPDATE_CLIENTS);
        }
    }
    static void tick(ServerLevel city){var census=NapoliCivicLife.census(city);if(census==null)return;long day=NapoliBroadcast.day(city),period=city.getGameTime()/600;for(var d:DistrictLife.districts()){
        var l=ledger(city,d.id());var s=CityEconomy.stock(city,key(d));if(l.delivered()<day&&NapoliBroadcast.time(city)>=1000&&l.till()>=24&&!(CityEvents.active(city)&&CityEvents.event(day)==CityEvents.Event.STRIKE)){
            var goods=new HashMap<>(l.goods());for(var p:products())if(!p.id().equals("pane"))goods.put(p.id(),Math.min(p.initial()*2,goods.getOrDefault(p.id(),0)+Math.max(1,p.initial()/2)));l=new Ledger(Map.copyOf(goods),l.till()-24,day);put(city,d.id(),l);s=new CityEconomy.Stock(Math.min(192,s.grain()+24),s.flour(),s.bread(),s.processed(),day);}
        var worker=staff(city,d);boolean virtual=worker!=null&&worker.profession()==NapoliCivicLife.Job.BAKER&&city.getEntity(worker.id())==null;CityEconomy.put(city,key(d),CityEconomy.produce(s,period,virtual));
    }}
    static void register(){ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});
        CommandRegistrationCallback.EVENT.register((d,r,e)->d.register(Commands.literal("negozio").then(Commands.literal("bevande").then(Commands.argument("quartiere",StringArgument.word()).then(Commands.argument("pagina",net.minecraft.commands.arguments.IntegerArgument.integer(1)).executes(c->drinksMenu(c.getSource().getPlayerOrException(),StringArgument.getString(c,"quartiere"),net.minecraft.commands.arguments.IntegerArgument.getInteger(c,"pagina"))))))));
        UseBlockCallback.EVENT.register((p,level,hand,hit)->{if(!(p instanceof ServerPlayer player)||hand!=InteractionHand.MAIN_HAND||level.dimension()!=NapoliMap.LEVEL)return InteractionResult.PASS;for(var d:DistrictLife.districts())if(hit.getBlockPos().equals(d.business().entrance().east(2))){menu(player,d.id());return InteractionResult.SUCCESS;}return InteractionResult.PASS;});
        CommandRegistrationCallback.EVENT.register((d,r,e)->d.register(Commands.literal("negozio").executes(c->{var p=c.getSource().getPlayerOrException();var near=DistrictLife.districts().stream().min(Comparator.comparingDouble(q->q.business().entrance().distSqr(p.blockPosition()))).orElseThrow();return menu(p,near.id());}).then(Commands.literal("apri").then(Commands.argument("quartiere",StringArgument.word()).executes(c->menu(c.getSource().getPlayerOrException(),StringArgument.getString(c,"quartiere"))))).then(Commands.literal("compra").then(Commands.argument("quartiere",StringArgument.word()).then(Commands.argument("articolo",StringArgument.word()).executes(c->buy(c.getSource().getPlayerOrException(),StringArgument.getString(c,"quartiere"),StringArgument.getString(c,"articolo"))))))));
    }
    private DistrictShops(){}
}
