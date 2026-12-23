package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Bodies: food that stays, movement that takes it off, the ball that rolls; athletes who differ, play differently and grow up to where their body lets them. */
public final class PhysiqueGameTest {
    private static int pizzas(net.minecraft.server.level.ServerPlayer p, float walk, int most) {
        for (int n = 1; n <= most; n++) { Physique.ate(p, new ItemStack(Napuli.PIZZA), false); for (int i = 0; i < 60; i++) Physique.effort(p, walk); if (Physique.look(p).rolls()) return n; } return most + 1;
    }
    @GameTest public void foodStaysOnWhoDoesNotMove(GameTestHelper h) {
        var lazy = PhoneServicesGameTest.player(h, "Pigro"); var active = PhoneServicesGameTest.player(h, "Attivo"); lazy.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); active.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); double pace = lazy.getAttributeValue(Attributes.MOVEMENT_SPEED);
        int a = pizzas(lazy, 0, 60), b = pizzas(active, 2.5f, 60); Napuli.LOGGER.info("[CORPO] a ball after {} pizzas on the sofa; running a minute after each of 60: fat {}", a, Physique.fat(active));
        h.assertTrue(a >= 18 && a <= 42, "pizzas before rolling " + a); h.assertTrue(b > 60 && Physique.fat(active) < 34, "who runs stays thin " + Physique.fat(active));
        h.assertTrue(Physique.rolls(lazy) && lazy.getAttributeValue(Attributes.STEP_HEIGHT) > 1 && lazy.getAttributeValue(Attributes.MOVEMENT_SPEED) < pace, "a ball rolls over steps, slowly");
        float first = Physique.gain(10, 0, 0, false, null), last = Physique.gain(10, 100, 0, false, null); h.assertTrue(last > first * 5, "the tenth meal weighs more than the first " + first + " " + last);
        int seconds = 0; while (Physique.look(lazy).rolls() && seconds < 5000) { Physique.effort(lazy, 2.5f); seconds++; } Napuli.LOGGER.info("[CORPO] on his feet after {} seconds of running, {} kg", seconds, Physique.kilos(lazy)); h.assertTrue(seconds > 40 && seconds < 420, "back on his feet " + seconds);
        Physique.set(lazy, 60, 0); float before = Physique.fat(lazy); Physique.exercise(lazy, 170, 0); h.assertTrue(before - Physique.fat(lazy) > 1.5, "the gym takes it off"); for (int i = 0; i < 40; i++) Physique.exercise(lazy, 0, 3); h.assertTrue(Physique.muscle(lazy) > 45 && Physique.muscle(lazy) <= 85, "muscles " + Physique.muscle(lazy)); h.succeed();
    }
    @GameTest public void nobodyIsGoodAtEverything(GameTestHelper h) {
        for (var a : Build.values()) for (var b : Build.values()) if (a != b) h.assertTrue(a.pace > b.pace || a.strength > b.strength || a.jump > b.jump || a.stamina > b.stamina || a.touch > b.touch || a.eats < b.eats, a + " beats something of " + b);
        var p = PhoneServicesGameTest.player(h, "Fisico"); h.assertTrue(Physique.rating(p, "pace", 99) == 99 && Physique.rating(p, "strength", 99) == 99, "who has not chosen has no ceilings");
        Physique.choose(p, Build.STOCKY, ""); h.assertTrue(Physique.rating(p, "pace", 99) == 78 && Physique.rating(p, "strength", 90) > 90 && Physique.rating(p, "pace", 60) < 60, "stocky: strong and slow"); Physique.choose(p, Build.QUICK, ""); h.assertTrue(Physique.build(p) == Build.STOCKY, "not from one day to the next");
        var skills = List.of(80, 80, 80, 80, 80); int thin = Physique.today(p, TeamSport.BASKET, skills).get(4); Physique.set(p, 84, 0); int fat = Physique.today(p, TeamSport.BASKET, skills).get(4); h.assertTrue(fat < thin - 20, "eighty kilos too many show on court " + thin + " " + fat);
        var c = new Squads.Career("b_camaldoli", 1, List.of(50, 50, 50, 50, 50), 0, 0, 0, 0); for (int i = 0; i < 99; i++) c = c.better(4, 1, Physique.cap(p, TeamSport.BASKET, 4)); h.assertTrue(c.skills().get(4) == Build.STOCKY.cap(TeamSport.BASKET, 4), "he stops where his body stops"); h.succeed();
    }
    @GameTest public void athletesGrowAndAge(GameTestHelper h) {
        var builds = new EnumMap<Build, Integer>(Build.class); var tempers = new EnumMap<Temper, Integer>(Temper.class); double worst = 0, sum = 0; int n = 0, grew = 0, young = 0, rose = 0, old = 0, fell = 0;
        for (var s : TeamSport.values()) for (var club : s.clubs()) { double mean = 0; for (int i = 0; i < s.each; i++) { var a = Athletes.of(s, club, i, 40, Map.of()); for (int v : a.skills()) mean += v / 5. / s.each; } double off = mean - Athletes.points(club.strength()); worst = Math.max(worst, Math.abs(off)); sum += off; n++;
            for (int i = 0; i < s.each * 2; i++) {
                var a = Athletes.of(s, club, i, 40, Map.of()); var again = Athletes.of(s, club, i, 40, Map.of()); h.assertTrue(a.name().equals(again.name()) && Arrays.equals(a.skills(), again.skills()), "the same day tells the same story"); builds.merge(a.build(), 1, Integer::sum); tempers.merge(a.temper(), 1, Integer::sum);
                for (int k = 0; k < 5; k++) h.assertTrue(a.skills()[k] <= a.build().cap(s, k) && a.ceiling()[k] <= a.build().cap(s, k), "nobody over the ceiling of his body"); h.assertTrue(a.age() >= 18 && a.age() <= 34, "age " + a.age());
                var later = Athletes.of(s, club, i, 40 + TeamSport.SEASON, Map.of()); if (!later.key().equals(a.key())) { h.assertTrue(later.age() < a.age(), "a boy takes his place"); continue; } if (a.age() <= 21) { young++; if (later.overall(s) > a.overall(s)) rose++; } if (a.age() >= 30) { old++; if (later.overall(s) < a.overall(s)) fell++; }
            } }
        Napuli.LOGGER.info("[CORPO] builds {} tempers {}; clubs off by {} on average, {} at most; young who grow {}/{}, old who go down {}/{}", builds, tempers, Math.round(sum / n * 10) / 10., Math.round(worst * 10) / 10., rose, young, fell, old);
        h.assertTrue(builds.size() == 5 && tempers.size() == 7, "all kinds"); h.assertTrue(Math.abs(sum / n) < 2.5, "clubs keep their strength " + sum / n); h.assertTrue(rose > young * .9 && fell > old * .7, "they grow and they age"); h.assertTrue(Athletes.grown(21, Temper.WORKER.work) > Athletes.grown(21, Temper.LAZY.work) + .15, "who works gets there first");
        var s = TeamSport.BASKET; var club = s.club("b_camaldoli"); var city = h.getLevel(); var a = Athletes.of(city, s, club, 0); int[] did = {6, 1, 0, 0, 1}; for (int i = 0; i < 8; i++) Athletes.learn(city, s, List.of(Athletes.of(city, s, club, 0)), List.of(did)); var b = Athletes.of(city, s, club, 0);
        h.assertTrue(b.skills()[0] > a.skills()[0] && b.skills()[0] - a.skills()[0] > b.skills()[3] - a.skills()[3], "who shoots learns to shoot " + a.skills()[0] + " " + b.skills()[0]); h.succeed();
    }
    /** the same five bodies, only the character changes */
    @GameTest(maxTicks = 400) public void characterShowsOnTheCourt(GameTestHelper h) {
        var s = TeamSport.BASKET; var club = s.club("b_portici"); int[] passes = new int[2], shots = new int[2], steals = new int[2];
        for (int n = 0; n < 8; n++) {
            var hall = Halls.CAMALDOLI; for (int x = hall.x1 >> 4; x <= hall.x2 >> 4; x++) for (int z = hall.z1 >> 4; z <= hall.z2 >> 4; z++) { h.getLevel().setChunkForced(x, z, true); h.getLevel().getChunk(x, z); }
            var g = new BasketMatch(h.getLevel(), hall.place(), 240 * 20); for (var m : g.men) { var a = Athletes.of(s, club, m.slot, 40, Map.of()); m.npc = NapoliResident.spawn(h.getLevel(), NapoliResident.Role.FOOTBALL_PLAYER, net.minecraft.core.BlockPos.containing(hall.middle()), 0); m.npc.setNoAi(true); m.be(a, 0); m.temper = m.side == 0 ? Temper.SELFISH : Temper.GENEROUS; m.at = new net.minecraft.world.phys.Vec3(-BasketMatch.dir(m.side) * (2 + m.slot), 0, (m.slot - 2) * 2.4); }
            g.start(); for (int i = 0; i < 240 * 20 + 400 && g.over == 0; i++) g.tick(); for (var m : g.men) { passes[m.side] += m.passes; shots[m.side] += m.shots; steals[m.side] += m.steals; m.npc.discard(); } g.close();
        }
        Napuli.LOGGER.info("[CORPO] eight matches: selfish {} passes {} shots, generous {} passes {} shots", passes[0], shots[0], passes[1], shots[1]); double a = passes[0] / (double) shots[0], b = passes[1] / (double) shots[1]; h.assertTrue(b > a * 1.25, "the generous pass more for every shot " + a + " " + b); h.succeed();
    }
}
