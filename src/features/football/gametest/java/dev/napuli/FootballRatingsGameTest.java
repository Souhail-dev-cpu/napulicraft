package dev.napuli;

import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

public final class FootballRatingsGameTest {
    @GameTest public void footballContinentalMatchUsesMaradonaPitchAndStand(GameTestHelper h) {
        var city = h.getLevel();
        RealCityFixture.draw(city, FootballPractice.Venue.stadiumCenter(), 96);
        var venue = FootballPractice.Venue.maradona(city);
        h.assertTrue(venue != null && venue.y() == FootballPractice.Venue.stadiumCenter().getY(),
                "The stadium pitch and a safe spectator position are generated");
        h.assertTrue(venue.arena().contains(Vec3.atBottomCenterOf(venue.stand()))
                && !venue.inside(venue.field(Vec3.atBottomCenterOf(venue.stand()))) && venue.hasView(city),
                "The stand is outside the field lines with a clear view of the pitch");
        var game = new FootballPractice.Game(city, venue);
        try {
            h.assertTrue(game.team.length == 22 && java.util.Arrays.stream(game.team)
                    .allMatch(npc -> venue.inside(venue.field(npc.position())) && npc.getBlockY() == venue.y()),
                    "Both starting elevens spawn on the Maradona turf");
            game.ball = new Vec3(venue.maxX() + .1, venue.y() + .1, venue.midZ() + .5);
            game.setOwner(-1);
            game.velocity = new Vec3(.8, 0, 0);
            game.playBall();
            h.assertTrue(game.home == 1, "The Maradona goal line scores at the real pitch coordinates");
        } finally {
            game.removeActors();
        }
        h.succeed();
    }

    @GameTest public void eliteRatingsChangeTheOutcomeOnThePitch(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        var game = new FootballPractice.Game(h.getLevel());
        try {
            h.assertTrue(game.substitute(player, 0), "A real player takes the striker slot");
            var seat = game.seat(player);
            int slot = game.slotOf(player);
            int rivalSlot = FootballLineup.SIZE + 1;
            var opponent = game.team[rivalSlot];
            for (var npc : game.team) if (npc != null) npc.setPos(pitch(390, 12));

            train(player, "DIFENSORE", 0);
            FootballPractice.updateMovement(player, game);
            double baseline = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            approach(game, player, slot, opponent);
            game.playBall();
            h.assertTrue(game.owner == rivalSlot, "A close challenge wins against the untrained striker");

            train(player, "DIFENSORE", 65);
            FootballPractice.updateMovement(player, game);
            h.assertTrue(FootballPractice.pace(player) == 99 && player.getAttributeValue(Attributes.MOVEMENT_SPEED) > baseline,
                    "99 pace raises the player's live movement attribute");
            approach(game, player, slot, opponent);
            game.playBall();
            h.assertTrue(game.owner == slot, "The slower defender cannot steal from the 99-pace runner while chasing");
            opponent.setPos(pitch(400.55, 33.5));
            game.motion[FootballLineup.SIZE + 1] = new Vec3(-.21, 0, 0);
            game.playBall();
            h.assertTrue(game.owner == rivalSlot, "A defender already in front can still challenge a fast player");

            opponent.setPos(pitch(390, 12));
            train(player, "ATTACCANTE", 0);
            double normalShot = shoot(game, player, slot);
            h.assertTrue(game.home == 0, "The unassisted wide shot misses");
            train(player, "ATTACCANTE", 65);
            h.assertTrue(FootballPractice.shooting(player) == 99, "The striker reaches 99 shooting");
            double eliteShot = shoot(game, player, slot);
            h.assertTrue(eliteShot > normalShot && game.home == 1,
                    "The same input at 99 shooting gives a harder shot and scores");

            var stats = FootballPractice.stats(player, game);
            var own = stats.lineup().get(slot);
            var rival = stats.lineup().get(rivalSlot);
            h.assertTrue(stats.live() && stats.lineup().size() == FootballLineup.TOTAL && own.goals() == 1 && own.shots() == 2,
                    "Player cards use actual shot and goal counts from this match");
            h.assertTrue(own.ratings().shooting() == FootballPractice.shooting(player) && own.side() == 0,
                    "The player's card uses the same ratings as the simulation");
            var starter = FootballStats.Ratings.fromSnapshot(java.util.List.of(65, 68, 34, 51, 55, 49, 64));
            h.assertTrue(java.util.Arrays.equals(starter.faceValues(), new int[]{65, 68, 49, 64, 34, 53})
                    && starter.stamina() == 55 && starter.overall() == 55,
                    "Face values summarize strength and stamina under physical and keep the career overall");
            var legacy = FootballStats.Ratings.fromSnapshot(java.util.List.of(65, 68, 34, 51, 55));
            h.assertTrue(legacy.passing() == -1 && legacy.dribbling() == -1 && legacy.physical() == 53,
                    "Earlier cards keep their physical ratings without assuming new stats");
            h.assertTrue(own.ratings().passing() > starter.passing() && own.ratings().dribbling() > starter.dribbling()
                    && FootballRatings.passRange(own.ratings().passing()) > FootballRatings.passRange(starter.passing())
                    && FootballRatings.skillProtection(own.ratings().dribbling()) > FootballRatings.skillProtection(starter.dribbling()),
                    "Role training improves passing reach and skill-move protection");
            h.assertTrue(rival.npc() && rival.side() == 1 && rival.ratings().defense() > rival.ratings().shooting()
                            && rival.ratings().overall() > 0 && rival.recoveries() == 2,
                    "Opponent cards show the same roster attributes used by the cards and measured recoveries");
            var buffer = io.netty.buffer.Unpooled.buffer();
            try {
                FootballStats.CODEC.encode(buffer, stats);
                h.assertTrue(stats.equals(FootballStats.CODEC.decode(buffer)), "The clientbound data round trips exactly");
            } finally {
                buffer.release();
            }

            train(player, "DIFENSORE", 0);
            prepareInterception(game, seat);
            h.assertTrue(game.tryInterception(player) == 0, "Base defense cannot reach a ball 2.8 blocks away");
            train(player, "DIFENSORE", 65);
            prepareInterception(game, seat);
            h.assertTrue(FootballPractice.defending(player) == 99 && game.tryInterception(player) == 1 && game.owner == slot,
                    "99 defense wins possession in the same interception");
            var choices = Map.of(SportAction.Move.ROULETTE, 20, SportAction.Move.FEINT, 10, SportAction.Move.SIDE_STEP, 14);
            for (var entry : choices.entrySet()) {
                seat.protectedUntil = 0;
                seat.stamina = 100;
                player.setDeltaMovement(Vec3.ZERO);
                h.assertTrue(game.skill(player, entry.getKey()) == 1 && seat.stamina == 100 - entry.getValue(),
                        "Each skill works through the match and spends its own stamina: " + entry.getKey());
                h.assertTrue(game.owner == slot && seat.dribbleEnds - seat.dribbleStarted == entry.getKey().ticks
                                && player.getDeltaMovement().horizontalDistanceSqr() > .06,
                        "The skill moves the carrier and keeps control for the animation interval");
                h.assertTrue(game.skill(player, entry.getKey()) == 0, "A skill cannot be stacked during the same animation");
            }
        } finally {
            FootballPractice.updateMovement(player, null);
            game.removeActors();
            h.getLevel().getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest public void roleAndTrainingXpRemainSpecificToTheCareer(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        try {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            h.assertTrue(FootballPractice.selectRole(player, "ATTACCANTE") && !FootballPractice.selectRole(player, "DIFENSORE"),
                    "The first choice defines the career role");
            int base = FootballPractice.shooting(player);
            int pace = FootballPractice.pace(player);
            h.assertTrue(FootballPractice.overall(player) == 55, "Overall is the rounded mean of the five ratings");
            h.assertTrue(FootballGym.earnXp(player, "shooting") == 40 && FootballPractice.shooting(player) == base,
                    "A completed primary drill awards XP before increasing the rating");
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            FootballGym.completeDrill(player, FootballGym.Drill.ACCURACY);
            FootballGym.completeDrill(player, FootballGym.Drill.ACCURACY);
            h.assertTrue(FootballPractice.shooting(player) == base + 1 && FootballGym.progressXp(player, "shooting") == 20
                            && FootballPractice.pace(player) == pace,
                    "Three primary sessions earn one point and carry 20 XP forward for that rating only");
            player.setAttached(FootballPractice.ROLE_TRAINING, Map.of("ATTACCANTE", 100));
            h.assertTrue(FootballPractice.overall(player) == 99 && FootballGym.earnXp(player, "shooting") == 0,
                    "Individual ratings and overall stop at 99");
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest public void footballSeasonLimitsGrowthAcrossTransfersAndResetsNextSeason(GameTestHelper h) {
        var level = h.getLevel();
        var city = level.getServer().getLevel(NapoliMap.LEVEL);
        var league = city == null ? level : city;
        var previous = league.getAttached(CityLeague.SEASON);
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var player = players.getFirst();
            league.setAttached(CityLeague.SEASON, CityLeague.schedule(3, 0));
            try {
                FootballPractice.selectRole(player, "ATTACCANTE");
                player.setAttached(CityLeague.MEMBER, new CityLeague.Member("partenope", 3));
                var before = FootballPractice.stats(player).profile().ratings();
                var program = FootballTrainingProgram.forPlayer(player);
                int first = FootballGym.earnXp(player, "shooting");
                h.assertTrue(first == 47 && program.xpPercent("shooting", true) > program.xpPercent("strength", true),
                        "Club investment, department-specific staff and training facilities affect earnings");
                h.assertTrue(program.xpPercent("shooting", true) > program.xpPercent("shooting", false),
                        "Coached club facilities improve on a public session");

                for (String attribute : java.util.List.of("pace", "shooting", "defense", "strength", "stamina", "passing", "dribbling")) {
                    int startingValue = FootballPractice.rating(player, attribute);
                    for (int i = 0; i < 55; i++) FootballGym.earnXp(player, attribute);
                    h.assertTrue(FootballPractice.rating(player, attribute) == startingValue + 10
                                    && FootballGym.progressXp(player, attribute) == 0
                                    && FootballGym.earnXp(player, attribute) == 0,
                            "Every trained rating stops at +10 with no surplus XP: " + attribute);
                }
                var developed = FootballPractice.stats(player).profile().ratings();
                h.assertTrue(developed.overall() == before.overall() + 10 && developed.physical() == before.physical() + 10,
                        "The overall and grouped physical rating also gain at most 10");

                player.setAttached(CityLeague.MEMBER, new CityLeague.Member("napoli", 3));
                h.assertTrue(FootballGym.earnXp(player, "shooting") == 0,
                        "A transfer does not reset training limits");
                league.setAttached(CityLeague.SEASON, CityLeague.schedule(4, 8));
                int nextSeason = FootballGym.earnXp(player, "shooting");
                h.assertTrue(nextSeason == 67 && nextSeason > first
                                && FootballPractice.rating(player, "shooting") == developed.shooting(),
                        "The new season permits more XP at the new club and retains all earned points");
                FootballGym.earnXp(player, "shooting");
                h.assertTrue(FootballPractice.rating(player, "shooting") == developed.shooting() + 1,
                        "Training yields new rating gains after the rollover");
            } finally {
                if (previous == null) league.removeAttached(CityLeague.SEASON);
                else league.setAttached(CityLeague.SEASON, previous);
            }
        });
        h.succeed();
    }

    private static void train(ServerPlayer player, String position, int sessions) {
        player.setAttached(FootballPractice.POSITION, position);
        player.setAttached(FootballPractice.ROLE_TRAINING, Map.of(position, sessions));
    }

    /** a spot of the training pitch, in the numbers the ground was drawn with */
    private static Vec3 pitch(double x, double z) {
        var origin = FootballGround.at(0, 64, 0);
        return new Vec3(origin.getX() + x, origin.getY(), origin.getZ() + z);
    }

    private static void approach(FootballPractice.Game game, ServerPlayer player, int slot, NapoliResident opponent) {
        player.setPos(pitch(400, 33.5));
        player.setYRot(-90);
        game.seat(player).movement = new Vec3(.26, 0, 0);
        opponent.setPos(pitch(400.70, 33.5));
        game.motion[FootballLineup.SIZE + 1] = new Vec3(.21, 0, 0);
        game.setOwner(slot);
        game.held = 20;
    }

    private static double shoot(FootballPractice.Game game, ServerPlayer player, int slot) {
        player.setPos(FootballGround.MAX_X - 14, FootballGround.Y, FootballGround.MID_Z + .5);
        player.setYRot(-61);
        game.setOwner(slot);
        game.playBall();
        if (!game.playerKick(player, FootballPractice.Kick.DRIVE)) throw new IllegalStateException("Shot input was refused");
        // the ball leaves when the foot arrives, not when the key is pressed
        if (game.velocity.lengthSqr() > 0) throw new IllegalStateException("The ball left before the foot arrived");
        for (int step = 0; step < 4 && game.owner >= 0; step++) game.playBall();
        double initial = game.velocity.horizontalDistance();
        for (int step = 0; step < 26; step++) game.playBall();
        return initial;
    }

    private static void prepareInterception(FootballPractice.Game game, FootballPractice.Seat seat) {
        seat.player.setPos(pitch(400, 33.5));
        seat.player.setYRot(-90);
        seat.nextInterception = 0;
        game.setOwner(-1);
        game.kicker = -1;
        game.ball = pitch(402.8, 33.5);
    }
}
