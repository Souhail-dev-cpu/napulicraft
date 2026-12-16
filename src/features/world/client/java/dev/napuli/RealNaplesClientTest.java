package dev.napuli;

import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Opt-in photo tour of the 1:1 centre (-Dnapuli.realtest=true): x, height above the sea, z, yaw, pitch, name. */
public final class RealNaplesClientTest {
    private record View(double x, double y, double z, float yaw, float pitch, String name) {}
    private static final class Tour { static final View[] ALL = java.util.stream.Stream.concat(java.util.Arrays.stream(new View[]{
            new View(3, -2, -92, 90, -4, "n_gambrinus"), new View(-154, -2, -95, -90, -4, "n_brandi"), new View(-26, -2, -371, 160, -4, "n_pintauro"), new View(106, -2, -312, 90, -4, "n_sephora"),
            new View(-293.5, 59.6, -365.5, 135, 12, "i_scala"), new View(-286.5, 59.6, -365.5, 135, 15, "i_stanza_a"), new View(-293.5, 59.6, -358.5, 135, 15, "i_stanza_b"), new View(-300.5, 59.6, -365.5, 135, 15, "i_stanza_c"), new View(-286.5, 55.6, -358.5, 135, 15, "i_stanza_d"), new View(-293.5, 50.6, -365.5, 135, 5, "i_terra"), new View(60.5, 33, -518.5, 135, 12, "i_ufficio"), new View(280, 36, -1300, 180, 0, "i_gesu"),
            new View(868, -3, -1856, -90, -12, "duomo"), new View(250, 33, -1230, 180, -10, "gesu"), new View(-560, 300, -700, 110, 30, "sant_elmo"), new View(-4585, 110, 1120, 180, 30, "maradona"), new View(-4660, 50, 887, -90, 12, "maradona_dentro"),
            new View(2100, 60, -1900, 90, 20, "garibaldi"), new View(2600, 110, -2330, 200, 8, "direzionale"), new View(-4700, 480, -2200, -125, 25, "camaldoli"), new View(-7000, 120, 4600, 0, 30, "nisida"), new View(-1250, 330, -600, 180, 30, "vomero_alto"), new View(900, 260, -600, 150, 35, "centro_alto"),
            new View(40, 75, -10, 57, 25, "plebiscito"), new View(0, 34, 10, 57, -8, "basilica"), new View(-48, 37, 35, 57, -14, "basilica_vicino"), new View(-20, 34, -20, 110, -4, "braccio"), new View(-50, 33.2, -35, 80, 0, "colonnato"),
            new View(-5, 45, -10, -123, 4, "palazzo_reale"), new View(30, 33, -22, -123, -14, "reale_vicino"), new View(50, -4, -226, -32, -10, "san_carlo"), new View(77, 31, -240, 180, -12, "galleria_dentro"),
            new View(150, 95, -190, 130, 30, "galleria_tetto"), new View(285, 42, -340, -62, 8, "maschio_angioino"), new View(390, 85, -180, 180, 30, "maschio_alto"), new View(385, 24, -275, 100, 0, "maschio_cortile"), new View(-130, 45, 760, -40, 14, "castel_ovo"),
            new View(-8, -2, -420, 180, -4, "toledo"), new View(-70, -2, -560, 90, -4, "quartieri"), new View(120, 190, 330, 160, 38, "aerea_sud"), new View(260, 160, -650, 35, 35, "aerea_nord"),
            new View(-150, 16, 690, -80, 8, "lungomare"), new View(-41, 42, 10, 52, 8, "cavallo"), new View(66.5, -1.4, 323, 90, -4, "s_pensilina"), new View(199, -1.4, 284, 90, -4, "s_palina"), new View(149, -1.4, 77.5, 180, -4, "s_semaforo"), new View(-292, -1.4, 46.5, 180, -4, "s_metro"), new View(116, -1.4, 51, 90, -4, "s_cabina"), new View(-293.5, -2.4, -523, -90, -4, "s_targa"), new View(124, -1.4, 84, -90, -4, "s_fontanella"), new View(37.5, -2.6, -65, -90, -4, "s_statua"), new View(225, -2.6, -405, -60, 0, "municipio"), new View(20, -2.4, -186, -100, 0, "trieste_trento")}), places().stream()).toArray(View[]::new); }
    private static final String[] HELD = {"pistola", "revolver", "carabina", "coltello", "manganello", "mazza_da_strada", "spranga", "ciabatta", "tirapugni", "bomba_carta"};
    private static final boolean OLD_WORLD = System.getProperty("napuli.realtest.only", "").equals("vecchio_mondo");
    private static int titles, step;
    private static volatile int crowds;
    private static boolean starting;
    private static volatile boolean ready, failed, planned;

    public static void register() {
        if (!Boolean.getBoolean("napuli.realtest")) return;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (failed) { mc.stop(); return; }
            if (mc.player == null) {
                if (OLD_WORLD && titles > 80 && ++titles % 100 == 0) Napuli.LOGGER.info("[REALTEST] opening: {}", mc.gui.screen());
                if (mc.gui.screen() instanceof TitleScreen && ++titles == 80) {
                    if (OLD_WORLD) { mc.createWorldOpenFlows().openWorld("vecchio-mondo", () -> { throw new IllegalStateException("The old world did not open"); }); return; }
                    var settings = new LevelSettings("Napoli reale test", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("napoli-reale-" + System.currentTimeMillis(), settings, SelectWorldScreen.TEST_OPTIONS, WorldPresets::createTestWorldDimensions, new TitleScreen());
                }
                return;
            }
            if (mc.getSingleplayerServer() == null) return;
            if (mc.gui.screen() != null && !(mc.gui.screen() instanceof TitleScreen)) mc.gui.setScreen(null);
            if (OLD_WORLD) {
                // a world of the old city, put in the saves folder of the test beforehand: it must open in the new one with its people
                if (++step == 1) mc.options.pauseOnLostFocus = false;
                if (step == 400 || step == 1500) Screenshot.grab(mc.gameDirectory, "reale-vecchio_mondo_" + step + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (step == 1500) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    var people = NapoliCivicLife.census(city).people();
                    long housed = people.stream().filter(c -> CityLivingHomes.known(c.property()) != null).count();
                    Napuli.LOGGER.info("[REALTEST] old world: in {} at {}, {} people, {} with a home, {} about, cash {}", p.level().dimension(), p.blockPosition(), people.size(), housed, java.util.stream.StreamSupport.stream(CityEntities.residents(city).spliterator(), false).count(), NapoliStreet.cash(p));
                    if (p.level() != city || people.isEmpty() || housed < people.size() / 2) throw new IllegalStateException("The old city did not move");
                    Napuli.LOGGER.info("[REALTEST] ALL PASSED: old world");
                });
                return;
            }
            if (!starting) {
                starting = true;
                mc.options.pauseOnLostFocus = false;
                mc.options.cloudStatus().set(CloudStatus.OFF);
                mc.options.renderDistance().set(Boolean.getBoolean("napuli.planner") || System.getProperty("napuli.realtest.only", "").equals("controllo") ? 5 : Integer.getInteger("napuli.realtest.distance", 20));
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                server(mc, p -> {
                    p.setGameMode(System.getProperty("napuli.realtest.only", "").equals("vita") ? GameType.CREATIVE : GameType.SPECTATOR);
                    var s = p.level().getServer();
                    for (var command : new String[] {"time set 5000", "weather clear", "gamerule advance_time false"}) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command);
                    ready = true;
                });
            }
            if (!ready) return;
            if (Boolean.getBoolean("napuli.planner")) {
                if (++step % 3 == 0 && step > 20 && !planned) server(mc, p -> {
                    try {
                        planned = planned || RealPlanner.step(p.level().getServer().getLevel(RealNaples.LEVEL), java.nio.file.Path.of("../../tools/real-map/luoghi_richiesti.txt"), java.nio.file.Path.of("luoghi.json")); }
                    catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                    if (planned) Napuli.LOGGER.info("[REALTEST] ALL PASSED: planner");
                });
                return;
            }
            String only = System.getProperty("napuli.realtest.only", "");
            if (only.equals("vita")) { life(mc); return; }
            if (only.equals("controllo")) {
                if (++step > 20 && step % 4 == 0 && !planned) server(mc, p -> {
                    planned = planned || RealPlacesTest.step(p.level().getServer().getLevel(RealNaples.LEVEL));
                    if (planned) Napuli.LOGGER.info("[REALTEST] ALL PASSED: places");
                });
                return;
            }
            int phase = step / 220, local = step % 220;
            step++;
            int held = phase - Tour.ALL.length;
            if (held >= 0 && held < HELD.length) {
                // the remade weapons in the hand: first person, then seen from the front
                if (!only.isEmpty() && !only.contains("armi")) { step = (phase + 1) * 220; return; }
                if (local == 0) {
                    if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    server(mc, p -> {
                        p.setGameMode(GameType.CREATIVE);
                        if (held == 0) RealNaples.visit(p, "plebiscito");
                        if (held == 0) measureDome(p.level().getServer().getLevel(RealNaples.LEVEL));
                        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Napuli.id(HELD[held]))));
                    });
                }
                if (local == 60 && held > 0 || local == 160) Screenshot.grab(mc.gameDirectory, "mano-" + HELD[held] + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> Napuli.LOGGER.info("[REALTEST] held {}", HELD[held]));
                if (local == 165) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                if (local == 185) Screenshot.grab(mc.gameDirectory, "terza-" + HELD[held] + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (local == 190) step = (phase + 1) * 220;
                return;
            }
            if (held >= HELD.length) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: {} views", Tour.ALL.length); mc.stop(); return; }
            var view = Tour.ALL[phase];
            if (!only.isEmpty() && !only.contains(view.name)) { step = (phase + 1) * 220; return; }
            if (local == 0) server(mc, p -> {
                var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                if (city == null) throw new IllegalStateException("The real map dimension is missing");
                POSED.forEach(net.minecraft.world.entity.Entity::discard); POSED.clear();
                if (view.name.startsWith("l_salita")) pose(city, (int) Math.floor(view.x), (int) Math.floor(view.z) - 6);
                // negative height = eyes above the nearest open street, positive = metres above the sea
                var street = RealNaples.arrival(new RealNaples.Stop((int) view.x, (int) view.z, 0));
                boolean street0 = view.y < 0 && !view.name.startsWith("l_");
                p.teleportTo(city, street0 ? street.getX() + .5 : view.x, street0 ? street.getY() - 2 - view.y : RealNaplesGenerator.SEA + view.y, street0 ? street.getZ() + .5 : view.z, Set.of(), view.yaw, view.pitch, true);
            });
            if (local == 60 && view.name.equals("toledo")) server(mc, p -> RealWalkTest.run(p.level().getServer().getLevel(RealNaples.LEVEL)));
            if (local == 210) Screenshot.grab(mc.gameDirectory, "reale-" + view.name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> Napuli.LOGGER.info("[REALTEST] screenshot {} at {} fps", view.name, mc.getFps()));
        });
    }

    private static final java.util.Map<java.util.UUID, net.minecraft.world.phys.Vec3> SEEN = new java.util.HashMap<>();
    /** an ordinary player waits in the street: people and traffic must be there, and on the move */
    private static void life(Minecraft mc) {
        var places = new String[]{"municipio", "garibaldi", "dante", "vanvitelli", "vittoria"};
        int phase = step / 1200, local = step++ % 1200;
        if (phase >= places.length) {
            if (crowds < places.length) { Napuli.LOGGER.error("[REALTEST] FAILED: only {} squares of {} are alive", crowds, places.length); failed = true; return; }
            Napuli.LOGGER.info("[REALTEST] ALL PASSED: life"); mc.stop(); return; }
        if (local == 0) server(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            var at = NapoliAtlas.find(places[phase]).arrival();
            p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 0, 4, true);
        });
        if (local == 900) server(mc, p -> {
            SEEN.clear();
            for (var e : p.level().getEntities(p, p.getBoundingBox().inflate(110, 30, 110))) if (e instanceof CityVehicle || e instanceof NapoliResident) SEEN.put(e.getUUID(), e.position());
        });
        if (local == 1100) server(mc, p -> {
            int cars = 0, carsMoved = 0, people = 0, peopleMoved = 0, lost = 0;
            double sunk = 0;
            for (var e : SEEN.entrySet()) {
                var now = p.level().getEntity(e.getKey());
                if (now == null) { lost++; continue; }
                boolean moved = now.position().distanceTo(e.getValue()) > 2;
                if (now instanceof CityVehicle) { cars++; if (moved) carsMoved++; } else { people++; if (moved) peopleMoved++; }
                if (now.getY() < RealNaplesGenerator.SEA) sunk++;
            }
            int paved = 0, foot = 0, walk = 0, sky = 0, hidden = 0;
            var city = p.level();
            for (int dx = -28; dx <= 28; dx++) for (int dz = -26; dz <= 26; dz++) {
                int x = p.getBlockX() + dx, z = p.getBlockZ() + dz;
                if (!CityStreets.paved(x, z)) continue;
                paved++;
                if (RealMap.get().surface(x, z) == RealMap.ROAD) continue;
                foot++;
                var at = new net.minecraft.core.BlockPos(x, CityStreets.walkingHeight(x, z) + 1, z);
                if (!NapoliResidentHomes.walkable(city, at)) continue;
                walk++;
                if (!city.canSeeSky(at)) continue;
                sky++;
                if (ResidentArrival.unobserved(city, at)) hidden++;
            }
            Napuli.LOGGER.info("[REALTEST] pavement: paved {} foot {} walkable {} sky {} hidden {}; visitors {} of {}, admitted {}, pressure {}", paved, foot, walk, sky, hidden, VirtualPopulation.active(city),
                    CityLifeConfig.settings.virtualResidentsMaximum, city.getAttachedOrElse(VirtualPopulation.ADMITTED, Set.of()).size(), CityLoading.status());
            if (VirtualPopulation.active(city) >= 10) crowds++;
            Napuli.LOGGER.info("[REALTEST] life at {}: vehicles {} moving {}, people {} moving {}, gone {}, below ground {}", places[phase], cars, carsMoved, people, peopleMoved, lost, (int) sunk);
        });
        if (local == 1105 || local == 1150) Screenshot.grab(mc.gameDirectory, "reale-vita_" + places[phase] + (local == 1105 ? "" : "_2") + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
        if (local == 1108 && mc.player != null) mc.player.setYRot(180);
    }

    /** the rooms, the works and the stations where the life of the game takes place */
    private static java.util.List<View> places() {
        var all = new java.util.ArrayList<View>();
        for (var id : new String[]{"leone", "viva_5", "atlas_home_vanvitelli_0", "forno", "mercato", "servizi", "pubblico", "trasporti", "media", "cantiere", "uffici", "ospedale", "caserma", "impiego", "banca_1"}) {
            if (Boolean.getBoolean("napuli.planner")) break;
            var u = RealPlaces.unit(id);
            for (int room = 0; room < 2; room++) all.add(at(u.at(room * 7 + 3, 5), 180, 14, "l_" + id + "_" + room));
        }
        if (Boolean.getBoolean("napuli.planner")) return all;
        for (var place : new String[] {"municipio", "dante", "vanvitelli"}) all.add(climb(place));
        all.addAll(doors("municipio", 46, 12)); all.addAll(doors("dante", 60, 6));
        all.add(at(NapoliPrison.GATE.north(22).above(6), 0, 12, "l_carcere_fuori")); all.add(at(NapoliPrison.LOBBY, 0, 8, "l_carcere_atrio")); all.add(at(NapoliPrison.YARD.above(2), 0, 12, "l_carcere_cortile"));
        all.add(at(FootballGround.CENTRE.offset(0, 22, -46), 0, 25, "l_centro_sportivo")); all.add(at(FootballGround.at(354, 64, 13), 180, 10, "l_palestra"));
        all.add(at(RealGrounds.MINE.offset(0, 0, 3), 180, 10, "l_miniera_ingresso")); all.add(at(RealGrounds.MINE.offset(0, 24, 30), 180, 40, "l_miniera_alto")); all.add(at(RealGrounds.Ground.MINIERA.at(262, 51, -55), -90, 5, "l_miniera_galleria"));
        all.add(at(NapoliCast.TUNNEL_START, 90, 5, "l_sotterranea")); all.add(at(NapoliCast.CISTERN, 180, 5, "l_sotterranea_cisterna")); all.add(at(NapoliCast.TUNNEL_ENTRY.above(2), 180, 10, "l_sotterranea_scala")); all.add(at(NapoliPrison.CELLS.getFirst().above(), 90, 8, "l_carcere_cella")); all.add(at(NapoliPrison.YARD.above(8), 180, 25, "l_carcere_alto"));
        all.add(at(WorkResources.farm().offset(10, 5, 10), 135, 25, "l_orto")); all.add(at(RealPlaces.point("deposito").offset(3, 0, 3), 135, 5, "l_deposito"));
        all.add(new View(-4688, 42, 925, 180, 12, "l_maradona_campo")); all.add(new View(-4660, 60, 830, 25, 30, "l_maradona_alto"));
        for (var id : new String[]{"toledo_metro", "municipio", "dante", "garibaldi"}) {
            var stop = CityNetwork.stop(id);
            all.add(at(stop.lift().offset(-5, 1, -8), -35, 8, "l_fermata_" + id));
            all.add(at(stop.centre().atY(19).offset(6, 1, -6), 45, 8, "l_banchina_" + id));
        }
        all.add(at(CityNetwork.stop("carlo_iii").curb().offset(-4, 1, -4), -45, 8, "l_fermata_bus"));
        return all;
    }
    private static final java.util.List<net.minecraft.world.entity.Entity> POSED = new java.util.ArrayList<>();
    /** a car, a scooter with its rider and three passers-by on the slope, as they stand when they stop */
    private static void pose(net.minecraft.server.level.ServerLevel city, int x, int z) {
        for (int i = 0; i < 5; i++) {
            net.minecraft.world.entity.Entity e = i == 0 ? Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT) : i == 1 ? Napuli.MOTORINO.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT)
                    : NapoliResident.create(city, NapoliResident.Role.values()[i], net.minecraft.core.BlockPos.containing(x, 80, z), 0);
            double a = x + (i == 0 ? -3.5 : i == 1 ? 1.5 : i * 1.4), b = z + (i < 2 ? .5 : i == 3 ? 2.2 : 1.2);
            e.setPos(a, RealSlope.height(a, b), b);
            e.setYRot(i < 2 ? -90 : i * 90); e.setYBodyRot(e.getYRot()); e.setYHeadRot(e.getYRot());
            ((net.minecraft.world.entity.Mob) e).setNoAi(true);
            city.addFreshEntity(e);
            POSED.add(e);
        }
    }
    private static View climb(String place) {
        var c = NapoliAtlas.find(place).arrival();
        int bx = c.getX(), bz = c.getZ(); double best = 0;
        for (int x = c.getX() - 90; x < c.getX() + 90; x++) for (int z = c.getZ() - 90; z < c.getZ() + 90; z += 2) {
            boolean free = true;
            for (int i = -7; i <= 7 && free; i++) for (int k = -1; k <= 7 && free; k++) free = !Float.isNaN(RealSlope.corner(x + i, z + k, 0)) && RealMap.get().surface(x + i, z + k) != RealMap.GRASS && Math.abs(RealSlope.height(x + i, z + k) - RealSlope.height(x + i + .99, z + k)) < .6;
            double rise = free ? Math.abs(RealSlope.height(x + 6, z) - RealSlope.height(x - 6, z)) : 0;
            if (rise > best) { best = rise; bx = x; bz = z; }
        }
        return new View(bx, RealSlope.height(bx + .5, bz + 6.5) - RealNaplesGenerator.SEA - .2, bz + 6.5, 180, 8, "l_salita_" + place);
    }

    /** the thresholds where the street slopes most, seen from three metres: no light may pass under them */
    private static java.util.List<View> doors(String place, int radius, int count) {
        var map = RealMap.get();
        var centre = NapoliAtlas.find(place).arrival();
        record Door(int x, int z, float slope) {}
        var found = new java.util.ArrayList<Door>();
        for (int x = centre.getX() - radius; x <= centre.getX() + radius; x++) for (int z = centre.getZ() - radius; z <= centre.getZ() + radius; z++) {
            if (map.buildingId(x, z) == 0 || map.wall(x, z) != RealMap.DOOR) continue;
            var d = RealNaplesGenerator.dir(map.facing(x, z));
            int a = x + d.getStepX(), b = z + d.getStepZ();
            if (Float.isNaN(RealSlope.corner(a, b, 0))) continue;
            float far = 0;
            for (int i = 0; i < 4; i++) far = Math.max(far, Math.abs(RealSlope.corner(a, b, i) - RealNaplesGenerator.SEA - 1 - map.ground(a, b)));
            found.add(new Door(x, z, far));
        }
        found.sort(java.util.Comparator.comparingDouble(q -> -q.slope()));
        var out = new java.util.ArrayList<View>();
        for (var q : found.subList(0, Math.min(count, found.size()))) {
            var d = RealNaplesGenerator.dir(map.facing(q.x(), q.z()));
            out.add(new View(q.x() + .5 + d.getStepX() * 3.2 + d.getStepZ() * 1.3, map.ground(q.x() + d.getStepX(), q.z() + d.getStepZ()) + 1.3, q.z() + .5 + d.getStepZ() * 3.2 - d.getStepX() * 1.3,
                    d.getOpposite().toYRot() + 20, 28, "l_soglia_" + place + "_" + out.size()));
            Napuli.LOGGER.info("[REALTEST] door {} {} at {} {} facing {} base {} street {} look {}", place, out.size() - 1, q.x(), q.z(), d, map.building(q.x(), q.z()).base(), map.ground(q.x() + d.getStepX(), q.z() + d.getStepZ()), map.building(q.x(), q.z()).style());
            out.add(new View(q.x() + .5 + d.getStepX() * .9 + d.getStepZ() * .3, map.ground(q.x() + d.getStepX(), q.z() + d.getStepZ()) + 1.3, q.z() + .5 + d.getStepZ() * .9 - d.getStepX() * .3,
                    d.getOpposite().toYRot() - 25, 50, "l_soglia_" + place + "_" + (out.size() - 1) + "b"));
        }
        return out;
    }
    private static View at(net.minecraft.core.BlockPos p, float yaw, float pitch, String name) { return new View(p.getX() + .5, p.getY() - RealNaplesGenerator.SEA, p.getZ() + .5, yaw, pitch, name); }

    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var s = mc.getSingleplayerServer();
        s.execute(() -> {
            try { action.accept(s.getPlayerList().getPlayers().getFirst()); }
            catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED on server", e); }
        });
    }

    private RealNaplesClientTest() {}

    /** San Francesco di Paola is 53 m tall, plus its cross */
    private static void measureDome(net.minecraft.server.level.ServerLevel city) {
        int top = Integer.MIN_VALUE, foot = RealNaplesGenerator.SEA + RealMap.get().ground(0, 0);
        for (int cx = -8; cx <= -5; cx++) for (int cz = 1; cz <= 5; cz++) {
            var chunk = city.getChunk(cx, cz);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                top = Math.max(top, chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z));
        }
        Napuli.LOGGER.info("[REALTEST] basilica height {}", top - foot);
        if (top - foot < 50 || top - foot > 62) throw new IllegalStateException("San Francesco di Paola is " + (top - foot) + " m tall instead of 53");
    }
}
