package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;

/** Whole matches at every game of the hall: turns, rules, money and who wins. */
public final class GameHallGameTest {
    private static GameTable table(GameTestHelper h, GameTable.Kind kind) {
        var t = Napuli.GAME_TABLE.create(h.getLevel(), EntitySpawnReason.EVENT);
        var at = h.absolutePos(new BlockPos(2, 1, 2));
        t.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        t.setYRot(180);
        t.set(kind, "Prova");
        h.getLevel().addFreshEntity(t);
        h.runBeforeTestEnd(t::discard);
        return t;
    }
    private static ServerPlayer player(GameTestHelper h, GameTable t, int cash) {
        var p = PhoneServicesGameTest.player(h, "Giocatore" + names++);
        p.setGameMode(GameType.SURVIVAL);
        p.snapTo(t.getX() + 1.6, t.getY(), t.getZ() + 1.6, 0, 0);
        NapoliStreet.credit(p, cash - NapoliStreet.cash(p));
        return p;
    }
    private static int names;
    private static boolean mine(GameTable t, ServerPlayer p) { return t.state.phase == GameTable.PLAY && t.state.turnOf(p.getUUID()); }

    @GameTest(maxTicks = 9000) public void tenFramesAgainstTheRegular(GameTestHelper h) {
        var t = table(h, GameTable.Kind.BOWLING); var p = player(h, t, 10); var dice = new Random(4);
        h.assertTrue(t.act(p, GameTable.JOIN, new double[] {GameTable.REGULAR, 0}), "The match begins");
        h.assertTrue(NapoliStreet.cash(p) == 4, "Six euro for a game: " + NapoliStreet.cash(p));
        h.onEachTick(() -> {
            if (mine(t, p)) { var s = BowlingPhysics.think(t.state.standing, .6, dice); h.assertTrue(t.act(p, GameTable.SHOOT, new double[] {s.x(), s.angle(), s.power(), s.spin()}), "The ball is thrown"); h.assertTrue(!t.act(p, GameTable.SHOOT, new double[] {0, 0, 1, 0}), "One ball at a time"); }
        });
        h.succeedWhen(() -> {
            var s = t.state;
            h.assertTrue(s.phase == GameTable.OVER, "Still playing");
            for (int i = 0; i < 2; i++) {
                var pins = Arrays.stream(s.pins[i]).boxed().toList();
                h.assertTrue(BowlingPhysics.turn(pins)[0] == 10 && pins.size() >= 11 && pins.size() <= 21, "Ten frames: " + pins);
                h.assertTrue(BowlingPhysics.totals(pins).getLast() == s.score[i] && s.score[i] > 20 && s.score[i] <= 300, "A real score: " + s.score[i]);
            }
            h.assertTrue(s.winner == (s.score[0] == s.score[1] ? -1 : s.score[0] > s.score[1] ? 0 : 1), "The best one wins");
        });
    }

    @GameTest(maxTicks = 14000) public void eightBallKeepsTheRules(GameTestHelper h) {
        var t = table(h, GameTable.Kind.BILIARDO); var p = player(h, t, 10); var dice = new Random(9);
        h.assertTrue(t.act(p, GameTable.JOIN, new double[] {GameTable.REGULAR, 0}), "The match begins");
        int[] turn = {-1};
        h.onEachTick(() -> {
            var s = t.state;
            if (s.phase == GameTable.PLAY) for (int a = 0; a < 16; a++) if (!PoolPhysics.down(s.balls, a)) h.assertTrue(Math.abs(s.balls[a * 2]) <= PoolPhysics.HALF_W + .01 && Math.abs(s.balls[a * 2 + 1]) <= PoolPhysics.HALF_L + .01, "On the cloth: " + a);
            if (s.group[0] != 0) h.assertTrue(s.group[0] + s.group[1] == 3, "One has the solids, the other the stripes");
            if (!mine(t, p) || t.tickCount % 6 != 0) return;
            if (s.breaking) { h.assertTrue(!t.act(p, GameTable.SHOOT, new double[] {0, 1, 0, 0, 0, -.6}), "The break is from behind the line"); t.act(p, GameTable.SHOOT, new double[] {0, 1, 0, 0, .02, .7}); return; }
            var a = PoolPhysics.think(s.balls, s.group[s.turn], .8, dice);
            h.assertTrue(t.act(p, GameTable.SHOOT, new double[] {a.angle(), a.power(), a.side(), a.follow()}), "The shot is taken");
        });
        h.succeedWhen(() -> {
            var s = t.state;
            h.assertTrue(s.phase == GameTable.OVER, "Still playing: phase " + s.phase + " turn " + s.turn + " hand " + s.hand + " shots " + s.thrown + " " + s.note + " " + Arrays.toString(s.balls));
            h.assertTrue(PoolPhysics.down(s.balls, 8) && s.winner >= 0, "It ends with the eight");
        });
    }

    @GameTest(maxTicks = 100) public void theWhiteCanBePlayedFromTheJaws(GameTestHelper h) {
        for (boolean hand : new boolean[] {false, true}) {
            var t = table(h, GameTable.Kind.BILIARDO); var p = player(h, t, 10);
            t.act(p, GameTable.JOIN, new double[] {GameTable.ALONE, 0});
            t.state.breaking = false; t.state.hand = hand;
            t.state.balls[0] = -.552; t.state.balls[1] = .005;
            h.assertTrue(!PoolPhysics.free(t.state.balls, -.552, .005, 0), "In the jaws of the side pocket");
            double[] shot = hand ? new double[] {Math.PI / 2, .3, 0, 0, (float) -.552, (float) .005} : new double[] {Math.PI / 2, .3, 0, 0};
            h.assertTrue(t.act(p, GameTable.SHOOT, shot) && t.state.phase == GameTable.SHOT, "The shot is taken, ball in hand: " + hand);
        }
        h.succeed();
    }

    @GameTest(maxTicks = 100) public void theMachineThrowsAtTheChosenSpeed(GameTestHelper h) {
        var dice = new java.util.Random(4);
        for (int level = 0; level < 3; level++) for (int i = 0; i < 50; i++) {
            var ball = BattingPhysics.pitch(level, dice);
            double measured = (ball.at(0)[2] - ball.at(ball.flight())[2]) / ball.flight() * 3.6;
            h.assertTrue(Math.abs(measured - BattingPhysics.SPEEDS[level]) < .01 && ball.kmh() == BattingPhysics.SPEEDS[level], "Chosen " + BattingPhysics.SPEEDS[level] + ", thrown at " + measured);
        }
        h.succeed();
    }

    @GameTest(maxTicks = 2600) public void tenPitchesInTheCage(GameTestHelper h) {
        var t = table(h, GameTable.Kind.BATTUTA); var p = player(h, t, 10);
        h.assertTrue(!t.act(p, GameTable.JOIN, new double[] {GameTable.REGULAR, 0}), "Nobody to play against here");
        h.assertTrue(t.act(p, GameTable.JOIN, new double[] {GameTable.ALONE, 1}), "The machine starts");
        int[] seen = {0, 0};
        h.onEachTick(() -> {
            var s = t.last();
            if (t.state.phase != GameTable.SHOT || s.what != 2 || s.n == seen[0]) return;
            var ball = new BattingPhysics.Pitch(s.p[0], s.p[1], s.p[2]);
            if (h.getLevel().getGameTime() == s.at) h.assertTrue(!t.act(p, GameTable.SHOOT, new double[] {0, 0, .8}), "Not before the pitch");
            if (h.getLevel().getGameTime() - s.at < (BattingPhysics.WINDUP + ball.flight()) * 20) return;
            seen[0] = s.n;
            h.assertTrue(t.act(p, GameTable.SHOOT, new double[] {0, ball.x(), ball.y() - .015}), "The swing counts");
            if (t.state.note.startsWith("Valida") || t.state.note.startsWith("FUORI") || t.state.note.startsWith("Volata")) seen[1]++;
        });
        h.succeedWhen(() -> { h.assertTrue(t.state.phase == GameTable.OVER, "Still playing"); h.assertTrue(seen[1] >= 7 && t.state.thrown > 40 && t.state.score[0] > 0, "Good swings go far: " + seen[1] + ", " + t.state.thrown); });
    }

    @GameTest(maxTicks = 700) public void twoFriendsAtTheDarts(GameTestHelper h) {
        var t = table(h, GameTable.Kind.FRECCETTE); var a = player(h, t, 5); var b = player(h, t, 5); var poor = player(h, t, 1);
        h.assertTrue(!t.act(poor, GameTable.JOIN, new double[] {GameTable.ALONE, 0}) && NapoliStreet.cash(poor) == 1, "No money, no darts");
        h.assertTrue(t.act(a, GameTable.JOIN, new double[] {GameTable.FRIEND, 0}) && t.state.phase == GameTable.WAIT, "Waiting for a friend");
        h.assertTrue(!t.act(a, GameTable.JOIN, new double[] {GameTable.FRIEND, 0}), "Not against himself");
        h.assertTrue(t.act(b, GameTable.JOIN, new double[] {GameTable.FRIEND, 0}) && t.state.phase == GameTable.PLAY, "Two players");
        h.assertTrue(NapoliStreet.cash(a) == 3 && NapoliStreet.cash(b) == 3, "Each pays his own");
        h.assertTrue(!t.act(b, GameTable.SHOOT, new double[] {0, 0}), "Not his turn");
        int[] thrown = {0};
        h.onEachTick(() -> { if (t.state.phase == GameTable.PLAY && mine(t, a) && thrown[0] < 3 && t.act(a, GameTable.SHOOT, new double[] {0, 0})) thrown[0]++; });
        h.succeedWhen(() -> {
            h.assertTrue(thrown[0] == 3 && mine(t, b), "Three darts, then the other one");
            h.assertTrue(t.state.score[0] >= 301 - 150 && t.state.score[0] <= 301 - 75 && t.state.score[1] == 301, "Three in the middle: " + t.state.score[0]);
            t.act(b, GameTable.LEAVE, new double[0]);
            h.assertTrue(t.state.phase == GameTable.OVER && t.state.winner == 0, "Who leaves has lost");
        });
    }

    @GameTest(maxTicks = 1700) public void aMinuteOfBaskets(GameTestHelper h) {
        var t = table(h, GameTable.Kind.CANESTRO); var p = player(h, t, 5);
        h.assertTrue(t.act(p, GameTable.JOIN, new double[] {GameTable.ALONE, 0}), "A coin in the machine");
        h.assertTrue(!t.act(p, GameTable.SHOOT, new double[] {.5, 0}), "Not before the start");
        int[] balls = {0};
        h.onEachTick(() -> { if (t.state.phase == GameTable.PLAY && t.act(p, GameTable.SHOOT, new double[] {.5, 0})) balls[0]++; });
        h.succeedWhen(() -> { h.assertTrue(t.state.phase == GameTable.OVER, "Still playing"); h.assertTrue(balls[0] > 100 && t.state.score[0] >= 200, "Perfect throws go in: " + balls[0] + ", " + t.state.score[0]); });
    }

    @GameTest(maxTicks = 9000) public void firstToSixAtTableFootball(GameTestHelper h) {
        var t = table(h, GameTable.Kind.BILIARDINO); var p = player(h, t, 5); var dice = new Random(3);
        h.assertTrue(t.act(p, GameTable.JOIN, new double[] {GameTable.REGULAR, 0}), "The ball is in");
        h.onEachTick(() -> { if (t.state.phase == GameTable.PLAY && t.football != null) { var ball = FoosballPhysics.unpack(t.live()); t.act(p, GameTable.AIM, new double[] {Math.clamp(ball[0] * 4 + dice.nextGaussian() * .2, -1, 1), dice.nextInt(9) == 0 ? 1 : 0}); } });
        h.succeedWhen(() -> { h.assertTrue(t.state.phase == GameTable.OVER, "Still playing"); h.assertTrue(t.state.score[t.state.winner] == FoosballPhysics.GOALS && t.state.score[1 - t.state.winner] < FoosballPhysics.GOALS, "Six goals"); });
    }
}
