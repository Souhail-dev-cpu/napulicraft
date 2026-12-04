package dev.napuli;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Local stock and reservations, settled on the server against the existing euro wallet. */
final class CityMarket {
    enum Sector { AGRICOLTURA, LEGNO, MINIERA, FERRAMENTA, EDILIZIA, DECORAZIONI, ALIMENTARI, PESCHERIA, BAR }
    record Product(String id, Item item, Sector sector, int price, String label) {
        ItemStack stack(int count) {
            var stack=new ItemStack(item,count);
            if(!label.isEmpty())stack.set(DataComponents.CUSTOM_NAME,Component.literal(label));
            return stack;
        }
    }
    record Stock(int units,long day) {
        static final Codec<Stock> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.INT.fieldOf("units").forGetter(Stock::units),Codec.LONG.fieldOf("day").forGetter(Stock::day)
        ).apply(i,Stock::new));
    }
    record Business(String sector,int till,Optional<UUID> owner,Map<String,Stock> stocks) {
        static final Codec<Business> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.STRING.fieldOf("sector").forGetter(Business::sector),Codec.INT.fieldOf("till").forGetter(Business::till),
                UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Business::owner),
                Codec.unboundedMap(Codec.STRING,Stock.CODEC).fieldOf("stocks").forGetter(Business::stocks)
        ).apply(i,Business::new));
    }
    record Order(String place,String product,int count,int cost,long day) {
        static final Codec<Order> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.STRING.fieldOf("place").forGetter(Order::place),Codec.STRING.fieldOf("product").forGetter(Order::product),
                Codec.INT.fieldOf("count").forGetter(Order::count),Codec.INT.fieldOf("cost").forGetter(Order::cost),
                Codec.LONG.fieldOf("day").forGetter(Order::day)
        ).apply(i,Order::new));
    }
    private static final AttachmentType<Map<String,Business>> BUSINESSES=AttachmentRegistry.<Map<String,Business>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING,Business.CODEC)).buildAndRegister(Napuli.id("place_businesses"));
    private static final AttachmentType<Order> ORDER=AttachmentRegistry.<Order>builder()
            .persistent(Order.CODEC).copyOnDeath().buildAndRegister(Napuli.id("place_market_order"));
    private static final AttachmentType<Map<String,Integer>> STAFF_RANK=AttachmentRegistry.<Map<String,Integer>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING,Codec.INT)).buildAndRegister(Napuli.id("place_market_staff_rank"));
    private static final int TILL_LIMIT=1000000, OPENING_COST=48;
    private static final Set<String> TECHNICAL=Set.of("air","bedrock","barrier","light","structure_void","structure_block",
            "jigsaw","debug_stick","spawner","trial_spawner","vault","end_portal_frame","reinforced_deepslate","frogspawn",
            "budding_amethyst","command_block","chain_command_block","repeating_command_block","test_block","test_instance_block");
    private static final class Catalog {
        static final Map<String,Product> PRODUCTS=build();
    }

    private static Map<String,Product> build() {
        var products=new HashMap<String,Product>();
        for(var item:BuiltInRegistries.ITEM){
            var key=BuiltInRegistries.ITEM.getKey(item);
            String path=key.getPath();
            if(!key.getNamespace().equals("minecraft")||TECHNICAL.contains(path)||path.startsWith("infested_")||path.endsWith("_spawn_egg"))continue;
            Sector sector=classify(path,item);
            if(sector!=null)products.put(key.toString(),new Product(key.toString(),item,sector,sector==Sector.MINIERA?4:2,""));
        }
        products.put("napuli:limonata_serata",new Product("napuli:limonata_serata",Items.HONEY_BOTTLE,Sector.BAR,3,"Limonata della serata"));
        products.put("napuli:spuma_serata",new Product("napuli:spuma_serata",Items.HONEY_BOTTLE,Sector.BAR,3,"Spuma al cedro"));
        // A named vanilla food/drink retains its ordinary use behavior.
        products.put("napuli:succo_serata",new Product("napuli:succo_serata",Items.HONEY_BOTTLE,Sector.BAR,4,"Succo di melograno"));
        products.put("napuli:caffe",new Product("napuli:caffe",Napuli.CAFE,Sector.BAR,2,""));
        // All trades can source their ordinary ingredients in the city, even on a Naples-only server.
        for(var trade:CityTradesCatalog.trades()){
            for(var lot:trade.requirements()){
                String key=lot.id();
                if(products.containsKey(key))continue;
                var sector=switch(trade.base().category){
                    case FOOD -> Sector.ALIMENTARI;
                    case HEALTH -> Sector.AGRICOLTURA;
                    case BUILDING, TRANSPORT -> Sector.FERRAMENTA;
                    case TRADE, MEDIA, SERVICES -> Sector.DECORAZIONI;
                    default -> Sector.ALIMENTARI;
                };
                products.put(key,new Product(key,lot.item(),sector,4,""));
            }
        }
        return Map.copyOf(products);
    }

    private static Sector classify(String id,Item item) {
        if(id.matches("(cod|salmon|tropical_fish|pufferfish)(?:_bucket)?|cooked_(cod|salmon)|kelp|dried_kelp|sea_pickle|water_bucket|ink_sac|glow_ink_sac|nautilus_shell|prismarine.*|seagrass"))return Sector.PESCHERIA;
        if(id.matches(".*(?:_seeds|_sapling)|apple|carrot|potato|beetroot|wheat|pumpkin|melon|melon_slice|sweet_berries|glow_berries|sugar_cane|cocoa_beans|bamboo|hay_block"))return Sector.AGRICOLTURA;
        if(id.matches(".*(?:_ore|_ingot|_nugget)|raw_.*|coal|charcoal|diamond|emerald|lapis_lazuli|amethyst_shard|quartz|ancient_debris"))return Sector.MINIERA;
        if(id.matches("redstone.*|.*(?:_pickaxe|_shovel|_hoe|_axe|_sword)|bucket|shears|flint_and_steel|torch|lantern|piston|sticky_piston|hopper|dispenser|dropper|repeater|comparator|lever|observer"))return Sector.FERRAMENTA;
        if(id.matches("(?:stripped_)?(?:oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|pale_oak|crimson|warped|bamboo)_.*|bookshelf|chiseled_bookshelf|ladder|stick"))return Sector.LEGNO;
        if(item.getDefaultInstance().has(DataComponents.FOOD)||id.matches("milk_bucket|sugar|egg|glass_bottle|bowl"))return Sector.ALIMENTARI;
        if(id.matches(".*(?:_wool|_carpet|_banner|_bed|_dye|_candle|_tulip)|flower_pot|decorated_pot|painting|item_frame|glow_item_frame"))return Sector.DECORAZIONI;
        return item instanceof BlockItem?Sector.EDILIZIA:null;
    }

    static int catalogSize(){return Catalog.PRODUCTS.size();}
    static List<Product> products(){return Catalog.PRODUCTS.values().stream().sorted(Comparator.comparing(Product::id)).toList();}

    static void register(){
        UseEntityCallback.EVENT.register((player,level,hand,entity,hit)->{
            if(!(player instanceof ServerPlayer serverPlayer)||!(entity instanceof NapoliResident resident)
                    ||hand!=InteractionHand.MAIN_HAND||player.isShiftKeyDown()
                    ||NapoliCivicLife.profile(serverPlayer.level(),resident.getUUID())!=null)return InteractionResult.PASS;
            var place=staffedPlace(serverPlayer,resident);
            if(place==null)return InteractionResult.PASS;
            menu(serverPlayer,place.id(),1);
            return InteractionResult.SUCCESS;
        });
    }

    static CityPlaces.Place staffedPlace(ServerPlayer player,NapoliResident resident){
        if(player.distanceToSqr(resident)>25||!CityCompanion.inCity(player))return null;
        for(var entry:player.level().getAttachedOrElse(CityPlaces.STAFF,Map.of()).entrySet()){
            if(!entry.getValue().equals(resident.getUUID()))continue;
            var place=place(player,entry.getKey());
            if(place!=null&&present(player,place)&&place.contains(resident.blockPosition()))return place;
        }
        return null;
    }
    static boolean hasBusiness(ServerLevel city,String id) {
        var current=city.getAttachedOrElse(BUSINESSES,Map.of()).get(id);
        return current!=null&&current.owner().isPresent();
    }
    static boolean owns(ServerLevel city,String id,UUID player){
        var current=city.getAttachedOrElse(BUSINESSES,Map.of()).get(id);
        return current!=null&&current.owner().filter(player::equals).isPresent();
    }

    private static Sector defaultSector(CityPlaces.Place place){
        if(place.type().nightlife())return Sector.BAR;
        if(place.id().startsWith("banco_"))return Sector.values()[place.id().charAt(6)-'0'];
        return place.type()==CityPlaces.Type.RISTORANTE?Sector.ALIMENTARI:Sector.EDILIZIA;
    }
    private static Business business(ServerLevel city,CityPlaces.Place place){
        return city.getAttachedOrElse(BUSINESSES,Map.of()).getOrDefault(place.id(),
                new Business(defaultSector(place).name(),120,Optional.empty(),Map.of()));
    }
    private static Sector sector(Business business){
        try{return Sector.valueOf(business.sector());}catch(IllegalArgumentException invalid){return Sector.EDILIZIA;}
    }
    private static void put(ServerLevel city,String id,Business business){
        var all=new HashMap<>(city.getAttachedOrElse(BUSINESSES,Map.of()));all.put(id,business);
        city.setAttached(BUSINESSES,Map.copyOf(all));
    }
    static void removeData(ServerLevel city,String id){
        var all=new HashMap<>(city.getAttachedOrElse(BUSINESSES,Map.of()));
        if(all.remove(id)!=null)city.setAttached(BUSINESSES,Map.copyOf(all));
        resetStaffRank(city,id);
    }

    static void resetStaffRank(ServerLevel city,String id){
        var ranks=new HashMap<>(city.getAttachedOrElse(STAFF_RANK,Map.of()));
        if(ranks.remove(id)!=null)city.setAttached(STAFF_RANK,Map.copyOf(ranks));
    }

    private static int capacity(){return CityLifeConfig.settings.marketStock;}
    private static int quantity(Business business,String product,long day){
        var stored=business.stocks().get(product);
        return stored==null?capacity():(int)Math.clamp(stored.units()+Math.max(0,Math.min(7,day-stored.day()))*(capacity()/2L),0L,capacity());
    }
    private static int buyPrice(Product product,int stock){
        return Math.max(2,product.price()+CityLifeConfig.settings.marketPriceOffset+(capacity()-stock)/Math.max(1,capacity()/4));
    }
    private static void settle(ServerLevel city,CityPlaces.Place place,Business business,Product product,int stock,int till){
        var stocks=new HashMap<>(business.stocks());
        stocks.put(product.id(),new Stock(stock,NapoliBroadcast.day(city)));
        put(city,place.id(),new Business(business.sector(),till,business.owner(),Map.copyOf(stocks)));
    }

    record Wholesale(int cost, Map<String,Business> orders) {
        void commit(ServerLevel city) {
            var businesses=new HashMap<>(city.getAttachedOrElse(BUSINESSES,Map.of()));
            businesses.putAll(orders);
            city.setAttached(BUSINESSES,Map.copyOf(businesses));
        }
    }

    /** Prepare the whole invoice against actual business stock before settling any line. */
    static Wholesale wholesale(ServerLevel city,List<CityTradesCatalog.Lot> needs,int budget){
        if(!CityLifeConfig.settings.marketEnabled)return null;
        var vendors=CityPlaces.list(city).stream().filter(p->p.type().business()&&open(city,p)).toList();
        var orders=new HashMap<String,Business>();
        long day=NapoliBroadcast.day(city);
        int cost=0;
        for(var need:needs){
            var product=Catalog.PRODUCTS.get(need.id());
            if(product==null||!product.item().isEnabled(city.enabledFeatures()))return null;
            int remaining=need.count();
            for(var place:vendors){
                var vendor=orders.get(place.id());
                if(vendor==null)vendor=business(city,place);
                if(sector(vendor)!=product.sector())continue;
                int available=quantity(vendor,product.id(),day);
                int units=Math.min(remaining,available);
                if(units==0)continue;
                int price=units*buyPrice(product,available);
                if(price>budget-cost)continue;
                var stock=new HashMap<>(vendor.stocks());
                stock.put(product.id(),new Stock(available-units,day));
                orders.put(place.id(),new Business(vendor.sector(),Math.min(TILL_LIMIT,vendor.till()+price),vendor.owner(),Map.copyOf(stock)));
                cost+=price;
                remaining-=units;
                if(remaining==0)break;
            }
            if(remaining>0)return null;
        }
        return new Wholesale(cost,Map.copyOf(orders));
    }

    private static CityPlaces.Place place(ServerPlayer player,String id){
        if(!CityLifeConfig.settings.marketEnabled||!CityCompanion.inCity(player))return null;
        var place=CityPlaces.find(player.level(),id);
        return place!=null&&place.type().business()?place:null;
    }
    private static boolean present(ServerPlayer player,CityPlaces.Place place){
        if(player.isSpectator()||!player.isAlive()||Carabinieri.isJailed(player))return false;
        return place.contains(player.blockPosition())||place.entrance().distToCenterSqr(player.position())<=36;
    }
    private static boolean open(ServerLevel city,CityPlaces.Place place){
        if(place.type().nightlife())return CityMovida.open(city,place);
        return Math.floorMod(NapoliBroadcast.time(city),24000)<17000;
    }
    private static int error(ServerPlayer player,String text){player.sendSystemMessage(Component.literal(text));return 0;}
    private static int notice(ServerPlayer player,String text){player.sendSystemMessage(Component.literal(text));return 1;}

    static int menu(ServerPlayer player,String id,int page){
        var place=place(player,id);
        if(place==null)return error(player,"Attività non disponibile a Napoli.");
        var city=player.level();var business=business(city,place);var day=NapoliBroadcast.day(city);
        var sector=sector(business);var products=Catalog.PRODUCTS.values().stream().filter(p->p.sector()==sector)
                .filter(p->p.item().isEnabled(city.enabledFeatures())).sorted(Comparator.comparing(Product::id)).toList();
        int first=Math.min(Math.max(0,page-1),(Math.max(1,products.size())-1)/CityPlaces.PAGE_SIZE)*CityPlaces.PAGE_SIZE;
        var rows=new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry(open(city,place)?"Banco aperto":"Banco chiuso",sector.name().toLowerCase(Locale.ROOT)+" · "+id+" · "+place.entrance().toShortString(),"luoghi vai "+id));
        rows.add(new CompanionBoard.Entry("Vendi dall'inventario","Consulta il prezzo di ritiro degli articoli che hai con te.","attivita vendite "+id));
        var order=player.getAttached(ORDER);
        if(order!=null&&order.place().equals(id)&&order.day()==day)
            rows.add(new CompanionBoard.Entry(Component.literal("Ritira ordine"),Component.literal("Quantità "+order.count()+" · totale "+order.cost()+" €"),"attivita ritira "+id,"Annulla","attivita annulla"));
        if(business.owner().isEmpty())rows.add(new CompanionBoard.Entry("Prendi in gestione","Apertura "+OPENING_COST+" €. Le vendite alimentano la cassa.","attivita avvia "+id));
        else if(owns(city,id,player.getUUID()))rows.add(new CompanionBoard.Entry("Cassa · "+business.till()+" €","Prelievo di 10 €.","attivita incassa "+id+" 10"));
        for(var product:products.subList(first,Math.min(first+CityPlaces.PAGE_SIZE,products.size()))){
            int amount=quantity(business,product.id(),day);
            rows.add(new CompanionBoard.Entry(product.stack(1).getHoverName(),Component.literal(buyPrice(product,amount)+" € · disponibili "+amount+" · "+product.id()),
                    "attivita compra "+id+" "+product.id()+" 1","Ordina","attivita ordina "+id+" "+product.id()+" 1"));
        }
        int number=first/CityPlaces.PAGE_SIZE;
        if(first>0)rows.add(new CompanionBoard.Entry("Pagina precedente","","attivita pagina "+id+" "+number));
        if(first+CityPlaces.PAGE_SIZE<products.size())rows.add(new CompanionBoard.Entry("Pagina successiva","","attivita pagina "+id+" "+(number+2)));
        return CityCompanion.show(player,"attivita",place.name(),rows);
    }

    static int trade(ServerPlayer player,String id,String key,int count,String action){
        var place=place(player,id);
        if(place==null)return error(player,"Raggiungi il banco del negozio.");
        return tradeAt(player,place,key,count,action);
    }

    static int tradeAt(ServerPlayer player,CityPlaces.Place place,String key,int count,String action){
        if(!present(player,place))return error(player,"Raggiungi il banco del negozio.");
        var city=player.level();if(!open(city,place))return error(player,"Il negozio è chiuso.");
        var business=business(city,place);var product=Catalog.PRODUCTS.get(key.contains(":")?key:"minecraft:"+key);
        if(product==null||product.sector()!=sector(business)||!product.item().isEnabled(city.enabledFeatures())||count<1||count>64)return error(player,"Articolo o quantità non disponibile in questo settore.");
        long day=NapoliBroadcast.day(city);int stock=quantity(business,product.id(),day);int price=buyPrice(product,stock);
        if(action.equals("vendi"))return sell(player,place,business,product,stock,count);
        if(stock<count)return error(player,"Scorte insufficienti per questa quantità.");
        int cost=price*count;
        if(action.equals("ordina")){
            var previous=player.getAttached(ORDER);
            if(previous!=null&&previous.day()==day)return error(player,"Hai già un ordine da ritirare o annullare.");
            settle(city,place,business,product,stock-count,business.till());
            player.setAttached(ORDER,new Order(place.id(),product.id(),count,cost,day));
            return notice(player,"Merce riservata fino a domani. Pagherai al ritiro "+cost+" €.");
        }
        return purchase(player,place,business,product,count,cost,stock-count);
    }

    private static int sales(ServerPlayer player,String id){
        var place=place(player,id);
        if(place==null||!present(player,place))return error(player,"Raggiungi il negozio per vendere.");
        var business=business(player.level(),place);var sector=sector(business);
        var goods=new HashMap<String,Integer>();
        for(var stack:PlayerInventoryPlan.copy(player)){
            if(stack.isEmpty())continue;
            String key=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            var product=Catalog.PRODUCTS.get(key);
            if(product!=null&&product.sector()==sector&&ItemStack.isSameItemSameComponents(stack,product.stack(1)))goods.merge(key,stack.getCount(),Integer::sum);
        }
        var rows=new ArrayList<CompanionBoard.Entry>();
        for(var key:goods.keySet().stream().sorted().toList()){
            var product=Catalog.PRODUCTS.get(key);
            int space=capacity()-quantity(business,key,NapoliBroadcast.day(player.level()));
            rows.add(new CompanionBoard.Entry(product.stack(1).getHoverName(),Component.literal(Math.max(1,product.price()/2)+" € ciascuno · in borsa "+goods.get(key)+" · spazio scorte "+space),"attivita vendi "+id+" "+key+" 1"));
        }
        if(rows.isEmpty())rows.add(new CompanionBoard.Entry("Nessun articolo ritirabile","Questo banco compra solo prodotti del suo settore.",""));
        rows.add(new CompanionBoard.Entry("Torna al catalogo","","attivita apri "+id));
        return CityCompanion.show(player,"vendita",place.name(),rows);
    }

    private static int purchase(ServerPlayer player,CityPlaces.Place place,Business business,Product product,int count,int cost,int remaining){
        if(NapoliStreet.cash(player)<cost)return error(player,"Portafoglio insufficiente. Servono "+cost+" €.");
        var inventory=PlayerInventoryPlan.copy(player);
        if(!PlayerInventoryPlan.add(inventory,product.stack(count)))return error(player,"Libera spazio nell'inventario.");
        PlayerInventoryPlan.apply(player,inventory);
        NapoliStreet.credit(player,-cost,"purchase",place.name());
        int commission=commission(player.level(),place,business,cost);
        settle(player.level(),place,business,product,remaining,Math.min(TILL_LIMIT,business.till()+cost-commission));
        return notice(player,"Acquisto completato · "+count+" × "+product.stack(1).getHoverName().getString()+" · "+cost+" €.");
    }

    private static int commission(ServerLevel city,CityPlaces.Place place,Business business,int cost){
        var staff=city.getAttachedOrElse(CityPlaces.STAFF,Map.of()).get(place.id());
        if(business.owner().isEmpty()||staff==null||!(city.getEntity(staff) instanceof NapoliResident resident)
                ||!resident.isAlive()||resident.isSleeping()||!place.contains(resident.blockPosition()))return 0;
        var profile=NapoliCivicLife.profile(city,staff);
        if(profile==null)return 0;
        int rank=city.getAttachedOrElse(STAFF_RANK,Map.of()).getOrDefault(place.id(),0);
        int amount=Math.min(Math.min(cost,rank+1),NapoliStreet.MAX_CASH-profile.balance());
        if(amount<=0)return 0;
        CityOccupations.money(city,staff,amount);
        return amount;
    }

    private static int sell(ServerPlayer player,CityPlaces.Place place,Business business,Product product,int stock,int count){
        if(!product.label().isEmpty()||stock+count>capacity())return error(player,"Il banco non può ritirare questa merce.");
        int value=Math.max(1,product.price()/2)*count;
        if(business.till()<value||!NapoliStreet.canCredit(player,value))return error(player,"Cassa o capienza del portafoglio insufficiente.");
        var inventory=PlayerInventoryPlan.copy(player);int remaining=count;
        for(var stack:inventory){
            if(remaining==0)break;
            if(!ItemStack.isSameItemSameComponents(stack,product.stack(1)))continue;
            int taken=Math.min(remaining,stack.getCount());stack.shrink(taken);remaining-=taken;
        }
        if(remaining>0)return error(player,"Non hai abbastanza articoli standard di questo tipo.");
        PlayerInventoryPlan.apply(player,inventory);
        NapoliStreet.credit(player,value,"income",place.name());
        settle(player.level(),place,business,product,stock+count,business.till()-value);
        return notice(player,"Vendita completata · "+value+" €.");
    }

    private static int order(ServerPlayer player,String id,boolean cancel){
        var order=player.getAttached(ORDER);
        if(order==null)return error(player,"Nessun ordine registrato.");
        return orderAt(player,place(player,cancel?order.place():id),cancel);
    }

    static int orderAt(ServerPlayer player,CityPlaces.Place place,boolean cancel){
        var order=player.getAttached(ORDER);
        if(order==null)return error(player,"Nessun ordine registrato.");
        var city=player.level();
        long day=NapoliBroadcast.day(city);
        if(order.day()!=day||cancel&&place==null){player.removeAttached(ORDER);return notice(player,"Prenotazione chiusa.");}
        if(place==null||!place.id().equals(order.place())||!cancel&&(!present(player,place)||!open(city,place)))return error(player,"Ritira l'ordine al banco aperto indicato nella prenotazione.");
        var business=business(city,place);var product=Catalog.PRODUCTS.get(order.product());
        if(product==null||product.sector()!=sector(business)){player.removeAttached(ORDER);return error(player,"L'articolo non è più a catalogo.");}
        int stock=quantity(business,product.id(),day);
        if(cancel){
            settle(city,place,business,product,Math.min(capacity(),stock+order.count()),business.till());
            player.removeAttached(ORDER);return notice(player,"Ordine annullato.");
        }
        int result=purchase(player,place,business,product,order.count(),order.cost(),stock);
        if(result>0)player.removeAttached(ORDER);
        return result;
    }

    private static int claim(ServerPlayer player,String id){
        var place=place(player,id);
        if(place==null||!present(player,place)||place.type().nightlife())return error(player,"Puoi prendere in gestione un'attività commerciale dal suo ingresso.");
        var business=business(player.level(),place);
        if(business.owner().isPresent()||NapoliStreet.cash(player)<OPENING_COST)return error(player,"Attività già affidata o portafoglio insufficiente.");
        NapoliStreet.credit(player,-OPENING_COST,"purchase",place.name());
        put(player.level(),id,new Business(business.sector(),0,Optional.of(player.getUUID()),business.stocks()));
        return notice(player,"Ora gestisci "+place.name()+".");
    }
    private static int withdraw(ServerPlayer player,String id,int amount){
        var place=place(player,id);
        if(place==null||!present(player,place)||!owns(player.level(),id,player.getUUID()))return error(player,"Serve il gestore al banco.");
        var business=business(player.level(),place);
        if(amount>business.till()||!NapoliStreet.canCredit(player,amount))return error(player,"Cassa o capienza del portafoglio insufficiente.");
        put(player.level(),id,new Business(business.sector(),business.till()-amount,business.owner(),business.stocks()));
        NapoliStreet.credit(player,amount,"income",place.name());
        return notice(player,"Prelevati "+amount+" € dalla cassa.");
    }

    private static int deposit(ServerPlayer player,String id,int amount){
        var place=place(player,id);
        if(place==null||!present(player,place)||!owns(player.level(),id,player.getUUID()))return error(player,"Serve il gestore al banco.");
        var business=business(player.level(),place);
        if(amount>NapoliStreet.cash(player)||business.till()+amount>TILL_LIMIT)return error(player,"Portafoglio o capienza della cassa insufficiente.");
        NapoliStreet.credit(player,-amount,"expense",place.name());
        put(player.level(),id,new Business(business.sector(),business.till()+amount,business.owner(),business.stocks()));
        return notice(player,"Versati "+amount+" € nella cassa del negozio.");
    }

    private static int employment(ServerPlayer player,String id,String action,String candidate){
        var place=place(player,id);
        if(place==null||!present(player,place)||!owns(player.level(),id,player.getUUID()))return error(player,"Serve il gestore al banco.");
        var city=player.level();var staff=new HashMap<>(city.getAttachedOrElse(CityPlaces.STAFF,Map.of()));
        var ranks=new HashMap<>(city.getAttachedOrElse(STAFF_RANK,Map.of()));
        var current=staff.get(id);
        switch(action){
            case "assumi"->{
                UUID uuid;
                try{uuid=UUID.fromString(candidate);}catch(IllegalArgumentException invalid){return error(player,"Inserisci l'UUID del residente.");}
                var profile=NapoliCivicLife.profile(city,uuid);
                int age=profile==null?0:profile.age(NapoliBroadcast.day(city));
                if(current!=null||staff.containsValue(uuid)||age<18||age>=CityLifeConfig.settings.retirementAge
                        ||!(city.getEntity(uuid) instanceof NapoliResident resident)||player.distanceToSqr(resident)>64)
                    return error(player,"Serve un residente adulto del censimento presente entro 8 blocchi e senza un incarico al banco.");
                staff.put(id,uuid);ranks.put(id,0);
            }
            case "licenzia"->{if(current==null)return error(player,"Il negozio non ha un addetto.");staff.remove(id);ranks.remove(id);}
            case "promuovi"->{
                int rank=ranks.getOrDefault(id,0);
                if(current==null||rank>=2)return error(player,"L'addetto manca o ha già il grado massimo.");
                ranks.put(id,rank+1);
            }
            default->{return 0;}
        }
        city.setAttached(CityPlaces.STAFF,Map.copyOf(staff));city.setAttached(STAFF_RANK,Map.copyOf(ranks));
        return notice(player,"Incarico al banco aggiornato per "+place.name()+".");
    }

    static void register(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher){
        var root=Commands.literal("attivita");
        root.then(Commands.literal("apri").then(Commands.argument("id",StringArgumentType.word())
                .executes(c->menu(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),1))));
        root.then(Commands.literal("pagina").then(Commands.argument("id",StringArgumentType.word())
                .then(Commands.argument("pagina",IntegerArgumentType.integer(1))
                        .executes(c->menu(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),IntegerArgumentType.getInteger(c,"pagina"))))));
        root.then(Commands.literal("vendite").then(Commands.argument("id",StringArgumentType.word()).executes(c->sales(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id")))));
        for(String action:List.of("compra","vendi","ordina"))root.then(Commands.literal(action)
                .then(Commands.argument("id",StringArgumentType.word()).then(Commands.argument("articolo",IdentifierArgument.id())
                        .then(Commands.argument("quantita",IntegerArgumentType.integer(1,64)).executes(c->trade(c.getSource().getPlayerOrException(),
                                StringArgumentType.getString(c,"id"),IdentifierArgument.getId(c,"articolo").toString(),IntegerArgumentType.getInteger(c,"quantita"),action))))));
        root.then(Commands.literal("ritira").then(Commands.argument("id",StringArgumentType.word()).executes(c->order(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),false))));
        root.then(Commands.literal("annulla").executes(c->order(c.getSource().getPlayerOrException(),"",true)));
        root.then(Commands.literal("avvia").then(Commands.argument("id",StringArgumentType.word()).executes(c->claim(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id")))));
        root.then(Commands.literal("incassa").then(Commands.argument("id",StringArgumentType.word()).then(Commands.argument("importo",IntegerArgumentType.integer(1,NapoliStreet.MAX_CASH))
                .executes(c->withdraw(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),IntegerArgumentType.getInteger(c,"importo"))))));
        root.then(Commands.literal("versa").then(Commands.argument("id",StringArgumentType.word()).then(Commands.argument("importo",IntegerArgumentType.integer(1,NapoliStreet.MAX_CASH))
                .executes(c->deposit(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),IntegerArgumentType.getInteger(c,"importo"))))));
        root.then(Commands.literal("assumi").then(Commands.argument("id",StringArgumentType.word()).then(Commands.argument("npc",StringArgumentType.word())
                .executes(c->employment(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),"assumi",StringArgumentType.getString(c,"npc"))))));
        for(String action:List.of("licenzia","promuovi"))root.then(Commands.literal(action).then(Commands.argument("id",StringArgumentType.word())
                .executes(c->employment(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),action,""))));
        dispatcher.register(root);
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands(){
        var sectors=Commands.argument("id",StringArgumentType.word());
        for(var sector:Sector.values())sectors.then(Commands.literal(sector.name().toLowerCase(Locale.ROOT)).executes(c->{
            var city=c.getSource().getLevel();var place=CityPlaces.find(city,StringArgumentType.getString(c,"id"));
            if(city.dimension()!=NapoliMap.LEVEL||place==null||!place.type().business())return CityPlaces.fail(c.getSource(),"Scegli un'attività registrata a Napoli.");
            var business=business(city,place);
            put(city,place.id(),new Business(sector.name(),business.till(),business.owner(),business.stocks()));
            return CityPlaces.success(c.getSource(),"Settore aggiornato per "+place.name()+".");
        }));
        return Commands.literal("shop").then(Commands.literal("sector").then(sectors))
                .then(Commands.literal("open").then(Commands.argument("id",StringArgumentType.word()).executes(c->menu(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"id"),1))));
    }
    private CityMarket(){}
}
