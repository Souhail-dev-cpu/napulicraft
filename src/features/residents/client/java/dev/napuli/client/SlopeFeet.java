package dev.napuli.client;

import dev.napuli.RealSlope;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;

/** On a slope each foot rests at its own height: the body goes down to the lower one, the other leg bends up under it. */
public final class SlopeFeet {
    private SlopeFeet() {}

    /** a vehicle lies on its wheels: to be called when the pose already looks where the vehicle goes */
    static void lean(com.mojang.blaze3d.vertex.PoseStack pose, RealSlope.Lean lean) {
        if (lean == RealSlope.Lean.LEVEL) return;
        pose.translate(0, lean.lift(), 0);
        pose.rotateDegrees(com.mojang.math.Axis.XP, lean.pitch() * Mth.RAD_TO_DEG);
        pose.rotateDegrees(com.mojang.math.Axis.ZP, lean.roll() * Mth.RAD_TO_DEG);
    }

    public static void settle(HumanoidModel<?> model, HumanoidRenderState state) {
        if (state.isPassenger || state.hasPose(Pose.SLEEPING) || state.swimAmount > 0 || Minecraft.getInstance().level == null || !RealSlope.here(Minecraft.getInstance().level)) return;
        double ground = RealSlope.height(state.x, state.z);
        if (Double.isNaN(ground) || Math.abs(ground - state.y) > .2) return;
        float right = foot(model.rightLeg, state, ground), left = foot(model.leftLeg, state, ground), low = Math.min(0, Math.min(right, left));
        if (Math.abs(right) + Math.abs(left) < .05f) return;
        model.root().y -= low;
        model.rightLeg.y -= right - low;
        model.leftLeg.y -= left - low;
    }

    /** ground under this foot above the middle of the body, in model pixels */
    private static float foot(ModelPart leg, HumanoidRenderState state, double ground) {
        float scale = 15 * state.scale, side = leg.x / scale, ahead = -Mth.sin(leg.xRot) * 11 / scale, yaw = state.bodyRot * Mth.DEG_TO_RAD;
        double h = RealSlope.height(state.x - Mth.sin(yaw) * ahead + Mth.cos(yaw) * side, state.z + Mth.cos(yaw) * ahead + Mth.sin(yaw) * side);
        return Double.isNaN(h) || Math.abs(h - ground) > .6 ? 0 : Math.clamp((float) (h - ground) * scale, -4.5f, 4.5f);
    }
}
