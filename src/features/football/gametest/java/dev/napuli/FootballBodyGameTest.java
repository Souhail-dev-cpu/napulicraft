package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Keepers that dive, slides, headers, crosses and the ball that goes out: measured on many repetitions, not on one. */
public final class FootballBodyGameTest {
    @GameTest public void aKeeperStopsManyShotsButNotAllOfThem(GameTestHelper h) {
        var game = new FootballPractice.Game(h.getLevel());
        try {
            var v = game.venue;
            int goals = 0, saves = 0, shots = 0, wide = 0, dives = 0;
            for (int n = 0; n < 160; n++) {
                for (int i = 0; i < game.team.length; i++) game.body.free(i);
                for (int i = 1; i < game.team.length; i++) if (i != 11) game.team[i].setPos(v.midX(), v.y(), v.minZ() + 2 + i);
                game.setOwner(4);
                double from = 11 + n % 8, z = v.midZ() + .5 + (n % 5 - 2) * 2.2;
                game.team[4].setPos(v.maxX() + 1 - from, v.y(), z);
                game.team[11].setPos(v.maxX() - 1.5, v.y(), v.midZ() + .5 + Math.clamp((z - v.midZ()) * .2, -1, 1));
                int before = game.home, kept = game.body.saves, dived = game.body.dives;
                game.held = 13;
                for (int t = 0; t < 45 && game.home == before && game.body.saves == kept; t++) { if (t < 6) game.motion[4] = Vec3.ZERO; game.step(); }
                shots++;
                dives += game.body.dives - dived;
                if (game.home > before) goals++; else if (game.body.saves > kept) saves++; else wide++;
            }
            Napuli.LOGGER.info("[SPORT] keeper: {} shots, {} goals, {} saves, {} wide or caught standing, {} dives", shots, goals, saves, wide, dives);
            h.assertTrue(goals > shots * .15 && goals < shots * .7, "Goals are neither impossible nor automatic: " + goals + "/" + shots);
            h.assertTrue(saves > shots * .15, "The keeper saves: " + saves + "/" + shots);
        } finally { game.removeActors(); }
        h.succeed();
    }

    @GameTest public void aWholeMatchHasSlidesHeadersCrossesAndRestarts(GameTestHelper h) {
        int passes = 0, shots = 0, headers = 0, crosses = 0, slides = 0, out = 0, goals = 0, saves = 0;
        for (int match = 0; match < 8; match++) {
        var game = new FootballPractice.Game(h.getLevel());
        try {
            int still = 0, longest = 0, waits = 0;
            Vec3 last = game.ball;
            for (int t = 0; t < 2900; t++) {
                game.ticks++;
                boolean waited = game.body.waiting();
                game.step();
                if (game.body.waiting() && !waited) waits++;
                still = game.ball.distanceToSqr(last) < 1e-6 ? still + 1 : 0;
                longest = Math.max(longest, still);
                last = game.ball;
                h.assertTrue(Double.isFinite(game.ball.x) && Double.isFinite(game.ball.y) && game.ball.y < game.venue.y() + 30, "The ball stays on the pitch");
            }
            var b = game.body;
            Napuli.LOGGER.info("[SPORT] match: {}-{}, passes {}, shots {}, saves {}, headers {}, crosses {}, slides {}, restarts {}, steals {}, longest stop {}", game.home, game.away, game.passes, game.shots, b.saves, b.headers, b.crosses, b.slides, waits, game.interceptions, longest);
            passes += game.passes; shots += game.shots; headers += b.headers; crosses += b.crosses; slides += b.slides; out += waits; goals += game.home + game.away; saves += b.saves;
            h.assertTrue(longest < 190, "The match never stops for good: " + longest);
            for (int i = 0; i < game.team.length; i++) h.assertTrue(game.venue.arena().contains(game.team[i].position()), "Nobody leaves the ground");
        } finally { game.removeActors(); }
        }
        h.assertTrue(passes > 120 && shots > 8, "Both teams play: " + passes + " passes, " + shots + " shots");
        h.assertTrue(slides > 4 && out > 4 && headers > 3, "Slides " + slides + ", restarts " + out + ", headers " + headers);
        h.succeed();
    }

    @GameTest public void playersCrossHeadSlideAndDive(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Bomber");
        p.setGameMode(GameType.SURVIVAL);
        var game = new FootballPractice.Game(h.getLevel());
        try {
            var v = game.venue;
            h.assertTrue(game.substitute(p, 0), "He plays for the home side");
            int slot = game.slotOf(p);
            for (var npc : game.team) if (npc != null) npc.setPos(v.minX() + 3, v.y(), v.minZ() + 3);
            // the cross reaches the box at the height of a head
            p.setPos(v.maxX() - 12, v.y(), v.maxZ() - 4); p.setYRot(-120);
            game.setOwner(slot); game.playBall();
            h.assertTrue(game.playerKick(p, FootballPractice.Kick.CROSS) && game.owner == slot, "The leg swings first");
            for (int t = 0; t < 5 && game.owner >= 0; t++) game.playBall();
            h.assertTrue(game.owner < 0 && game.velocity.y > .15, "Then the ball rises");
            double high = 0, atBox = 0;
            double near = 99;
            for (int t = 0; t < 60 && game.owner < 0; t++) { game.playBall(); high = Math.max(high, game.ball.y - v.y()); double off = Math.hypot(game.ball.x - (v.maxX() - 7), game.ball.z - (v.midZ() - .7)); if (off < near) { near = off; atBox = game.ball.y - v.y(); } }
            h.assertTrue(high > 2.2 && atBox > 1.1 && atBox < 3.6, "It crosses the box at the height of a jump: " + atBox + ", highest " + high);
            // a high ball is headed towards the goal
            game.setOwner(-1);
            p.setPos(v.maxX() - 9, v.y(), v.midZ() + .5); p.setYRot(-90);
            game.kicker = 5; game.ball = new Vec3(v.maxX() - 9, v.y() + 3.4, v.midZ() - 4.5); game.velocity = new Vec3(0, .1, .5);
            h.assertTrue(game.body.aerial(game.seat(p), slot) == 1, "The header is asked for while the ball flies");
            int heads = game.body.headers;
            for (int t = 0; t < 25 && game.body.headers == heads; t++) game.playBall();
            h.assertTrue(game.body.headers == heads + 1 && game.velocity.x > .4, "The forehead sends it at goal");
            // a slide takes the ball from a rival in front
            game.setOwner(-1);
            int rival = 12;
            p.setPos(v.midX(), v.y(), v.midZ() + .5); p.setYRot(-90); p.setOnGround(true);
            game.team[rival].setPos(v.midX() + 2.6, v.y(), v.midZ() + .5);
            game.setOwner(rival); game.playBall(); game.seat(p).stamina = 90; game.ticks += 200;
            h.assertTrue(game.playerSlide(p) == 1, "He goes down");
            Napuli.LOGGER.info("[SPORT] slide: {} {} way {} rival {} ball {}", game.where(p), game.owner, game.look(p), game.where(game.team[rival]), game.ball);
            for (int t = 0; t < 9 && game.owner == rival; t++) { p.setPos(p.getX() + .3, v.y(), p.getZ()); game.body.always(); game.playBall(); }
            h.assertTrue(game.owner == slot, "The ball is his");
            game.restoreNpc(h.getLevel(), p);
            // in goal: he dives and holds or pushes it away
            h.assertTrue(game.substitute(p, 0, true) && game.slotOf(p) == 0, "He can keep goal");
            int kept = 0;
            for (int n = 0; n < 10; n++) {
                game.ticks += 60; game.seat(p).stamina = 90; game.setOwner(-1);
                p.setPos(v.minX() + 1.5, v.y(), v.midZ() + .5); p.setYRot(-90);
                game.kicker = 15; game.ball = new Vec3(v.minX() + 6.5, v.y(), v.midZ() + 2.0); game.velocity = new Vec3(-.8, 0, 0);
                int before = game.body.saves;
                game.body.dive(game.seat(p), 0);
                for (int t = 0; t < 12 && game.body.saves == before && game.owner < 0 && game.pause == 0; t++) { if (t < 5) p.setPos(p.getX(), v.y(), p.getZ() + .12); game.playBall(); }
                if (game.body.saves > before) kept++;
            }
            h.assertTrue(kept >= 8, "A dive to the right side stops the ball: " + kept + "/10");
        } finally {
            FootballPractice.updateMovement(p, null);
            game.removeActors();
            h.getLevel().getServer().getPlayerList().remove(p);
        }
        h.succeed();
    }
}
