package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.*;
import dev.napuli.Viaggi.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the ships and aeroplanes of the timetable. They are no entities: those are only told of within a few chunks,
 * and a ship of three hundred metres or an airliner on the approach is seen from the other side of town.
 * Beyond the drawn world they are shown smaller and nearer, in the same place of the sky.
 */
public final class ViaggiClient {
    private static final Map<String, MeshModel> MODELS = new HashMap<>();
    private static final Set<String> HIDDEN = new HashSet<>(), QUAY = new HashSet<>();
    private static final Map<String, Noise> NOISES = new HashMap<>();
    private static final Map<String, Integer> PHASES = new HashMap<>();
    /** moves the timetable for pictures and checks */
    public static double shift;
    private static int ticks, drawn;

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(ViaggiClient::draw);
        ClientTickEvents.END_CLIENT_TICK.register(ViaggiClient::tick);
    }
    public static int drawn() { return drawn; }
    private static boolean here(Minecraft mc) { return mc.level != null && mc.player != null && mc.level.dimension() == NapoliMap.LEVEL; }
    public static double now(Minecraft mc, float partial) { return mc.level.getOverworldClockTime() % Viaggi.DAY + partial + shift; }

    private static MeshModel model(String mesh) {
        return MODELS.computeIfAbsent(mesh, id -> { var m = new MeshModel(id, false); m.bright("notte", "luci", "fari", "strobo"); return m; });
    }

    private static void draw(LevelSubmitContext context) {
        var mc = Minecraft.getInstance();
        drawn = 0;
        if (!here(mc)) return;
        var level = context.levelState();
        var camera = level.cameraRenderState.pos;
        double time = now(mc, level.worldPartialTicks), far = Math.max(64, mc.options.getEffectiveRenderDistance() * 16 * .82);
        double day = ((time % Viaggi.DAY) + Viaggi.DAY) % Viaggi.DAY;
        boolean night = day > 12400 && day < 23600;
        var out = context.submitNodeCollector();
        var stack = context.poseStack();
        for (var v : Viaggi.voyages()) {
            var pose = v.at(time);
            if (pose == null || HIDDEN.contains(v.id)) continue;
            var m = model(v.mesh);
            m.show("notte", night);
            boolean moored = v.docked(time);
            if (v.plane()) {
                m.show("carrello", v.wheels(time));
                m.show("fari", pose.speed() > 2);
                m.show("strobo", ((int) time + v.id.hashCode() & 31) < 3);
            } else {
                m.show("passerellaL", moored && QUAY.contains(v.id + "L"));
                m.show("passerellaR", moored && QUAY.contains(v.id + "R"));
            }
            double sway = v.plane() ? 0 : (moored ? .12 : .5) * (v.kind.equals("crociera") ? .5 : 1.6), beat = time * .035 + v.id.hashCode() % 50;
            put(m, v.look, pose, (float) (sway * Math.sin(beat * .8)), (float) (sway * Math.sin(beat)), v.halfLength(), camera, far, mc, stack, out, v.plane() ? 6000 : 1900);
            if (!v.plane() && pose.speed() > 1.5) foam(v, pose, camera, far, mc, stack, out);
        }
        for (var p : Viaggi.parked()) {
            var m = model(p.mesh());
            m.show("notte", false); m.show("carrello", true); m.show("fari", false); m.show("strobo", false);
            put(m, p.look(), p.pose(), 0, 0, 19, camera, far, mc, stack, out, 900);
        }
    }

    private static void put(MeshModel m, String look, Pose pose, float pitch, float roll, double half, Vec3 camera, double far, Minecraft mc, PoseStack stack, SubmitNodeCollector out, double limit) {
        Vec3 rel = pose.at().subtract(camera);
        double d = rel.length();
        if (d > limit) return;
        double near = Math.max(1, d + half * .6), k = Math.min(1, far / near);
        // on the edge of the drawn sea a ship still sits on the water
        double y = k < 1 && pose.y() < 70 ? rel.y * Mth.lerp(k, k, 1) : rel.y * k;
        stack.pushPose();
        stack.translate(rel.x * k, y, rel.z * k);
        stack.scale((float) k, (float) k, (float) k);
        stack.rotate(Axis.YP.rotationDegrees(180 - pose.yaw()));
        stack.rotate(Axis.XP.rotationDegrees(pose.pitch() + pitch));
        stack.rotate(Axis.ZP.rotationDegrees(-pose.roll() + roll));
        m.spin();
        m.submit(stack, out, texture(look), light(mc, pose), OverlayTexture.NO_OVERLAY);
        stack.popPose();
        drawn++;
    }
    private static void foam(Voyage v, Pose pose, Vec3 camera, double far, Minecraft mc, PoseStack stack, SubmitNodeCollector out) {
        double d = pose.at().subtract(camera).length();
        if (d > far + v.halfLength()) return;
        double force = Math.min(1, pose.speed() / 9), w = v.halfWidth() * (2.3 + 1.7 * force), l = v.halfLength() * (2 + 1.6 * force);
        var from = pose.point(0, 0, -v.halfLength() * .72);
        stack.pushPose();
        stack.translate(from.x - camera.x, 62.93 - camera.y, from.z - camera.z);
        stack.rotate(Axis.YP.rotationDegrees(180 - pose.yaw()));
        stack.scale((float) w, 1, (float) l);
        model("scia").submit(stack, out, texture("scia"), light(mc, pose), OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }
    private static Identifier texture(String look) { return Napuli.id("textures/entity/mezzi/" + look + ".png"); }
    private static int light(Minecraft mc, Pose pose) {
        var at = BlockPos.containing(pose.x(), Math.max(pose.y(), 63) + 6, pose.z());
        int block = mc.level.hasChunkAt(at) ? mc.level.getBrightness(LightLayer.BLOCK, at) : 0;
        return 15 << 20 | block << 4;
    }

    private static void tick(Minecraft mc) {
        if (!here(mc)) { for (var n : NOISES.values()) n.end(); NOISES.clear(); return; }
        if (mc.isPaused()) return;
        ticks++;
        double time = now(mc, 0);
        if (ticks % 20 == 1) hide(mc, time);
        for (var v : Viaggi.voyages()) {
            var pose = v.at(time);
            if (pose == null) { PHASES.remove(v.id); continue; }
            double d = pose.at().distanceTo(mc.player.getEyePosition());
            var old = NOISES.get(v.id);
            if (old != null && old.isStopped()) { NOISES.remove(v.id); old = null; }
            if (old == null && d < Noise.reach(v)) { var n = new Noise(v); NOISES.put(v.id, n); mc.getSoundManager().play(n); }
            if (v.plane()) continue;
            int left = v.left(time);
            Integer before = PHASES.put(v.id, left);
            if (before != null && d < 900) {
                // one long blast a minute before leaving, three when the lines are off, one on the way in
                for (int at : v.kind.equals("aliscafo") ? new int[]{60} : new int[]{1200, 0, -90, -180}) if (before > at && left <= at) blow(mc, pose, v, d);
                int in = v.leave - v.arrive + 900;
                if (before > in && left <= in) blow(mc, pose, v, d);
            }
            if (pose.speed() > 2 && d < 110) for (int i = 0; i < 5; i++) {
                double side = mc.level.getRandom().nextBoolean() ? 1 : -1, aft = -v.halfLength() + mc.level.getRandom().nextDouble() * v.halfLength() * .5;
                var p = pose.point(side * v.halfWidth() * (.35 + .65 * Math.min(1, (aft + v.halfLength()) / (v.halfLength() * .4))), 0, aft);
                mc.level.addParticle(ParticleTypes.SPLASH, p.x, 63.1, p.z, side * .1, .25, .1);
            }
        }
        var player = mc.player.position();
        if (ticks % 40 == 0 && mc.level.getRandom().nextInt(5) == 0 && player.y < 90 && mc.level.isBrightOutside()
                && RealCoast.near(mc.player.getBlockX(), mc.player.getBlockZ(), 60)) {
            var r = mc.level.getRandom();
            mc.level.playLocalSound(player.x + r.nextInt(60) - 30, player.y + 14, player.z + r.nextInt(60) - 30, CityTravel.GULL, SoundSource.AMBIENT, .55f, .88f + r.nextFloat() * .28f, false);
        }
    }
    private static void blow(Minecraft mc, Pose pose, Voyage v, double d) {
        var to = pose.at().subtract(mc.player.getEyePosition()).normalize().scale(Math.min(d, 24)).add(mc.player.getEyePosition());
        mc.level.playLocalSound(to.x, to.y, to.z, CityTravel.HORN, SoundSource.NEUTRAL, (float) (2.4 * (1 - d / 950)), v.kind.equals("crociera") ? .84f : v.kind.equals("traghetto") ? 1.05f : 1.6f, false);
    }

    /** whatever lies behind a hill that is not drawn is not drawn either, and on which side the quay is */
    private static void hide(Minecraft mc, double time) {
        HIDDEN.clear();
        var eye = mc.player.getEyePosition();
        double drawn = mc.options.getEffectiveRenderDistance() * 16 * .8;
        for (var v : Viaggi.voyages()) {
            if (QUAY.isEmpty() || ticks < 40) for (int s = -1; s <= 1; s += 2) { var p = v.berth().point(s * (v.halfWidth() + 8), 0, 20); if (v.kind.equals("crociera") && !RealCoast.sea(Mth.floor(p.x), Mth.floor(p.z))) QUAY.add(v.id + (s < 0 ? "L" : "R")); }
            var pose = v.at(time);
            if (pose == null) continue;
            var to = pose.at().add(0, v.plane() ? 6 : v.kind.equals("crociera") ? 38 : 8, 0);
            double d = to.distanceTo(eye);
            if (d < drawn + 40 || d > 6000) continue;
            for (double s = drawn; s < d - v.halfLength(); s += 24) {
                var p = eye.lerp(to, s / d);
                if (p.y > 560) continue;
                if (RealCoast.outline(Mth.floor(p.x), Mth.floor(p.z)) > p.y) { HIDDEN.add(v.id); break; }
            }
        }
    }

    private static final class Noise extends AbstractTickableSoundInstance {
        private final Voyage v;
        static double reach(Voyage v) { return v.plane() ? 700 : v.kind.equals("crociera") ? 230 : 150; }
        Noise(Voyage v) {
            super(v.plane() ? CityTravel.JET : CityTravel.ENGINE, SoundSource.NEUTRAL, RandomSource.create());
            this.v = v; looping = true; delay = 0; volume = .01f; attenuation = SoundInstance.Attenuation.NONE; tick();
        }
        void end() { stop(); }
        @Override public void tick() {
            var mc = Minecraft.getInstance();
            if (!here(mc)) { stop(); return; }
            double time = now(mc, 0);
            var pose = v.at(time);
            if (pose == null) { stop(); return; }
            var ear = mc.player.getEyePosition(); var way = pose.at().subtract(ear); double d = Math.max(0, way.length() - v.halfLength() * .5), reach = reach(v);
            if (d > reach + 30) { stop(); return; }
            double power, tone;
            if (v.plane()) { boolean leaving = v.left(time) < 0; double roll = Math.min(1, pose.speed() / 70); power = v.docked(time) ? .10 : .22 + .78 * roll * (leaving ? 1 : .62); tone = .72 + .38 * roll * (leaving ? 1 : .8); }
            else { power = (v.docked(time) ? .25 : .5 + .5 * Math.min(1, pose.speed() / 10)) * (v.kind.equals("aliscafo") ? .8 : .6); tone = (v.kind.equals("crociera") ? .7 : v.kind.equals("aliscafo") ? 1.45 : 1) * (.92 + .16 * Math.min(1, pose.speed() / 10)); }
            double near = Math.max(0, 1 - d / reach);
            volume += ((float) (power * near * near * (v.plane() ? 1.5 : 1)) - volume) * .12f;
            pitch += ((float) tone - pitch) * .08f;
            var from = ear.add(way.normalize().scale(Math.min(8, way.length())));
            x = from.x; y = from.y; z = from.z;
        }
        @Override public boolean canStartSilent() { return true; }
    }
    private ViaggiClient() {}
}
