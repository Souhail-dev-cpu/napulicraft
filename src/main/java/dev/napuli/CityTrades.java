package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Contracts and goods are saved independently of residents and their schedules. */
final class CityTrades {
    static final int CAPACITY = 256;
    static final BlockPos DEPOT = CityProfessions.Category.TRADE.site().offset(8, 0, 7);
    static final int DEPOT_PRICE = 6;

    record Assignment(String trade, long lastDay) {
        static final Assignment EMPTY = new Assignment("", Long.MIN_VALUE);
        static final Codec<Assignment> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("trade").forGetter(Assignment::trade),
                Codec.LONG.fieldOf("last_day").forGetter(Assignment::lastDay)
        ).apply(i, Assignment::new));

        Assignment choose(CityTradesCatalog.Trade specialty) {
            return new Assignment(specialty == null ? "" : specialty.id(), lastDay);
        }

        CityTradesCatalog.Trade active() { return CityTradesCatalog.trade(trade); }
    }

    static final AttachmentType<Map<String, Assignment>> RESIDENTS = AttachmentRegistry
            .<Map<String, Assignment>>builder().persistent(Codec.unboundedMap(Codec.STRING, Assignment.CODEC))
            .buildAndRegister(Napuli.id("trade_residents"));
    static final AttachmentType<Assignment> CONTRACT = AttachmentRegistry.<Assignment>builder()
            .persistent(Assignment.CODEC).copyOnDeath().buildAndRegister(Napuli.id("trade_contract"));
    static final AttachmentType<Map<String, Integer>> DEPOT_STOCK = AttachmentRegistry
            .<Map<String, Integer>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.INT))
            .buildAndRegister(Napuli.id("trade_depot"));

    static void register() {
        CityTradesCatalog.ids(); // Validate the packaged definitions at startup.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 100 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city != null) processResidents(city, NapoliBroadcast.day(city), NapoliBroadcast.time(city));
        });
    }

    static Map<String, Integer> stock(ServerLevel city) { return city.getAttachedOrElse(DEPOT_STOCK, Map.of()); }
    static Assignment contract(ServerPlayer player) { return player.getAttachedOrElse(CONTRACT, Assignment.EMPTY); }

    static void choose(ServerPlayer player, CityTradesCatalog.Trade trade) {
        player.setAttached(CONTRACT, contract(player).choose(trade));
    }

    static CityTradesCatalog.Trade specialty(ServerLevel city, NapoliCivicLife.Citizen citizen) {
        if (CityJobCatalogue.activeContract(city, citizen.id()) != null || CityJobCatalogue.hasOperatorSpecialty(city, citizen))
            return null;
        var assignment = city.getAttachedOrElse(RESIDENTS, Map.of()).get(citizen.id().toString());
        var trade = assignment == null ? null : assignment.active();
        return trade != null && citizen.profession() == trade.base() ? trade : null;
    }

    static void assign(ServerLevel city, NapoliCivicLife.Citizen citizen, CityTradesCatalog.Trade trade) {
        var residents = new HashMap<>(city.getAttachedOrElse(RESIDENTS, Map.of()));
        var key = citizen.id().toString();
        var current = residents.getOrDefault(key, Assignment.EMPTY);
        if (trade == null && current.lastDay() < NapoliBroadcast.day(city)) {
            if (residents.remove(key) == null) return;
        } else {
            residents.put(key, current.choose(trade));
        }
        city.setAttached(RESIDENTS, Map.copyOf(residents));
    }

    static String complete(ServerPlayer player, long day) {
        var city = player.level();
        var assignment = contract(player);
        var trade = assignment.active();
        if (trade == null || !trade.enabled(city)) return "Scegli un contratto disponibile.";
        if (assignment.lastDay() >= day) return "Hai già completato un lotto oggi.";
        if (!hasEquipment(player, trade.equipment())) return "Porta con te l'attrezzatura indicata nel contratto.";

        var inventory = PlayerInventoryPlan.copy(player);
        for (var input : trade.requirements()) {
            if (!take(inventory, input)) return "Materiali insufficienti. Il contratto richiede oggetti standard.";
        }
        for (var remainder : trade.returns()) {
            if (!PlayerInventoryPlan.add(inventory, new ItemStack(remainder.item(), remainder.count())))
                return "Libera spazio per i contenitori vuoti.";
        }
        var next = new HashMap<>(stock(city));
        if (!add(next, trade.output())) return "Magazzino pieno per questo articolo.";
        if (WorkEconomy.fund(city) < trade.wage()) return "Fondo comunale insufficiente.";
        if (!NapoliStreet.canCredit(player, trade.wage())) return "Portafoglio pieno.";

        if (!WorkEconomy.wage(player, trade.wage())) return "Pagamento non disponibile.";
        PlayerInventoryPlan.apply(player, inventory);
        city.setAttached(DEPOT_STOCK, Map.copyOf(next));
        player.setAttached(CONTRACT, new Assignment(trade.id(), day));
        return null;
    }

    static String buy(ServerPlayer player, Item item, int count) {
        var city = player.level();
        var lot = new CityTradesCatalog.Lot(item, count);
        var next = new HashMap<>(stock(city));
        if (!remove(next, lot.id(), count)) return "Scorte insufficienti per questo articolo.";
        int cost = DEPOT_PRICE * count;
        if (NapoliStreet.cash(player) < cost) return "Servono " + cost + " €.";
        var inventory = PlayerInventoryPlan.copy(player);
        if (!PlayerInventoryPlan.add(inventory, new ItemStack(item, count))) return "Libera spazio nell'inventario.";

        PlayerInventoryPlan.apply(player, inventory);
        NapoliStreet.credit(player, -cost, "purchase", "Magazzino dei mestieri");
        WorkEconomy.revenue(city, cost);
        city.setAttached(DEPOT_STOCK, Map.copyOf(next));
        return null;
    }

    private static boolean hasEquipment(ServerPlayer player, Item item) {
        if (player.getOffhandItem().is(item)) return true;
        for (int slot = 0; slot < 36; slot++) if (player.getInventory().getItem(slot).is(item)) return true;
        return false;
    }

    private static boolean take(List<ItemStack> inventory, CityTradesCatalog.Lot lot) {
        int remaining = lot.count();
        var standard = new ItemStack(lot.item());
        for (var stack : inventory) {
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, standard)) {
                int count = Math.min(remaining, stack.getCount());
                stack.shrink(count);
                remaining -= count;
                if (remaining == 0) return true;
            }
        }
        return false;
    }

    private static boolean add(Map<String, Integer> stock, CityTradesCatalog.Lot lot) {
        String id = lot.id();
        int amount = stock.getOrDefault(id, 0) + lot.count();
        if (amount > CAPACITY) return false;
        stock.put(id, amount);
        return true;
    }

    private static boolean remove(Map<String, Integer> stock, String id, int count) {
        int available = stock.getOrDefault(id, 0);
        if (available < count) return false;
        if (available == count) stock.remove(id);
        else stock.put(id, available - count);
        return true;
    }

    static void processResidents(ServerLevel city, long day, long time) {
        var census = NapoliCivicLife.census(city);
        if (census == null) return;
        var current = city.getAttachedOrElse(RESIDENTS, Map.of());
        var remaining = new HashMap<String, Assignment>();
        List<NapoliCivicLife.Citizen> updated = null;
        for (int i = 0; i < census.people().size(); i++) {
            var citizen = census.people().get(i);
            var key = citizen.id().toString();
            var assignment = current.getOrDefault(key, Assignment.EMPTY);
            if (CityJobCatalogue.activeContract(city, citizen.id()) != null) {
                if (current.containsKey(key)) remaining.put(key, assignment);
                continue;
            }
            var profession = citizen.profession();
            var trade = assignment.active();
            if (citizen.age(day) >= CityLifeConfig.settings.retirementAge || CityJobCatalogue.hasOperatorSpecialty(city, citizen)) {
                trade = null;
            } else if (trade == null || profession != trade.base()) {
                trade = automaticTrade(city, citizen, profession, day);
                if (trade != null) assignment = assignment.choose(trade);
            }
            if (trade == null) {
                if (assignment.lastDay() >= day) remaining.put(key, assignment.choose(null));
                continue;
            }
            remaining.put(key, assignment);
            if (assignment.lastDay() >= day || !trade.enabled(city) || !CityProfessions.open(trade.base(), time, day)
                    || CityResidentSafety.absent(city, citizen.id()) || CityPublicOrder.jailed(city, citizen.id())
                    || CitySimulation.activity(city, citizen, CitySimulation.life(city, citizen.id()), time) != NapoliHouseholds.Activity.WORK
                    || CityRoutines.performance(city, citizen.id(), day) == 0
                    || citizen.balance() > NapoliStreet.MAX_CASH - trade.residentBonus()) continue;
            if (!residentLot(city, trade)) continue;

            if (updated == null) updated = new ArrayList<>(census.people());
            updated.set(i, citizen.withMoney(citizen.balance() + trade.residentBonus(), citizen.job()));
            remaining.put(key, new Assignment(trade.id(), day));
        }
        if (updated != null) city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(census.day(), List.copyOf(updated)));
        if (!current.equals(remaining)) city.setAttached(RESIDENTS, Map.copyOf(remaining));
    }

    private static CityTradesCatalog.Trade automaticTrade(ServerLevel city, NapoliCivicLife.Citizen citizen,
                                                           NapoliCivicLife.Job profession, long day) {
        var available = CityTradesCatalog.tradesFor(profession);
        if (available.isEmpty() || CityResidentSafety.absent(city, citizen.id()) || CityPublicOrder.jailed(city, citizen.id())
                || !CityProfessions.eligible(profession, citizen, CitySimulation.life(city, citizen.id()), day)) return null;

        // Start at a stable position per citizen so colleagues can specialize in different tasks.
        int start = Math.floorMod(citizen.id().hashCode(), available.size());
        for (int i = 0; i < available.size(); i++) {
            var trade = available.get((start + i) % available.size());
            if (trade.enabled(city)) return trade;
        }
        return null;
    }

    static boolean residentLot(ServerLevel city, CityTradesCatalog.Trade trade) {
        int budget = WorkEconomy.fund(city) - trade.residentBonus();
        if (budget < 0) return false;
        var next = new HashMap<>(stock(city));
        var missing = new ArrayList<CityTradesCatalog.Lot>();
        if (trade.supplier()) {
            missing.add(trade.output());
        } else {
            for (var input : trade.inputs()) {
                int amount = Math.min(next.getOrDefault(input.id(), 0), input.count());
                if (amount > 0) remove(next, input.id(), amount);
                if (amount < input.count()) missing.add(new CityTradesCatalog.Lot(input.item(), input.count() - amount));
            }
            for (var returned : trade.returns()) if (!add(next, returned)) return false;
        }
        if (!add(next, trade.output())) return false;
        int cost = 0;
        if (!missing.isEmpty()) {
            var order = CityMarket.wholesale(city, missing, budget);
            if (order == null) return false;
            order.commit(city);
            cost = order.cost();
        }
        city.setAttached(WorkEconomy.FUND, budget - cost);
        city.setAttached(DEPOT_STOCK, Map.copyOf(next));
        return true;
    }

    private CityTrades() {}
}
