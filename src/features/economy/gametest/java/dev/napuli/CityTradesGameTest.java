package dev.napuli;

import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class CityTradesGameTest {
    @GameTest public void everySpecialtyPaysAndProducesItsOwnLot(GameTestHelper h) {
        var ids = CityTradesCatalog.ids();
        h.assertTrue(ids.size() == 1000 && new HashSet<>(ids).size() == 1000, "All 1000 codes are distinct");
        var legacy = NapoliCivicLife.Job.values();
        h.assertTrue(legacy.length == 85 && legacy[1] == NapoliCivicLife.Job.BAKER
                && legacy[84] == NapoliCivicLife.Job.FIREFIGHTER, "Existing census IDs are stable");
        var market = CityMarket.products().stream().map(CityMarket.Product::id).collect(java.util.stream.Collectors.toSet());

        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var player = players.getFirst();
            var city = player.level();
            var oldStock = city.getAttached(CityTrades.DEPOT_STOCK);
            var oldFund = city.getAttached(WorkEconomy.FUND);
            try {
                city.setAttached(WorkEconomy.FUND, 200_000);
                city.setAttached(CityTrades.DEPOT_STOCK, Map.of());
                long day = 0;
                var operations = new HashSet<String>();
                for (var trade : CityTradesCatalog.trades()) {
                    h.assertTrue(operations.add(trade.method() + ":" + trade.output().id()), "Each operation has a distinct product: " + trade.id());
                    player.getInventory().clearContent();
                    CityTrades.choose(player, trade);
                    var inventory = PlayerInventoryPlan.copy(player);
                    PlayerInventoryPlan.add(inventory, new ItemStack(trade.equipment()));
                    for (var input : trade.requirements()) {
                        h.assertTrue(market.contains(input.id()), "The city has a supplier for " + input.id());
                        h.assertTrue(PlayerInventoryPlan.add(inventory, new ItemStack(input.item(), input.count())), "Recipe fits in inventory");
                    }
                    PlayerInventoryPlan.apply(player, inventory);
                    int cash = NapoliStreet.cash(player);
                    int stock = CityTrades.stock(city).getOrDefault(trade.output().id(), 0);
                    String error = CityTrades.complete(player, ++day);
                    h.assertTrue(error == null, trade.id() + " must complete in a standard city: " + error);
                    h.assertTrue(CityTrades.stock(city).get(trade.output().id()) == stock + trade.output().count()
                            && NapoliStreet.cash(player) == cash + trade.wage(), "Only the planned lot and wage are granted: " + trade.id());
                    for (var returned : trade.returns())
                        h.assertTrue(WorkResources.count(player, returned.item()) == returned.count(), "Crafting containers are returned: " + trade.id());
                }
                h.assertTrue(operations.size() == 915, "Every specialty was completed");
            } finally {
                city.setAttached(CityTrades.DEPOT_STOCK, oldStock);
                city.setAttached(WorkEconomy.FUND, oldFund);
            }
        });
        h.succeed();
    }

    @GameTest public void tradeKeepsItemsAndDayWhenSettlementIsRejected(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var player = players.getFirst();
            var city = player.level();
            var oldStock = city.getAttached(CityTrades.DEPOT_STOCK);
            var oldFund = city.getAttached(WorkEconomy.FUND);
            var trade = CityTradesCatalog.trade("fabbrica_bread");
            try {
                city.setAttached(WorkEconomy.FUND, 0);
                city.setAttached(CityTrades.DEPOT_STOCK, Map.of());
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(Items.CRAFTING_TABLE));
                var wheat = new ItemStack(Items.WHEAT, 3);
                wheat.set(DataComponents.CUSTOM_NAME, Component.literal("Grano da conservare"));
                player.getInventory().setItem(1, wheat);
                CityTrades.choose(player, trade);
                int cash = NapoliStreet.cash(player);
                h.assertTrue(CityTrades.complete(player, 10) != null && WorkResources.count(player, Items.WHEAT) == 3,
                        "A named stack cannot be consumed as a commodity");
                player.getInventory().setItem(1, new ItemStack(Items.WHEAT, 3));
                h.assertTrue(CityTrades.complete(player, 10) != null && WorkResources.count(player, Items.WHEAT) == 3
                        && CityTrades.stock(city).isEmpty() && NapoliStreet.cash(player) == cash, "No inputs are lost when funds are insufficient");
                city.setAttached(WorkEconomy.FUND, 500);
                h.assertTrue(CityTrades.complete(player, 10) == null, "The same inputs can be retried after financing");
                CityTrades.choose(player, null);
                CityTrades.choose(player, CityTradesCatalog.trade("cuoci_glass"));
                h.assertTrue(CityTrades.complete(player, 10) != null && CityTrades.complete(player, 9) != null
                        && NapoliStreet.cash(player) == cash + trade.wage(), "Changing contracts or rewinding time cannot pay twice");
                h.assertTrue(CityTrades.buy(player, Items.BREAD, 1) == null && WorkResources.count(player, Items.BREAD) == 1
                        && CityTrades.buy(player, Items.BREAD, 1) != null, "Only stock produced by work is available for pickup");
            } finally {
                city.setAttached(CityTrades.DEPOT_STOCK, oldStock);
                city.setAttached(WorkEconomy.FUND, oldFund);
            }
        });
        h.succeed();
    }

    @GameTest public void residentsUseExistingAttendanceAndSaveTheirSpecialtySeparately(GameTestHelper h) {
        var city = h.getLevel();
        var oldStock = city.getAttached(CityTrades.DEPOT_STOCK);
        var oldFund = city.getAttached(WorkEconomy.FUND);
        var oldResidents = city.getAttached(CityTrades.RESIDENTS);
        var oldCensus = city.getAttached(NapoliCivicLife.CENSUS);
        var oldWork = city.getAttached(CityRoutines.WORK);
        long time = city.getOverworldClockTime();
        var clock = city.getServer().createCommandSourceStack().withLevel(city).withSuppressedOutput();
        try {
            city.getServer().getCommands().performPrefixedCommand(clock, "time set 5000");
            long day = NapoliBroadcast.day(city);
            var trade = CityTradesCatalog.trade("fabbrica_bread");
            var resident = new NapoliCivicLife.Citizen(UUID.randomUUID(), "Fornaio prova", false,
                    day - 28L * CityLifeConfig.settings.daysPerYear, 40, trade.base().ordinal(), "", "", "", false);
            var original = new NapoliCivicLife.Census(day, List.of(resident));
            city.setAttached(NapoliCivicLife.CENSUS, original);
            city.setAttached(CityTrades.DEPOT_STOCK, Map.of("minecraft:wheat", 3));
            city.setAttached(WorkEconomy.FUND, 100);
            city.setAttached(CityRoutines.WORK, Map.of());
            city.setAttached(CityTrades.RESIDENTS, Map.of());
            CityTrades.processResidents(city, day, 5000);
            h.assertTrue(CityTrades.specialty(city, resident) == trade, "A resident in an existing census is assigned without a command");
            h.assertTrue(NapoliCivicLife.census(city) == original, "Saving a specialty leaves the census record untouched");
            h.assertTrue(CityTrades.stock(city).get("minecraft:wheat") == 3, "The NPC must first attend work");
            city.setAttached(CityRoutines.WORK, Map.of(resident.id().toString(), new CityRoutines.Work(day, 1)));
            CityTrades.processResidents(city, day, 5000);
            var paid = NapoliCivicLife.profile(city, resident.id());
            h.assertTrue(paid.equals(resident.withMoney(40 + trade.residentBonus(), resident.job()))
                    && CityTrades.stock(city).equals(Map.of("minecraft:bread", 1)), "Only the observed shift produces goods and adds its bonus");
            CityTrades.processResidents(city, day, 5000);
            h.assertTrue(NapoliCivicLife.profile(city, resident.id()).equals(paid), "The shift is settled once");
            var assignment = city.getAttached(CityTrades.RESIDENTS).get(resident.id().toString());
            var encoded = CityTrades.Assignment.CODEC.encodeStart(JsonOps.INSTANCE, assignment).getOrThrow();
            var decoded = CityTrades.Assignment.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
            h.assertTrue(decoded.equals(assignment) && decoded.lastDay() == day && decoded.active() == trade,
                    "The specialty and most recent shift survive serialization");

            var retrained = paid.withMoney(paid.balance(), NapoliCivicLife.Job.CARPENTER.ordinal());
            city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(day, List.of(retrained)));
            CityTrades.processResidents(city, day, 5000);
            var next = city.getAttached(CityTrades.RESIDENTS).get(resident.id().toString());
            h.assertTrue(next.active().base() == retrained.profession() && next.lastDay() == day,
                    "A change of base profession assigns a compatible specialty and keeps the previous payment day");
        } finally {
            city.setAttached(CityTrades.DEPOT_STOCK, oldStock);
            city.setAttached(WorkEconomy.FUND, oldFund);
            city.setAttached(CityTrades.RESIDENTS, oldResidents);
            city.setAttached(NapoliCivicLife.CENSUS, oldCensus);
            city.setAttached(CityRoutines.WORK, oldWork);
            city.getServer().getCommands().performPrefixedCommand(clock, "time set " + time);
        }
        h.succeed();
    }

    @GameTest public void automaticAssignmentHonorsEligibilityAndManualChoices(GameTestHelper h) {
        var city = h.getLevel();
        var oldResidents = city.getAttached(CityTrades.RESIDENTS);
        var oldCensus = city.getAttached(NapoliCivicLife.CENSUS);
        var oldLife = city.getAttached(CitySimulation.LIFE);
        long day = NapoliBroadcast.day(city);
        var base = NapoliCivicLife.Job.CARPENTER;
        var eligible = citizen(day, 25, base);
        var manual = citizen(day, 25, base);
        var schoolAge = citizen(day, 12, base);
        var retired = citizen(day, CityLifeConfig.settings.retirementAge, base);
        var unhealthy = citizen(day, 25, base);
        var unrelated = citizen(day, 25, NapoliCivicLife.Job.HAIRDRESSER);
        var census = new NapoliCivicLife.Census(day, List.of(eligible, manual, schoolAge, retired, unhealthy, unrelated));
        var operatorChoice = CityTradesCatalog.trade("fabbrica_oak_door");
        try {
            city.setAttached(CityTrades.RESIDENTS, Map.of());
            city.setAttached(NapoliCivicLife.CENSUS, census);
            var healthy = CitySimulation.life(city, unhealthy.id());
            CitySimulation.put(city, unhealthy.id(), healthy.career(20, healthy.reputation(), healthy.experience(),
                    healthy.rank(), healthy.absences(), healthy.memories()));
            CityTrades.assign(city, manual, operatorChoice);

            CityTrades.processResidents(city, day, 0);
            var chosen = CityTrades.specialty(city, eligible);
            h.assertTrue(chosen != null && chosen.base() == base, "An eligible resident gets a specialty even outside the shift");
            h.assertTrue(CityTrades.specialty(city, manual) == operatorChoice, "A compatible manual assignment takes precedence");
            for (var excluded : List.of(schoolAge, retired, unhealthy, unrelated))
                h.assertTrue(CityTrades.specialty(city, excluded) == null, "Ineligible residents receive no specialty");

            CitySimulation.put(city, unhealthy.id(), healthy);
            CityTrades.processResidents(city, day, 0);
            h.assertTrue(CityTrades.specialty(city, unhealthy) != null, "A resident can qualify on a later pass");
            h.assertTrue(CityTrades.specialty(city, eligible) == chosen && NapoliCivicLife.census(city) == census,
                    "Reevaluation keeps the assignment stable and leaves the census untouched");
        } finally {
            city.setAttached(CityTrades.RESIDENTS, oldResidents);
            city.setAttached(NapoliCivicLife.CENSUS, oldCensus);
            city.setAttached(CitySimulation.LIFE, oldLife);
        }
        h.succeed();
    }

    private static NapoliCivicLife.Citizen citizen(long day, int age, NapoliCivicLife.Job job) {
        return new NapoliCivicLife.Citizen(UUID.randomUUID(), "Residente prova", false,
                day - (long) age * CityLifeConfig.settings.daysPerYear, 40, job.ordinal(), "", "", "", false);
    }
}
