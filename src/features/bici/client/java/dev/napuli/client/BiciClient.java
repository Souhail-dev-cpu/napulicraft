package dev.napuli.client;

import dev.napuli.Bicicletta;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;

/** Feet that follow the pedals, hands on the bars; on the electric scooter one stands with a foot behind the other. */
public final class BiciClient {
    private static Bicicletta under(int id) { var mc = Minecraft.getInstance(); var e = mc.level == null ? null : mc.level.getEntity(id); return e != null && e.getVehicle() instanceof Bicicletta b ? b : null; }
    public static boolean stands(int id) { var b = under(id); return b != null && b.stands(); }
    public static boolean pose(HumanoidModel<?> m, int id, float age) {
        var b = under(id); if (b == null) return false; float part = age % 1, turn = b.steering(part);
        if (b.stands()) { m.rightLeg.setRotation(.16f, 0, .03f); m.leftLeg.setRotation(-.2f, 0, -.02f); m.rightLeg.z += 1.2f; m.leftLeg.z -= 1; m.rightArm.setRotation(-1.02f + turn * .5f, -.14f, 0); m.leftArm.setRotation(-1.02f - turn * .5f, .14f, 0); return true; }
        float a = b.turned(part) * .45f; for (int side = 0; side < 2; side++) { var leg = side == 0 ? m.rightLeg : m.leftLeg; float t = a + side * Mth.PI, up = Mth.cos(t); leg.setRotation(-.98f - .36f * up, side == 0 ? .06f : -.06f, 0); ((SportActionClient.Bend) (Object) leg).napuli$bend(.95f + .42f * up, SportActionClient.KNEE); }
        m.rightArm.setRotation(-1.08f + turn * .35f, -.06f, 0); m.leftArm.setRotation(-1.08f - turn * .35f, .06f, 0); return true;
    }
    private BiciClient() {}
}
