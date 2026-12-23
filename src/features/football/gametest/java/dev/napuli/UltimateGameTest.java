package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class UltimateGameTest {
    @GameTest public void chemistryRewardsPeopleWhoKnowEachOther(GameTestHelper h) {
        var club = UltimateTeam.Club.starter();
        h.assertTrue(UltimateChemistry.total(club.squad()) == UltimateChemistry.FULL, "eleven of the same club know each other");
        var mixed = new ArrayList<UltimatePromotions.Edition>(); var teams = FootballDivisions.Division.values();
        for (int slot = 0; slot < FootballLineup.SIZE; slot++) { var clubs = teams[slot % 4].clubs; mixed.add(UltimatePromotions.squad(clubs.get(slot * 3 % clubs.size()).id()).get(slot)); }
        h.assertTrue(UltimateChemistry.total(mixed) < 20, "strangers do not: " + UltimateChemistry.total(mixed));
        var together = UltimateChemistry.together(club.squad());
        h.assertTrue(together.get(4).card().overall() == club.squad().get(4).card().overall() + 3, "three points are worth three OVR");
        h.succeed();
    }
    @GameTest public void theBestLineupIsNeverWorse(GameTestHelper h) {
        var club = UltimateTeam.Club.starter(); var random = new Random(5);
        for (int i = 0; i < 25; i++) club = club.buy(0, UltimateTeam.Pack.BASE.draw(List.of(), club.collection().keySet(), random));
        long t = System.nanoTime(); var ids = UltimateChemistry.best(club.collection().values().stream().map(UltimateTeam.Owned::edition).toList()); long ms = (System.nanoTime() - t) / 1000000;
        var next = club.field(ids);
        int before = UltimateMatch.overall(UltimateChemistry.together(club.squad())), after = UltimateMatch.overall(UltimateChemistry.together(next.squad()));
        h.assertTrue(after >= before, before + " -> " + after); h.assertTrue(next.squad().stream().map(UltimatePromotions.Edition::player).distinct().count() == 11, "eleven different people");
        Napuli.LOGGER.info("[UT] best lineup {} -> {} in {} ms", before, after, ms);
        h.succeed();
    }
    @GameTest public void packsKeepTheirWord(GameTestHelper h) {
        var random = new Random(9); int gold = 0, silver = 0, all = 0;
        for (int i = 0; i < 2000; i++) for (var e : UltimateTeam.Pack.BASE.draw(List.of(), random)) { all++; if (e.card().rarity() == FootballCards.Rarity.GOLD) gold++; else if (e.card().rarity() == FootballCards.Rarity.SILVER) silver++; }
        h.assertTrue(Math.abs(gold * 100. / all - 8) < 1.5 && Math.abs(silver * 100. / all - 32) < 2.5, gold + " " + silver + " of " + all);
        h.assertTrue(UltimateTeam.Pack.GOLD.draw(List.of(), random).stream().allMatch(e -> e.card().overall() >= 75), "a gold pack is gold");
        var promo = UltimatePromotions.release(0).cards(); var owned = new HashSet<String>();
        for (int i = 0; i < promo.size(); i++) { var c = UltimateTeam.Pack.PROMO.draw(promo, owned, random).getFirst(); h.assertTrue(owned.add(c.id()), "a special card came twice"); }
        h.succeed();
    }
    @GameTest public void copiesAreWorthSomething(GameTestHelper h) {
        var bronze = UltimatePromotions.base().stream().filter(e -> e.card().rarity() == FootballCards.Rarity.BRONZE && !e.card().clubId().equals("partenope")).toList();
        var club = UltimateTeam.Club.starter().buy(0, List.of(bronze.get(0), bronze.get(0), bronze.get(0), bronze.get(1), bronze.get(1)));
        int credits = club.credits();
        h.assertTrue(club.duplicates() == 3 && club.duplicateValue() == 9, "three copies, nine credits");
        var sold = club.sellDuplicates();
        h.assertTrue(sold.credits() == credits + 9 && sold.duplicates() == 0 && sold.collection().size() == club.collection().size(), "one of each stays");
        var swap = club.swap(FootballCards.Rarity.BRONZE);
        h.assertTrue(swap.size() == 5, "five to give: " + swap.size());
        var prize = UltimatePromotions.base().stream().filter(e -> e.card().rarity() == FootballCards.Rarity.SILVER).findFirst().orElseThrow();
        var after = club.give(swap, List.of(prize));
        h.assertTrue(after.collection().containsKey(prize.id()) && !after.collection().containsKey(bronze.get(0).id()) && after.squad().size() == 11, "given and received");
        h.succeed();
    }
    @GameTest public void divisionsGoUpAndDown(GameTestHelper h) {
        var g = UltimateDivision.Progress.START; UltimateDivision.Step s = null;
        for (int i = 0; i < 8; i++) { s = UltimateDivision.play(g, i < 5 ? 1 : -1); g = s.progress(); }
        h.assertTrue(g.division() == 9 && g.season() == 2 && g.played() == 0 && s.credits() > 0, "five wins are enough to go up: " + s);
        for (int i = 0; i < 8; i++) g = UltimateDivision.play(g, -1).progress();
        h.assertTrue(g.division() == 10 && g.best() == 9, "and eight defeats to go down");
        g = g.on(4).count("GIOCA", 2).claim(UltimateDivision.Goal.GIOCA).claim(UltimateDivision.Goal.DIECI);
        h.assertTrue(!g.on(5).claimed().contains("GIOCA") && g.on(5).claimed().contains("DIECI"), "daily goals start again, the others do not");
        // fair rivals: about half of the matches of a side of that level
        var random = new Random(3); int won = 0, n = 0;
        var club = UltimateTeam.Club.starter();
        for (var rival : FootballDivisions.Division.D.clubs) for (int i = 0; i < 6; i++) { var m = UltimateMatch.simulate(UltimateChemistry.together(club.squad()), UltimateChemistry.together(UltimatePromotions.squad(rival.id())), random); n++; if (m.home() > m.away()) won++; }
        Napuli.LOGGER.info("[UT] starter wins {}% in the Serie D", won * 100 / n);
        h.assertTrue(won * 100 / n > 22 && won * 100 / n < 62, "the first division is playable: " + won * 100 / n);
        h.succeed();
    }
}
