package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.Sdraiati;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.*;
import org.joml.Quaternionf;

/** Whoever lies on a sunbed: back on the rest, legs straight, one in three with the hands behind the head. */
public final class ReclineClient {
    private static float back(int id) { var mc = Minecraft.getInstance(); var e = mc.level == null ? null : mc.level.getEntity(id); return e == null || !e.isPassenger() ? 0 : Sdraiati.back(e); }
    public static void rotate(LivingEntityRenderState state, PoseStack stack) {
        int id = state instanceof AvatarRenderState a ? a.id : state instanceof NapoliResidentModel.State r ? r.footballActor : -1; float back = id < 0 ? 0 : back(id); if (back == 0) return;
        stack.translate(0, .7f, 0); stack.rotate(new Quaternionf().rotationX(back)); stack.translate(0, -.7f, 0);
    }
    /** true when the limbs have been laid down, and knees and elbows have to follow */
    public static boolean pose(HumanoidModel<?> m, int id) {
        float back = back(id); if (back == 0) return false; m.rightLeg.setRotation(back - 1.52f, .05f, .02f); m.leftLeg.setRotation(back - 1.52f, -.05f, -.02f); m.head.xRot = Math.clamp(m.head.xRot, -.6f, .3f) * .4f + .22f; m.head.yRot *= .5f;
        if (id % 3 == 0) { m.rightArm.setRotation(-2.75f, -.35f, -.55f); m.leftArm.setRotation(-2.75f, .35f, .55f); } else { m.rightArm.setRotation(back * .2f - .22f, 0, .16f); m.leftArm.setRotation(back * .2f - .22f, 0, -.16f); } m.body.setRotation(0, 0, 0); return true;
    }
    private ReclineClient() {}
}
