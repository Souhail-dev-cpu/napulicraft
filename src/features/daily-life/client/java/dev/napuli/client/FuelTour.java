package dev.napuli.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.input.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the petrol station. */
public final class FuelTour {
    private static int phase, at;
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-benzina_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    private static void next(int t) { phase = phase == 0 && System.getenv("NAPULI_SELF") != null ? 3 : phase + 1; at = t + 1; }
    public static boolean step(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        int u = t - at;
        switch (phase) {
            case 0 -> { if (u == 0) server.accept(FuelStage::arrive); if (u == 240) { photo(mc, "piazzale"); next(t); } }
            case 1, 2 -> { // a customer and the attendant
                boolean bike = phase == 2; String n = bike ? "moto" : "auto";
                if (u == 0) server.accept(p -> FuelStage.customer(p, bike));
                if (u == 30 || u == 60) photo(mc, n + "_arriva" + u);
                if (u < 60 || u < 900 && !FuelStage.busy() && u < 300) return false;
                if (from < 0) from = u;
                int k = u - from;
                if (k == 6) { server.accept(FuelStage::near); mc.options.fov().set(60); }
                if (k > 10 && k % 12 == 0) photo(mc, n + "_" + String.format("%03d", k));
                if (k > 20 && !FuelStage.busy() || k > 700) { Napuli.LOGGER.info("[REALTEST] ok: {} served in {} ticks", n, k); from = -1; mc.options.fov().set(70); next(t); }
            }
            case 3 -> { // self service, with the player's own hands
                if (u == 0) { server.accept(FuelStage::mine); }
                if (u == 40) { Napuli.LOGGER.info("[REALTEST] aiming at {} {}", mc.hitResult.getType(), mc.hitResult.getLocation()); mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 43) mc.options.keyUse.setDown(false);
                if (u == 56) { photo(mc, "schermo"); if (!(mc.gui.screen() instanceof PumpScreen s)) throw new AssertionError("No pump screen: " + mc.gui.screen()); if (s.served()) throw new AssertionError("Self comes first"); s.choose(10); }
                if (u == 62) { server.accept(FuelStage::beside); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); }
                if (u == 70) server.accept(FuelStage::click);
                if (u == 104) server.accept(FuelStage::pump);
                if (u == 124) server.accept(FuelStage::back);
                if (u == 130) server.accept(FuelStage::click);
                if (u == 160) mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (u == 180) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (u == 300) server.accept(FuelStage::pump);
                if (u == 324) server.accept(FuelStage::back);
                if (u == 330) server.accept(FuelStage::click);
                if (u >= 72 && u < 184 && u % 8 == 0 || u == 310 || u == 340 || u == 350) photo(mc, "self_" + String.format("%03d", u));
                if (u == 372) server.accept(FuelStage::paid);
                if (u == 380) { mc.options.setCameraType(CameraType.FIRST_PERSON); return true; }
            }
            default -> {}
        }
        return false;
    }
    private static int from = -1;
    private FuelTour() {}
}
