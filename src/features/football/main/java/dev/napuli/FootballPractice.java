package dev.napuli;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FootballPractice {
    private static final int XI = FootballLineup.SIZE;
    private static final int KICKOFF_SLOT = 4, MATCH_TICKS = 20 * 150;
    static final String ACTOR = "napuli_practice_actor";
    private static final String BALL = "napuli_practice_ball";
    private static final AABB ARENA = AABB.encapsulatingFullBlocks(FootballGround.at(358, 62, -3), FootballGround.at(464, 78, 62));
    private static final WeakHashMap<ServerLevel, Game> GAMES = new WeakHashMap<>();
    /** whoever plays in the shoes of a card has its legs until the match is over */
    /** tenths of a point learned on the pitch, by player of a club */
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<java.util.Map<String, Integer>> LEARNED = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<java.util.Map<String, Integer>>builder().persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.INT)).buildAndRegister(Napuli.id("calcio_crescita"));
    private static final WeakHashMap<ServerPlayer, FootballStats.Ratings> LOAN = new WeakHashMap<>();
    /** a match that is not of the championship: the cards of Ultimate Team, or the trial of a club */
    record Outcome(boolean finished, int home, int away, int goals, int shots, int passes, int recoveries, int assists) {}
    static final class Special {
        final ServerPlayer player; final String home, away; final List<FootballCards.Card> homeCards, awayCards; final int length;
        final java.util.function.Consumer<Outcome> end; final Vec3 back; final float yaw;
        Special(ServerPlayer player, String home, String away, List<FootballCards.Card> homeCards, List<FootballCards.Card> awayCards, int length, boolean goesBack, java.util.function.Consumer<Outcome> end) {
            this.player = player; this.home = home; this.away = away; this.homeCards = homeCards; this.awayCards = awayCards; this.length = length; this.end = end;
            back = goesBack ? player.position() : null; yaw = player.getYRot();
        }
        FootballCards.Card card(int slot) { return slot < XI ? homeCards.get(slot) : awayCards.get(slot - XI); }
        private static String club(List<FootballCards.Card> cards) {
            return cards.stream().map(FootballCards.Card::clubId).filter(c -> !c.isEmpty()).collect(java.util.stream.Collectors.groupingBy(c -> c, java.util.TreeMap::new, java.util.stream.Collectors.counting()))
                    .entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse("napoli");
        }
    }
    /** slot = the man of the home side whose place he takes; legs = the ratings he plays with, null for his own */
    static int startSpecial(Special match, int slot, FootballStats.Ratings legs) {
        var p = match.player;
        if (Carabinieri.isJailed(p) || Carabinieri.isWanted(p) || p.isPassenger()) return CityCompanion.fail(p, "Ora non puoi giocare.");
        if (!arrive(p)) return 0;
        var city = p.level(); var old = GAMES.get(city);
        if (old != null && java.util.Arrays.stream(old.players).anyMatch(s -> s != null)) return CityCompanion.fail(p, "Il campo è occupato da un'altra partita. Riprova fra poco.");
        if (old != null) { old.saveLeague(city); old.removeActors(); GAMES.remove(city); }
        FootballGym.clear(p);
        var game = new Game(city, Venue.PRACTICE, match);
        GAMES.put(city, game);
        if (legs != null) LOAN.put(p, legs);
        if (!game.sit(p, slot)) { LOAN.remove(p); return 0; }
        game.setOwner(KICKOFF_SLOT); game.ball = game.spot(KICKOFF_SLOT).add(.55, 0, 0);
        say(p, slot == 0 ? "controls_keeper" : "controls");
        return 1;
    }

    private static final AttachmentType<Career> CAREER = AttachmentRegistry.<Career>builder()
            .persistent(Career.CODEC).copyOnDeath().buildAndRegister(Napuli.id("football_career"));

    enum Position {
        ATTACCANTE(68, 65, 34, 51, 55, 49, 64),
        CENTROCAMPISTA(54, 62, 52, 52, 66, 67, 59),
        DIFENSORE(38, 52, 70, 69, 58, 56, 42);

        final int shooting, speed, defense, strength, stamina, passing, dribbling;

        Position(int shooting, int speed, int defense, int strength, int stamina, int passing, int dribbling) {
            this.shooting = shooting;
            this.speed = speed;
            this.defense = defense;
            this.strength = strength;
            this.stamina = stamina;
            this.passing = passing;
            this.dribbling = dribbling;
        }
    }

    static final AttachmentType<String> POSITION = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING).copyOnDeath().buildAndRegister(Napuli.id("football_position"));

    static final AttachmentType<java.util.Map<String, Integer>> ROLE_TRAINING =
            AttachmentRegistry.<java.util.Map<String, Integer>>builder()
                    .persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath().buildAndRegister(Napuli.id("football_role_training"));
    private static final net.minecraft.resources.Identifier MOVEMENT_BONUS = Napuli.id("football_pace");

    enum Kick { PASS, DRIVE, CURL, CHIP, CROSS }

    private FootballPractice() {}

    public record MatchStats(int passes, int shots, int interceptions, double playerKickDistance, double playerKickHeight) {}

    public static boolean atSportsGround(int x, int z) {
        return x >= FootballGround.START_RUN.getX() - 4 && x <= FootballGround.MAX_X + 6
                && z >= FootballGround.STAND.getZ() - 10 && z <= FootballGround.MAX_Z + 6;
    }

    public static MatchStats statistics(ServerLevel level) {
        Game game = GAMES.get(level);
        return game == null ? new MatchStats(0, 0, 0, 0, 0)
                : new MatchStats(game.passes, game.shots, game.interceptions, game.playerKickDistance, game.playerKickHeight);
    }

    public static int fitness(ServerPlayer player) { return career(player).fitness(); }

    /** the match on the pitch, if there is one */
    static Game match(ServerLevel city) { return GAMES.get(city); }
    static boolean isPlaying(ServerPlayer p) { var game=GAMES.get(p.level());return game!=null&&game.controls(p); }
    private static final AttachmentType<Integer> LEAGUE_PASSES = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("football_league_passes"));
    private static final AttachmentType<Integer> LEAGUE_RECOVERIES = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("football_league_recoveries"));
    static int careerMatches(ServerPlayer p) { return career(p).matches(); }
    static int careerGoals(ServerPlayer p) { return career(p).goals(); }
    static int leaguePasses(ServerPlayer p) { return p.getAttachedOrElse(LEAGUE_PASSES,0); }
    static int leagueRecoveries(ServerPlayer p) { return p.getAttachedOrElse(LEAGUE_RECOVERIES,0); }
    static void awardLeague(ServerPlayer p,int goals,int passes,int recoveries) {
        var c=career(p);
        p.setAttached(CAREER,new Career(c.matches()+1,c.goals()+goals,c.fitness(),c.trainingDay()));
        p.setAttached(LEAGUE_PASSES,leaguePasses(p)+passes);
        p.setAttached(LEAGUE_RECOVERIES,leagueRecoveries(p)+recoveries);
    }
    static int startLeague(ServerPlayer p,CityLeague.Fixture fixture) {
        if(!arrive(p))return 0;var city=p.level();var game=GAMES.get(city);
        if(game!=null&&!game.leagueId.equals(fixture.id())){p.sendOverlayMessage(Component.literal("Il campo è occupato da un'altra partita."));return 0;}
        fixture=CityLeague.begin(city,fixture);
        if (game == null) {
            game = new Game(city);
            game.configureLeague(fixture);
            GAMES.put(city, game);
        }
        if(!game.controls(p)&&!game.substitute(p,CityLeague.side(p,fixture)))return 0;
        return 1;
    }

    static boolean activeFixture(ServerLevel city, String id) {
        var game = GAMES.get(city);
        return game != null && id.equals(game.leagueId);
    }

    static int startEuropean(ServerPlayer p, CityLeague.Fixture fixture, boolean play) {
        if (!arrive(p)) return 0;
        var city = p.level();
        var game = GAMES.get(city);
        if (game != null && !game.leagueId.equals(fixture.id()))
            return CityCompanion.fail(p, "C’è già una partita in corso. Riprova quando finisce.");
        if (game == null) {
            var venue = Venue.maradona(city);
            if (venue == null) return CityCompanion.fail(p, "Il campo del Maradona non è disponibile in questo mondo.");
            game = new Game(city, venue);
            game.configureLeague(CityLeague.begin(city, fixture));
            GAMES.put(city, game);
        }
        if (play) {
            if (!game.controls(p) && !game.substitute(p, CityLeague.side(p, fixture))) {
                say(p, "team_full");
                return 0;
            }
            say(p, "controls");
        } else {
            if (game.controls(p)) game.restoreNpc(city, p);
            game.venue.watchFromStand(p);
            say(p, "watch");
        }
        return 1;
    }

    private record Career(int matches, int goals, int fitness, long trainingDay) {
        static final Career BEGINNER = new Career(0, 0, 0, Long.MIN_VALUE);
        static final Codec<Career> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("matches").forGetter(Career::matches),
                Codec.INT.fieldOf("goals").forGetter(Career::goals),
                Codec.INT.fieldOf("fitness").forGetter(Career::fitness),
                Codec.LONG.fieldOf("training_day").forGetter(Career::trainingDay)).apply(i, Career::new));
    }

    private static final AttachmentType<GlobalPos> RETURN_POINT =
            AttachmentRegistry.create(Napuli.id("football_return_point"));

    static void register() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(FootballMenu.TYPE, FootballMenu.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(FootballControls.TYPE, FootballControls.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(SportAction.TYPE, SportAction.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(FootballStats.TYPE, FootballStats.CODEC);
        FootballGym.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, kind) -> {
            var drills = Commands.literal("esercizio");
            for (var drill : FootballGym.Drill.values())
                drills.then(Commands.literal(drill.id).executes(c -> Squads.footballDrill(c.getSource().getPlayerOrException(), drill)));
            dispatcher.register(
                Commands.literal("calcio").executes(c -> profile(c.getSource().getPlayerOrException()))
                        .then(Commands.literal("guarda").executes(c -> enter(c.getSource().getPlayerOrException(), false)))
                        .then(Commands.literal("gioca").executes(c -> enter(c.getSource().getPlayerOrException(), true))
                                .then(Commands.literal("napoli").executes(c -> enter(c.getSource().getPlayerOrException(), true, 0)))
                                .then(Commands.literal("ospiti").executes(c -> enter(c.getSource().getPlayerOrException(), true, XI))
                                        .then(Commands.literal("portiere").executes(c -> enter(c.getSource().getPlayerOrException(), true, XI, true))))
                                .then(Commands.literal("portiere").executes(c -> enter(c.getSource().getPlayerOrException(), true, 0, true))))
                        .then(Commands.literal("esci").executes(c -> exit(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("torna").executes(c -> returnToEntry(c.getSource().getPlayerOrException()))).then(kickCommand("passa", Kick.PASS)).then(kickCommand("tira", Kick.DRIVE))
                        .then(kickCommand("effetto", Kick.CURL)).then(kickCommand("pallonetto", Kick.CHIP)).then(kickCommand("cross", Kick.CROSS))
                        .then(Commands.literal("testa").executes(c -> aerial(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("scivolata").executes(c -> slide(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("chiedi").executes(c -> offBall(c.getSource().getPlayerOrException(), false)))
                        .then(Commands.literal("intercetta").executes(c -> offBall(c.getSource().getPlayerOrException(), true)))
                        .then(Commands.literal("ruolo").then(positionOption("attaccante", Position.ATTACCANTE))
                                .then(positionOption("centrocampista", Position.CENTROCAMPISTA)).then(positionOption("difensore", Position.DIFENSORE)))
                        .then(Commands.literal("statistiche").executes(c -> profile(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("roulette").executes(c -> skill(c.getSource().getPlayerOrException(), SportAction.Move.ROULETTE)))
                        .then(Commands.literal("finta").executes(c -> skill(c.getSource().getPlayerOrException(), SportAction.Move.FEINT)))
                        .then(Commands.literal("tocco").executes(c -> skill(c.getSource().getPlayerOrException(), SportAction.Move.SIDE_STEP)))
                                                .then(drills)
                        .then(Commands.literal("palestra").executes(c -> gym(c.getSource().getPlayerOrException()))));
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (level.dimension() == NapoliMap.LEVEL && entity instanceof NapoliResident npc)
                FootballFacilities.updateStaffAppearance(npc);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> LOAN.clear());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> GAMES.entrySet().removeIf(entry -> {
            if (entry.getKey().getServer() != server) return false;
            entry.getValue().saveLeague(entry.getKey());
            entry.getValue().removeActors();
            return true;
        }));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL);
            Game game = city == null ? null : GAMES.get(city);
            if (city != null && server.getTickCount() % 100 == 0) FootballFacilities.tend(city);
            if (game != null && !game.tick(city)) GAMES.remove(city);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                boolean inMatch = city != null && player.level() == city && game != null && GAMES.get(city) == game
                        && game.controls(player) && game.inside(game.where(player));
                updateMovement(player, inMatch ? game : null);
                FootballGym.tick(player);
            }
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.dimension() != NapoliMap.LEVEL || hand != InteractionHand.MAIN_HAND || player.isSpectator())
                return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (!(player instanceof ServerPlayer server) || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            Game game = GAMES.get(server.level());
            return game != null && pos.getY() == game.venue.y - 1 && game.inside(game.venue.field(Vec3.atCenterOf(pos)))
                    && game.playerKick(server, player.isShiftKeyDown() ? Kick.DRIVE : Kick.PASS)
                    ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
    }

    static boolean interact(NapoliResident npc, net.minecraft.world.entity.player.Player player) {
        boolean trainer = npc.entityTags().contains(FootballFacilities.TRAINER_TAG);
        if (!trainer && !npc.entityTags().contains(FootballFacilities.RECEPTION_TAG)) return false;
        if (player instanceof ServerPlayer server && server.level().dimension() == NapoliMap.LEVEL
                && !server.isSpectator() && server.distanceToSqr(npc) <= 36 && !Carabinieri.isJailed(server)) {
            if (trainer) gym(server);
            else menu(server);
        }
        return true;
    }

    private static void menu(ServerPlayer player) {
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, FootballMenu.TYPE)) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                    new FootballMenu(player.getAttached(RETURN_POINT) != null, player.getAttached(POSITION) != null));
            return;
        }
        var actions = new java.util.ArrayList<>(List.of(
                option("watch_option", "guarda"), option("play_option", "gioca napoli"),
                option("away_option", "gioca ospiti"),
                option("training_option", "palestra"), option("profile_option", ""), option("league_option", "campionato")));
        if (player.getAttached(RETURN_POINT) != null) actions.add(option("return_option", "torna"));
        player.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(
                Component.translatable("napuli.football.menu"), Optional.empty(), true, false, DialogAction.CLOSE,
                List.of(), List.of()), actions, Optional.empty(), 2)));
    }

    private static ActionButton option(String label, String command) {
        return new ActionButton(new CommonButtonData(Component.translatable("napuli.football." + label), 132),
                Optional.of(new StaticAction(new ClickEvent.RunCommand(command.isEmpty() ? "/calcio" : "/calcio " + command))));
    }

    private static boolean arrive(ServerPlayer player) {
        if (player.isSpectator() || Carabinieri.isJailed(player) || Carabinieri.isWanted(player)) return false;
        GlobalPos origin = GlobalPos.of(player.level().dimension(), player.blockPosition());
        if (player.level().dimension() != NapoliMap.LEVEL && NapoliMap.visit(player) == 0) return false;
        if (origin.dimension() != NapoliMap.LEVEL || !atGround(Vec3.atCenterOf(origin.pos())))
            player.setAttached(RETURN_POINT, origin);
        return true;
    }

    private static boolean atGround(Vec3 pos) {
        return Venue.stadiumBounds().contains(pos)
                || pos.x >= FootballGround.MIN_X - 15 && pos.x <= FootballGround.MAX_X + 6 && pos.z >= FootballGround.MIN_Z - 13 && pos.z <= FootballGround.MAX_Z + 6;
    }

    private static int returnToEntry(ServerPlayer p) {
        if (p.level().dimension() != NapoliMap.LEVEL || !atGround(p.position())
                || Carabinieri.isJailed(p) || Carabinieri.isWanted(p)) return 0;
        GlobalPos origin = p.getAttached(RETURN_POINT);
        if (origin == null) {
            say(p, "no_return");
            return 0;
        }
        ServerLevel destination = p.level().getServer().getLevel(origin.dimension());
        BlockPos pos = origin.pos();
        if (destination == null || !destination.getBlockState(pos).isAir()
                || !destination.getBlockState(pos.above()).isAir() || !destination.getBlockState(pos.below()).isSolidRender()) {
            say(p, "no_return");
            return 0;
        }
        ServerLevel city = p.level();
        if (!p.teleportTo(destination, pos.getX() + .5, pos.getY(), pos.getZ() + .5, Set.of(), p.getYRot(), p.getXRot(), true))
            return 0;
        Game game = GAMES.get(city);
        if (game != null && game.controls(p)) game.restoreNpc(city, p);
        p.removeAttached(RETURN_POINT);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> kickCommand(String name, Kick shot) {
        return Commands.literal(name).executes(c -> {
            ServerPlayer player = c.getSource().getPlayerOrException();
            Game game = GAMES.get(player.level());
            if (game == null || !game.controls(player)) {
                say(player, "not_playing");
                return 0;
            }
            if (game.playerKick(player, shot)) return 1;
            if (shot == Kick.DRIVE && game.owner < 0) return aerial(player); // no ball at the feet, but one is coming
            say(player, "no_ball");
            return 0;
        });
    }

    private static Game match(ServerPlayer player) {
        Game game = GAMES.get(player.level());
        if (game != null && game.controls(player) && game.inside(game.where(player)) && !Carabinieri.isJailed(player)) return game;
        say(player, "not_playing");
        return null;
    }
    private static int aerial(ServerPlayer player) {
        Game game = match(player);
        return game == null ? 0 : game.body.aerial(game.seat(player), game.slotOf(player));
    }
    private static int slide(ServerPlayer player) {
        Game game = match(player);
        return game == null ? 0 : game.playerSlide(player);
    }

    private static int offBall(ServerPlayer player, boolean intercept) {
        Game game = GAMES.get(player.level());
        if (game == null || !game.controls(player) || !game.inside(game.where(player)) || Carabinieri.isJailed(player)) {
            say(player, "not_playing");
            return 0;
        }
        if (intercept && game.slotOf(player) % XI == 0) return game.body.dive(game.seat(player), game.slotOf(player));
        if (intercept && player.isSprinting()) return game.playerSlide(player);
        return intercept ? game.tryInterception(player) : game.requestPass(player);
    }

    private static int enter(ServerPlayer player, boolean play) {
        return enter(player, play, -1);
    }

    private static int enter(ServerPlayer player, boolean play, int side) { return enter(player, play, side, false); }

    private static int enter(ServerPlayer player, boolean play, int side, boolean goal) {
        if (!arrive(player)) return 0;
        ServerLevel city = player.level();
        Game game = GAMES.computeIfAbsent(city, Game::new);
        if (play) {
            if(!game.leagueId.isEmpty()){var fixture=CityLeague.fixture(city,game.leagueId);side=fixture==null?-1:CityLeague.side(player,fixture);if(side<0)return 0;}
            if (game.special != null && !game.controls(player)) return CityCompanion.fail(player, "Il campo è occupato da un'altra partita. Riprova fra poco.");
            if (!game.controls(player) && !game.substitute(player, side, goal)) {
                say(player, "team_full");
                return 0;
            }
            say(player, goal ? "controls_keeper" : "controls");
            say(player, game.slotOf(player) < XI ? "team_home" : "team_away");
        } else {
            if (game.controls(player)) game.restoreNpc(city, player);
            game.venue.watchFromStand(player);
            say(player, "watch");
        }
        return 1;
    }

    private static int exit(ServerPlayer player) {
        Game game = GAMES.get(player.level());
        if (game == null || !game.controls(player)) return 0;
        game.restoreNpc(player.level(), player);
        game.venue.watchFromStand(player);
        return 1;
    }

    private static int gym(ServerPlayer player) {
        if (!arrive(player)) return 0;
        Game game = GAMES.get(player.level());
        if (game != null && game.controls(player)) game.restoreNpc(player.level(), player);
        teleport(player, FootballGround.START_RUN, 0);
        FootballGym.clear(player);
        FootballGym.menu(player);
        return 1;
    }

    private static Career career(ServerPlayer p) { return p.getAttachedOrElse(CAREER, Career.BEGINNER); }

    static Position position(ServerPlayer p) {
        return Position.valueOf(p.getAttachedOrElse(POSITION, Position.ATTACCANTE.name()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> positionOption(String key, Position position) {
        return Commands.literal(key).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Game game = GAMES.get(p.level());
            if (game != null && game.controls(p)) return 0;
            if (!selectRole(p, position.name())) {
                say(p, "role_locked", roleLabel(p));
                return 0;
            }
            return attributes(p);
        });
    }

    static boolean selectRole(ServerPlayer p, String role) {
        String existing = p.getAttached(POSITION);
        if (existing != null) return existing.equals(role);
        p.setAttached(POSITION, Position.valueOf(role).name());
        return true;
    }

    static Component roleLabel(ServerPlayer p) {
        return Component.translatable("napuli.football.position." + position(p).name().toLowerCase(java.util.Locale.ROOT));
    }

    public static int overall(ServerPlayer p) {
        return ratings(p).overall();
    }

    private static int attributes(ServerPlayer p) {
        var ratings = ratings(p);
        say(p, "attributes", roleLabel(p), ratings.pace(), ratings.shooting(), ratings.passing(), ratings.dribbling(),
                ratings.defense(), ratings.physical(), ratings.overall());
        return 1;
    }

    private static int roleTraining(ServerPlayer p) {
        return p.getAttachedOrElse(ROLE_TRAINING, java.util.Map.of()).getOrDefault(position(p).name(), 0);
    }

    static void updateMovement(ServerPlayer player, Game game) {
        var movement = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (movement == null) return;
        if (game == null) {
            if (movement.hasModifier(MOVEMENT_BONUS)) movement.removeModifier(MOVEMENT_BONUS);
            return;
        }
        double bonus = FootballRatings.paceBonus(pace(player));
        var old = movement.getModifier(MOVEMENT_BONUS);
        if (old == null || old.amount() != bonus) movement.addOrUpdateTransientModifier(
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(MOVEMENT_BONUS, bonus,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    static int shooting(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.shooting();
        return Physique.rating(p, "shooting", Math.min(99, FootballRatings.trained(position(p).shooting, roleTraining(p), fitness(p), position(p) == Position.ATTACCANTE) + FootballGym.bonus(p, "shooting")));
    }

    public static int pace(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.pace();
        return Physique.rating(p, "pace", Math.min(99, FootballRatings.trained(position(p).speed, roleTraining(p), fitness(p), position(p) == Position.CENTROCAMPISTA) + FootballGym.bonus(p, "pace")));
    }

    static int defending(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.defense();
        return Physique.rating(p, "defense", Math.min(99, FootballRatings.trained(position(p).defense, roleTraining(p), fitness(p), position(p) == Position.DIFENSORE) + FootballGym.bonus(p, "defense")));
    }

    private static int strength(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.strength();
        return Physique.rating(p, "strength", Math.min(99, FootballRatings.trained(position(p).strength, roleTraining(p), fitness(p), position(p) == Position.DIFENSORE) + FootballGym.bonus(p, "strength")));
    }

    private static int staminaRating(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.stamina();
        return Physique.rating(p, "stamina", Math.min(99, FootballRatings.trained(position(p).stamina, roleTraining(p), fitness(p), position(p) == Position.CENTROCAMPISTA) + FootballGym.bonus(p, "stamina")));
    }

    private static int passing(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.passing();
        return Physique.rating(p, "passing", Math.min(99, FootballRatings.trained(position(p).passing, roleTraining(p), fitness(p),
                position(p) == Position.CENTROCAMPISTA) + FootballGym.bonus(p, "passing")));
    }

    private static int dribbling(ServerPlayer p) {
        var loan = LOAN.get(p); if (loan != null) return loan.dribbling();
        return Physique.rating(p, "dribbling", Math.min(99, FootballRatings.trained(position(p).dribbling, roleTraining(p), fitness(p),
                position(p) == Position.ATTACCANTE) + FootballGym.bonus(p, "dribbling")));
    }

    static int rating(ServerPlayer p, String rating) {
        return switch (rating) {
            case "shooting" -> shooting(p);
            case "passing" -> passing(p);
            case "dribbling" -> dribbling(p);
            case "pace" -> pace(p);
            case "defense" -> defending(p);
            case "strength" -> strength(p);
            case "stamina" -> staminaRating(p);
            default -> throw new IllegalArgumentException(rating);
        };
    }

    static boolean primaryRating(ServerPlayer p, String rating) {
        return switch (position(p)) {
            case ATTACCANTE -> rating.equals("shooting") || rating.equals("dribbling");
            case CENTROCAMPISTA -> rating.equals("pace") || rating.equals("stamina") || rating.equals("passing");
            case DIFENSORE -> rating.equals("defense") || rating.equals("strength");
        };
    }

    private static int capacity(ServerPlayer p) { return 60 + staminaRating(p); }

    private static int skill(ServerPlayer p, SportAction.Move move) {
        Game game = GAMES.get(p.level());
        return game == null ? 0 : game.skill(p, move);
    }

    private static int profile(ServerPlayer p) {
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, FootballStats.TYPE))
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, stats(p));
        else return attributes(p);
        return 1;
    }

    static FootballStats stats(ServerPlayer viewer) {
        return stats(viewer, GAMES.get(viewer.level()));
    }

    static FootballStats stats(ServerPlayer viewer, Game game) {
        var member = viewer.getAttached(CityLeague.MEMBER);
        String club = member == null ? "" : CityLeague.name(member.team());
        var career = career(viewer);
        var profile = new FootballStats.Line(viewer.getGameProfile().name(), roleKey(viewer), club, -1, false,
                career.matches(), ratings(viewer), career.goals(), -1, leaguePasses(viewer), leagueRecoveries(viewer));
        if (game == null || !game.venue.arena.inflate(8, 4, 8).contains(viewer.position()) && !game.controls(viewer))
            return new FootballStats("", "", 0, 0, profile, List.of());
        String home = "Napoli", away = "Juventus";
        if (game.special != null) { home = game.special.home; away = game.special.away; }
        var fixture = game.leagueId.isEmpty() ? null : CityLeague.fixture(viewer.level(), game.leagueId);
        if (fixture != null) {
            home = CityLeague.name(fixture.home());
            away = CityLeague.name(fixture.away());
        }
        var lineup = new java.util.ArrayList<FootballStats.Line>(FootballLineup.TOTAL);
        for (int slot = 0; slot < game.players.length; slot++) {
            int side = slot < XI ? 0 : 1;
            String sideName = side == 0 ? home : away;
            Seat seat = game.players[slot];
            if (seat != null) {
                var player = seat.player;
                lineup.add(new FootballStats.Line(player.getGameProfile().name(), roleKey(player), sideName, side,
                        false, -1, ratings(player), seat.goals, seat.shots, seat.completedPasses, seat.recoveries));
            } else {
                var match = game.npcStats[slot];
                var npc = game.npcProfile(slot);
                String roleKey = npc.role();
                var attributes = FootballStats.Ratings.fromSnapshot(npc.identity().ratings());
                lineup.add(new FootballStats.Line(game.npcName(slot), roleKey, sideName, side, true, -1,
                        attributes, match.goals, match.shots, match.passes, match.recoveries, game.keeper(slot)));
            }
        }
        return new FootballStats(home, away, game.home, game.away, profile, List.copyOf(lineup));
    }

    private static FootballStats.Ratings ratings(ServerPlayer p) {
        return new FootballStats.Ratings(pace(p), shooting(p), defending(p), strength(p), staminaRating(p), passing(p), dribbling(p));
    }

    private static String roleKey(ServerPlayer p) {
        return "napuli.football.position." + position(p).name().toLowerCase(java.util.Locale.ROOT);
    }

    static FootballCards.Profile cardProfile(ServerPlayer player, int assists) {
        var attributes = ratings(player);
        var identity = new FootballCards.Identity(FootballCardBook.nationality(player), "player/" + player.getUUID(),
                attributes.snapshot());
        return new FootballCards.Profile(player.getGameProfile().name(), roleKey(player), attributes.overall(), assists, identity);
    }

    static final class NpcMatchStats {
        int goals, shots, passes, recoveries, assists, leagueTicks;
    }

    static void say(ServerPlayer p, String key, Object... args) {
        NapoliNotice.show(p, Component.translatable("napuli.football." + key, args));
    }

    private static void teleport(ServerPlayer player, BlockPos pos, float yaw) {
        player.teleportTo(player.level(), pos.getX() + .5, pos.getY(), pos.getZ() + .5, Set.of(), yaw, 0, true);
    }

    record Venue(int minX, int maxX, int minZ, int maxZ, int y, AABB arena, BlockPos stand,
                 double goalHeight, double goalHalfWidth, double turn) {
        private static final Venue PRACTICE = new Venue(FootballGround.MIN_X, FootballGround.MAX_X,
                FootballGround.MIN_Z, FootballGround.MAX_Z, FootballGround.Y, ARENA, FootballGround.STAND, 2.44, 3.66, 0);
        static Venue practice() { return PRACTICE; }
        static Venue stadium() {
            var center = stadiumCenter();
            return new Venue(center.getX() - RealLandmarks.PITCH_LENGTH, center.getX() + RealLandmarks.PITCH_LENGTH,
                    center.getZ() - RealLandmarks.PITCH_WIDTH, center.getZ() + RealLandmarks.PITCH_WIDTH,
                    center.getY(), stadiumBounds(), center, 2.44, 3.66, RealLandmarks.PITCH_TURN);
        }

        int midX() { return (minX + maxX) / 2; }
        int midZ() { return (minZ + maxZ) / 2; }
        boolean inside(Vec3 field) {
            return field.x >= minX + .5 && field.x <= maxX + .5 && field.z >= minZ + .5 && field.z <= maxZ + .5;
        }

        // The match is played in coordinates of its own, goals at the two ends of x. A pitch that lies askew in the
        // city, like the one of the Maradona, is turned about its centre by an angle.
        private static Vec3 turned(Vec3 v, double angle) {
            double cos = Math.cos(angle), sin = Math.sin(angle);
            return angle == 0 ? v : new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos);
        }
        private Vec3 middle() { return new Vec3(midX() + .5, 0, midZ() + .5); }
        Vec3 field(Vec3 world) { return turn == 0 ? world : turned(world.subtract(middle()), -turn).add(middle()); }
        Vec3 world(Vec3 field) { return turn == 0 ? field : turned(field.subtract(middle()), turn).add(middle()); }
        Vec3 fieldWay(Vec3 world) { return turned(world, -turn); }
        Vec3 worldWay(Vec3 field) { return turned(field, turn); }

        static AABB stadiumBounds() {
            var center = stadiumCenter();
            return new AABB(Vec3.atLowerCornerOf(center.offset(-110, -3, -135)), Vec3.atLowerCornerOf(center.offset(111, 40, 136)));
        }

        static BlockPos stadiumCenter() { return RealLandmarks.STADIUM; }

        /** the real pitch of the stadium: long side almost north to south */
        static Venue maradona(ServerLevel city) {
            var center = stadiumCenter();
            var pitch = stadium();
            if (!city.getBlockState(center.below()).isSolidRender()) return null;
            for (int away = -56; away >= -86; away--) for (int along = -6; along <= 6; along++) {
                var spot = BlockPos.containing(pitch.world(new Vec3(pitch.midX() + .5 + along, center.getY(), pitch.midZ() + .5 + away)));
                for (int height = 18; height >= 3; height--) {
                    var feet = spot.above(height);
                    if (city.getBlockState(feet).isAir() && city.getBlockState(feet.above()).isAir()
                            && city.getBlockState(feet.below()).isSolidRender() && pitch.seenFrom(city, feet))
                        return new Venue(pitch.minX, pitch.maxX, pitch.minZ, pitch.maxZ, pitch.y, pitch.arena, feet,
                                pitch.goalHeight, pitch.goalHalfWidth, pitch.turn);
                }
            }
            return null;
        }
        boolean hasView(ServerLevel city) { return seenFrom(city, stand); }

        private boolean seenFrom(ServerLevel city, BlockPos from) {
            var eye = Vec3.atBottomCenterOf(from).add(0, 1.62, 0);
            for (int x : new int[]{-32, 0, 32}) {
                var target = world(new Vec3(midX() + .5 + x, y + 1, midZ() + .5));
                int steps = (int) Math.ceil(eye.distanceTo(target) * 2);
                for (int n = 1; n < steps; n++)
                    if (!city.getBlockState(BlockPos.containing(eye.lerp(target, n / (double) steps))).isAir())
                        return false;
            }
            return true;
        }

        void watchFromStand(ServerPlayer p) {
            var towards = new Vec3(midX() + .5, y + 1, midZ() + .5).subtract(Vec3.atBottomCenterOf(stand).add(0, 1.62, 0));
            float pitch = this == PRACTICE ? 0 : (float) Math.toDegrees(Math.atan2(-towards.y, towards.horizontalDistance()));
            p.teleportTo(p.level(), stand.getX() + .5, stand.getY(), stand.getZ() + .5, Set.of(), yaw(towards), pitch, true);
        }

    }

    static float yaw(Vec3 way) { return (float) Math.toDegrees(Math.atan2(-way.x, way.z)); }

    static final class Seat {
        final ServerPlayer player;
        double stamina;
        int requestUntil, nextInterception, protectedUntil, nextFoul, goals, shots, completedPasses, recoveries, assists, leagueTicks;
        Vec3 previous, movement = Vec3.ZERO;
        int dribbleStarted, dribbleEnds;
        float dribbleAngle;
        FootballControls lastControls;
        int controlsSentAt;

        Seat(ServerPlayer player) {
            this.player = player;
            stamina = capacity(player);
        }

        void tick(Vec3 current) {
            movement = previous == null ? Vec3.ZERO : flat(current.subtract(previous));
            previous = current;
            if (player.isSprinting()) stamina = Math.max(0, stamina - FootballRatings.staminaDrain(pace(player), staminaRating(player)));
            else stamina = Math.min(capacity(player), stamina + .32 + staminaRating(player) * .004);
            if (stamina <= 1) player.setSprinting(false);
        }
    }

    static final class Game {
        final Venue venue;
        final NapoliResident[] team = new NapoliResident[FootballLineup.TOTAL];
        final Display.ItemDisplay marker;
        private final SportBall roll = new SportBall();
        final Vec3[] motion = new Vec3[team.length];
        final Seat[] players = new Seat[team.length];
        final NpcMatchStats[] npcStats = new NpcMatchStats[team.length];
        String leagueId = "", homeClub = "napoli", awayClub = "juventus";
        final FootballKeeperRatings[] keepers = new FootballKeeperRatings[2];
        int assistSlot = -1, assistReceiver = -1, assistAt;
        Vec3 ball, velocity = Vec3.ZERO;
        int ticks, unattended, home, away, owner = -1, kicker = -1, pickupDelay, held;
        int passes, shots, interceptions;
        /** ticks left of the party after a goal */
        int pause;
        final MatchMoves body = new MatchMoves(this);
        boolean passInFlight;
        double playerKickDistance, playerKickHeight, curve;

        Game(ServerLevel city) { this(city, Venue.PRACTICE); }

        /** not null: the lineups are these cards, and somebody waits for the result */
        final Special special;
        final int length;

        Game(ServerLevel city, Venue venue) { this(city, venue, null); }
        Game(ServerLevel city, Venue venue, Special special) {
            this.venue = venue; this.special = special; length = special == null ? MATCH_TICKS : special.length;
            if (special != null) { homeClub = Special.club(special.homeCards); awayClub = Special.club(special.awayCards); }
            ball = spot(KICKOFF_SLOT).add(.55, 0, 0);
            int reach = venue.turn == 0 ? 6 : 6 + (venue.maxX - venue.minX) / 2;
            for (int x = (venue.minX - (venue.turn == 0 ? 6 : 0)) >> 4; x <= (venue.maxX + (venue.turn == 0 ? 6 : 0)) >> 4; x++)
                for (int z = (venue.minZ - reach) >> 4; z <= (venue.maxZ + reach) >> 4; z++)
                    city.getChunk(x, z);
            for (var npc : city.getEntitiesOfClass(NapoliResident.class, venue.arena, n -> n.entityTags().contains(ACTOR))) npc.discard();
            for (var item : city.getEntitiesOfClass(ItemEntity.class, venue.arena, n -> n.entityTags().contains(BALL))) item.discard();
            for (var display : city.getEntitiesOfClass(Display.ItemDisplay.class, venue.arena, n -> n.entityTags().contains(BALL))) display.discard();
            refreshKeepers();
            for (int i = 0; i < team.length; i++) spawn(city, i);
            marker = SportBall.create(city, "palla_calcio", .23f);
            showBall();
            marker.addTag(BALL);
            city.addFreshEntity(marker);
            setOwner(KICKOFF_SLOT);
        }

        private void configureLeague(CityLeague.Fixture fixture) {
            leagueId = fixture.id();
            homeClub = fixture.home();
            awayClub = fixture.away();
            refreshKeepers();
            home = fixture.homeGoals();
            away = fixture.awayGoals();
            ticks = fixture.elapsed();
            for (int slot = 0; slot < team.length; slot++) {
                var saved = fixture.players().get(FootballCardBook.npcId(leagueClub(slot), slot % XI));
                if (saved != null) {
                    var match = npcStats[slot];
                    match.goals = saved.goals();
                    match.passes = saved.passes();
                    match.recoveries = saved.recoveries();
                    match.assists = saved.profile().assists();
                    match.leagueTicks = saved.ticks();
                }
                team[slot].setCustomName(Component.literal(npcName(slot)));
                team[slot].setEmploymentAppearance(NapoliResident.Role.FOOTBALL_PLAYER, FootballCardBook.variant(leagueClub(slot), slot % XI));
                team[slot].setItemSlot(EquipmentSlot.CHEST, matchShirt(slot));
                shape(slot);
            }
        }

        private String leagueClub(int slot) { return slot < XI ? homeClub : awayClub; }

        private void refreshKeepers() {
            if (special != null) { keepers[0] = special.card(0).keeperRatings(); keepers[1] = special.card(XI).keeperRatings(); if (keepers[0] != null && keepers[1] != null) return; }
            keepers[0] = FootballKeeperRatings.forClub(homeClub, FootballCardBook.npcOverall(homeClub, 0) + grown(0));
            keepers[1] = FootballKeeperRatings.forClub(awayClub, FootballCardBook.npcOverall(awayClub, 0) + grown(XI));
        }

        FootballKeeperRatings keeper(int slot) {
            return slot % XI == 0 && players[slot] == null ? keepers[slot / XI] : null;
        }

        private FootballCards.Profile npcProfile(int slot) {
            if (special != null) { var c = special.card(slot); return new FootballCards.Profile(c.name(), c.role(), c.overall(), npcStats[slot].assists, c.identity()); }
            var who = FootballCardBook.npc(leagueClub(slot), slot % XI, npcStats[slot].assists); int up = grown(slot); if (up == 0) return who;
            var better = who.identity().ratings().stream().map(r -> Math.min(97, r + up)).toList();
            return new FootballCards.Profile(who.name(), who.role(), Math.min(97, who.overall() + up), who.assists(), new FootballCards.Identity(who.identity().country(), who.identity().portrait(), better));
        }
        /** the points a player of the championship has gained by playing: his next card shows them */
        private int grown(int slot) { return leagueId.isEmpty() || !(marker.level() instanceof ServerLevel city) ? 0 : city.getAttachedOrElse(LEARNED, java.util.Map.of()).getOrDefault(FootballCardBook.npcId(leagueClub(slot), slot % XI), 0) / 10; }
        /** a match makes better whoever did something in it, as much as his character wants to learn and his body lets him */
        private void learn(ServerLevel city) {
            var all = new java.util.HashMap<>(city.getAttachedOrElse(LEARNED, java.util.Map.of()));
            for (int slot = 0; slot < players.length; slot++) if (players[slot] == null) {
                var s = npcStats[slot]; int did = Math.min(12, 1 + s.goals * 3 + s.assists * 2 + s.passes / 6 + s.recoveries / 3), most = Math.max(0, Math.min(80, (94 - FootballCardBook.npcOverall(leagueClub(slot), slot % XI)) * 10));
                all.merge(FootballCardBook.npcId(leagueClub(slot), slot % XI), Math.min(most, Math.round(did * temper(slot).work)), (a, b) -> Math.min(most, a + b));
            }
            city.setAttached(LEARNED, java.util.Map.copyOf(all));
        }

        private int look(int slot) {
            if (special != null) { var parts = special.card(slot).identity().portrait().split("/"); if (parts.length > 1 && parts[0].equals("football")) return Integer.parseInt(parts[1]); }
            return FootballCardBook.variant(leagueClub(slot), slot % XI);
        }
        /** the cards run as fast as they say, without breaking the balance of the match */
        private int legs(int slot) { int role = npcPace(slot % XI) + Math.round((build(slot).pace - 91) * .4f + grown(slot) * .35f); return special == null ? role : role + (int) Math.round((special.card(slot).ratings().pace() - 65) * .35); }

        private final Build[] builds = new Build[FootballLineup.TOTAL]; private final Temper[] tempers = new Temper[FootballLineup.TOTAL];
        /** body from the numbers of his card, character from who he is */
        private void shape(int slot) {
            var who = npcProfile(slot); int seed = who.name().hashCode(); builds[slot] = Build.of(FootballStats.Ratings.fromSnapshot(who.identity().ratings()), seed); tempers[slot] = Temper.of(seed * 31 + 5);
            if (slot % XI == 0 && builds[slot] != Build.POWERFUL) builds[slot] = Build.LANKY; if (team[slot] != null) Physique.dress(team[slot], builds[slot]);
        }
        Build build(int slot) { return builds[slot] == null ? Build.ATHLETIC : builds[slot]; }
        private Temper temper(int slot) { return tempers[slot] == null ? Temper.COOL : tempers[slot]; }

        private String npcName(int slot) { return npcProfile(slot).name(); }

        private ItemStack matchShirt(int slot) {
            return FootballKits.shirt(leagueClub(slot), slot >= XI, slot % XI == 0);
        }

        private void spawn(ServerLevel city, int slot) {
            if (npcStats[slot] == null) npcStats[slot] = new NpcMatchStats();
            var npc = NapoliResident.spawn(city, NapoliResident.Role.FOOTBALL_PLAYER, BlockPos.containing(venue.world(spot(slot))), faceGoal(slot));
            npc.addTag(ACTOR);
            npc.setEmploymentAppearance(NapoliResident.Role.FOOTBALL_PLAYER, look(slot));
            npc.setNoAi(true);
            npc.setPermanentlyInvulnerable(true);
            npc.setCustomName(Component.literal(npcName(slot)));
            npc.setCustomNameVisible(true);
            npc.setItemSlot(EquipmentSlot.CHEST, matchShirt(slot));
            team[slot] = npc;
            shape(slot);
            motion[slot] = Vec3.ZERO;
        }

        int slotOf(ServerPlayer p) {
            for (int slot = 0; slot < players.length; slot++)
                if (players[slot] != null && players[slot].player == p) return slot;
            return -1;
        }

        boolean controls(ServerPlayer p) { return slotOf(p) >= 0; }

        Seat seat(ServerPlayer p) { return players[slotOf(p)]; }

        boolean substitute(ServerPlayer p, int side) { return substitute(p, side, false); }

        /** goal: between the posts, whatever his role */
        boolean substitute(ServerPlayer p, int side, boolean goal) {
            Position role = FootballPractice.position(p);
            int preferred = goal ? 0 : switch (role) {
                case ATTACCANTE -> 4;
                case CENTROCAMPISTA -> 2;
                case DIFENSORE -> 1;
            };
            int slot = FootballLineup.available(preferred, side, index -> players[index] != null);
            return slot >= 0 && sit(p, slot);
        }
        boolean sit(ServerPlayer p, int slot) {
            if (players[slot] != null) return false;
            Vec3 at = position(slot);
            Seat seat = new Seat(p);
            players[slot] = seat;
            body.free(slot);
            if (!leagueId.isEmpty()) {
                var fixture = CityLeague.fixture(p.level(), leagueId);
                var saved = fixture == null ? null : fixture.players().get(p.getUUID().toString());
                if (saved != null) {
                    seat.goals = saved.goals();
                    seat.completedPasses = saved.passes();
                    seat.recoveries = saved.recoveries();
                    seat.assists = saved.profile().assists();
                    seat.leagueTicks = saved.ticks();
                }
            }
            if (assistSlot == slot || assistReceiver == slot) assistSlot = -1;
            if (kicker == slot) kicker = -1;
            if (team[slot] != null) team[slot].discard();
            team[slot] = null;
            teleport(p, BlockPos.containing(venue.world(at)), faceGoal(slot));
            if (owner == slot) held = 0;
            return true;
        }

        void restoreNpc(ServerLevel city, ServerPlayer player) {
            int slot = slotOf(player);
            if (slot < 0) return;
            saveLeague(city);
            if (owner == slot) setOwner(-1);
            if (kicker == slot) kicker = -1;
            if (assistSlot == slot || assistReceiver == slot) assistSlot = -1;
            players[slot] = null;
            spawn(city, slot);
        }

        Vec3 position(int index) {
            if (players[index] != null) return where(players[index].player);
            return team[index] == null ? spot(index) : where(team[index]);
        }

        Vec3 where(net.minecraft.world.entity.Entity actor) { return venue.field(actor.position()); }
        Vec3 look(ServerPlayer p) { return venue.fieldWay(flat(p.getLookAngle())).normalize(); }
        private float faceGoal(int slot) { return yaw(venue.worldWay(new Vec3(slot < XI ? 1 : -1, 0, 0))); }
        private void showBall() {
            var at = venue.world(ball);
            roll.move(marker, new Vec3(at.x, at.y + .24, at.z), .24);
        }

        Vec3 movement(int index) {
            return players[index] == null ? motion[index] : players[index].movement;
        }

        int requestPass(ServerPlayer p) {
            int slot = slotOf(p);
            if (owner < 0 || owner == slot || (owner < XI) != (slot < XI)) return 0;
            Seat request = players[slot];
            if (ticks < request.requestUntil) return 0;
            request.requestUntil = ticks + 45;
            if (players[owner] != null) say(players[owner].player, "teammate_requests", p.getDisplayName());
            return 1;
        }

        int skill(ServerPlayer p, SportAction.Move move) {
            int slot = slotOf(p);
            if (slot < 0 || owner != slot || !inside(where(p))) return 0;
            Seat seat = players[slot];
            int staminaCost = switch (move) {
                case ROULETTE -> 20;
                case FEINT -> 10;
                case SIDE_STEP -> 14;
                default -> throw new IllegalArgumentException("Not a dribbling move: " + move);
            };
            if (seat.stamina < staminaCost || ticks < seat.protectedUntil) return 0;
            seat.stamina -= staminaCost;
            seat.protectedUntil = ticks + move.ticks + FootballRatings.skillProtection(dribbling(p));
            Vec3 forward = flat(p.getLookAngle()).normalize();
            boolean left = p.isShiftKeyDown();
            float angle = move == SportAction.Move.FEINT ? .60f : move == SportAction.Move.SIDE_STEP ? 1.57f : 1.12f;
            Vec3 sidestep = forward.yRot(left ? angle : -angle)
                    .scale(move == SportAction.Move.FEINT ? .30 : move == SportAction.Move.SIDE_STEP ? .46 : .52);
            seat.dribbleStarted = ticks;
            seat.dribbleEnds = ticks + move.ticks;
            seat.dribbleAngle = (left ? 1 : -1) * (move == SportAction.Move.ROULETTE ? (float) (Math.PI * 2) : angle);
            p.push(sidestep.x, move == SportAction.Move.ROULETTE ? .08 : .02, sidestep.z);
            p.syncVelocity = true;
            SportAction.play(p, move, left);
            return 1;
        }

        int tryInterception(ServerPlayer player) {
            int slot = slotOf(player);
            Seat seat = players[slot];
            if (seat.stamina < 8 || ticks < seat.nextInterception
                    || owner >= 0 && (owner < XI) == (slot < XI) || kicker >= 0 && (kicker < XI) == (slot < XI)) return 0;
            if (owner >= 0 && players[owner] != null && !playerDuel(players[owner], slot)) return 0;
            seat.nextInterception = ticks + 16;
            seat.stamina -= 8;
            body.play(slot, SportAction.Move.TACKLE, false);
            Vec3 toBall = flat(ball.subtract(where(player)));
            double range = FootballRatings.interceptionRange(defending(player));
            if (toBall.lengthSqr() > range * range || Math.abs(player.getY() - ball.y) > 1.3
                    || toBall.lengthSqr() > .16 && look(player).dot(toBall.normalize()) < FootballRatings.minimumFacing(defending(player))) {
                say(player, "intercept_missed");
                return 0;
            }
            interceptions++;
            if(owner>=0||kicker>=0)seat.recoveries++;
            setOwner(slot);
            return 1;
        }

        boolean playerKick(ServerPlayer p, Kick shot) {
            int slot = slotOf(p);
            if (slot < 0 || owner != slot || !inside(where(p))) return false;
            Seat seat = players[slot];
            Vec3 facing = look(p);
            if (facing.lengthSqr() < .01) return false;
            if (body.striking()) return false;
            if (shot == Kick.CROSS) {
                seat.stamina = Math.max(0, seat.stamina - 4);
                double ahead = ((slot < XI ? venue.maxX : venue.minX) - ball.x) * (slot < XI ? 1 : -1);
                if (ahead < 46) { body.cross(slot); return true; }
                Vec3 far = ball.add(facing.scale(24));
                body.strike(slot, SportAction.Move.CROSS, false, facing, () -> { contactSound(p, false); passes++; kick(far.subtract(ball), .85); velocity = body.loft(far, .5, .85); passInFlight = true; });
                return true;
            }
            Vec3 way = facing;
            // the hands of a keeper throw, the foot of everybody else needs a moment to arrive at the ball
            var move = shot == Kick.PASS && body.hands ? SportAction.Move.GOAL_THROW : SportAction.Move.valueOf(shot.name());
            body.strike(slot, move, false, way, () -> { contactSound(p, shot == Kick.PASS); release(p, seat, slot, way, shot); });
            return true;
        }

        /** the ball leaves the foot of the player */
        private void release(ServerPlayer p, Seat seat, int slot, Vec3 facing, Kick shot) {
            double lift = Math.clamp(-p.getXRot() - 4, 0, 30) * .016;
            if (shot != Kick.PASS) {
                shots++;
                seat.shots++;
                int rating = shooting(p);
                double fitnessBoost = FootballRatings.shotBoost(rating);
                facing = aimShot(slot, facing, rating);
                if (seat.stamina < 12) fitnessBoost -= .16;
                seat.stamina = Math.max(0, seat.stamina - 5);
                switch (shot) {
                    case DRIVE -> { kick(facing, 1.08 + fitnessBoost); velocity = velocity.add(0, lift, 0); }
                    case CURL -> {
                        double bend = where(p).z > venue.midZ() ? 1 : -1;
                        kick(facing.yRot((float) (-bend * .13)), .92 + fitnessBoost);
                        curve = bend * .036;
                        velocity = velocity.add(0, .13 + lift, 0);
                    }
                    case CHIP -> {
                        kick(facing, .73 + fitnessBoost * .6);
                        velocity = velocity.add(0, .43, 0);
                    }
                    default -> throw new IllegalStateException("Unexpected shot " + shot);
                }
            } else {
                Vec3 target = null;
                int passing = passing(p);
                double best = FootballRatings.passAlignment(passing);
                double range = FootballRatings.passRange(passing);
                int first = slot < XI ? 0 : XI;
                for (int i = first; i < first + XI; i++) {
                    if (i == slot) continue;
                    Vec3 to = position(i).subtract(ball);
                    double alignment = flat(to).normalize().dot(facing);
                    if (alignment <= best || to.lengthSqr() > range * range) continue;
                    best = alignment;
                    target = position(i);
                }
                if (target == null) { passes++; kick(facing, .64); }
                else pass(target);
                passInFlight = true;
            }
        }

        /** the player goes down on the grass: he takes the ball clean, or stays there for a second */
        int playerSlide(ServerPlayer p) {
            int slot = slotOf(p);
            Seat seat = players[slot];
            if (seat.stamina < 14 || ticks < seat.nextInterception || owner >= 0 && owner < XI == slot < XI || !p.onGround()) return 0;
            seat.stamina -= 14;
            seat.nextInterception = ticks + 44;
            Vec3 way = look(p), push = venue.worldWay(way.scale(.72));
            p.setDeltaMovement(push.x, .02, push.z);
            p.syncVelocity = true;
            p.setSprinting(false);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 24, 3, false, false, false));
            body.slide(slot, way);
            return 1;
        }

        void recovered(int slot) {
            if (players[slot] == null) npcStats[slot].recoveries++;
            else players[slot].recoveries++;
        }

        Vec3 aimShot(int slot, Vec3 facing, int rating) {
            double goalX = slot < XI ? venue.maxX + 1 : venue.minX;
            double centreZ = venue.midZ() + .5;
            double keeperZ = position(slot < XI ? XI : 0).z;
            double targetZ = centreZ + (keeperZ >= centreZ ? -1.85 : 1.85);
            Vec3 towardsGoal = flat(new Vec3(goalX, ball.y, targetZ).subtract(ball));
            if (towardsGoal.horizontalDistanceSqr() > 33 * 33 || facing.dot(towardsGoal.normalize()) < .78)
                return facing;
            return facing.lerp(towardsGoal.normalize(), FootballRatings.aimAssist(rating)).normalize();
        }

        /** one twentieth of a second of football */
        void step() {
            body.always();
            driveTeams();
            playBall();
            if (pickupDelay > 0) pickupDelay--;
        }

        boolean tick(ServerLevel city) {
            for (Seat seat : players) {
                if (seat == null) continue;
                ServerPlayer p = seat.player;
                if (city.getServer().getPlayerList().getPlayer(p.getUUID()) != p || p.level() != city || !p.isAlive()
                        || !venue.arena.contains(p.position()) || Carabinieri.isJailed(p) || p.isSpectator()) {
                    restoreNpc(city, p);
                } else {seat.tick(where(p));seat.leagueTicks++;}
            }
            if (special != null && slotOf(special.player) < 0) { over(new Outcome(false, home, away, 0, 0, 0, 0, 0)); removeActors(); return false; }
            boolean audience = false;
            for (ServerPlayer p : city.players()) if (venue.arena.contains(p.position())) { audience = true; break; }
            unattended = audience ? 0 : unattended + 1;
            if (unattended > 100 || ticks >= length) {
                saveLeague(city);
                if (ticks >= length) finish(city);
                removeActors();
                return false;
            }
            if (!audience) return true;
            ticks++;
            if (!leagueId.isEmpty()) {
                for (int slot = 0; slot < players.length; slot++)
                    if (players[slot] == null) npcStats[slot].leagueTicks++;
                if (ticks % 200 == 0) saveLeague(city);
            }
            step();
            showBall();
            if (ticks % 20 == 0) hud(city);
            if (ticks % 5 == 0) {
                for (int slot = 0; slot < players.length; slot++) {
                    Seat seat = players[slot];
                    if (seat == null || !inside(where(seat.player))
                            || !net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(seat.player, FootballControls.TYPE)) continue;
                    boolean homeSide = slot < XI;
                    int situation = owner < 0 ? (kicker >= 0 && (kicker < XI) == homeSide ? FootballControls.TEAM_PASS : FootballControls.FREE)
                            : owner == slot ? FootballControls.YOURS
                            : (owner < XI) == homeSide ? FootballControls.TEAM : FootballControls.OPPONENT;
                    var controls=new FootballControls(situation,
                            Math.clamp((int)(100*seat.stamina/capacity(seat.player)),0,100),!homeSide);
                    if(!controls.equals(seat.lastControls)||ticks-seat.controlsSentAt>=10){
                        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(seat.player,controls);
                        seat.lastControls=controls;
                        seat.controlsSentAt=ticks;
                    }
                }
            }
            return true;
        }

        void removeActors() {
            for (var npc : team) if (npc != null) npc.discard();
            marker.discard();
        }

        private void saveLeague(ServerLevel city) {
            if (leagueId.isEmpty()) return;
            var roster = new java.util.HashMap<String, CityLeague.Participant>();
            for (int slot = 0; slot < players.length; slot++) {
                int side = slot < XI ? 0 : 5;
                var seat = players[slot];
                if (seat != null) {
                    roster.put(seat.player.getUUID().toString(), new CityLeague.Participant(side, seat.leagueTicks,
                            seat.goals, seat.completedPasses, seat.recoveries, cardProfile(seat.player, seat.assists)));
                } else {
                    var npc = npcStats[slot];
                    if (npc.leagueTicks > 0) roster.put(FootballCardBook.npcId(leagueClub(slot), slot % XI),
                            new CityLeague.Participant(side, npc.leagueTicks, npc.goals, npc.passes, npc.recoveries, npcProfile(slot)));
                }
            }
            CityLeague.progress(city, leagueId, home, away, ticks, roster);
        }

        private void driveTeams() {
            Vec3 projected = ball.add(velocity.scale(7));
            int homePress = nearest(0, projected, -1);
            int awayPress = nearest(XI, projected, -1);
            int homeCover = nearest(0, projected, homePress);
            int awayCover = nearest(XI, projected, awayPress);
            for (int slot = 0; slot < team.length; slot++) {
                var npc = team[slot];
                if (npc == null) continue;
                if (body.busy(slot)) { body.carry(slot); continue; }
                if (npc.getY() != venue.y && pause == 0) npc.setPos(npc.getX(), venue.y, npc.getZ());
                int role = slot % XI, direction = slot < XI ? 1 : -1;
                var keeper = keeper(slot);
                boolean inPossession = owner >= 0 && (owner < XI) == (slot < XI);
                Vec3 base = spot(slot), pos = where(npc), target;
                double speed = .17;
                Vec3 errand = body.errand(slot);
                if (errand != null) {
                    target = errand;
                    speed = .29;
                } else if (pause > 0) {
                    target = base;
                    speed = .13;
                } else if (slot == owner && body.hands) {
                    target = pos.add(direction * 2, 0, 0);
                    speed = .07;
                } else if (body.waiting() && slot == (slot < XI ? homePress : awayPress)) {
                    // keep the distance from a ball that is about to be put back in play
                    Vec3 away = flat(pos.subtract(ball));
                    target = ball.add((away.lengthSqr() < .01 ? new Vec3(-direction, 0, 0) : away.normalize()).scale(5));
                } else if (slot == owner) {
                    // Carry into the available lane before looking to pass or shoot.
                    int opponent = slot < XI ? awayPress : homePress;
                    Vec3 defender = opponent < 0 ? null : position(opponent);
                    double lane = defender != null && defender.distanceToSqr(pos) < 36 ? (pos.z < defender.z ? -4 : 4) : 0;
                    // along the line there is nowhere to go: inside
                    if (Math.abs(pos.z - venue.midZ() - .5) > 14) lane = -Math.signum(pos.z - venue.midZ() - .5) * 4;
                    target = pos.add(direction * 6, 0, lane);
                    double left = (slot < XI ? venue.maxX : venue.minX) + .5 - pos.x;
                    // near the box he points at the goal
                    if (Math.abs(left) < 34 && lane == 0) target = pos.add(flat(new Vec3(left, 0, venue.midZ() + .5 - pos.z)).normalize().scale(6));
                    speed = .30;
                } else if (role == 0) {
                    double depth = (projected.x - base.x) * direction;
                    target = owner < 0 && depth > -1 && depth < 7 && Math.abs(projected.z - base.z) < 6
                            ? projected : base.add(direction * Math.clamp((ball.x - base.x) * direction * .07, 0, 4),
                            0, Math.clamp((ball.z - base.z) * keeper.laneTracking(), -4, 4));
                    // once the ball is struck there is no time left to run: he has to throw himself
                    speed = owner < 0 && velocity.x * direction < -.45 ? .08 : .21;
                } else if (!inPossession && slot == (slot < XI ? homePress : awayPress)) {
                    target = projected;
                    speed = .27 + .02 * temper(slot).press;
                } else if (!inPossession && owner >= 0 && slot == (slot < XI ? homeCover : awayCover)) {
                    double depth = Math.max(12, (ball.x - ownGoal(slot)) * direction - 7);
                    double side = Math.clamp((venue.midZ() + .5 - ball.z) * .45, -5, 5);
                    target = new Vec3(ownGoal(slot) + direction * depth, venue.y, ball.z + side);
                    speed = .23;
                } else if (inPossession) {
                    target = supportLane(slot);
                    speed = .22;
                } else {
                    double advance = (ball.x - venue.midX() - .5) * .38;
                    double depth = (base.x + advance - ownGoal(slot)) * direction;
                    double width = (base.z - venue.midZ() - .5) * .72;
                    double shift = (ball.z - venue.midZ() - .5) * .35;
                    target = new Vec3(ownGoal(slot) + direction * Math.max(14, depth),
                            venue.y, venue.midZ() + .5 + width + shift);
                }
                target = new Vec3(Math.clamp(target.x, venue.minX + 1.5, venue.maxX - .5),
                        venue.y, Math.clamp(target.z, venue.minZ + 1.5, venue.maxZ - .5));
                // Sprint speeds for the CPU mirror its positional strengths.
                speed *= .86 + FootballRatings.paceBonus(keeper == null ? legs(slot) : keeper.speed());
                Vec3 delta = flat(target.subtract(pos));
                Vec3 desired = delta.normalize().scale(Math.min(speed, delta.horizontalDistance() * .22));
                Vec3 movement = motion[slot].lerp(desired, keeper == null ? .24 : .24 + (keeper.reflexes() - 75) * .003);
                motion[slot] = movement;
                npc.move(net.minecraft.world.entity.MoverType.SELF, venue.worldWay(movement));
                Vec3 facing = movement.horizontalDistanceSqr() > .0025 ? movement : flat(ball.subtract(pos));
                if (facing.lengthSqr() > .01) {
                    float angle = yaw(venue.worldWay(facing));
                    float turn = Math.clamp(net.minecraft.util.Mth.wrapDegrees(angle - npc.getYRot()), -12f, 12f);
                    npc.setYRot(npc.getYRot() + turn);
                    npc.setYBodyRot(npc.getYRot());
                    npc.setYHeadRot(npc.getYRot());
                }
            }
        }

        private int nearest(int first, Vec3 target, int excluded) {
            int closest = -1;
            double distance = Double.POSITIVE_INFINITY;
            for (int i = first + 1; i < first + XI; i++) {
                if (i == excluded || team[i] == null) continue;
                double candidate = flat(position(i).subtract(target)).lengthSqr();
                if (candidate < distance) {
                    distance = candidate;
                    closest = i;
                }
            }
            return closest;
        }

        private double ownGoal(int slot) {
            return (slot < XI ? venue.minX : venue.maxX) + .5;
        }

        private Vec3 supportLane(int slot) {
            var shape = FootballLineup.position(slot);
            int sign = slot < XI ? 1 : -1;
            double depth = (ball.x - ownGoal(slot)) * sign;
            double forward = switch (shape.line()) {
                case KEEPER -> -24;
                case DEFENSE -> -12;
                case MIDFIELD -> 3;
                case ATTACK -> 15;
            };
            Vec3 base = spot(slot);
            // the front men run behind the defence, the others come along
            double hold = switch (shape.line()) { case ATTACK -> .18; case MIDFIELD -> .32; default -> .42; };
            double depthLimit = switch (shape.line()) { case ATTACK -> venue.maxX - venue.minX - 9; case MIDFIELD -> venue.maxX - venue.minX - 18; default -> 52; };
            double preferred = (base.x - ownGoal(slot)) * sign;
            double x = ownGoal(slot) + sign * Math.clamp(preferred * hold + (depth + forward) * (1 - hold), 12, depthLimit);
            double z = base.z + (ball.z - venue.midZ() - .5) * .20;
            // the ball is on the wing near the goal: into the box, one to each post
            if (shape.line() == FootballLineup.Line.ATTACK && depth > venue.maxX - venue.minX - 34 && Math.abs(ball.z - venue.midZ() - .5) > 8)
                { z = venue.midZ() + .5 + (slot % 2 == 0 ? 2.2 : -2.6); x = ownGoal(slot) + sign * (venue.maxX - venue.minX - 8.5); }
            Vec3 best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int offset : new int[]{0, -5, 5}) {
                Vec3 target = new Vec3(x, venue.y, Math.clamp(z + offset, venue.minZ + 2, venue.maxZ - 1));
                double score = -Math.abs(offset) * .15;
                for (int foe = slot < XI ? XI : 0; foe < (slot < XI ? team.length : XI); foe++)
                    if (segmentDistance(position(foe), ball, target) < 3) score -= 3;
                if (target.distanceToSqr(ball) < 36) score -= 4;
                int first = slot < XI ? 0 : XI;
                for (int teammate = first + 1; teammate < first + XI; teammate++)
                    if (teammate != slot && target.distanceToSqr(position(teammate)) < 12) score -= 3;
                if (score > bestScore) {
                    bestScore = score;
                    best = target;
                }
            }
            return best;
        }

        void playBall() {
            if (pause > 0) {
                // the ball lies in the net while they celebrate
                velocity = flat(velocity).scale(.6).add(0, velocity.y - .036, 0);
                ball = ball.add(velocity);
                double line = ball.x > venue.midX() ? venue.maxX + .5 : venue.minX + .5, out = Math.signum(line - venue.midX());
                ball = new Vec3(line + out * Math.clamp((ball.x - line) * out, .25, 1.1), Math.max(venue.y, ball.y), ball.z);
                if (--pause == 0) body.kickoff();
                return;
            }
            if (body.dead()) return;
            if (owner >= 0) {
                Vec3 pos = position(owner);
                int direction = owner < XI ? 1 : -1;
                Seat carrier = players[owner];
                Vec3 travel = carrier != null ? look(carrier.player) : motion[owner];
                if (carrier == null && body.facing(owner) != null) travel = body.facing(owner);
                if (travel.lengthSqr() < .0025) travel = new Vec3(direction, 0, 0);
                if (carrier != null && ticks < carrier.dribbleEnds) {
                    float phase = (float) (ticks - carrier.dribbleStarted) / (carrier.dribbleEnds - carrier.dribbleStarted);
                    float turn = Math.abs(carrier.dribbleAngle) > Math.PI ? phase : (float) Math.sin(phase * Math.PI);
                    travel = travel.yRot(carrier.dribbleAngle * turn);
                }
                ball = new Vec3(pos.x, venue.y, pos.z).add(travel.normalize().scale(.62));
                held++;
                if (body.hands) ball = body.held(owner, travel.normalize());
                if (body.swing()) return;
                if (body.hands) {
                    // a keeper does not hold it for ever
                    if (carrier == null ? held > 34 && !body.busy(owner) : held > 160) keeperThrow();
                    return;
                }
                for (int i = owner < XI ? XI : 0; i < (owner < XI ? team.length : XI); i++) {
                    if (held > (carrier == null ? 24 : 18) && players[i] == null && body.mayTake(i) && (carrier != null
                            ? playerDuel(carrier, i) : ball.distanceToSqr(position(i)) < .62
                                    && travel.normalize().dot(flat(position(i).subtract(pos)).normalize()) > .55
                                    && flat(motion[i]).dot(flat(pos.subtract(position(i)))) > .015)) {
                        if (carrier == null && body.dribbles(owner)) return;
                        interceptions++;
                        npcStats[i].recoveries++;
                        body.play(i, SportAction.Move.TACKLE, false);
                        setOwner(i);
                        return;
                    }
                }
                if (carrier == null) {
                    if (held >= 9 && held % 3 == 0) npcKick();
                } else if (!inside(pos)) {
                    setOwner(-1);
                }
                return;
            }
            Vec3 previous = ball;
            ball = ball.add(velocity);
            if (kicker >= 0 && players[kicker] != null) {
                playerKickDistance += velocity.horizontalDistance();
                playerKickHeight = Math.max(playerKickHeight, ball.y - venue.y);
            }
            double vertical = velocity.y;
            if (ball.y > venue.y || vertical > 0) vertical -= .036;
            if (ball.y < venue.y) {
                ball = new Vec3(ball.x, venue.y, ball.z);
                vertical = vertical < -.18 ? -vertical * .28 : 0;
            }
            velocity = flat(velocity).yRot((float) curve).scale(ball.y > venue.y ? .992 : .978).add(0, vertical, 0);
            curve *= .94;
            if (body.flying(previous)) return;
            if (!inside(ball)) {
                int edge = ball.x <= venue.minX + .5 ? venue.minX : venue.maxX;
                double line = edge + .5;
                boolean crossed = (previous.x - line) * (ball.x - line) <= 0 && ball.x != previous.x;
                double z = crossed ? previous.z + (ball.z - previous.z) * (line - previous.x) / (ball.x - previous.x) : ball.z;
                double height = crossed ? previous.y + (ball.y - previous.y) * (line - previous.x) / (ball.x - previous.x) : ball.y;
                if (crossed && height < venue.y + venue.goalHeight && Math.abs(z - venue.midZ() - .5) < venue.goalHalfWidth) {
                    boolean homeScored = edge == venue.maxX;
                    if (homeScored) home++; else away++;
                    if (kicker >= 0 && (kicker < XI) == homeScored) {
                        if (players[kicker] == null) npcStats[kicker].goals++;
                        else players[kicker].goals++;
                        if (!passInFlight && assistSlot >= 0 && assistReceiver == kicker && ticks - assistAt <= 160) {
                            if (players[assistSlot] == null) npcStats[assistSlot].assists++;
                            else players[assistSlot].assists++;
                        }
                    }
                    int scorer = kicker;
                    var into = velocity;
                    setOwner(-1);
                    velocity = into;
                    body.goal(homeScored, scorer);
                } else if (!body.out(previous)) {
                    ball = new Vec3(Math.clamp(ball.x, venue.minX + 1, venue.maxX),
                            venue.y, Math.clamp(ball.z, venue.minZ + 1, venue.maxZ));
                    velocity = Vec3.ZERO;
                    kicker = -1;
                    assistSlot = -1;
                }
                return;
            }
            if (pickupDelay >= 5) return;
            int best = -1;
            double closest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < team.length; i++) {
                if (pickupDelay > 0 && i == kicker || !body.mayTake(i)) continue;
                Vec3 position = position(i);
                var keeper = keeper(i);
                double reach = keeper != null ? keeper.reachHeight() : i % XI == 0 ? 1.7
                        : players[i] == null ? .7 : FootballRatings.controlHeight(dribbling(players[i].player));
                if (Math.min(previous.y, ball.y) > position.y + reach) continue;
                double distance = segmentDistance(position, previous, ball);
                double radius = keeper == null ? .90 : keeper.reachRadius();
                // a pass is cut out by who stands on its way, not by who is near it
                if (keeper == null && players[i] == null && passInFlight && kicker >= 0 && (kicker < XI) != (i < XI) && velocity.horizontalDistance() > .3) radius = .28;
                if (distance < radius && distance < closest) { closest = distance; best = i; }
            }
            if (best >= 0) {
                int passer = passInFlight && kicker >= 0 && kicker != best && (best < XI) == (kicker < XI) ? kicker : -1;
                if (passer >= 0) {
                    if (players[passer] == null) npcStats[passer].passes++;
                    else players[passer].completedPasses++;
                }
                if (kicker >= 0 && (best < XI) != (kicker < XI)) {
                    interceptions++;
                    if (players[best] == null) npcStats[best].recoveries++;
                    else players[best].recoveries++;
                }
                double pace = velocity.horizontalDistance();
                boolean gathered = best % XI == 0 && (keeper(best) != null ? passer < 0 : Math.abs(ball.x - ownGoal(best)) < 16.5);
                setOwner(best);
                if (gathered) {
                    body.hands = true;
                    if (pace > .12) body.play(best, ball.y - venue.y > 1.4 ? SportAction.Move.CATCH_HIGH : SportAction.Move.CATCH_LOW, false);
                }
                if (passer >= 0) {
                    assistSlot = passer;
                    assistReceiver = best;
                    assistAt = ticks;
                }
            }
        }

        private static int npcPace(int role) {
            return role == 2 || role == 3 ? 67 : role == 1 ? 54 : 60;
        }

        private static int npcDefense(int role) { return FootballLineup.position(role).line() == FootballLineup.Line.DEFENSE ? 66 : 50; }

        private boolean playerDuel(Seat carrier, int opponent) {
            if (ticks < carrier.protectedUntil) return false;
            ServerPlayer p = carrier.player;
            Vec3 delta = flat(position(opponent).subtract(where(p)));
            if (delta.lengthSqr() > 1.1 * 1.1) return false;
            Vec3 facing = look(p);
            double angle = facing.dot(delta.normalize());
            if (angle < -.20 && ticks >= carrier.nextFoul && movement(opponent).dot(delta) < -.04) {
                carrier.protectedUntil = ticks + 38;
                carrier.nextFoul = ticks + 100;
                say(p, "foul");
                CityEffects.sound(p.level(),null, p.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_FLUTE.value(),
                        net.minecraft.sounds.SoundSource.PLAYERS, .8f, 1.65f);
            }
            double movingForward = carrier.movement.dot(delta.normalize());
            Seat challenger = players[opponent];
            int chasingPace = challenger == null ? npcPace(opponent % XI) : pace(challenger.player);
            if (chasingPace < pace(p) && carrier.movement.horizontalDistanceSqr() > .04
                    && carrier.movement.normalize().dot(movement(opponent).normalize()) > .65) return false;
            int defense = challenger == null ? npcDefense(opponent % XI) + Math.round((build(opponent).strength - 89) * .5f) : defending(challenger.player);
            double reach = FootballRatings.tackleDistance(defense, strength(p));
            return angle > .48 && delta.lengthSqr() < reach * reach
                    && movingForward > .025;
        }

        /** from the hands of the keeper: rolled to a free mate, or a long kick when nobody is */
        private void keeperThrow() {
            int slot = owner, sign = slot < XI ? 1 : -1;
            int mate = -1;
            double best = 7;
            for (int i = slot + 1; i < slot + XI; i++) {
                double length = flat(position(i).subtract(ball)).horizontalDistance(), free = 9;
                if (length < 6 || length > 26) continue;
                for (int foe = slot < XI ? XI : 0; foe < (slot < XI ? team.length : XI); foe++) free = Math.min(free, Math.sqrt(segmentDistance(position(foe), ball, position(i))));
                if (free > best * .35 && free > 2.4) { best = free / .35; mate = i; }
            }
            if (mate >= 0) {
                Vec3 to = position(mate).add(movement(mate).scale(8));
                body.strike(slot, SportAction.Move.GOAL_THROW, false, flat(to.subtract(ball)).normalize(), () -> { ball = new Vec3(ball.x, venue.y + 1.2, ball.z); contactSound(body.body(slot), true); pass(to); });
            } else {
                Vec3 to = new Vec3(venue.midX() + .5 + sign * 3, venue.y, venue.midZ() + .5 + (ticks % 19 - 9) * 1.3);
                body.strike(slot, SportAction.Move.CHIP, false, flat(to.subtract(ball)).normalize(), () -> { ball = new Vec3(ball.x, venue.y + .4, ball.z); contactSound(body.body(slot), false); kick(to.subtract(ball), 1); velocity = body.loft(to, 1.9, 1); });
            }
        }

        private void npcKick() {
            if (body.busy(owner) || body.striking()) return;
            int sign = owner < XI ? 1 : -1, goal = owner < XI ? venue.maxX + 1 : venue.minX;
            double distance = (goal - ball.x) * sign;
            // who thinks only of the goal tries from farther out, who plays for the others goes nearer first
            if (distance < 25 + temper(owner).shoot * 20 && Math.abs(ball.z - venue.midZ()) < 13 && owner % XI != 0) {
                var chance = team[owner].getRandom();
                int slot = owner;
                // low in the corner, half way up or under the bar; the farther the wilder
                double wild = (.25 + distance * .022) * (1 - temper(slot).calm * (ticks > length * .8 ? .5 : .2));
                Vec3 target = new Vec3(goal, venue.y, venue.midZ() + .5 + (chance.nextBoolean() ? 1 : -1) * venue.goalHalfWidth * (.35 + chance.nextDouble() * .6) + chance.nextGaussian() * wild);
                double height = chance.nextInt(3) == 0 ? 0 : Math.max(0, chance.nextDouble() * venue.goalHeight + chance.nextGaussian() * wild * .5), power = .92 + chance.nextDouble() * .2;
                boolean curl = chance.nextInt(4) == 0;
                shots++;
                npcStats[slot].shots++;
                body.strike(slot, curl ? SportAction.Move.CURL : SportAction.Move.DRIVE, false, flat(target.subtract(ball)).normalize(), () -> {
                    contactSound(team[slot], false);
                    double time = Math.max(3, flat(target.subtract(ball)).horizontalDistance() / power);
                    double bend = curl ? (chance.nextBoolean() ? 1 : -1) * .03 : 0;
                    kick(flat(target.subtract(ball)).yRot((float) (-bend * 4)), power);
                    curve = bend;
                    velocity = velocity.add(0, height < .15 ? 0 : height / time + .018 * (time - 1), 0);
                });
                return;
            }
            // from the wing: into the box, for whoever arrives
            if (distance < 24 && Math.abs(ball.z - venue.midZ() - .5) > 10 && owner % XI != 0) { body.cross(owner); return; }
            Vec3 target = null, over = null;
            boolean pressed = false;
            for (int foe = owner < XI ? XI : 0; foe < (owner < XI ? team.length : XI); foe++) pressed |= flat(position(foe).subtract(ball)).lengthSqr() < 7;
            // with grass in front he carries it on; with a man on him he gives it to whoever is free
            double best = owner % XI == 0 ? -12 : !pressed ? held < 70 ? 5 : 0 : held < 16 ? 1.5 : -7, bestOver = 0;
            best -= temper(owner).pass * 6;
            for (int i = owner < XI ? 0 : XI; i < (owner < XI ? XI : team.length); i++) {
                if (i == owner) continue;
                // a front man gets it in front of him, to run onto
                Vec3 receiver = position(i).add(movement(i).scale(7)).add(FootballLineup.position(i).line() == FootballLineup.Line.ATTACK ? sign * 3 : 0, 0, 0);
                Vec3 delta = receiver.subtract(ball);
                double length = delta.horizontalDistance();
                if (length < 4 || length > 29) continue;
                double score = delta.x * sign * .5 - length * .12 + Math.abs(delta.z) * .06;
                double open = score;
                Vec3 way = flat(delta).normalize();
                for (int foe = owner < XI ? XI : 0; foe < (owner < XI ? team.length : XI); foe++) {
                    Vec3 to = flat(position(foe).subtract(ball));
                    // who presses from the side or from behind does not close a pass that goes the other way
                    if (to.lengthSqr() < 5 && to.normalize().dot(way) < .55) continue;
                    double off = segmentDistance(position(foe), ball, receiver);
                    if (off < 1.1) { score = Double.NEGATIVE_INFINITY; break; }
                    else if (off < 3.25) score -= 6;
                }
                if (score == Double.NEGATIVE_INFINITY && length > 12 && i % XI != 0 && open > bestOver) { over = receiver; bestOver = open; }
                if (players[i] != null && ticks < players[i].requestUntil && score > -4) score += 10;
                if (score > best) { target = receiver; best = score; }
            }
            // now and then the long ball behind the defence is worth more than the easy one
            if (over != null && bestOver > 4 && pressed && team[owner].getRandom().nextInt(5) == 0) target = null;
            if (target != null) {
                int slot = owner;
                Vec3 to = target;
                body.strike(slot, SportAction.Move.PASS, false, flat(to.subtract(ball)).normalize(), () -> { contactSound(team[slot], true); pass(to); });
                for (Seat seat : players) if (seat != null) seat.requestUntil = 0;
            }
            else if (over != null && pressed && (held >= 18 || bestOver > 4)) {
                // nobody free along the grass: over their heads
                int slot = owner;
                Vec3 to = over;
                body.strike(slot, SportAction.Move.CHIP, false, flat(to.subtract(ball)).normalize(), () -> { contactSound(team[slot], false); passes++; kick(to.subtract(ball), .7); velocity = body.loft(to, 1.6, .7); passInFlight = true; });
            }
            else if (held >= (pressed ? 45 : 240)) {
                int slot = owner;
                Vec3 way = new Vec3(sign, 0, (venue.midZ() + .5 - ball.z) * .16).normalize();
                body.strike(slot, SportAction.Move.PASS, false, way, () -> { contactSound(team[slot], true); kick(way, .65); });
            }
        }

        void contactSound(net.minecraft.world.entity.LivingEntity actor, boolean pass) {
            if (actor == null || !(actor.level() instanceof ServerLevel city)) return;
            var spot = venue.world(ball);
            CityEffects.particles(city,net.minecraft.core.particles.ParticleTypes.POOF, spot.x, spot.y + .12, spot.z,
                    pass ? 1 : 3, .09, .03, .09, .015);
            CityEffects.sound(city,null, actor.blockPosition(), net.minecraft.sounds.SoundEvents.WOOL.hitSound().orElseThrow().value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, pass ? .42f : .75f, pass ? 1.15f : .78f);
        }

        void pass(Vec3 target) {
            passes++;
            Vec3 direction = target.subtract(ball);
            var keeper = keeper(owner);
            double power = keeper == null ? 1 : keeper.passPower();
            kick(direction, Math.clamp(direction.horizontalDistance() * .035 + .42, .58, 1.12) * power);
            passInFlight = true;
        }

        void kick(Vec3 direction, double speed) {
            body.kicked();
            passInFlight = false;
            kicker = owner;
            owner = -1;
            held = 0;
            pickupDelay = 6;
            curve = 0;
            velocity = flat(direction).normalize().scale(speed);
        }

        void setOwner(int next) {
            body.lost();
            pause = 0;
            assistSlot = -1;
            passInFlight = false;
            owner = next;
            curve = 0;
            held = 0;
            kicker = -1;
            velocity = Vec3.ZERO;
        }

        private void hud(ServerLevel city) {
            int seconds = (length - ticks + 19) / 20;
            String clock = seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
            Component score = Component.translatable("napuli.football.score", home, away, clock);
            if (special != null) score = Component.literal(special.home + " " + home + " – " + away + " " + special.away + " · " + clock);
            if(!leagueId.isEmpty()){var f=CityLeague.fixture(city,leagueId);if(f!=null)score=Component.literal(CityLeague.name(f.home())+" "+home+" – "+away+" "+CityLeague.name(f.away())+" · "+clock);}
            for (ServerPlayer p : city.players()) {
                if (!venue.arena.contains(p.position())) continue;
                p.sendOverlayMessage(owner >= 0 && players[owner] != null && players[owner].player == p ? score.copy().append("  ·  ")
                        .append(Component.translatable("napuli.football.possession")) : score);
            }
        }

        private void over(Outcome outcome) {
            LOAN.remove(special.player);
            if (special.player.isAlive() && !special.player.isRemoved()) special.end.accept(outcome);
        }
        private void finish(ServerLevel city) {
            if (special != null) {
                var p = special.player; var s = players[slotOf(p)];
                venue.watchFromStand(p);
                if (special.back != null) p.teleportTo(city, special.back.x, special.back.y, special.back.z, Set.of(), special.yaw, 0, true);
                over(new Outcome(true, home, away, s.goals, s.shots, s.completedPasses, s.recoveries, s.assists));
                return;
            }
            if(!leagueId.isEmpty()){saveLeague(city);learn(city);CityLeague.complete(city,leagueId);for(var p:city.players())CityLeague.claim(p);}
            for (Seat seat : players) {
                if (seat == null) continue;
                ServerPlayer p = seat.player;
                Career c = career(p);
                if(leagueId.isEmpty())p.setAttached(CAREER, new Career(c.matches() + 1, c.goals() + seat.goals, c.fitness(), c.trainingDay()));
                venue.watchFromStand(p);
            }
            for (ServerPlayer p : city.players()) if (venue.arena.contains(p.position())) say(p, "final", home, away);
        }
        private Vec3 spot(int slot) {
            var position = FootballLineup.position(slot);
            int direction = FootballLineup.home(slot) ? 1 : -1;
            int goal = FootballLineup.home(slot) ? venue.minX : venue.maxX;
            return new Vec3(goal + direction * (venue.maxX - venue.minX) * position.depth() + .5,
                    venue.y, venue.midZ() + .5 + direction * (venue.maxZ - venue.minZ) / 2.0 * position.lane());
        }

        private Vec3 mid() { return new Vec3(venue.midX() + .5, venue.y, venue.midZ() + .5); }
        private boolean inside(Vec3 pos) { return venue.inside(pos); }

    }

    static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }


    private static double segmentDistance(Vec3 point, Vec3 start, Vec3 end) {
        Vec3 segment = flat(end.subtract(start)), offset = flat(point.subtract(start));
        double length = segment.lengthSqr();
        double progress = length == 0 ? 0 : Math.clamp(offset.dot(segment) / length, 0, 1);
        return offset.subtract(segment.scale(progress)).lengthSqr();
    }
}
