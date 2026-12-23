package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.Physique;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The body as it is seen: every part grows by its own amount, the belly is a box more cut out of the same skin, and who is too fat rolls. Still all boxes. */
public final class PhysiqueClient {
    public static final String BELLY = "napuli_pancia", JACKET = "napuli_pancia_giacca";
    /** seven rows of the trunk, from the ribs to the belt: with this corner the sides fall on the same rows of the skin */
    public static void belly(MeshDefinition mesh, String name, int v, CubeDeformation size) {
        mesh.getRoot().getChild("body").addOrReplaceChild(name, CubeListBuilder.create().texOffs(16, v).addBox(-4, -3.5f, -2, 8, 7, 4, size), PartPose.offset(0, 7.5f, 0));
    }
    public static void flat(HumanoidModel<?> m) { for (var n : new String[] {BELLY, JACKET}) if (m.body.hasChild(n)) m.body.getChild(n).visible = false; }
    static PartPose belly(HumanoidModel<?> m) { if (!m.body.hasChild(BELLY)) return null; var b = m.body.getChild(BELLY); return b.visible ? b.storePose() : null; }
    static void belly(HumanoidModel<?> clothes, PartPose as) { if (as == null || !clothes.body.hasChild(BELLY)) return; var b = clothes.body.getChild(BELLY); b.visible = true; b.loadPose(as); }

    // ---------------------------------------------------------------- who weighs what, eased from tick to tick
    private static final class Shown { float fat, was; float ball, ballWas, turn, turnWas; Vec3 at; int seen; }
    private static final Map<Integer, Shown> PLAYERS = new HashMap<>();
    private static int ticks;
    private static final float RADIUS = .66f;

    static void register() { ClientTickEvents.END_CLIENT_TICK.register(PhysiqueClient::tick); }
    private static void tick(Minecraft mc) {
        if (mc.level == null) { PLAYERS.clear(); speed = Vec3.ZERO; return; } if (mc.isPaused()) return; ticks++;
        for (Player p : mc.level.players()) {
            var look = Physique.look(p); var s = PLAYERS.computeIfAbsent(p.getId(), id -> { var n = new Shown(); n.fat = n.was = look.fat(); return n; }); s.seen = ticks;
            s.was = s.fat; s.fat += Math.clamp(look.fat() - s.fat, -.8f, .8f); s.ballWas = s.ball; s.turnWas = s.turn;
            var now = p.position(); var d = s.at == null ? Vec3.ZERO : now.subtract(s.at); s.at = now; double far = d.horizontalDistance(); boolean rolls = Physique.rolls(p) && far < 3;
            s.ball = Math.clamp(s.ball + (rolls && far > .035 ? .16f : -.09f), 0, 1);
            if (s.ball > 0 && far > .01) { float yaw = p.yBodyRot * Mth.DEG_TO_RAD; double ahead = -Mth.sin(yaw) * d.x + Mth.cos(yaw) * d.z; s.turn += (float) (Math.abs(ahead) > far * .5 ? ahead : far) / RADIUS; }
            else if (s.turn != 0) { // comes to rest on his feet
                float whole = Math.round(s.turn / Mth.TWO_PI) * Mth.TWO_PI; s.turn += (whole - s.turn) * .22f; if (Math.abs(whole - s.turn) < .02f) { s.turn = 0; s.turnWas = 0; }
            }
            if (rolls && s.ball > .8f && (int) (s.turn / Mth.PI) != (int) (s.turnWas / Mth.PI)) mc.level.playLocalSound(now.x, now.y, now.z, SoundEvents.WOOL.stepSound().orElseThrow().value(), net.minecraft.sounds.SoundSource.PLAYERS, .5f, .55f, false);
        }
        PLAYERS.values().removeIf(s -> s.seen != ticks); if (mc.player != null) drive(mc, mc.player);
    }

    // ---------------------------------------------------------------- a ball does not stop when the legs do
    private static Vec3 speed = Vec3.ZERO; private static double height; private static boolean turned;
    private static void drive(Minecraft mc, LocalPlayer p) {
        boolean rolls = Physique.rolls(p);
        // he has to see himself; the first person comes back when he stands
        if (rolls && !turned && mc.options.getCameraType().isFirstPerson() && !HudClient.playing()) { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); turned = true; }
        if (!rolls && turned) { turned = false; if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON); }
        double fell = p.getY() - height; height = p.getY(); if (!rolls || p.isInWater() || p.onClimbable()) { speed = Vec3.ZERO; return; } if (!p.onGround()) return;
        if (p.horizontalCollision && speed.horizontalDistance() > .14) {
            speed = speed.scale(-.55); p.playSound(SoundEvents.SLIME_JUMP_SMALL, .8f, .7f); p.setDeltaMovement(speed.x, .16, speed.z); return;
        }
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, sin = Mth.sin(yaw), cos = Mth.cos(yaw), a = p.xxa, b = p.zza; boolean pushes = Math.abs(a) + Math.abs(b) > .01f;
        double push = p.isSprinting() ? .0112 : .0072; var want = new Vec3(a * cos - b * sin, 0, b * cos + a * sin); if (want.lengthSqr() > 1) want = want.normalize();
        speed = speed.scale(pushes ? .955 : .93).add(want.scale(push)); double v = speed.horizontalDistance();
        // downhill it goes by itself, uphill it costs
        if (fell < -.015 && fell > -1.2 && v > .02) speed = speed.scale(1 + Math.min(.12, -fell * .28)); else if (fell > .03) speed = speed.scale(.965);
        v = speed.horizontalDistance(); if (v > .58) speed = speed.scale(.58 / v); if (v < .004) speed = Vec3.ZERO; p.setDeltaMovement(speed.x, p.getDeltaMovement().y, speed.z);
    }

    // ---------------------------------------------------------------- the figure
    /** true when anything has changed from the figure of everybody */
    public static boolean shape(HumanoidModel<?> m, AvatarRenderState state) {
        var mc = Minecraft.getInstance(); var e = mc.level == null ? null : mc.level.getEntity(state.id); if (e == null) return false; var look = Physique.look(e); var s = PLAYERS.get(state.id); float part = state.ageInTicks % 1;
        float fat = s == null ? look.fat() : Mth.lerp(part, s.was, s.fat), t = fat < 20 ? (fat - 20) / 20 * .2f : (fat - 20) / 80, ball = s == null || state.isPassenger ? 0 : Mth.lerp(part, s.ballWas, s.ball);
        return shape(m, t, look.muscle() / 100f, ball * ball * (3 - 2 * ball));
    }
    /** an athlete has the figure he was born with */
    static void shape(HumanoidModel<?> m, int id) {
        var mc = Minecraft.getInstance(); var e = mc.level == null ? null : mc.level.getEntity(id); if (e == null) return; var look = Physique.look(e); if (!look.athlete() || look.body() == null) return; shape(m, look.body().wide, look.body().brawn * .55f, 0);
    }
    /** t: from -0.2 skin and bones to 1 a ball; u: muscle; ball: how far he has gone from walking to rolling */
    private static boolean shape(HumanoidModel<?> m, float t, float u, float ball) {
        if (Math.abs(t) < .012f && u < .02f && ball == 0) return false; float fat = Math.max(0, t), wide = 1 + (t > 0 ? .27f : .5f) * t + .11f * u, deep = 1 + (t > 0 ? .38f : .9f) * t + .12f * u;
        m.body.xScale *= wide; m.body.zScale *= deep;
        if (fat > .04f) for (var n : new String[] {BELLY, JACKET}) if (m.body.hasChild(n)) {
            var b = m.body.getChild(n); b.visible = n.equals(BELLY) || !m.body.hasChild("jacket") || m.body.getChild("jacket").visible;
            b.xScale = 1 + .32f * fat; b.yScale = 1 + .16f * fat; b.zScale = 1 + (.95f + .35f * ball) * fat; b.z = -1.45f * fat * (1 - ball);
        }
        float arm = 1 + (t > 0 ? .24f : .4f) * t + .24f * u, out = 4 * (wide - 1) + (arm - 1) * .8f, leg = 1 + .4f * t + .05f * u;
        for (int side = -1; side <= 1; side += 2) { // -1 is the right
            var a = side < 0 ? m.rightArm : m.leftArm; var l = side < 0 ? m.rightLeg : m.leftLeg;
            a.x += side * out; a.xScale *= arm; a.zScale *= arm; a.zRot -= side * (.5f * fat + .06f * u);
            l.x += side * 1.9f * .4f * t; l.xScale *= leg; l.zScale *= 1 + .42f * t + .06f * u;
            if (ball > 0) {
                a.xRot = Mth.lerp(ball, a.xRot, 0); a.yRot = Mth.lerp(ball, a.yRot, 0); a.zRot = Mth.lerp(ball, a.zRot, -side * 1.3f); a.yScale *= 1 - .42f * ball; a.y += 2.6f * ball;
                l.xRot = Mth.lerp(ball, l.xRot, 0); l.zRot = Mth.lerp(ball, l.zRot, -side * .22f); l.yScale *= 1 - .52f * ball; l.y -= .6f * ball;
            }
        }
        m.head.xScale *= 1 + .1f * fat; m.head.zScale *= 1 + .08f * fat; m.head.y += 4.4f * ball; m.head.xRot = Mth.lerp(ball, m.head.xRot, .1f); return true;
    }
    /** the waddle, and the roll around the middle of the ball */
    public static void rotate(LivingEntityRenderState state, PoseStack stack) {
        if (!(state instanceof AvatarRenderState a) || a.isPassenger) return; var s = PLAYERS.get(a.id); if (s == null) return; float part = a.ageInTicks % 1, fat = Math.max(0, Mth.lerp(part, s.was, s.fat) - 30) / 70, ball = Mth.lerp(part, s.ballWas, s.ball);
        if (fat > 0 && ball < 1) stack.rotate(new Quaternionf().rotationZ(Mth.sin(a.walkAnimationPos * .6662f) * .11f * fat * (1 - ball) * Math.min(1, a.walkAnimationSpeed * 1.6f)));
        if (ball <= 0 && s.turn == 0) return; float turn = Mth.lerp(part, s.turnWas, s.turn);
        stack.translate(0, 1.05f - .39f * ball, 0); stack.rotate(new Quaternionf().rotationX(-turn)); stack.translate(0, -1.05f, 0);
    }
    private PhysiqueClient() {}
}
