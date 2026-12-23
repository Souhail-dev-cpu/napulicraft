package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;

/** The sheet of the exam, the points, the classes of the insurance, the double row and the drives of the schools. */
public final class PatenteGameTest {
    @GameTest public void theory(GameTestHelper h) {
        h.assertTrue(Quiz.ALL.size() >= 45 && new HashSet<>(Quiz.ALL.stream().map(Quiz.Q::text).toList()).size() == Quiz.ALL.size(), "statements " + Quiz.ALL.size());
        for (int n = 0; n < 40; n++) { var s = new Quiz.Sheet(new Random(n), 0); long yes = s.asked.stream().filter(Quiz.Q::yes).count(); h.assertTrue(s.asked.size() == Quiz.QUESTIONS && yes >= 4 && yes <= 6 && new HashSet<>(s.asked).size() == Quiz.QUESTIONS, "a fair sheet"); }
        var good = new Quiz.Sheet(new Random(1), 0); good.answer(!good.asked.get(0).yes(), 10); for (int i = 1; i < Quiz.QUESTIONS; i++) good.answer(good.asked.get(i).yes(), 10); h.assertTrue(good.result == 1 && good.wrong == 1, "one mistake passes"); var bad = new Quiz.Sheet(new Random(2), 0); bad.answer(!bad.asked.get(0).yes(), 10); bad.answer(!bad.asked.get(1).yes(), 10); h.assertTrue(bad.result == 2, "two do not");
        var late = new Quiz.Sheet(new Random(3), 0); late.answer(true, Quiz.SECONDS * 20L); h.assertTrue(late.result == 2, "out of time"); h.succeed();
    }
    @GameTest public void pointsAndInsurance(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Autista"); p.setGameMode(GameType.SURVIVAL); Patente.lose(p, 3, "x"); h.assertTrue(Patente.of(p).points() == 20, "nothing to lose without a licence"); Patente.theory(p, true); Patente.set(p, Patente.of(p).passed(true, true, 20)); Patente.lose(p, Patente.points(45), "x"); h.assertTrue(Patente.of(p).points() == 14, "six points"); Patente.lose(p, 30, "x"); h.assertTrue(!Patente.of(p).car() && !Patente.of(p).theory() && Patente.of(p).points() == 0, "withdrawn"); Patente.theory(p, true); h.assertTrue(Patente.of(p).points() == 20, "and back");
        h.assertTrue(Patente.premium(14) == 60 && Patente.premium(1) == 21, "premiums"); NapoliStreet.credit(p, 200 - NapoliStreet.cash(p), "prova", "Prova"); Patente.insure(p); h.assertTrue(Patente.insured(p) && NapoliStreet.cash(p) == 140, "insured " + NapoliStreet.cash(p));
        SpeedCameras.ticket(p, "Prova", 100); h.assertTrue(p.getAttachedOrElse(SpeedCameras.FINES, List.of()).getLast().due(Patente.today(p)) == 70, "a ticket with its discount"); h.succeed();
    }
    @GameTest public void doubleRowsAndDrives(GameTestHelper h) {
        var map = RealMap.get(); int kerb = 0, twice = 0; for (int x = -900; x < 700; x += 3) for (int z = -1800; z < 200; z += 7) switch (Patente.parking(x, z)) { case KERB -> kerb++; case DOUBLE -> twice++; default -> {} } Napuli.LOGGER.info("[PATENTE] kerb {} double {}", kerb, twice); h.assertTrue(kerb > 1000 && twice > 200, "kerbs and rows " + kerb + " " + twice);
        int ok = 0, all = 0; for (var o : Uffici.ALL) if (o.kind().equals("guida")) { all++; var w = Esame.way(o.at(), 11); if (w == null) { Napuli.LOGGER.info("[PATENTE] no drive from {}", o); continue; } ok++; h.assertTrue(Patente.parking(BlockPos.containing(w.end().at()).getX(), BlockPos.containing(w.end().at()).getZ()) == Patente.Place.KERB, "the slot is at the kerb " + w); }
        h.assertTrue(ok >= all - 1 && ok > 4, "drives " + ok + " of " + all); h.succeed();
    }
}
