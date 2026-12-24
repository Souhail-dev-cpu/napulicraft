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
    private static int heard;
    private record View(double x, double y, double z, float yaw, float pitch, String name) {}
    private static final class Tour { static final View[] ALL = java.util.stream.Stream.concat(java.util.Arrays.stream(new View[]{
            new View(-2467, 12, 674, -90, 26, "rampe_chiaia"), new View(-2450, 9, 684, 146, 14, "salita_basoli"),
            new View(-41, 58, -2645, -63, -6, "ponte_sanita"), new View(-15, 77, -2660, 0, 12, "sopra_sanita"),
            new View(-967, 151, -3103, -34, 3, "viadotto"), new View(64, 10, 98, 55, 0, "vittoria"),
            new View(132, 11, 51, 55, 10, "imbocco_est"),
            new View(-4375, 335, -3996, 56, 49, "curva_collina"), new View(143, 17, 47, 42, 30, "strisce_salita"),
            new View(-238.5, -4, -1703.5, -64, 21, "salita_centro"),
            new View(881.5, 35, -1851.5, -90, -20, "duomo_portale"), new View(904.5, 30, -1851.5, 90, -24, "duomo_scala"),
            new View(-243, -1.5, -1232, 180, 0, "n_flor"), new View(-659, -1.5, -30, 0, 0, "n_mattozzi"),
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
    private static int titles, step, placeTicks, accessIndex, blocked;
    private static volatile boolean entrancesChecked;
    private static volatile int crowds;
    private static boolean starting;
    private static volatile boolean ready, failed, planned, visiting, placesChecked;

    public static void register() {
        if (!Boolean.getBoolean("napuli.realtest")) return;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (failed || planned) { mc.stop(); return; }
            if (mc.player == null) {
                if (OLD_WORLD && titles >= 80 && ++titles % 100 == 0) {
                    var asks = mc.gui.screen();
                    var buttons = asks == null ? java.util.List.<net.minecraft.client.gui.components.Button>of() : asks.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance).map(net.minecraft.client.gui.components.Button.class::cast).toList();
                    Napuli.LOGGER.info("[REALTEST] opening: {} {}", asks, buttons.stream().map(b -> b.getMessage().getString()).toList());
                    // a warning about the copy: go on without a second copy
                    if (asks != null && !(asks instanceof TitleScreen) && buttons.size() > 1) buttons.get(asks instanceof net.minecraft.client.gui.screens.BackupConfirmScreen ? 1 : 0).onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0, false));
                    return;
                }
                if (mc.gui.screen() instanceof TitleScreen && ++titles == 80) {
                    if (OLD_WORLD) { mc.createWorldOpenFlows().openWorld("vecchio-mondo", () -> { throw new IllegalStateException("The old world did not open"); }); return; }
                    var settings = new LevelSettings("Napoli reale test", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("napoli-reale-" + System.currentTimeMillis(), settings, SelectWorldScreen.TEST_OPTIONS, WorldPresets::createTestWorldDimensions, new TitleScreen());
                }
                return;
            }
            if (mc.getSingleplayerServer() == null) return;
            boolean blocks = System.getProperty("napuli.realtest.only", "").equals("blocchi");
            if (blocks && ready) {
                if (++step == 40) {
                    var entries = CityBlockTabTest.open(mc);
                    server(mc, p -> CityBlockTabTest.place(p, entries));
                }
                if (step == 65) Screenshot.grab(mc.gameDirectory, "reale-blocchi.png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (step == 90) mc.stop();
                return;
            }
            if (mc.gui.screen() != null && !(mc.gui.screen() instanceof TitleScreen)
                    && !(mc.gui.screen() instanceof dev.napuli.client.PressScreen)
                    && !System.getProperty("napuli.realtest.only", "").equals("giornale")
                    && !(mc.gui.screen() instanceof dev.napuli.client.GameScreen)
                    && !((java.util.Set.of("quotidiano", "benzina", "lotta", "pallavolo", "tennis", "squadre", "ultimate").contains(System.getProperty("napuli.realtest.only", "")) || System.getProperty("napuli.realtest.only", "").startsWith("novita")) && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen)) && !(mc.gui.screen() instanceof dev.napuli.client.CafeScreen)) mc.gui.setScreen(null);
            if (OLD_WORLD) {
                // a world of the old city, put in the saves folder of the test beforehand: it must open in the new one with its people
                if (++step == 1) mc.options.pauseOnLostFocus = false;
                // through streets that were built before the androni: their chunks are renewed while they load
                if (step == 420 || step == 780 || step == 1140) { int k = step / 360 - 1; server(mc, p -> { p.setGameMode(GameType.SPECTATOR); p.teleportTo(p.level(), 760, 120, -640 - 380 * k, java.util.Set.of(), 180, 40, true); }); }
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
                    p.setGameMode(blocks || System.getProperty("napuli.realtest.only", "").equals("vita") ? GameType.CREATIVE : GameType.SPECTATOR);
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
            if (only.equals("mezzi") || only.equals("persone")) {
                if (ModelPhotoTest.tick(mc, step++, only.equals("persone"))) mc.stop();
                return;
            }
            if (only.equals("cronaca")) {
                int t=step++;
                if(t==0 || t==120 || t==220 || t==320 || t==560 || t==800) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    if(t==0) p.teleportTo(city,532,70,113,Set.of(),-20,20,true);
                    else if(t==120 || t==220) {
                        var o=HarbourRescue.OFFICES.get(t==120?0:1);
                        p.teleportTo(city,o.getX()+.5,o.getY(),o.getZ()+12.5,Set.of(),180,-11,true);
                    } else p.teleportTo(city,-1815.5,67,405,Set.of(),180,t==560?-40:10,true);
                });
                if(t==207 || t==214) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var o=HarbourRescue.OFFICES.getFirst();
                    p.teleportTo(city,o.getX()+(t==207?.5:-.87),o.getY()+(t==207?0:4.48),o.getZ()+2.85,Set.of(),t==207?180:211,t==207?12:23,true);
                });
                if(t==272 || t==286 || t==298) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var o=HarbourRescue.OFFICES.getLast();
                    boolean upstairs=t==286;
                    p.teleportTo(city,o.getX()+(upstairs?1.83:.5),o.getY()+(upstairs?4.44:0),o.getZ()+2.85,Set.of(),upstairs?144:180,upstairs?23:12,true);
                });
                if(t==100 || t==200 || t==300) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    Napuli.LOGGER.info("[REALTEST] view {} {}",t,t==100?city.getBlockState(new net.minecraft.core.BlockPos(551,62,131)):city.getBlockState(HarbourRescue.OFFICES.get(t==200?0:1)));
                });
                if(t==500) server(mc,p -> {
                    var team=p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(18),
                            n->n.staff()==NapoliResident.Staff.FIREFIGHTER || n.staff()==NapoliResident.Staff.FIRE_CHIEF);
                    if(team.size()!=2 || team.getFirst().staff()==team.getLast().staff()) throw new AssertionError("Fire crew");
                });
                if(t==520) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    p.teleportTo(city,-1814.25,66,396.75,Set.of(),154,10,true);
                });
                if(t==380) server(mc,p -> Napuli.LOGGER.info("[REALTEST] dispatch {}",HarbourRescue.start(p.level().getServer().getLevel(RealNaples.LEVEL),new net.minecraft.core.BlockPos(-1816,66,392),false)));
                if(t==306) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var desk=city.getEntitiesOfClass(NapoliResident.class,new net.minecraft.world.phys.AABB(HarbourRescue.OFFICES.get(1)).inflate(3),n->n.staff()==NapoliResident.Staff.GINO);
                    if(desk.size()!=1 || desk.getFirst().isPushable()) throw new AssertionError("Gino at the counter");
                    desk.getFirst().mobInteract(p,net.minecraft.world.InteractionHand.MAIN_HAND);
                });
                if(t==318){
                    if(!(mc.gui.screen() instanceof dev.napuli.client.PressScreen)) throw new AssertionError("Reporter");
                    mc.gui.setScreen(null);
                }
                if(t==840) server(mc,p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.getInventory().setItem(0,new net.minecraft.world.item.ItemStack(Phones.ITEMS.get(PhoneModel.IQOO_16)));
                    Phones.open(p,null);
                    Phones.action(p,new PhonePacket.Action(p.getAttached(Phones.SESSION).token(),"press","",""));
                });
                if(t==884 && !(mc.gui.screen() instanceof dev.napuli.client.PressScreen)) throw new AssertionError("Phone news");
                if(t==910) server(mc,p -> {
                    var s=p.level().getServer();
                    s.setWeatherParameters(0,2400,true,false);
                    CityPress.open(p,2);
                });
                if(t==1010) server(mc,p -> {
                    var news=CityPress.edition(p.level().getServer().getLevel(RealNaples.LEVEL),0);
                    Napuli.LOGGER.info("[REALTEST] edition {}",news);
                    if(!news.weather().equals("Pioggia") || news.stories().stream().noneMatch(s -> s.contains("Rogo spento"))) throw new AssertionError("Weather/incident");
                });
                if(t==105 || t==205 || t==213 || t==219 || t==268 || t==282 || t==296 || t==305 || t==515 || t==548 || t==735 || t==885 || t==945)
                    Screenshot.grab(mc.gameDirectory,"reale-news"+t+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});
                if(t==1040) {
                    if(!(mc.gui.screen() instanceof dev.napuli.client.PressScreen)) throw new AssertionError("Edicola");
                    Napuli.LOGGER.info("[REALTEST] ALL PASSED: cronaca");
                    mc.stop();
                }
                return;
            }
            if (only.equals("stampa")) {
                // the photographs of the newspaper that no other tour takes
                var spots = new View[] {new View(-150, 13, 690, -72, 2, "press_vesuvio"), new View(-7000, 75, 4400, 20, 16, "press_pontile"), new View(-6800, 60, 4300, 60, 14, "press_pontile2"), new View(18, 22.3, 9, 141, 6, "press_carabinieri"),
                        new View(-5662 + 11.4, 0, 1686 + 26.5, 158, 6, "press_bowling"), new View(-5662 + 20.6, 0, 1686 + 14.2, 200, 14, "press_biliardo"), new View(-5662 + 4.4, 0, 1686 - 1.2, 205, 8, "press_battuta")};
                int i = step / 230, f = step++ % 230;
                if (i >= spots.length) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: stampa"); mc.stop(); return; }
                var spot = spots[i];
                if (f == 0) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    double y = i > 3 ? GameHall.corner().getY() + (i == 6 ? .6 : .9) : RealNaplesGenerator.SEA + spot.y;
                    p.teleportTo(city, spot.x, y, spot.z, Set.of(), spot.yaw, spot.pitch, true);
                });
                if (f == 120 && i == 3) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    car.configureNetwork("", 0);
                    car.serviceKind(2);
                    var at = RealNaples.arrival(new RealNaples.Stop(12, 2, 0));
                    car.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, 70, 0);
                    city.addFreshEntity(car);
                    for (int k = 0; k < 2; k++) { var post = RealNaples.arrival(new RealNaples.Stop(15 - k * 2, 5 - k, 0)); var npc = NapoliResident.create(city, NapoliResident.Role.CARABINIERE, post, 0); npc.setNoAi(true); npc.setYRot(-40); npc.setYHeadRot(-40 + k * 30); npc.setYBodyRot(-40); city.addFreshEntity(npc); }
                    Napuli.LOGGER.info("[REALTEST] car at {}", at);
                });
                if (f == 215) Screenshot.grab(mc.gameDirectory, "reale-" + spot.name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                return;
            }
            if (only.equals("quotidiano")) {
                try { if (failed) return; if (dev.napuli.client.DailyLifeTour.step(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: quotidiano"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("gesti")) {
                try { if (failed) return; if (dev.napuli.client.SportTour.gestures(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: gesti"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("benzina")) {
                try { if (failed) return; if (dev.napuli.client.FuelTour.step(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: benzina"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("pallavolo") || only.equals("tennis")) {
                try { if (failed) return; if (dev.napuli.client.NetTour.run(mc, step++, action -> server(mc, action), only)) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: " + only); failed = true; mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); mc.stop(); }
                return;
            }
            if (only.startsWith("novita")) {
                try { if (failed) return; if (dev.napuli.client.NovitaTour.run(mc, step++, action -> server(mc, action), only)) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: " + only); failed = true; mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); mc.stop(); }
                return;
            }
            if (only.equals("squadre")) {
                try { if (failed) return; if (dev.napuli.client.SquadsTour.run(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: " + only); failed = true; mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); mc.stop(); }
                return;
            }
            if (only.startsWith("viaggi")) {
                try { if (failed) return; if (dev.napuli.client.ViaggiTour.run(mc, step++, action -> server(mc, action), only)) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: " + only); failed = true; mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); mc.stop(); }
                return;
            }
            if (only.equals("lotta")) {
                try { if (failed) return; if (dev.napuli.client.DuelTour.run(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: lotta"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("campi")) {
                try { if (failed) return; if (dev.napuli.client.SportTour.grounds(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: campi"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("basket")) {
                try { if (failed) return; if (dev.napuli.client.SportTour.basket(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: basket"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("calcio")) {
                try { if (failed) return; if (dev.napuli.client.SportTour.pitch(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: calcio"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("sala")) {
                try { if (dev.napuli.client.GameHallTour.step(mc, step++, action -> server(mc, action))) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: sala"); mc.stop(); } }
                catch (Throwable e) { failed = true; Napuli.LOGGER.error("[REALTEST] FAILED", e); }
                return;
            }
            if (only.equals("pose")) {
                // the player from the front: jacket, sleeves and trousers must stay on the limb in every pose
                int t = step++;
                if (t == 0) server(mc, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), 10, 70, 57, Set.of(), 0, 0, true);
                });
                if (t == 60) server(mc, p -> {
                    var at = RealNaples.arrival(new RealNaples.Stop(10, 57, 0));
                    p.teleportTo(p.level(), at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 0, 0, true);
                    p.getAbilities().flying = false; p.onUpdateAbilities();
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Phones.ITEMS.values().iterator().next()));
                });
                if (t == 65) { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
                if (t == 110) server(mc, p -> p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(VicoliItems.forProduct("Sigarette"))));
                if (t == 120) mc.options.keyUse.setDown(true);
                if (t == 170) mc.options.keyUse.setDown(false);
                if (t == 220) server(mc, p -> {
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    var bike = Napuli.MOTORINO.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    bike.snapTo(p.getX(), p.getY(), p.getZ(), 0, 0);
                    p.level().addFreshEntity(bike);
                    if (!p.startRiding(bike, true, true)) throw new AssertionError("The rider gets on");
                });
                if (t == 105 || t == 145 || t == 280) Screenshot.grab(mc.gameDirectory, "reale-pose" + t + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (t == 300) { mc.options.setCameraType(CameraType.FIRST_PERSON); Napuli.LOGGER.info("[REALTEST] ALL PASSED: pose"); mc.stop(); }
                return;
            }
            if (only.equals("autoradio")) {
                // the player at the wheel of his own car: dashboard, wheel of the stations, the talk show on the air
                int t = step++;
                if (t == 0) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    p.setGameMode(GameType.CREATIVE);
                    p.teleportTo(city, 10, 70, 57, Set.of(), 0, 0, true);
                });
                if (t == 60) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    var at = RealNaples.arrival(new RealNaples.Stop(10, 57, 0));
                    var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    car.configureNetwork("", 0);
                    car.configurePersonal(p.getUUID());
                    car.setNoGravity(false);
                    car.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
                    city.addFreshEntity(car);
                    p.teleportTo(city, at.getX() + .5, at.getY(), at.getZ() + 2.5, Set.of(), 0, 0, true);
                    if (!p.startRiding(car, true, true)) throw new AssertionError("The owner gets in");
                });
                if (t == 80 && mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                if (t == 95) mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(.02);
                if (t == 100) net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Radio.Tune(Radio.TALK));
                if (t == 125 || t == 175) Screenshot.grab(mc.gameDirectory, "reale-autoradio" + t + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (t == 130) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (t > 100 && dev.napuli.client.RadioClient.onAir()) heard++;
                if (t == 420) {
                    var car = (CityVehicle) mc.player.getVehicle();
                    Napuli.LOGGER.info("[REALTEST] radio heard for {} ticks, cue {}, now {}", heard, car.talkCue(), mc.level.getGameTime());
                    mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.);
                    if (car.station() != Radio.TALK || heard < 60) throw new AssertionError("The car radio must be heard: " + car.station());
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    Napuli.LOGGER.info("[REALTEST] ALL PASSED: autoradio");
                    mc.stop();
                }
                return;
            }
            if (only.equals("giornale")) {
                // every page of both papers, some stories in full, then the bulletin on television
                int t = step++;
                if (t == 0) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    p.teleportTo(city, 140, 72, -20, Set.of(), 0, 0, true);
                });
                if (t == 60) server(mc, p -> {
                    var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                    city.getServer().setWeatherParameters(0, 24000, true, true);
                    CityPress.report(city, "Strade", new net.minecraft.core.BlockPos(124, 66, 42), "Buca sulla carreggiata. Operai al lavoro.");
                    CityPress.report(city, "Quartieri", new net.minecraft.core.BlockPos(1480, 67, -1272), "Scopa al Mercato - Scopa, Antonio 4 a 2 con Rosa.");
                    CityPress.report(city, "Cronaca", new net.minecraft.core.BlockPos(2100, 66, -1900), "Fermato Ciro_99: rapina");
                    CityPress.report(city, "Cronaca", new net.minecraft.core.BlockPos(-1816, 66, 392), "In volo elicottero e Canadair. Squadra a terra sul posto.");
                    CityPress.open(p, 0);
                });
                var shots = new int[][]{{0, 0, -1}, {1, 0, -1}, {0, 1, -1}, {1, 1, -1}, {0, 2, -1}, {1, 2, -1}, {0, 3, -1}, {1, 3, -1}, {0, 4, -1}, {1, 4, -1}, {0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 4}};
                int i = (t - 90) / 14;
                if (t >= 90 && i < shots.length) {
                    var paper = (dev.napuli.client.PressScreen) mc.gui.screen();
                    if ((t - 90) % 14 == 0) paper.show(shots[i][0], shots[i][1], shots[i][2]);
                    if ((t - 90) % 14 == 9) Screenshot.grab(mc.gameDirectory, "reale-giornale" + i + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                }
                if (t == 300) server(mc, p -> NapoliBroadcast.showProgram(p, NapoliBroadcast.Channel.WEATHER));
                if (t == 340) Screenshot.grab(mc.gameDirectory, "reale-giornale_tv.png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (t == 350) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: giornale"); mc.stop(); }
                return;
            }
            if (only.equals("tavoli")) {
                int index=step/285,frame=step++%285;
                if(index>=3){ Napuli.LOGGER.info("[REALTEST] ALL PASSED: tavoli"); mc.stop(); return; }
                var site=SeniorClubs.SITES.get(index==2?2:3+index);
                if(frame==0 || frame==110 || frame==205 || frame==240) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var o=site.at();
                    p.teleportTo(city,o.getX()+.5,o.getY()+(frame==0 || frame==205?0:.45),o.getZ()+(frame==0?6.5:frame==205?10.5:2.55),Set.of(),180,frame==0?5:frame==205?0:28,true);
                });
                if(frame==90 || frame==182 || frame==262) server(mc,p -> {
                    var actors=p.level().getEntitiesOfClass(NapoliResident.class,new net.minecraft.world.phys.AABB(site.at()).inflate(5),n->n.gatheringLine!=null);
                    Napuli.LOGGER.info("[REALTEST] {} {} {}",site.id(),frame,actors.stream().map(n->n.isPassenger()+" y="+n.getY()+" "+n.getOffhandItem()).toList());
                    var sign=site.at().offset(0,3,5);
                    if (!(p.level().getBlockEntity(sign) instanceof StreetFurniture.Name label) || !label.text().contains("|"))
                        throw new AssertionError("Missing street scoreboard");
                    if (index==0 && actors.stream().filter(n->!n.getOffhandItem().isEmpty()).count()!=2)
                        throw new AssertionError("Missing cards");
                    if (actors.size()!=(index==2?4:3) || actors.stream().anyMatch(n->!n.isPassenger())) throw new AssertionError("Lost a seated player");
                });
                if(frame==76 || frame==152 || frame==164 || frame==174 || frame==220 || frame==275)
                    Screenshot.grab(mc.gameDirectory,"reale-gioco"+index+"-"+frame+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});
                return;
            }
            if (only.equals("ritrovi")) {
                int index=step/115, frame=step++%115;
                if(index>=SeniorClubs.SITES.size()) {
                    int t=step-1-115*SeniorClubs.SITES.size();
                    var hole=new net.minecraft.core.BlockPos(124,66,42);
                    if (t==0) server(mc,p -> p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL),130,69,46,Set.of(),124,22,true));
                    if (t==45) server(mc,p -> {
                        var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                        Napuli.LOGGER.info("[REALTEST] road {} eligible {}",city.getBlockState(hole),RoadWorks.locate(city,124,42,true));
                        if (city.getBlockState(hole).equals(RealGround.ASPHALT)) city.removeBlock(hole,false);
                    });
                    if (t==220 || t==1430) server(mc,p -> {
                        var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                        long barriers=net.minecraft.core.BlockPos.betweenClosedStream(hole.offset(-2,1,-2),hole.offset(2,1,2))
                            .filter(b -> city.getBlockState(b).is(RealDecor.get("transenna_comunale").getBlock())).count();
                        int people=city.getEntitiesOfClass(NapoliResident.class,new net.minecraft.world.phys.AABB(hole).inflate(5),n->n.gatheringLine!=null).size();
                        boolean repaired=city.getBlockState(hole).equals(RealGround.ASPHALT);
                        Napuli.LOGGER.info("[REALTEST] barriers {} actors {} repaired {}",barriers,people,repaired);
                        if (t==220 ? barriers!=2 || people!=5 || repaired : barriers!=0 || people!=0 || !repaired)
                            throw new AssertionError("Road repair lifecycle");
                        if(t==1430) Napuli.LOGGER.info("[REALTEST] ALL PASSED: road works and clubs");
                    });
                    if(t==225) Screenshot.grab(mc.gameDirectory,"reale-cantiere.png",mc.gameRenderer.mainRenderTarget(),1,m->{});
                    if(t>1450) mc.stop();
                    return;
                }
                var site=SeniorClubs.SITES.get(index);
                if(frame==0) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var o=site.at();
                    p.teleportTo(city,o.getX()+.5,o.getY()+.5,o.getZ()+6.5,Set.of(),180,12,true);
                });
                if(frame==90) server(mc,p -> Napuli.LOGGER.info("[REALTEST] {} floor {} table {}",site.id(),
                        p.level().getBlockState(site.at().below()),p.level().getBlockState(site.at())));
                if(frame==105) Screenshot.grab(mc.gameDirectory,"reale-club"+index+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});
                return;
            }
            if (only.equals("mezzi")) {
                int index=step/85, frame=step++%85;
                if(index>=6) { Napuli.LOGGER.info("[REALTEST] ALL PASSED: vehicle views"); mc.stop(); return; }
                if(frame==0) server(mc,p -> {
                    var city=p.level().getServer().getLevel(RealNaples.LEVEL);
                    var point=RealNaples.arrival(new RealNaples.Stop(10,3,57));
                    double x=point.getX()+.5,z=point.getZ()+.5,y=RealSlope.streetHeight(x,z);
                    boolean rear=index>=3;
                    int kind=index%3;
                    double d=kind==0?4.6:kind==1?2.65:7.8;
                    p.teleportTo(city,x-d*.52,y+(kind==2?1.55:kind==1?-.19:.54),z+d*(rear?-.854:.854),Set.of(),rear?-31:-149,14,true);
                    POSED.forEach(net.minecraft.world.entity.Entity::discard); POSED.clear();
                    var mob=kind==1 ? Napuli.MOTORINO.create(city,net.minecraft.world.entity.EntitySpawnReason.EVENT)
                            : Napuli.CITY_VEHICLE.create(city,net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    if(mob instanceof CityVehicle car) { car.configureNetwork("",kind==2?1:0); car.configurePersonal(p.getUUID()); }
                    mob.snapTo(x,y,z,0,0); mob.setYRot(0); mob.setYBodyRot(0); mob.setYHeadRot(0);
                    mob.setNoGravity(true); mob.setNoAi(true);
                    if(!city.addFreshEntity(mob)) throw new IllegalStateException("Vehicle spawn failed");
                    POSED.add(mob);
                });
                if(frame==75) Screenshot.grab(mc.gameDirectory,"reale-mezzo"+index+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});
                return;
            }
            if (only.equals("vita")) { life(mc); return; }
            if (only.equals("serrande") || only.equals("caffe") || only.equals("kebab") || only.equals("pizza")) {
                if (ShopHoursClientTest.capture!=null) {
                    var shot=ShopHoursClientTest.capture;
                    ShopHoursClientTest.capture=null;
                    Screenshot.grab(mc.gameDirectory, "reale-"+shot+".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                }
                if (++step % 5 == 0 && !visiting) {
                    visiting = true;
                    server(mc, p -> {
                        planned = ShopHoursClientTest.step(p);
                        visiting = false;
                    });
                }
                return;
            }
            if (!entrancesChecked && only.contains("accessi")) {
                if (!visiting) {
                    visiting = true;
                    server(mc, p -> {
                        var city = p.level().getServer().getLevel(RealNaples.LEVEL);
                        var path = RealEntrances.PATHS.get(accessIndex++);
                        for (var at : path) city.getChunk(at.getX() >> 4, at.getZ() >> 4);
                        var start = path.getFirst().above();
                        var end = path.getLast().above();
                        if (!CityAccessibility.walkable(city, end)) end = end.above();
                        if (!CityAccessibility.connected(city, end, start)) {
                            blocked++;
                            Napuli.LOGGER.error("[REALTEST] Blocked passage {} from {} to {}", accessIndex, end, start);
                            for (var at : path) {
                                if (!CityAccessibility.walkable(city,at.above()) && !CityAccessibility.walkable(city,at.above(2)))
                                    Napuli.LOGGER.error("[REALTEST] obstruction at {} {} {} {}", at, city.getBlockState(at),
                                            city.getBlockState(at.above()), city.getBlockState(at.above(2)));
                            }
                        }
                        if (accessIndex == RealEntrances.PATHS.size()) {
                            if (blocked != 0 || accessIndex != 118) throw new AssertionError(blocked + " blocked of " + accessIndex);
                            Napuli.LOGGER.info("[REALTEST] ALL PASSED: {} entrances", accessIndex);
                            planned = only.equals("accessi");
                            entrancesChecked = true;
                        }
                        visiting = false;
                    });
                }
                return;
            }
            if (!placesChecked && (only.equals("controllo") || only.startsWith("controllo,"))) {
                if (++placeTicks > 20 && placeTicks % 4 == 0 && !visiting && !placesChecked) {
                    visiting = true;
                    server(mc, p -> {
                        if (RealPlacesTest.step(p.level().getServer().getLevel(RealNaples.LEVEL))) {
                            Napuli.LOGGER.info("[REALTEST] ALL PASSED: places");
                            planned = only.equals("controllo");
                            placesChecked = true;
                        }
                        visiting = false;
                    });
                }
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
                boolean street0 = view.y < 0 && !view.name.startsWith("l_");
                var street = street0 ? RealNaples.arrival(new RealNaples.Stop((int) view.x, (int) view.z, 0)) : null;
                p.teleportTo(city, street0 ? street.getX() + .5 : view.x, street0 ? street.getY() - 1 - view.y : RealNaplesGenerator.SEA + view.y, street0 ? street.getZ() + .5 : view.z, Set.of(), view.yaw, view.pitch, true);
            });
            if (local == 60 && view.name.equals("toledo")) server(mc, p -> RealWalkTest.run(p.level().getServer().getLevel(RealNaples.LEVEL)));
            if (local == 70 && (view.name.equals("rampe_chiaia") || view.name.equals("salita_basoli")))
                server(mc, p -> driveChiaia(p.level().getServer().getLevel(RealNaples.LEVEL)));
            if (local == 60 && view.name.equals("duomo")) server(mc, p -> checkDuomo(p.level().getServer().getLevel(RealNaples.LEVEL)));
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
            if (RealRooms.home(u)) {
                var plan = ApartmentPlan.of(u);
                for (var point : plan.points()) {
                    if (!java.util.Set.of(CityLivingHomes.Furniture.TV,CityLivingHomes.Furniture.STOVE,
                            CityLivingHomes.Furniture.SINK,CityLivingHomes.Furniture.DESK).contains(point.furniture())) continue;
                    var front = plan.cell(point.block().getX()-u.x(),point.block().getZ()-u.z()).front();
                    var camera = point.block().atY(u.y()).relative(front,point.furniture()==CityLivingHomes.Furniture.STOVE ? 5 : 3);
                    all.add(at(camera,front.getOpposite().toYRot(),12,"casa_"+id+"_"+point.furniture().name().toLowerCase(java.util.Locale.ROOT)));
                }
            }
            for (int room = 0; room < 2; room++) all.add(at(u.at(room * 7 + 3, 5), 180, 14, "l_" + id + "_" + room));
        }
        if (Boolean.getBoolean("napuli.planner")) return all;
        for (var place : new String[] {"municipio", "dante", "vanvitelli"}) all.add(climb(place));
        all.addAll(doors("municipio", 46, 12)); all.addAll(doors("dante", 60, 6));
        all.add(at(PrisonCampus.GATE.north(22).above(6), 0, 12, "l_carcere_fuori")); all.add(at(PrisonCampus.ENTRANCE, 0, 8, "l_carcere_atrio"));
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
    /** Reach the grocer's on the lower branch under normal car collision rules. */
    private static void driveChiaia(net.minecraft.server.level.ServerLevel city) {
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.configurePersonal(car.getUUID());
        car.setNoAi(true);
        float yaw = -14;
        car.snapTo(-2459.5, 69, 668.5, yaw, 0);
        double support = RoadContact.support(city, car.getBoundingBox());
        if (!Double.isFinite(support)) throw new IllegalStateException("Missing paving at Chiaia");
        car.snapTo(car.getX(), support, car.getZ(), yaw, 0);
        car.setYBodyRot(yaw);
        car.setYHeadRot(yaw);
        car.setOnGround(true);
        for (int i=0;i<20;i++) car.move(net.minecraft.world.entity.MoverType.SELF,
                new net.minecraft.world.phys.Vec3(.075,-.08,.3));
        if (Math.hypot(car.getX()+2458,car.getZ()-674.5)>.01 || !city.addFreshEntity(car))
            throw new IllegalStateException("Car blocked at " + car.position());
        POSED.add(car);
        Napuli.LOGGER.info("[REALTEST] Chiaia car reached {}",car.position());
    }
    /** a car, a scooter with its rider and three passers-by on the slope, as they stand when they stop */
    private static void pose(net.minecraft.server.level.ServerLevel city, int x, int z) {
        for (int i = 0; i < 5; i++) {
            net.minecraft.world.entity.Entity e = i == 0 ? Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT) : i == 1 ? Napuli.MOTORINO.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT)
                    : NapoliResident.create(city, NapoliResident.Role.values()[i], net.minecraft.core.BlockPos.containing(x, 80, z), 0);
            double a = x + (i == 0 ? -3.5 : i == 1 ? 1.5 : i * 1.4), b = z + (i < 2 ? .5 : i == 3 ? 2.2 : 1.2);
            e.setPos(a, RealSlope.streetHeight(a, b), b);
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
        return new View(bx, RealSlope.streetHeight(bx + .5, bz + 6.5) - RealNaplesGenerator.SEA - .2, bz + 6.5, 180, 8, "l_salita_" + place);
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

    private static void checkDuomo(net.minecraft.server.level.ServerLevel city) {
        int width = RealNaples.SMOOTH ? 0 : 1;
        for (int w = -width; w <= width; w++) {
            var entrance = new net.minecraft.core.BlockPos(898 + Math.max(0, w), 97, -1852 + w);
            if (!CityAccessibility.walkable(city, entrance) || !CityAccessibility.walkable(city, entrance.east(6).below(5)))
                throw new AssertionError("Blocked portal or landing at " + entrance);
            for (int i = 1; i <= 5; i++) {
                var step = entrance.east(i).below(i);
                var state = city.getBlockState(step);
                if (!state.is(RealDecor.get("scala_di_marmo").getBlock())
                        || state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING) != net.minecraft.core.Direction.WEST
                        || !CityAccessibility.walkable(city, step.above())) throw new AssertionError("Broken stair at " + step);
            }
        }
        Napuli.LOGGER.info("[REALTEST] Duomo portal and five steps to the nave passed");
    }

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
