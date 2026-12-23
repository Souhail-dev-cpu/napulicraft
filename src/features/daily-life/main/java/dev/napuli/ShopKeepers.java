package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;

/** Somebody behind the counter of every shop that is not a bar or a kitchen (those have their own staff). */
final class ShopKeepers {
    private static final String[] NAMES = {"Assunta", "Ciro", "Concetta", "Gennaro", "Nunzia", "Pasquale", "Titina", "Vincenzo", "Carmela", "Salvatore"};
    /** in the roster the odd looks are women, in the names above the even ones */
    static int look(int seed) { return seed % 500 * 2 + (seed % 2 == 0 ? 1 : 0); }
    private static final class Counter extends NeighbourGroup {
        final ShopHours.Front shop;
        Counter(ServerLevel rooms, ShopHours.Front shop) {
            super(rooms, SalesRooms.origin(shop.street()));
            this.shop = shop;
            int seed = Math.floorMod(shop.street().hashCode(), 9973);
            var place = place(rooms, at);
            if (place != null) actor(place, 180, NapoliResident.Role.PASSERBY, seed, NAMES[seed % NAMES.length], Uffici.line(shop)).setRosterLook(RosterAppearance.look(0, look(seed)));
        }
    }
    private static final Map<BlockPos, Counter> OPEN = new HashMap<>();

    static String line(String kind) {
        return switch (kind) {
            case "tabacchi" -> "Buongiorno! Lotto, Gratta e Vinci, valori bollati: dicite.";
            case "alimentari" -> "Che ve taglio? Si avite pesce frisco, m''o piglio io.".replace("''", "'");
            case "farmacia" -> "Buongiorno. Ricetta o consiglio?";
            case "fiori" -> "Songo fresche 'e stammatina, addurate!";
            case "barbiere" -> "Assettateve, ca mo tocca a vuje.";
            case "officina" -> "Lassate ccà, dimane è pronta. Forse.";
            case "abbigliamento" -> "Provate, provate: 'o camerino sta 'nfunno.";
            case "ufficio" -> "Pigliate 'o nummero e aspettate.";
            default -> "Buongiorno, dicite pure. Si guarda senza impegno.";
        };
    }
    private static BlockPos place(ServerLevel rooms, BlockPos o) {
        for (int z : new int[] {11, 12}) for (int x : new int[] {7, 8, 6, 9, 4}) {
            var at = o.offset(x, 0, z);
            if (rooms.getBlockState(at.below()).isSolid() && rooms.getBlockState(at).getCollisionShape(rooms, at).isEmpty() && rooms.getBlockState(at.above()).getCollisionShape(rooms, at.above()).isEmpty()) return at;
        }
        return null;
    }
    static NapoliResident of(BlockPos street) { var c = OPEN.get(street); return c == null || c.people.isEmpty() ? null : c.people.getFirst(); }
    static void open(ServerLevel rooms, ShopHours.Front shop) {
        if (!CafeService.dining(shop)) OPEN.computeIfAbsent(shop.street(), k -> new Counter(rooms, shop));
    }

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> OPEN.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var rooms = server.getLevel(SalesRooms.LEVEL); var city = server.getLevel(RealNaples.LEVEL);
            if (rooms == null || city == null) return;
            if (server.getTickCount() % 20 == 0) {
                var wanted = new HashSet<BlockPos>();
                for (var p : rooms.players()) {
                    var street = SalesRooms.address(p);
                    if (street == null || !wanted.add(street)) continue;
                    if (OPEN.containsKey(street)) continue;
                    var shop = SalesRooms.find(street, null);
                    if (shop != null && shop.trading(city)) open(rooms, shop);
                }
                OPEN.values().removeIf(c -> { if (wanted.contains(c.shop.street()) && c.shop.trading(city) && c.level == rooms && c.people.stream().allMatch(net.minecraft.world.entity.Entity::isAlive)) return false; c.close(); return true; });
            }
            OPEN.values().forEach(NeighbourGroup::tick);
        });
        // the tobacconist behaves like his counter: slips and cards
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || level.dimension() != SalesRooms.LEVEL || !(player instanceof ServerPlayer p) || OPEN.values().stream().noneMatch(c -> c.shop.kind().equals("tabacchi") && c.people.contains(entity))) return InteractionResult.PASS;
            if (p.getMainHandItem().getItem() instanceof ScratchCard card) return card.use(level, p, hand);
            Lotto.open(p);
            return InteractionResult.SUCCESS;
        });
        // whoever offers something more than goods
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || level.dimension() != SalesRooms.LEVEL || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            for (var c : OPEN.values()) if (c.people.contains(entity) && service(p, c.shop)) return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });
    }
    private static boolean service(ServerPlayer p, ShopHours.Front shop) {
        if (Animali.shop(shop.name())) return Animali.vet(p) > 0;
        return switch (shop.kind()) { case "barbiere" -> Aspetto.open(p) > 0; case "farmacia" -> Salute.pharmacy(p) > 0; case "fiori" -> Amore.flowers(p); case "ufficio" -> Uffici.open(p, shop); default -> false; };
    }
    private ShopKeepers() {}
}
