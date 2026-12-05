package dev.napuli.client;

import dev.napuli.VicoliItems;
import dev.napuli.VicoliItems.Form;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

/** Match both camera views to the ticks of the synced hand use. */
public final class VicoliUsePose {
    public record Gesture(float x, float y, float z, float pitch, float yaw, float roll,
                          float armPitch, float armYaw, float armRoll) {}

    public static Gesture gesture(Form form) {
        return switch (form) {
            case SMOKE -> new Gesture(.26f, -.20f, -.75f, 20, -35, 44, -1.61f, -.33f, -.22f);
            case NASAL -> new Gesture(.16f, -.13f, -.73f, -36, -22, 16, -1.85f, -.33f, -.17f);
            case TABLET -> new Gesture(.19f, -.18f, -.73f, 10, -27, 35, -1.55f, -.30f, -.16f);
            case BUCCAL -> new Gesture(.16f, -.18f, -.73f, 14, -30, 48, -1.59f, -.36f, -.19f);
            case ORAL -> new Gesture(.19f, -.19f, -.75f, 72, -21, 21, -1.68f, -.26f, -.19f);
            case INJECTION -> new Gesture(.08f, -.28f, -.84f, -18, 20, 107, -1.09f, -.80f, -.23f);
            case SPRAY -> new Gesture(.16f, -.14f, -.74f, -11, -26, 13, -1.76f, -.32f, -.20f);
            case TOPICAL -> new Gesture(.03f, -.27f, -.84f, 29, 37, -67, -1.03f, -.73f, -.23f);
        };
    }

    public static float amount(Form form, float elapsed) {
        float progress = Math.clamp(elapsed / form.ticks(), 0, 1);
        if (form == Form.SMOKE) {
            return .98f * window(progress, .02f, .20f, .40f, .55f)
                    + .98f * window(progress, .54f, .65f, .79f, 1);
        }
        float hold = form == Form.TABLET || form == Form.BUCCAL ? .64f : .79f;
        return window(progress, 0, .30f, hold, 1);
    }

    private static float window(float progress, float start, float raised, float lower, float end) {
        float t = Math.clamp(Math.min((progress - start) / (raised - start), (end - progress) / (end - lower)), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static float wristMotion(Form form, float elapsed) {
        float progress = Math.clamp(elapsed / form.ticks(), 0, 1);
        return switch (form) {
            case TOPICAL -> Mth.sin(progress * 7 * Mth.PI) * window(progress, .27f, .37f, .68f, .81f);
            case SPRAY -> window(progress, .49f, .54f, .57f, .64f);
            case INJECTION -> .6f * window(progress, .37f, .45f, .68f, .82f);
            default -> 0;
        };
    }

    public static void pose(PlayerModel model, AvatarRenderState state) {
        if (!state.isUsingItem || state.isVisuallySwimming || state.isFallFlying) return;
        boolean right = (state.useItemHand == InteractionHand.MAIN_HAND) == (state.mainArm == HumanoidArm.RIGHT);
        var arm = right ? model.rightArm : model.leftArm;
        var sleeve = right ? model.rightSleeve : model.leftSleeve;
        var stack = right ? state.rightHandItemStack : state.leftHandItemStack;
        var form = VicoliItems.form(stack);
        if (form == null) return;
        var gesture = gesture(form);
        float amount = amount(form, state.ticksUsingItem);
        float wrist = wristMotion(form, state.ticksUsingItem);
        float side = right ? 1 : -1;
        float head = form.usesBothArms() ? 0 : Math.clamp(model.head.xRot, -.65f, .65f) * .52f;
        float headTurn = form.usesBothArms() ? 0 : Math.clamp(model.head.yRot, -.55f, .55f) * .55f;
        arm.xRot = Mth.lerp(amount, arm.xRot, gesture.armPitch + head + .085f * wrist);
        arm.yRot = Mth.lerp(amount, arm.yRot, gesture.armYaw * side + headTurn);
        arm.zRot = Mth.lerp(amount, arm.zRot, gesture.armRoll * side);
        sleeve.loadPose(arm.storePose());
        if (form.usesBothArms()) {
            var other = right ? model.leftArm : model.rightArm;
            other.xRot = Mth.lerp(amount, other.xRot, -1.27f);
            other.yRot = Mth.lerp(amount, other.yRot, .48f * side);
            other.zRot = Mth.lerp(amount, other.zRot, .29f * side);
            (right ? model.leftSleeve : model.rightSleeve).loadPose(other.storePose());
        }
    }

    private VicoliUsePose() {}
}
