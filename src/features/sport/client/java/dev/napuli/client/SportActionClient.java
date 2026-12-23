package dev.napuli.client;

import dev.napuli.SportAction;
import dev.napuli.SportAction.Move;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the gestures the server announces: the same frames on a player, on a resident and on the clothes of both. */
public final class SportActionClient {
    /** a knee or an elbow: implemented by every ModelPart, back to straight when the pose is reset */
    public interface Bend { void napuli$bend(float angle, float joint); float napuli$angle(); float napuli$joint(); }
    static final float ELBOW = 4, KNEE = 6, OUT = 4;

    private record Playing(Move move, boolean left, int start, float[] from) {}
    private static final Map<Integer, Playing> ACTIVE = new HashMap<>();
    private static int tick;
    private static net.minecraft.client.multiplayer.ClientLevel level;

    private SportActionClient() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SportAction.TYPE, (packet, context) -> {
            var moves = Move.values();
            if (packet.move() >= 0 && packet.move() < moves.length) {
                syncLevel(context.client().level);
                play(packet.actor(), moves[packet.move()], packet.left());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            syncLevel(client.level);
            tick++;
            ACTIVE.values().removeIf(p -> tick - p.start >= p.move.ticks + (SportMotion.clip(p.move) == null ? 0 : OUT));
        });
    }
    static void play(int actor, Move move, boolean left) {
        if (move == Move.BENCH_STOP) { ACTIVE.remove(actor); return; }
        var before = ACTIVE.get(actor);
        var clip = SportMotion.clip(move);
        // a loop that goes on keeps its beat
        if (before != null && before.move == move && before.left == left && clip != null && clip.loop && tick - before.start <= move.ticks + 2) {
            int whole = (tick - before.start) / move.ticks * move.ticks;
            ACTIVE.put(actor, new Playing(move, left, before.start + whole, tick - before.start - whole < 3 ? before.from : now(before, 0)));
            return;
        }
        ACTIVE.put(actor, new Playing(move, left, tick, before == null || SportMotion.clip(before.move) == null ? null : now(before, 0)));
    }

    private static void syncLevel(net.minecraft.client.multiplayer.ClientLevel current) {
        if (current == level) return;
        level = current;
        ACTIVE.clear();
    }

    public static boolean bench(int id) {
        var pose = ACTIVE.get(id);
        return pose != null && (pose.move == Move.BENCH_IDLE || pose.move == Move.BENCH_PRESS);
    }
    public static boolean active(int id) { return ACTIVE.containsKey(id); }
    static Move move(int id) { var p = ACTIVE.get(id); return p == null ? null : p.move; }

    private static float ease(float t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    /** the channels at this moment, already scaled for the way in and the way out */
    private static float[] now(Playing p, float partial) {
        var out = new float[SportMotion.SIZE];
        float t = tick - p.start + partial;
        var clip = SportMotion.clip(p.move);
        clip.sample(clip.loop ? t % p.move.ticks : t, out);
        if (p.left) SportMotion.mirror(out);
        if (t >= p.move.ticks) out[SportMotion.TURN] = Mth.wrapDegrees(out[SportMotion.TURN]);
        if (p.from != null && t < 2.5f) {
            float k = ease(t / 2.5f);
            for (int i = 0; i < out.length; i++) {
                float from = p.from[i];
                // the body as a whole never unwinds a full turn to get back
                if (i == SportMotion.TURN || i == SportMotion.LEAN || i == SportMotion.ROLL) from = out[i] + Mth.wrapDegrees(from - out[i]);
                out[i] = Mth.lerp(k, from, out[i]);
            }
        }
        return out;
    }
    private static float weight(Playing p, float partial) {
        float t = tick - p.start + partial;
        return Math.min(p.from == null ? ease(t / 1.6f) : 1, 1 - ease((t - p.move.ticks) / OUT));
    }

    static int id(Object state) { return state instanceof NapoliResidentModel.State s ? s.footballActor : state instanceof AvatarRenderState a ? a.id : 0; }

    /** the body as a whole: leaps, dives and slides. Called where the renderer has just turned the figure to its yaw */
    public static void rotate(LivingEntityRenderState state, PoseStack stack) {
        int id = id(state);
        var p = id == 0 && !(state instanceof AvatarRenderState) ? null : ACTIVE.get(id);
        if (p == null || SportMotion.clip(p.move) == null) return;
        float partial = state.ageInTicks % 1, w = weight(p, partial);
        var c = now(p, partial);
        float up = c[SportMotion.Y];
        if (state instanceof AvatarRenderState && up > 0 && p.move != Move.FALL_OVER) up = 0; // a player really jumps
        stack.translate(c[SportMotion.X] * w, up * w, -c[SportMotion.Z] * w);
        if (c[SportMotion.TURN] == 0 && c[SportMotion.ROLL] == 0 && c[SportMotion.LEAN] == 0) return;
        float r = Mth.DEG_TO_RAD * w;
        stack.translate(0, .75f, 0);
        stack.rotate(new Quaternionf().rotationY(c[SportMotion.TURN] * r).rotateZ(-c[SportMotion.ROLL] * r).rotateX(-c[SportMotion.LEAN] * r));
        stack.translate(0, -.75f, 0);
    }

    private static final Vector3f AT = new Vector3f();
    private static void place(ModelPart part, float x, float y, float z, Quaternionf turn, float w) {
        var q = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).slerp(turn, w);
        var angles = q.get(new Matrix3f()).getEulerAnglesZYX(new Vector3f());
        part.x = Mth.lerp(w, part.x, x); part.y = Mth.lerp(w, part.y, y); part.z = Mth.lerp(w, part.z, z);
        part.setRotation(angles.x, angles.y, angles.z);
    }
    /** pitch, sideways, turn and joint of a limb; side = 1 right, -1 left */
    private static Quaternionf limb(float raise, float out, float turn, int side) {
        return new Quaternionf().rotationZYX(side * out * Mth.DEG_TO_RAD, turn * Mth.DEG_TO_RAD * side, -raise * Mth.DEG_TO_RAD);
    }
    private static final String[] COVERS = {"left_sleeve", "right_sleeve", "left_pants", "right_pants"};
    static void bend(ModelPart limb, float angle, float joint) {
        ((Bend) (Object) limb).napuli$bend(angle, joint);
        for (var name : COVERS) if (limb.hasChild(name)) ((Bend) (Object) limb.getChild(name)).napuli$bend(angle, joint);
    }
    private static void joint(ModelPart limb, float angle, float w, float at) {
        if (limb.hasChild("lower")) { var lower = limb.getChild("lower"); lower.xRot = Mth.lerp(w, lower.xRot, angle * Mth.DEG_TO_RAD); if (lower.visible) return; }
        bend(limb, angle * w * Mth.DEG_TO_RAD, at);
    }

    public static boolean pose(HumanoidModel<?> model, int id, float age) {
        var active = ACTIVE.get(id);
        if (active == null) return false;
        if (SportMotion.clip(active.move) == null) { gym(model, active, age); return true; }
        float partial = age % 1, w = weight(active, partial);
        var c = now(active, partial);
        float r = Mth.DEG_TO_RAD;
        // the chest turns over the hips and carries shoulders and neck with it
        var chest = new Quaternionf().rotationZYX(-c[SportMotion.BANK] * r, -c[SportMotion.TWIST] * r, c[SportMotion.BOW] * r);
        chest.transform(AT.set(0, -12, 0));
        float hx = AT.x, hy = 12 + AT.y, hz = AT.z;
        place(model.body, hx, hy, hz, chest, w);
        model.head.x = Mth.lerp(w, model.head.x, hx); model.head.y = Mth.lerp(w, model.head.y, hy); model.head.z = Mth.lerp(w, model.head.z, hz);
        // the eyes stay on the game: the head keeps its own look and adds to it
        model.head.xRot -= c[SportMotion.HP] * r * w; model.head.yRot -= c[SportMotion.HY] * r * w; model.head.zRot -= c[SportMotion.HR] * r * w;
        for (int side = 1; side >= -1; side -= 2) {
            int a = side == 1 ? SportMotion.RA : SportMotion.LA, l = side == 1 ? SportMotion.RL : SportMotion.LL;
            var arm = side == 1 ? model.rightArm : model.leftArm; var leg = side == 1 ? model.rightLeg : model.leftLeg;
            chest.transform(AT.set(-5 * side, -10, 0));
            place(arm, AT.x, 12 + AT.y, AT.z, new Quaternionf(chest).mul(limb(c[a], c[a + 1], -c[a + 2], side)), w);
            joint(arm, -c[a + 3], w, ELBOW);
            place(leg, -1.9f * side, 12, 0, limb(c[l], c[l + 1], c[l + 2], side), w);
            joint(leg, c[l + 3], w, KNEE);
        }
        return true;
    }

    private static void gym(HumanoidModel<?> model, Playing active, float age) {
        float phase = Math.clamp((tick - active.start + age % 1) / active.move.ticks, 0, 1), energy = (float) Math.sin(Math.PI * phase);
        if (active.move == Move.BENCH_IDLE || active.move == Move.BENCH_PRESS) {
            float extension = active.move == Move.BENCH_PRESS ? energy : 0;
            model.body.xRot = 0;
            model.head.xRot = 0;
            model.head.yRot = 0;
            model.leftLeg.xRot = .08f;
            model.rightLeg.xRot = .08f;
            model.leftArm.xRot = -1.12f - extension * .48f;
            model.rightArm.xRot = model.leftArm.xRot;
            model.leftArm.zRot = -.38f + extension * .18f;
            model.rightArm.zRot = -model.leftArm.zRot;
            return;
        }
        boolean overhead = active.move == Move.SHOULDER_PRESS;
        model.leftArm.xRot = overhead ? -1.45f - energy * 1.55f : -.65f - energy * .92f;
        model.rightArm.xRot = model.leftArm.xRot;
        model.leftArm.zRot = -.54f + energy * .28f;
        model.rightArm.zRot = -model.leftArm.zRot;
    }

    // ---------------------------------------------------------------- clothes that are a model of their own
    record Worn(PartPose head, PartPose body, PartPose rightArm, PartPose leftArm, PartPose rightLeg, PartPose leftLeg, float rightElbow, float leftElbow, float rightKnee, float leftKnee, PartPose belly) {}
    private static float lower(ModelPart limb, boolean articulated) { return articulated ? limb.getChild("lower").xRot : ((Bend) (Object) limb).napuli$angle(); }
    /** what a player wears follows him too: the pose just drawn, by entity */
    private static final Map<Integer, Worn> PLAYERS = new HashMap<>();
    public static void wearing(HumanoidModel<?> m, int id, boolean posed) { if (posed) PLAYERS.put(id, wear(m, false)); else PLAYERS.remove(id); }
    static Worn wear(HumanoidModel<?> m, boolean articulated) {
        return new Worn(m.head.storePose(), m.body.storePose(), m.rightArm.storePose(), m.leftArm.storePose(), m.rightLeg.storePose(), m.leftLeg.storePose(),
                lower(m.rightArm, articulated), lower(m.leftArm, articulated), lower(m.rightLeg, articulated), lower(m.leftLeg, articulated), PhysiqueClient.belly(m));
    }
    /** the shirt of a resident follows his chest and his arms, elbows included */
    public static void dress(HumanoidModel<?> clothes, Object state) {
        var w = clothes instanceof NapoliResidentModel || clothes instanceof net.minecraft.client.model.player.PlayerModel ? null : state instanceof NapoliResidentModel.State s ? s.worn : state instanceof AvatarRenderState a ? PLAYERS.get(a.id) : null;
        if (w == null) return;
        clothes.head.loadPose(w.head); clothes.body.loadPose(w.body); PhysiqueClient.belly(clothes, w.belly);
        clothes.rightArm.loadPose(w.rightArm); clothes.leftArm.loadPose(w.leftArm); clothes.rightLeg.loadPose(w.rightLeg); clothes.leftLeg.loadPose(w.leftLeg);
        bend(clothes.rightArm, w.rightElbow, ELBOW); bend(clothes.leftArm, w.leftElbow, ELBOW);
        bend(clothes.rightLeg, w.rightKnee, KNEE); bend(clothes.leftLeg, w.leftKnee, KNEE);
    }
}
