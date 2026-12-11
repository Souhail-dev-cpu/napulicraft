package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.tags.ItemTags;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;

/** Specialty counters share the neighborhood shop's till. Only touched stock lines are saved. */
final class CityResourceMarket {
    enum Department {
        PRODUCE("Ortofrutta"), WOOD("Falegnameria"), HARDWARE("Ferramenta"),
        MINERALS("Minerali e metalli"), BUILDING("Edilizia"), DECOR("Colori e decorazioni"),
        FOOD("Alimentari"), FISH("Pescheria"), MARKET("Emporio");
        final String label;
        Department(String label) { this.label = label; }
    }

    record Product(String id, Item item, Department department, int base, int capacity) {
        Component name() { return item.getDefaultInstance().getHoverName(); }
    }
    record Order(String district, String item, long ready) {
        static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("district").forGetter(Order::district),
                Codec.STRING.fieldOf("item").forGetter(Order::item),
                Codec.LONG.fieldOf("ready").forGetter(Order::ready)).apply(i, Order::new));
    }
    private static final AttachmentType<Order> ORDER = AttachmentRegistry.<Order>builder()
            .persistent(Order.CODEC).buildAndRegister(Napuli.id("market_order"));
    private static final Set<String> TECHNICAL = Set.of("air","bedrock","barrier","light","debug_stick",
            "jigsaw","structure_void","structure_block","test_instance_block","test_block","spawner",
            "trial_spawner","vault","reinforced_deepslate","budding_amethyst","end_portal_frame",
            "knowledge_book","petrified_oak_slab","player_head","suspicious_gravel","suspicious_sand",
            "frogspawn","infested_stone","infested_deepslate","ominous_item_spawner");
    private static final int PAGE_SIZE = 8;
    private static final String COMMAND = "/napuli shop ";
    private static class Catalog {
        static final Map<String,Product> ALL = build();
        static final EnumMap<Department,List<Product>> PAGES = group();
        static Map<String,Product> build() {
            var result = new TreeMap<String,Product>();
            for (var item : BuiltInRegistries.ITEM) {
                var key = BuiltInRegistries.ITEM.getKey(item);
                String id = key.getPath();
                if (!key.getNamespace().equals("minecraft") || TECHNICAL.contains(id)
                        || id.contains("command_block") || id.startsWith("infested_") || id.endsWith("_spawn_egg")) continue;
                Department category = classify(id, item);
                int price = basePrice(id, item, category);
                result.put(id, new Product(id,item,category,price,price >= 48 ? 2 : price >= 12 ? 6 : 16));
            }
            return Collections.unmodifiableMap(result);
        }
        static EnumMap<Department,List<Product>> group() {
            var groups = new EnumMap<Department,List<Product>>(Department.class);
            for (var d : Department.values()) groups.put(d, ALL.values().stream().filter(p -> p.department() == d).toList());
            return groups;
        }
    }

    static Map<String,Product> catalog() { return Catalog.ALL; }
    private static boolean contains(String id, String... words) {
        for (String word : words) if (id.contains(word)) return true;
        return false;
    }
    static Department classify(String id, Item item) {
        if (item.getDefaultInstance().isDamageableItem()) return Department.HARDWARE;
        if (id.equals("flower_pot") || id.endsWith("_banner_pattern") || id.endsWith("_pottery_sherd")) return Department.DECOR;
        if (id.equals("pumpkin_pie") || id.endsWith("_soup")) return Department.FOOD;
        if (contains(id,"fish","salmon","cod","kelp","squid","seagrass","nautilus","prismarine","coral","sea_pickle","water_bucket","sea_lantern","sponge","turtle")) return Department.FISH;
        if (item.getDefaultInstance().is(ItemTags.LOGS)) return Department.WOOD;
        if (id.equals("grass_block") || id.equals("mossy_stone_bricks") || id.startsWith("mossy_cobblestone")) return Department.BUILDING;
        if (id.equals("dragon_egg")) return Department.MARKET;
        if (id.equals("suspicious_stew") || id.equals("mushroom_stew") || id.equals("baked_potato")) return Department.FOOD;
        if (contains(id,"apple","carrot","potato","melon","pumpkin","beetroot","wheat","seeds","berries","cocoa","sugar_cane","mushroom","cactus","sapling","azalea","moss","vine","dripleaf","leaves","propagule","chorus","roots","lily_pad","bush","fern","grass","tulip","flower","poppy","daisy","tall_grass") && !id.startsWith("golden_") && !id.startsWith("enchanted_") && !id.endsWith("_stew")) return Department.PRODUCE;
        if (item.getDefaultInstance().has(DataComponents.FOOD) || contains(id,"milk","honey_bottle","egg","sugar","cake","cookie")) return Department.FOOD;
        if (contains(id,"oak","spruce","birch","acacia","jungle","mangrove","cherry","bamboo","crimson","warped","planks","bookshelf","bookcase","scaffolding","barrel","chest","ladder","stick","boat","_raft","crafting_table","cartography_table","composter","lectern","loom") && !id.endsWith("_ore")) return Department.WOOD;
        if (contains(id,"wool","carpet","banner","bed","painting","dye","candle","lantern","frame","glazed","stained","pottery","sherd","flower_pot","head","skull","glow_ink","leather","music_disc")) return Department.DECOR;
        if (id.endsWith("_ore") || id.endsWith("_ingot") || id.endsWith("_nugget") || id.startsWith("raw_")
                || Set.of("diamond","emerald","amethyst_shard","netherite_scrap","lapis_lazuli","coal","charcoal",
                        "quartz","diamond_block","emerald_block","gold_block","iron_block","copper_block",
                        "coal_block","netherite_block","lapis_block","amethyst_block","quartz_block","ancient_debris").contains(id)) return Department.MINERALS;
        if (contains(id,"iron_","copper","redstone","piston","hopper","dropper","dispenser","rail","minecart","anvil","tripwire","torch","bucket","button","lever","observer","comparator","repeater","daylight_detector","pressure_plate","lightning_rod","chain","crafter","furnace","stonecutter","smithing","blast_furnace","grindstone","bell","clock","compass","shears","flint","spyglass")) return Department.HARDWARE;
        return item instanceof BlockItem ? Department.BUILDING : Department.MARKET;
    }
    static int basePrice(String id, Item item, Department department) {
        int base = id.contains("netherite") || id.contains("ancient_debris") ? 100 :
                id.contains("diamond") ? 42 : id.contains("emerald") ? 30 :
                id.contains("gold") ? 15 : id.contains("iron") ? 7 : id.contains("copper") ? 4 :
                switch (department) {
                    case WOOD, PRODUCE, BUILDING -> 3;
                    case FOOD, FISH -> 4;
                    case DECOR -> 6;
                    case HARDWARE, MINERALS, MARKET -> 8;
                };
        // Quote both sides of reversible 9:1 compaction from the same raw unit.
        // Gold, iron and copper have a second tier (nuggets); block variants that can be
        // scraped or waxed back into a copper block must keep the full metal value.
        if (id.endsWith("_ingot") || id.endsWith("_block") || id.startsWith("raw_"))
            base = Math.max(12,base);
        if (department == Department.MINERALS && id.endsWith("_block")) {
            int units = id.equals("quartz_block") || id.equals("amethyst_block") ? 4 : 9;
            base *= units;
        }
        if (Set.of("coal_block","lapis_block","redstone_block","bone_block").contains(id)) base = 8 * 9;
        if (id.equals("glowstone")) base = 32;
        // Rich ores sell as ore, including the potential Fortune III yield.
        if (id.endsWith("_ore")) {
            if (id.contains("lapis") || id.contains("redstone")) base = 120;
            else if (id.contains("copper")) base = 64;
            else if (id.equals("nether_gold_ore")) base = 32;
            else base *= 2;
        }

        if (Set.of("copper","exposed_copper","weathered_copper","oxidized_copper",
                "waxed_copper_block","waxed_exposed_copper","waxed_weathered_copper","waxed_oxidized_copper").contains(id)) base = 12 * 9;
        if (item.getDefaultInstance().is(ItemTags.LOGS) || id.endsWith("_log") || id.endsWith("_wood")) base = 8;
        if (id.endsWith("_nugget")) base = Math.max(1, (Math.max(12,base) + 8) / 9);
        if (item.getDefaultInstance().isDamageableItem()) base *= 3;
        return switch (id) {
            case "nether_star","beacon","elytra","mace","dragon_egg","heavy_core","enchanted_golden_apple" -> 1500;
            case "totem_of_undying","heart_of_the_sea","trident","wither_skeleton_skull","conduit","netherite_upgrade_smithing_template" -> 260;
            case "shulker_shell" -> 48;
            case "end_crystal" -> 36;
            case "shulker_box" -> 100;
            default -> id.endsWith("_shulker_box") ? 100 : base;
        };
    }

    static Department department(DistrictLife.District district) {
        return Department.values()[DistrictLife.districts().indexOf(district) % Department.values().length];
    }
    private static String stockKey(Product p) { return "resource/" + p.id(); }
    static int stock(DistrictShops.Ledger ledger, Product p, long day) {
        int old = ledger.goods().getOrDefault(stockKey(p), p.capacity());
        int today = Math.clamp(day,Integer.MIN_VALUE,Integer.MAX_VALUE);
        long last = ledger.goods().getOrDefault("restock/" + p.id(), today);
        long age = Math.clamp(today - last, 0, 3);
        return old >= p.capacity() ? old : (int)Math.min(p.capacity(), old + age * Math.max(1, p.capacity() / 2));
    }
    private static void setStock(ServerPlayer player, DistrictLife.District d, Product p, int amount) {
        var ledger = DistrictShops.ledger(player.level(), d.id());
        var goods = new HashMap<>(ledger.goods());
        goods.put(stockKey(p),amount);
        // Keep the high-water mark if an operator has turned the calendar back.
        String key = "restock/" + p.id();
        goods.put(key,Math.max(goods.getOrDefault(key,0),Math.clamp(NapoliBroadcast.day(player.level()),Integer.MIN_VALUE,Integer.MAX_VALUE)));
        DistrictShops.put(player.level(),d.id(),new DistrictShops.Ledger(Map.copyOf(goods),ledger.till(),ledger.delivered()));
    }
    static int ask(Product p, int stock) {
        int base = (p.base() * CityLifeConfig.settings.marketPricePercent + 99) / 100;
        return stock >= p.capacity() ? base : base + (p.capacity() - stock) * base / (2 * p.capacity());
    }
    // A wallet stores whole euros. Cheap stackables are bought back by the lot so
    // splitting materials into sticks, nuggets or slabs cannot turn cents into euros.
    static int sellUnits(Product p) { return p.base() * CityLifeConfig.settings.marketPricePercent < 400 ? 8 : 1; }
    static int bid(Product p) {
        return Math.max(1, p.base() * sellUnits(p) * CityLifeConfig.settings.marketPricePercent / 400);
    }

    record Counter(DistrictLife.District district, UUID seller) {}
    private static Counter locate(ServerPlayer p) {
        var city = p.level();
        if (city.dimension() != NapoliMap.LEVEL || !p.isAlive() || p.isSpectator() || Carabinieri.isJailed(p)) return null;
        var d = DistrictLife.districts().stream().min(Comparator.comparingDouble(s -> s.business().entrance().distSqr(p.blockPosition()))).orElseThrow();
        if (d.business().entrance().distSqr(p.blockPosition()) <= 14*14) {
            var staff = DistrictShops.staff(city,d);
            if (staff != null) {
                var npc = city.getEntity(staff.id());
                if (npc != null && npc.distanceToSqr(p) <= 100 && p.hasLineOfSight(npc)
                        && CitySocial.bond(city,staff.id(),p.getUUID()).trust() >= 15) return new Counter(d,staff.id());
            }
        }
        BlockPos at = CityVenues.nearest(city,p.blockPosition(),"negozio",10);
        if (at == null) return null;
        d = DistrictLife.districts().stream().min(Comparator.comparingDouble(s -> s.business().entrance().distSqr(at))).orElseThrow();
        for (var npc : city.getEntitiesOfClass(NapoliResident.class,new AABB(at).inflate(8))) {
            var profile = NapoliCivicLife.profile(city,npc.getUUID());
            if (profile != null && CityEconomy.merchant(profile) && npc.distanceToSqr(p) <= 64 && p.hasLineOfSight(npc)
                    && CityHabits.working(profile,NapoliBroadcast.time(city),NapoliBroadcast.day(city))
                    && CitySocial.bond(city,npc.getUUID(),p.getUUID()).trust() >= 15) return new Counter(d,npc.getUUID());
        }
        return null;
    }
    private static int unavailable(ServerPlayer p) {
        return CityCompanion.fail(p,Component.literal("Avvicinati al banco durante il turno di un venditore disponibile."));
    }
    private static int dialog(ServerPlayer p,String title,Component description,List<ActionButton> buttons) {
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal(title),Optional.empty(),true,false,
                DialogAction.CLOSE,List.of(new PlainMessage(description,310)),List.of()),buttons,Optional.empty(),1)));
        return 1;
    }
    static int browse(ServerPlayer p,int requested) {
        var counter = locate(p);
        if (counter == null) return unavailable(p);
        var d = counter.district();
        var group = department(d);
        var products = Catalog.PAGES.get(group);
        int pages = Math.ceilDiv(products.size(), PAGE_SIZE), page = Math.clamp(requested,1,pages);
        var ledger = DistrictShops.ledger(p.level(),d.id());
        long day = NapoliBroadcast.day(p.level());
        var buttons = new ArrayList<ActionButton>();
        for (var product : products.subList((page-1)*PAGE_SIZE,Math.min(page*PAGE_SIZE,products.size()))) {
            int n = stock(ledger,product,day);
            buttons.add(CitySocial.button(Component.empty().append(product.name()).append(" · €"+ CityEconomy.price(p,counter.seller(),ask(product,n)) + " · " + n + " disp."), COMMAND + "view " + product.id()));
        }
        if (page > 1) buttons.add(CitySocial.button("Pagina precedente",COMMAND + "page " + (page-1)));
        if (page < pages) buttons.add(CitySocial.button("Pagina successiva",COMMAND + "page " + (page+1)));
        var order = p.getAttached(ORDER);
        if (order != null) buttons.add(CitySocial.button("Il mio ordine · " + order.district(),COMMAND + "collect"));
        buttons.add(CitySocial.button("Indirizzi dei reparti", COMMAND + "directory"));
        return dialog(p,group.label + " · " + d.name(),Component.literal("Pagina " + page + "/" + pages + "  ·  Saldo €" + NapoliStreet.cash(p)),buttons);
    }
    static int directory(ServerPlayer p) {
        var text = Component.empty();
        for (var d : DistrictLife.districts()) text.append(department(d).label + " · " + d.name() + " · " + d.business().entrance().toShortString() + "\n");
        return dialog(p,"Botteghe di Napoli",text,List.of(CitySocial.button("Banco vicino",COMMAND+"open")));
    }
    // Inventory.add can consume an unplaceable stack for players with infinite materials.
    // Charge or clear a reservation only after a real inventory slot accepts the item.
    private static boolean deliver(ServerPlayer p, Product product) {
        var slots = PlayerInventoryPlan.copy(p);
        if (!PlayerInventoryPlan.add(slots,new ItemStack(product.item()))) return false;
        PlayerInventoryPlan.apply(p,slots);
        return true;
    }

    static int product(ServerPlayer p,String id,String action) {
        var counter = locate(p);
        if (counter == null) return unavailable(p);
        return transact(p,counter,id,action);
    }
    static int transact(ServerPlayer p,Counter counter,String id,String action) {
        var d = counter.district();
        var product = catalog().get(id);
        if (product == null || product.department() != department(d)) return CityCompanion.fail(p,Component.literal("Articolo assente da questo reparto."));
        var ledger = DistrictShops.ledger(p.level(),d.id());
        long day = NapoliBroadcast.day(p.level());
        int n = stock(ledger,product,day), cost = CityEconomy.price(p,counter.seller(),ask(product,n)), offer = bid(product);
        if (action.equals("view")) {
            return dialog(p,department(d).label,Component.empty().append(product.name()).append(" · " + n + " unità disponibili"),
                    List.of(CitySocial.button("Compra 1 · €"+cost,COMMAND+"buy "+id),CitySocial.button("Vendi "+sellUnits(product)+" · €"+offer,COMMAND+"sell "+id),
                            CitySocial.button("Ordina 1 · €"+cost+" · domani",COMMAND+"order "+id),CitySocial.button("Catalogo",COMMAND+"open")));
        }
        if (action.equals("sell")) {
            if (ledger.till()<offer || !NapoliStreet.canCredit(p,offer) || n+sellUnits(product)>product.capacity()*2)
                return CityCompanion.fail(p,Component.literal("Il banco ha raggiunto il limite per il riacquisto."));
            var slots = PlayerInventoryPlan.copy(p);
            int missing = sellUnits(product);
            var expected = new ItemStack(product.item());
            for (var held : slots) {
                if (missing == 0) break;
                if (held.isEmpty() || !ItemStack.isSameItemSameComponents(held,expected)) continue;
                int taken = Math.min(missing,held.getCount());
                held.shrink(taken);
                missing -= taken;
            }
            if (missing > 0) return CityCompanion.fail(p,Component.literal("Servono "+sellUnits(product)+" pezzi integri, senza personalizzazioni."));
            PlayerInventoryPlan.apply(p,slots);
            setStock(p,d,product,n+sellUnits(product));
            DistrictShops.credit(p.level(),d,-offer);
            NapoliStreet.credit(p,offer,"sale",d.name());
        } else {
            if (NapoliStreet.cash(p)<cost) return CityCompanion.fail(p,Component.literal("Saldo insufficiente."));
            if (action.equals("order")) {
                if (p.getAttached(ORDER)!=null) return CityCompanion.fail(p,Component.literal("Ritira prima il tuo ordine precedente."));
                p.setAttached(ORDER,new Order(d.id(),id,day+1));
            } else if (action.equals("buy")) {
                if (n==0) return CityCompanion.fail(p,Component.literal("Merce esaurita. Puoi ordinarla per domani."));
                if (!deliver(p,product)) return CityCompanion.fail(p,Component.literal("Inventario pieno."));
                setStock(p,d,product,n-1);
            } else return 0;
            NapoliStreet.credit(p,-cost,"purchase",d.name());
            WorkEconomy.sale(p.level(),d,cost);
            CitySocial.purchased(p.level(),counter.seller(),p.getUUID());
        }
        p.sendOverlayMessage(Component.literal(action.equals("order") ? "Ordine pagato. Ritiro qui dal giorno "+(day+1)+"." : "Operazione completata · Saldo €"+NapoliStreet.cash(p)));
        return 1;
    }
    static int collect(ServerPlayer p) {
        return collect(p,locate(p),NapoliBroadcast.day(p.level()));
    }
    static int collect(ServerPlayer p, Counter counter, long day) {
        var order=p.getAttached(ORDER);
        if (order==null) return CityCompanion.fail(p,Component.literal("Nessun ordine da ritirare."));
        if (counter==null || !counter.district().id().equals(order.district())) return CityCompanion.fail(p,Component.literal("Ritira al banco di "+order.district()+"."));
        if (day<order.ready()) return CityCompanion.fail(p,Component.literal("Consegna prevista al giorno "+order.ready()+"."));
        var product=catalog().get(order.item());
        if (product==null || !deliver(p,product)) return CityCompanion.fail(p,Component.literal("Impossibile consegnare l'articolo in inventario."));
        p.removeAttached(ORDER);
        p.sendOverlayMessage(Component.literal("Ordine ritirato."));
        return 1;
    }
    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,selection)->{
            var shop = Commands.literal("shop")
                    .then(Commands.literal("open").executes(c -> browse(c.getSource().getPlayerOrException(),1)))
                    .then(Commands.literal("directory").executes(c -> directory(c.getSource().getPlayerOrException())))
                    .then(Commands.literal("collect").executes(c -> collect(c.getSource().getPlayerOrException())))
                    .then(Commands.literal("page").then(Commands.argument("pagina",IntegerArgument.integer(1))
                            .executes(c -> browse(c.getSource().getPlayerOrException(),IntegerArgument.getInteger(c,"pagina")))));
            for (String action : List.of("view","buy","sell","order"))
                shop.then(Commands.literal(action).then(Commands.argument("articolo",StringArgument.word())
                        .suggests(SuggestionProviders.serverOnly((server, context, builder) ->
                                SuggestionContext.suggest(catalog().keySet(), builder)))
                        .executes(c -> product(c.getSource().getPlayerOrException(),StringArgument.getString(c,"articolo"),action))));
            dispatcher.register(Commands.literal("napuli").then(shop));
        });
    }
    private CityResourceMarket() {}
}
