package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** Ring and mat: the combinations, the parry, the count on the floor, the throws; and residents that bring a match to its end. */
public final class DuelGameTest {
    private static <T extends Duel> T fill(GameTestHelper h, T d, float a, float b) {
        for (int i = 0; i < 2; i++) {
            var npc = NapoliResident.create(d.city, NapoliResident.Role.PASSERBY, BlockPos.containing(d.centre), 0);
            npc.setNoAi(true); npc.setPos(d.centre); d.city.addFreshEntity(npc); d.f[i].npc = npc; d.f[i].skill = i == 0 ? a : b; d.place(i, d.corner(i));
        }
        return d;
    }
    private static Vec3 centre(GameTestHelper h) {
        var c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 40, 0)));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) h.getLevel().getChunk((BlockPos.containing(c).getX() >> 4) + x, (BlockPos.containing(c).getZ() >> 4) + z);
        return c;
    }
    private static Bout bout(GameTestHelper h, Duel.Art art, float a, float b) { return fill(h, new Bout(h.getLevel(), centre(h), 2.95, art), a, b); }
    private static void end(Duel d) { for (var s : d.f) if (s.npc != null) s.npc.discard(); }
    /** both stand still at arm's length */
    private static void close(Duel d, double gap) { for (int i = 0; i < 2; i++) { d.f[i].idle = true; var at = d.centre.add(i == 0 ? -gap / 2 : gap / 2, 0, 0); d.place(i, at); } }
    private static Bout ready(GameTestHelper h, Duel.Art art) { var d = bout(h, art, 1, 1); d.pause = 1; d.tick(); close(d, 1.2); d.tick(); return d; }

    @GameTest public void fourBlowsInTimeAreACombination(GameTestHelper h) {
        for (var art : new Duel.Art[] {Duel.Art.BOXE, Duel.Art.KICKBOXING}) {
            var d = ready(h, art); int[] plan = {Duel.LIGHT, Duel.LIGHT, Duel.LIGHT, Duel.HEAVY};
            for (int t = 0, k = 0; t < 90; t++) { if (k < 4 && d.f[0].busy <= 4 && t % 4 == 0 && d.f[0].buffer < 0) d.act(0, plan[k++], 0); d.tick(); }
            h.assertTrue(d.longest == 4 && d.landed == 4, art + ": combination " + d.longest + ", landed " + d.landed);
            h.assertTrue(d.f[1].hp < 88 && d.f[1].hp > 70, art + ": what it takes " + d.f[1].hp);
            end(d);
        }
        h.succeed();
    }
    @GameTest public void slowBlowsAreNotACombination(GameTestHelper h) {
        var d = ready(h, Duel.Art.BOXE);
        for (int t = 0; t < 200; t++) { if (t % 45 == 0) d.act(0, Duel.LIGHT, 0); d.tick(); }
        h.assertTrue(d.longest == 1 && d.landed == 5, "One by one " + d.longest + " " + d.landed);
        end(d); h.succeed();
    }
    @GameTest public void guardParryAndDodge(GameTestHelper h) {
        var d = ready(h, Duel.Art.BOXE);
        // between two residents every blow takes six tenths
        // up for a while: the blow is softened
        d.act(1, Duel.GUARD, 0); for (int t = 0; t < 12; t++) d.tick();
        d.act(0, Duel.HEAVY, 0); for (int t = 0; t < 12; t++) d.tick();
        h.assertTrue(d.blocked == 1 && d.f[1].hp > 97, "Blocked " + d.blocked + " " + d.f[1].hp);
        // raised as it arrives: turned away, and the other is open
        d.act(1, Duel.OPEN, 0); for (int t = 0; t < 30; t++) d.tick();
        d.act(0, Duel.HEAVY, 0); d.tick(); d.act(1, Duel.GUARD, 0); for (int t = 0; t < 4; t++) d.tick();
        h.assertTrue(d.parried == 1 && d.f[0].stun > 10, "Parried " + d.parried + " " + d.f[0].stun);
        d.act(1, Duel.HEAVY, 0); for (int t = 0; t < 7; t++) d.tick();
        h.assertTrue(d.f[0].hp < 95, "The answer hurts more " + d.f[0].hp);
        for (int t = 0; t < 40; t++) d.tick();
        close(d, 1.2); double hp = d.f[1].hp;
        d.act(0, Duel.HEAVY, 0); d.tick(); d.act(1, Duel.DODGE, Duel.LEFT); for (int t = 0; t < 8; t++) d.tick();
        h.assertTrue(d.f[1].hp == hp && (d.dodged == 1 || d.gap() > 1.6), "Dodged " + d.dodged);
        end(d); h.succeed();
    }
    @GameTest public void aLongGuardBreaks(GameTestHelper h) {
        var d = ready(h, Duel.Art.KICKBOXING); boolean broken = false;
        d.act(1, Duel.GUARD, 0); for (int t = 0; t < 10; t++) d.tick();
        for (int t = 0; t < 260 && !broken; t++) { d.f[0].stamina = 100; if (t % 22 == 0) { close(d, 1.3); d.act(0, Duel.HEAVY, 0); } d.tick(); broken = d.f[1].stun > 18; }
        h.assertTrue(broken, "Nobody guards for ever " + d.f[1].stamina);
        end(d); h.succeed();
    }
    @GameTest public void whoGoesDownCanStandUp(GameTestHelper h) {
        var d = ready(h, Duel.Art.BOXE);
        d.f[1].hp = 3; d.f[1].npc.discard(); var p = PhoneServicesGameTest.player(h, "Pugile"); d.f[1].npc = null; d.f[1].player = p; p.setPos(d.centre.add(.6, 0, 0));
        d.act(0, Duel.HEAVY, 0); for (int t = 0; t < 8; t++) d.tick();
        h.assertTrue(d.down == 1, "On the floor");
        for (int t = 0; t < 70; t++) { if (t % 3 == 0) d.act(1, Duel.LIGHT, 0); d.tick(); }
        h.assertTrue(d.down < 0 && d.over == 0 && d.f[1].hp >= 30, "Up again " + d.f[1].hp + " " + d.down);
        d.f[1].hp = 1; p.setPos(d.f[0].at.add(1.1, 0, 0)); d.f[1].safe = 0;
        for (int t = 0; t < 40 && d.down < 0; t++) { p.setPos(d.f[0].at.add(1.1, 0, 0)); if (t % 14 == 0) d.act(0, Duel.HEAVY, 0); d.tick(); }
        h.assertTrue(d.down == 1, "Down twice");
        for (int t = 0; t < 230; t++) d.tick();
        h.assertTrue(d.over > 0 && d.f[0].said.contains("KO"), "Counted out: " + d.f[0].said);
        Duel.pace(p, 1); p.discard(); end(d); h.succeed();
    }
    @GameTest public void boutsBetweenResidentsEndAndTheBetterOneWins(GameTestHelper h) {
        int better = 0, n = 0;
        for (var art : new Duel.Art[] {Duel.Art.BOXE, Duel.Art.KICKBOXING}) for (int k = 0; k < 8; k++) {
            boolean even = k < 3; var d = bout(h, art, even ? .5f : .95f, even ? .5f : .2f); int t = 0; boolean[] won = {false};
            d.finished = (s, w) -> { if (s == d.f[0]) won[0] = w; };
            while (d.over == 0 && t++ < 6000) d.tick();
            Napuli.LOGGER.info("[SPORT] {} {}: {} s, round {}, thrown {}, landed {}, blocked {}, parried {}, dodged {}, longest {}, downs {}-{}, won {}", art, even ? "even" : "good-new", t / 20, d.round, d.thrown, d.landed, d.blocked, d.parried, d.dodged, d.longest, d.f[0].downs, d.f[1].downs, won[0]);
            h.assertTrue(d.over > 0, "It ends"); if (!even) { n++; if (won[0]) better++; }
            for (var s : d.f) h.assertTrue(Math.abs(s.at.x - d.centre.x) <= 3 && Math.abs(s.at.z - d.centre.z) <= 3, "Inside the ropes");
            end(d);
        }
        h.assertTrue(better >= n * .7, "The better one wins " + better + "/" + n);
        h.succeed();
    }

    private static JudoMatch hold(GameTestHelper h) {
        var d = fill(h, new JudoMatch(h.getLevel(), centre(h), 3.4), 1, 1); d.pause = 1; d.tick(); close(d, 1);
        d.act(0, Duel.LIGHT, 0); for (int t = 0; t < 8; t++) d.tick();
        h.assertTrue(d.grip == 0, "He has hold of him"); return d;
    }
    @GameTest public void pullOnTheBeatThenThrow(GameTestHelper h) {
        for (int dir : new int[] {Duel.AHEAD, Duel.BACK, Duel.LEFT}) {
            var d = hold(h); int pulls = 0;
            for (int t = 0; t < 400 && d.f[1].balance > 15; t++) { d.tick(); if (d.f[0].busy == 0 && Math.abs(d.marker() - .5) < .08) { d.act(0, Duel.LIGHT, 0); pulls++; } }
            for (int t = 0; t < 10; t++) d.tick();
            h.assertTrue(pulls >= 3 && pulls < 9, "Some work first: " + pulls);
            d.act(0, Duel.HEAVY, dir); h.assertTrue(d.throwing == 0, "He flies: " + d.f[0].said);
            for (int t = 0; t < 100; t++) d.tick();
            h.assertTrue(d.over > 0 && d.f[0].points == 2 && d.last.equals(JudoMatch.Throw.of(dir).title), "Ippon " + d.last + " " + d.f[0].points);
            end(d);
        }
        h.succeed();
    }
    @GameTest public void whoPullsAtRandomThrowsNobody(GameTestHelper h) {
        var d = hold(h);
        d.act(0, Duel.HEAVY, Duel.AHEAD); d.tick(); h.assertTrue(d.throwing < 0, "Still on his feet");
        for (int t = 0; t < 300; t++) { d.tick(); if (d.f[0].busy == 0 && Math.abs(d.marker() - .5) > .3) d.act(0, Duel.LIGHT, 0); }
        h.assertTrue(d.f[1].balance > 90 && d.f[0].balance < 40, "He loses his own balance " + d.f[0].balance + " " + d.f[1].balance);
        d.f[1].busy = 0; d.act(1, Duel.GUARD, 0); d.f[0].busy = 0; d.act(0, Duel.HEAVY, Duel.AHEAD);
        h.assertTrue(d.throwing == 1, "And is thrown himself");
        end(d); h.succeed();
    }
    @GameTest public void judoMatchesEndAndTheBetterOneWins(GameTestHelper h) {
        int better = 0;
        for (int k = 0; k < 10; k++) {
            boolean even = k < 3; var d = fill(h, new JudoMatch(h.getLevel(), centre(h), 3.4), even ? .5f : .95f, even ? .5f : .2f); int t = 0; boolean[] won = {false};
            d.finished = (s, w) -> { if (s == d.f[0]) won[0] = w; };
            while (d.over == 0 && t++ < 9000) d.tick();
            Napuli.LOGGER.info("[SPORT] JUDO {}: {} s, throws {}, ippon {}, countered {}, {}-{}, won {}", even ? "even" : "good-new", t / 20, d.throwsMade, d.ippons, d.counters, d.f[0].points, d.f[1].points, won[0]);
            h.assertTrue(d.over > 0, "It ends"); if (!even && won[0]) better++;
            end(d);
        }
        h.assertTrue(better >= 5, "The better one wins " + better + "/7"); h.succeed();
    }
    @GameTest public void beltsComeWithTheVictories(GameTestHelper h) {
        h.assertTrue(Dojo.belt(0) == 0 && Dojo.belt(1) == 1 && Dojo.belt(6) == 3 && Dojo.belt(99) == 6 && Dojo.skill(0) < Dojo.skill(8), "Belts");
        for (var m : new java.util.Map[] {Bout.BOXING, Bout.KICKING}) for (var k : m.keySet()) for (int i = 1; i < ((String) k).length(); i++) h.assertTrue(m.containsKey(((String) k).substring(0, i)), "Every combination can be reached: " + k);
        h.succeed();
    }
}
