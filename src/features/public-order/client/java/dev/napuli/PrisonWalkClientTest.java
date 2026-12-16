package dev.napuli;

import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

/** Integrated-client check of a real player's motion packets on both stair trips. */
public final class PrisonWalkClientTest {
    private static volatile boolean finished;
    private static int title, ticks, waiting;
    private static Vec3 previous, patrolStart, boardedAt;
    private static boolean transported, chamber, stairs, accompanied, admitted, yard;
    private static boolean inPrison, returned, unlocked, walkedOut, desk, sawStaff, nightShift;
    private static final PrisonWalk toKitchen=new PrisonWalk();
    private static int shift, startCash, nextOperation;

    public static void register() {
        if (!Boolean.getBoolean("napuli.prisonwalktest")) return;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (finished) { mc.stop(); return; }
            mc.options.pauseOnLostFocus=false;
            if (mc.player==null && ++waiting>3600) {
                Napuli.LOGGER.error("[ESCORT] Timed out on {}",mc.gui.screen());
                mc.stop();
                return;
            }
            if (mc.player==null && mc.gui.screen() instanceof TitleScreen && ++title==60) {
                Napuli.LOGGER.info("[ESCORT] Creating test world");
                var settings = new LevelSettings("Scorta", GameType.SURVIVAL,
                        new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("escort-"+System.currentTimeMillis(),settings,
                        SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(PrisonWalkClientTest::tick);
    }

    private static void tick(MinecraftServer server) {
        var city=server.getLevel(NapoliMap.LEVEL);
        if (finished || city==null || server.getPlayerList().getPlayers().isEmpty()) return;
        var p=server.getPlayerList().getPlayers().getFirst();
        if (ticks==0 && p.level()!=city) return;
        if (Boolean.getBoolean("napuli.policeresponsetest")) {
            finished=PoliceResponseClientTest.tick(server,p,++ticks);
            return;
        }
        if (Boolean.getBoolean("napuli.prisonvisittest")) {
            finished=PrisonVisitClientTest.tick(server,p,++ticks);
            return;
        }
        var cell=NapoliPrison.CELLS.get(10);
        if (++ticks==40) {
            var at=scene();
            p.teleportTo(city,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),180,0,true);
        }
        if (ticks<80) return;
        if (ticks==80) {
            if (!ServerPlayNetworking.canSend(p,EscortStep.TYPE)) throw new AssertionError("Missing walking receiver");
            Carabinieri.beginCustody(p,75);
            p.setAttached(PrisonEscort.CELL,cell);
        }
        if (ticks%100==0) {
            var agents=p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(80),PrisonEscort::officer);
            Napuli.LOGGER.info("[ESCORT] tick={} position={} escort={} remaining={}",ticks,p.position(),
                    agents.stream().map(NapoliResident::position).toList(),Carabinieri.jailSecondsLeft(p));
        }
        if (ticks>4400) throw new AssertionError("Escort stopped at "+p.position());
        var ride=p.getAttached(PhoneServices.TAXI);
        if (ride!=null && city.getEntity(ride.id()) instanceof CityVehicle car) {
            if (patrolStart==null) patrolStart=car.position();
            if (ticks%100==0) Napuli.LOGGER.info("[ESCORT] patrol={} agent={} aboard={}",car.position(),PatrolPickup.position(car),p.getVehicle()==car);
            if (p.getVehicle()==car) {
                if (boardedAt==null) {
                    if (car.position().distanceToSqr(patrolStart)<16 || car.isDriverSeat(p)) throw new AssertionError("No patrol pickup");
                    boardedAt=car.position();
                }
                transported |= car.position().distanceToSqr(boardedAt)>100;
                previous=null;
                return;
            }
        }
        if (ticks>650 && !transported) throw new AssertionError("Automatic patrol transfer did not complete");
        if (PrisonCampus.inside(p.level())!=inPrison) {
            if (previous==null || (inPrison ? PrisonCampus.THRESHOLD : PrisonCampus.ENTRANCE).distToCenterSqr(previous)>2)
                throw new AssertionError("World change away from portal "+previous);
            inPrison=!inPrison;
            previous=null;
            if (inPrison) verifyCampus(p.level());
            if (!inPrison) {
                if (shift!=3 || !desk || !returned || !walkedOut || !unlocked || !sawStaff || !nightShift || !stairs || !chamber || !transported
                        || Carabinieri.isJailed(p) || p.gameMode()!=GameType.SURVIVAL || !p.blockPosition().equals(Carabinieri.RELEASE))
                    throw new AssertionError("Incomplete prison cycle, escorted="+walkedOut+", staff="+sawStaff+", night="+nightShift+", shift="+shift);
                Napuli.LOGGER.info("[ESCORT] PASS: patrol, threshold, upper cell, activities, officer unlock, escorted exit and return to Naples");
                finished=true;
                return;
            }
        }
        if (previous!=null && previous.distanceToSqr(p.position())>2.25)
            throw new AssertionError("Unexpected displacement from "+previous+" to "+p.position());
        previous=p.position();
        chamber |= p.blockPosition().equals(NapoliPrison.VESTIBULE);
        stairs |= p.getY()>65 && p.getY()<69;
        if (!admitted && p.blockPosition().equals(PrisonEscort.front(cell))) {
            accompanied |= !p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(4),PrisonEscort::officer).isEmpty();
        }
        if (!admitted && Carabinieri.isJailed(p) && NapoliPrison.inCell(cell,p.blockPosition())) {
            admitted=true;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 14000");
        }
        if (admitted && !accompanied) throw new AssertionError("Escort failed to reach the upper cell door with the prisoner");
        yard |= admitted && NapoliPrison.inYard(p.blockPosition());
        if (PrisonExercise.onBreak(p) && shift<3) {
            var kitchen=PrisonRoom.KITCHEN;
            if (PrisonSecurity.openForPassage(p.level(),kitchen.door())
                    && toKitchen.step(p.level(),p,kitchen.at(0,3)) && ticks>=nextOperation) {
                if (shift==0) startCash=NapoliStreet.cash(p);
                var at=kitchen.station(shift);
                if (!PrisonLife.use(p.level(),p,at,net.minecraft.world.InteractionHand.MAIN_HAND))
                    throw new AssertionError("Kitchen station unavailable at "+at);
                nextOperation=ticks+35;
                if (++shift==3) {
                    PrisonLife.use(p.level(),p,at,net.minecraft.world.InteractionHand.MAIN_HAND);
                    if (NapoliStreet.cash(p)!=startCash+5) throw new AssertionError("Incorrect shift pay");
                    Napuli.LOGGER.info("[ESCORT] Kitchen shift paid exactly once");
                }
            }
        }
        returned |= yard && p.blockPosition().equals(cell);
        if (inPrison && ticks%20==0) sawStaff |= !p.level().getEntitiesOfClass(NapoliResident.class,
                p.getBoundingBox().inflate(48),PrisonRoster::actor).isEmpty();
        if (PrisonRelease.active(p)) {
            if (!nightShift && ticks%20==0) {
                var residents=p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(64),PrisonRoster::actor);
                long asleep=residents.stream().filter(n->n.activity()==NapoliHouseholds.Activity.SLEEP
                        && PrisonRoster.BEDS.contains(n.blockPosition())).count();
                if (asleep>0) {
                    Napuli.LOGGER.info("[ESCORT] Night roll call, {} inmates at their assigned cells",asleep);
                    nightShift=true;
                }
            }
            var guards=p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(8),PrisonEscort::officer);
            unlocked |= !guards.isEmpty() && NapoliPrison.inCell(cell,p.blockPosition())
                    && p.level().getBlockState(NapoliPrison.cellDoor(cell)).getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
            walkedOut |= !guards.isEmpty() && p.blockPosition().equals(NapoliPrison.VESTIBULE);
            desk |= walkedOut && p.blockPosition().equals(NapoliPrison.LOBBY);
        }
    }

    /** a street a short drive from the prison */
    static net.minecraft.core.BlockPos scene() {
        var gate=PrisonCampus.GATE;
        return CityRoutes.streets(gate,NapoliAtlas.find("garibaldi").arrival(),null).stream()
                .filter(at -> !at.closerThan(gate,90)).findFirst().orElseThrow();
    }

    private static void verifyCampus(net.minecraft.server.level.ServerLevel level) {
        for (var room:PrisonRoom.values()) {
            var lane=room.at(0,-3);
            var side=new net.minecraft.core.BlockPos(room.x<136 ? 90 : 182,64,51);
            if (!PrisonSecurity.openForPassage(level,room.door())
                    || !PlayerNavigator.walking(level,room.at(0,7),lane,4096).reached()
                    || !PlayerNavigator.walking(level,lane,side,4096).reached()
                    || !PlayerNavigator.walking(level,side,NapoliPrison.YARD,4096).reached())
                throw new AssertionError("Unreachable room "+room);
        }
        for (int x:new int[]{120,152})
            if (!PlayerNavigator.walking(level,new net.minecraft.core.BlockPos(x,64,82),NapoliPrison.YARD,4096).reached())
                throw new AssertionError("Disconnected gardens at "+x);
        Napuli.LOGGER.info("[ESCORT] All 16 rooms and both garden passages connected");
    }

    private PrisonWalkClientTest() {}
}
