package dev.napuli;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

/** Petrol, keys of the car, speed cameras, fish of the Gulf, Lotto and scratch cards. */
public final class DailyLifeGameTest {
    private static int names;
    private static ServerPlayer player(GameTestHelper h, int cash) {
        var p = PhoneServicesGameTest.player(h, "Cittadino" + names++);
        p.setGameMode(GameType.SURVIVAL);
        var at = h.absolutePos(new BlockPos(1, 1, 1));
        p.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        NapoliStreet.credit(p, cash - NapoliStreet.cash(p));
        return p;
    }
    private static Motorino bike(GameTestHelper h, ServerPlayer p) {
        var m = Napuli.MOTORINO.create(h.getLevel(), EntitySpawnReason.EVENT);
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        m.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        m.setAttached(ScooterGarage.OWNER, p.getUUID());
        h.getLevel().addFreshEntity(m); ScooterGarage.placed(p, m);
        h.runBeforeTestEnd(m::discard);
        return m;
    }
    private static CityVehicle car(GameTestHelper h, ServerPlayer p) {
        var c = Napuli.CITY_VEHICLE.create(h.getLevel(), EntitySpawnReason.EVENT);
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        c.configurePersonal(p.getUUID());
        c.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        h.getLevel().addFreshEntity(c);
        h.runBeforeTestEnd(() -> { MyVehicles.forget(h.getLevel(), c.getUUID()); c.discard(); });
        return c;
    }

    @GameTest public void aTankLastsNineKilometresAndACanFillsIt(GameTestHelper h) {
        var p = player(h, 100); var m = bike(h, p);
        h.assertTrue(Fuel.uses(m), "An owned scooter burns petrol");
        h.assertTrue(Math.abs(Fuel.after(m, 1, 4500) - .5f) < .001f && Fuel.after(m, .1f, 5000) == 0, "Half a tank in four kilometres and a half");
        m.mechanics().fuel(0);
        var can = new ItemStack(Fuel.CAN_ITEM, 2);
        h.assertTrue(Fuel.pour(p, m, can) && can.getCount() == 1 && Math.abs(m.mechanics().fuel() - 5 / 6f) < .01f, "Five litres of six: " + m.mechanics().fuel());
        m.mechanics().fuel(1);
        h.assertTrue(Fuel.pour(p, m, can) && can.getCount() == 1, "A full tank keeps the can");
        Fuel.keep(h.getLevel(), m.getUUID(), .37f);
        h.assertTrue(Fuel.take(h.getLevel(), m.getUUID()) == .37f && Fuel.take(h.getLevel(), m.getUUID()) == -1, "The tank waits in the pocket, once");
        h.succeed();
    }
    @GameTest public void litresAndEuroAgree(GameTestHelper h) {
        h.assertTrue(PetrolStations.cost(10, 1729) == 18 && PetrolStations.cost(0, 1729) == 0 && PetrolStations.cost(1, 1000) == 1, "Rounded up to the euro");
        var all = PetrolStations.all();
        h.assertTrue(all.size() == 156, "All the stations of the map: " + all.size());
        for (var s : all) h.assertTrue(s.milli() > 1600 && s.milli() < 1900 && RealMap.get().inside(s.at().getX(), s.at().getZ()), "A station in the city: " + s);
        h.succeed();
    }
    @GameTest(maxTicks = 120) public void theKeyFindsTheVehicle(GameTestHelper h) {
        var p = player(h, 0); var c = car(h, p); var other = player(h, 0);
        h.runAfterDelay(60, () -> {
            var mine = MyVehicles.of(p);
            h.assertTrue(mine.size() == 1 && mine.getFirst().id().equals(c.getUUID()) && mine.getFirst().loaded() == c, "The register knows the car: " + mine);
            h.assertTrue(MyVehicles.of(other).isEmpty(), "Nobody else sees it");
            h.assertTrue(MyVehicles.key(p) == 1, "The key answers");
            h.runAfterDelay(3, () -> {
                h.assertTrue(h.getLevel().getGameTime() - VehicleMechanics.of(c).lastHornTick() < 40, "And the car beeps");
                MyVehicles.forget(h.getLevel(), c.getUUID());
                h.assertTrue(!MyVehicles.cars(h.getLevel()).containsKey(c.getUUID().toString()), "Packed away it is forgotten");
                h.succeed();
            });
        });
    }
    @GameTest public void finesFollowTheSpeed(GameTestHelper h) {
        int noon = 6000, night = 18000;
        int[][] cases = {{50, 0}, {55, 0}, {56, 42}, {65, 42}, {66, 120}, {95, 120}, {96, 300}};
        for (var c : cases) h.assertTrue(SpeedCameras.amount(c[0], noon) == c[1], c[0] + " km/h: " + SpeedCameras.amount(c[0], noon));
        h.assertTrue(SpeedCameras.amount(70, night) == 160 && SpeedCameras.amount(52, night) == 0, "A third more at night");
        var p = player(h, 1000);
        h.assertTrue(SpeedCameras.fine(p, "Via Prova", 54) == null, "Within the tolerance");
        var f = SpeedCameras.fine(p, "Via Prova", 100);
        h.assertTrue(f != null && f.due(f.day()) == Math.round(f.amount() * .7f) && f.due(f.day() + 6) == f.amount() && f.due(f.day() + 10) == f.amount() * 2, "Discount, full, double");
        SpeedCameras.pay(p, f.id());
        h.assertTrue(NapoliStreet.cash(p) == 1000 - f.due(f.day()) && p.getAttachedOrElse(SpeedCameras.FINES, List.of()).isEmpty(), "Paid once");
        SpeedCameras.pay(p, f.id());
        h.assertTrue(NapoliStreet.cash(p) == 1000 - f.due(f.day()), "Never twice");
        h.assertTrue(SpeedCameras.all().size() == 8, "Eight cameras");
        h.succeed();
    }
    @GameTest public void theGulfGivesFishOfTheRightSize(GameTestHelper h) {
        var dice = RandomSource.create(5); var seen = EnumSet.noneOf(GulfFishing.Fish.class);
        for (int i = 0; i < 3000; i++) {
            var f = GulfFishing.pick(dice, i % 24, i % 5 == 0); seen.add(f);
            int g = GulfFishing.grams(f, dice);
            h.assertTrue(g >= f.light && g <= f.heavy && f.centimetres(g) <= f.length, f + " " + g);
        }
        h.assertTrue(seen.size() == 8, "All eight kinds: " + seen);
        var p = player(h, 0); var orata = GulfFishing.Fish.ORATA;
        h.assertTrue(GulfFishing.land(p, orata, orata.light / 3).isEmpty(), "A small one goes back into the sea");
        var big = GulfFishing.land(p, orata, 2000);
        h.assertTrue(GulfFishing.of(big) == orata && GulfFishing.grams(big) == 2000, "Two kilos of gilthead");
        h.assertTrue(GulfFishing.sell(p, big) == 36 && NapoliStreet.cash(p) == 36 && big.isEmpty(), "Eighteen euro a kilo: " + NapoliStreet.cash(p));
        h.succeed();
    }
    @GameTest public void theLottoPaysLikeTheRealOne(GameTestHelper h) {
        h.assertTrue(Math.abs(Lotto.prize(1, 1, 2, 2, 5) - 250) < 1e-6 && Math.abs(Lotto.prize(1, 1, 3, 2, 5) - 83.3333) < .001 && Math.abs(Lotto.prize(2, 2, 3, 3, 5) - 9000) < 1e-6
                && Math.abs(Lotto.prize(0, 1, 1, 1, 5) - 11.23) < 1e-6 && Math.abs(Lotto.prize(1, 1, 2, 2, Lotto.ALL) - 25) < 1e-6 && Lotto.prize(2, 1, 5, 2, 5) == 0, "Prizes of the table");
        var d = Lotto.draw(3, RandomSource.create(8));
        for (int w = 0; w < 10; w++) h.assertTrue(d.wheel(w).size() == 5 && new HashSet<>(d.wheel(w)).size() == 5 && d.wheel(w).stream().allMatch(n -> n >= 1 && n <= 90), "Five different numbers");
        var p = player(h, 20); var naples = d.wheel(Lotto.NAPLES);
        for (var bad : List.of(List.of(1), List.of(1, 1), List.of(0, 4), List.of(4, 91))) h.assertTrue(!Lotto.play(p, Lotto.NAPLES, 1, 1, bad), "Refused " + bad);
        h.assertTrue(!Lotto.play(p, 11, 1, 1, List.of(1, 2)) && !Lotto.play(p, 5, 1, -5, List.of(1, 2)) && !Lotto.play(p, 5, 1, 30, List.of(1, 2)) && NapoliStreet.cash(p) == 20, "Nothing is taken for a wrong slip");
        h.assertTrue(Lotto.play(p, Lotto.NAPLES, 1, 2, naples.subList(0, 2)) && NapoliStreet.cash(p) == 18, "Two euro on an ambo");
        var t = Lotto.tickets(h.getLevel(), p.getUUID()).getFirst();
        h.assertTrue(Lotto.settle(t, d) == 500, "An ambo pays 250 times: " + Lotto.settle(t, d));
        h.assertTrue(Lotto.cash(p) == 0, "Nothing before the draw");
        Lotto.pay(h.getLevel(), new Lotto.Draw(t.day(), d.numbers()));
        h.assertTrue(Lotto.cash(p) == 500 && NapoliStreet.cash(p) == 518 && Lotto.cash(p) == 0, "Cashed once");
        h.succeed();
    }
    @GameTest public void scratchCardsShowWhatTheyPay(GameTestHelper h) {
        var dice = RandomSource.create(12); long paid = 0, spent = 0; int won = 0, n = 0;
        for (var s : ScratchCard.Series.values()) for (int i = 0; i < 4000; i++) {
            var v = ScratchCard.view(ScratchCard.print(s, dice));
            int sum = 0; for (int k = 0; k < s.cells; k++) if (v.winning().contains(v.cells().get(k * 2))) sum += v.cells().get(k * 2 + 1);
            h.assertTrue(sum == v.won() && v.winning().size() == s.winning && v.cells().size() == s.cells * 2, "The numbers tell the prize");
            spent += s.price; paid += v.won(); n++; if (v.won() > 0) won++;
        }
        h.assertTrue(paid > spent * .5 && paid < spent * .95 && won > n * .22 && won < n * .32, "The house wins, one card in four pays: " + paid + "/" + spent + ", " + won + "/" + n);
        var p = player(h, 0);
        ItemStack card; do card = ScratchCard.print(ScratchCard.Series.VESUVIO, dice); while (ScratchCard.view(card).won() == 0);
        int prize = ScratchCard.view(card).won();
        p.setItemInHand(InteractionHand.MAIN_HAND, card);
        h.assertTrue(ScratchCard.collect(p) == prize && NapoliStreet.cash(p) == prize && ScratchCard.collect(p) == -1 && NapoliStreet.cash(p) == prize, "Paid once");
        h.succeed();
    }
    @GameTest public void smorfiaKnowsNinetyNumbers(GameTestHelper h) {
        for (int i = 0; i < 40; i++) h.assertTrue(ShopKeepers.look(i) % 2 == (i + 1) % 2 && ShopKeepers.look(i) < 1000, "A look for the name");
        h.assertTrue(Smorfia.size() == 90, "Ninety: " + Smorfia.size());
        for (int i = 1; i <= 90; i++) h.assertTrue(!Smorfia.name(i).isBlank() && !Smorfia.meaning(i).isBlank(), "Number " + i);
        h.assertTrue(Smorfia.find("gatto").contains(3) && Smorfia.find("paura").contains(90) && Smorfia.find("").isEmpty(), "Dreams become numbers");
        h.succeed();
    }
    @GameTest public void everythingHasAPictureAndAName(GameTestHelper h) {
        for (var id : List.of("tanica", "gratta_cornetto", "gratta_vesuvio", "gratta_tesoro", "alici", "cefalo", "triglia", "sarago", "orata", "spigola", "polpo", "seppia"))
            for (var path : List.of("items/" + id + ".json", "models/item/" + id + ".json", "textures/item/" + id + ".png")) h.assertTrue(DailyLifeGameTest.class.getResource("/assets/napuli/" + path) != null, path);
        for (var id : List.of("distributore_0", "distributore_1", "distributore_2", "totem_benzina_0", "totem_benzina_1", "totem_benzina_2", "autovelox", "autovelox_cartello"))
            for (var path : List.of("items/" + id + ".json", "meshes/" + id + ".json", "textures/entity/mezzi/" + id + ".png")) h.assertTrue(DailyLifeGameTest.class.getResource("/assets/napuli/" + path) != null, path);
        for (var l : List.of("it_it", "en_us", "nap_it")) try (var in = new InputStreamReader(DailyLifeGameTest.class.getResourceAsStream("/assets/napuli/lang/" + l + ".json"), StandardCharsets.UTF_8)) {
            var o = JsonParser.parseReader(in).getAsJsonObject();
            for (var item : DailyLife.ITEMS) h.assertTrue(o.has(item.getDescriptionId()), l + " " + item.getDescriptionId());
            for (var k : List.of("mezzi", "vicino", "multe", "lotto", "pesca")) h.assertTrue(o.has("napuli.ui.phone.city." + k) && o.has("napuli.ui.phone.city." + k + ".note"), l + " " + k);
        } catch (IOException e) { throw new UncheckedIOException(e); }
        h.succeed();
    }
}
