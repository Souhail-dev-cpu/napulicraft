package dev.napuli;

import dev.napuli.NapoliResident.Role;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** The characters of the story and the trades, each one at a real place of the map. */
final class NapoliCast {
    private NapoliCast() {}
    record Spot(Role role, BlockPos pos, float yaw) {}

    static final BlockPos PIZZERIA = RealPlaces.shop("pizzeria").counter(), PUTECA = RealPlaces.shop("puteca").counter(), SARTORIA = RealPlaces.shop("sartoria").counter(),
            ARMORY = RealPlaces.shop("armeria").counter(), MARKET = RealPlaces.shop("mercato").counter(), TOTONNO = RealPlaces.shop("totonno").counter(),
            GARAGE = RealPlaces.point("garage"), GIUSY = RealPlaces.point("giusy"), SOFIA = RealPlaces.point("sofia"), DOCK = RealPlaces.point("molo");
    static final BlockPos LAUNDRY = RealPlaces.point("lavanderia"), ROOF = RealPlaces.point("tetto"), ROOF_MARK = RealPlaces.point("tetto_segno"),
            TUNNEL_ENTRY = RealPlaces.point("sotterranea"), TUNNEL_START = RealGrounds.Ground.SOTTERRANEA.at(-19, 42, -125), CISTERN = RealGrounds.Ground.SOTTERRANEA.at(-1, 42, -109);

    static final List<Spot> SPOTS = spots();
    private static List<Spot> spots() {
        var all = new ArrayList<Spot>();
        all.add(new Spot(Role.TERESA, NapoliMap.CAFE, 20));
        all.add(new Spot(Role.LUCIA, NapoliMap.GALLERY, 130));
        all.add(new Spot(Role.CARMELA, PIZZERIA, 0));
        all.add(new Spot(Role.GIUSY, GIUSY, 180));
        all.add(new Spot(Role.SOFIA, SOFIA, 90));
        all.add(new Spot(Role.PEPPE_FETISH, PeppeFetish.STALL, 0));
        all.add(new Spot(Role.VENDOR, PUTECA, 0));
        all.add(new Spot(Role.TAILOR, SARTORIA, 0));
        all.add(new Spot(Role.MOTOR_DEALER, GARAGE, 0));
        all.add(new Spot(Role.ARMORER, ARMORY, 180));
        all.add(new Spot(Role.PORTER, DOCK, 180));
        all.add(new Spot(Role.PORTER, RealPlaces.point("terminal"), 180));
        all.add(new Spot(Role.PIZZAIOLO, TOTONNO, 0));
        all.add(new Spot(Role.PIZZAIOLO, RealPlaces.shop("megaride").counter(), 180));
        all.add(new Spot(Role.PIZZAIOLO, RealPlaces.shop("partenope").counter(), 180));
        at(all, Role.BUSKER, "busker", 180);
        at(all, Role.ADA, "ada", 0);
        at(all, Role.MICHELE, "michele", 0);
        at(all, Role.SALVATORE, "salvatore", 180);
        at(all, Role.ROSA, "rosa", 180);
        at(all, Role.NONNA, "nonna", 180);
        at(all, Role.PARCHEGGIATORE, "parcheggiatore", 90);
        at(all, Role.PRESEPAIO, "presepaio_1", 180);
        at(all, Role.PRESEPAIO, "presepaio_2", 0);
        for (int i = 1; i <= 2; i++) { at(all, Role.TIFOSO, "tifoso_" + i, 90); at(all, Role.SCUGNIZZO, "scugnizzo_" + i, 0); }
        for (int i = 1; i <= 16; i++) at(all, Role.PASSERBY, "passante_" + i, i * 70 % 360);
        for (var post : List.of("cc_municipio", "cc_castello", "cc_molo", "cc_plebiscito")) at(all, Role.CARABINIERE, post, 180);
        // the people with a job to offer
        all.add(new Spot(Role.BUCATO, LAUNDRY, 0));
        all.add(new Spot(Role.BUCATO, ROOF, -90));
        all.add(new Spot(Role.CUSTODE_TUNNEL, TUNNEL_ENTRY, 0));
        all.add(new Spot(Role.CUSTODE_TUNNEL, TUNNEL_START.offset(1, 0, -1), 0));
        all.add(new Spot(Role.MERCATANTE, MARKET, 0));
        at(all, Role.TURISTA, "turista", 180);
        at(all, Role.PESCATORE, "pescatore", 180);
        at(all, Role.CARTOMANTE, "cartomante", 0);
        at(all, Role.MUSICISTA, "musicista", 0);
        at(all, Role.GUARDIANO_PRESEPE, "presepe", 0);
        at(all, Role.CERTOSA_GUIDE, "luogo_san_martino", 0);
        all.addAll(NapoliHouseholds.spots());
        return List.copyOf(all);
    }
    private static void at(List<Spot> all, Role role, String place, float yaw) { all.add(new Spot(role, RealPlaces.point(place), yaw)); }
}
