package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.*;
import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.*;
import org.joml.Quaternionf;

/** Lanes, tables and machines at real size, and everything that moves on them. */
public final class GameTableRenderer extends EntityRenderer<GameTable, GameTableRenderer.State> {
    static final class State extends EntityRenderState { GameTable table; float delta; }
    private static final String[] MESH = {"sala_pista", "sala_biliardo", "sala_gabbia", "sala_bersaglio", "sala_biliardino", "sala_canestro"}, SKIN = {"pista", "biliardo", "gabbia", "bersaglio", "biliardino", "canestro"};
    private static final double[] TAG = {1.45, 1.5, 1.75, 2.5, 1.35, 3.3};
    private final MeshModel[] tables = new MeshModel[6];
    private final MeshModel ball = new MeshModel("sala_palla", false), pin = new MeshModel("sala_birillo", false), cue = new MeshModel("sala_stecca", false), bat = new MeshModel("sala_mazza", false), dart = new MeshModel("sala_freccia", false);
    private final Font font;

    GameTableRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        font = ctx.getFont();
        for (int i = 0; i < 6; i++) tables[i] = new MeshModel(MESH[i], false);
    }
    private static Identifier skin(String id) { return Napuli.id("textures/entity/sala/" + id + ".png"); }
    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(GameTable t, float delta) {
        return switch (t.kind()) { case BOWLING -> new AABB(t.toWorld(-1.4, -.5, -20.6), t.toWorld(1.4, 5, 4.7)); case BATTUTA -> new AABB(t.toWorld(-2.2, 0, -16), t.toWorld(2.2, 4.1, 2.2)); default -> t.getBoundingBox().inflate(3); };
    }
    @Override public void extractRenderState(GameTable t, State s, float delta) {
        super.extractRenderState(t, s, delta);
        s.table = t; s.delta = delta;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        s.nameTag = null;
        if (player == null || GameView.active()) return;
        var centre = t.getBoundingBox().getCenter();
        var shown = t.shown();
        if (net.minecraft.client.Minecraft.getInstance().crosshairPickEntity != t && (shown.phase != GameTable.WAIT || player.distanceToSqr(centre) > 12 * 12)) return;
        String line = shown.phase == GameTable.WAIT ? shown.who[0] + " aspetta uno sfidante" : shown.phase == GameTable.FREE || shown.phase == GameTable.OVER ? t.label() + " · clicca per giocare" : String.join(" contro ", shown.who);
        s.nameTag = Component.literal(line);
        s.nameTagAttachment = new Vec3(centre.x - t.getX(), TAG[t.kind().ordinal()], centre.z - t.getZ());
    }

    @Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        var t = s.table;
        var film = GameFilm.of(t);
        // under its own lamp
        int light = t.kind() == GameTable.Kind.BATTUTA ? s.lightCoords : s.lightCoords & 0xffff0000 | Math.max(s.lightCoords & 0xffff, 15 << 4), k = t.kind().ordinal();
        pose.pushPose();
        pose.rotate(Axis.YP.rotationDegrees(-90 * t.turns()));
        var mesh = tables[k];
        for (var part : mesh.root.getAllParts()) part.resetPose();
        boolean mine = GameView.on(t);
        switch (t.kind()) {
            case BOWLING -> lane(s, film, mesh, pose, out, light);
            case BILIARDO -> pool(s, film, mesh, pose, out, light, mine);
            case BATTUTA -> cage(s, film, mesh, pose, out, light, mine);
            case FRECCETTE -> darts(s, film, pose, out, light);
            case BILIARDINO -> foosball(s, film, mesh, pose, out, light);
            case CANESTRO -> hoop(s, film, pose, out, light);
        }
        mesh.spin();
        mesh.submit(pose, out, skin(SKIN[k]), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.submit(s, pose, out, camera);
    }
    private static ModelPart part(MeshModel mesh, String name) { return mesh.root.getChild(name); }
    private void sphere(PoseStack pose, SubmitNodeCollector out, String skin, double x, double y, double z, double r, Quaternionf turn, int light) {
        pose.pushPose();
        pose.translate(x, y, z);
        if (turn != null) pose.rotate(turn);
        pose.scale((float) r, (float) r, (float) r);
        ball.submit(pose, out, skin("palla_" + skin), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
    /** a line of writing on something that faces the player, centred on x */
    private void write(PoseStack pose, SubmitNodeCollector out, String text, double x, double y, double z, double high, int color, boolean centre) {
        pose.pushPose();
        pose.translate(x, y, z);
        float k = (float) high / 8;
        pose.scale(k, -k, k);
        out.submitText(pose, centre ? -font.width(text) / 2f : 0, 0, Component.literal(text).getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET, 0xf000f0, color, 0, 0);
        pose.popPose();
    }

    // ---------------------------------------------------------------- bowling
    private void lane(State s, GameFilm film, MeshModel mesh, PoseStack pose, SubmitNodeCollector out, int light) {
        var shown = s.table.shown();
        var roll = film.roll;
        double t = film.time(s.delta);
        var bar = part(mesh, "barra");
        double barY = .95, barD = 17.62;
        boolean playing = roll != null && t >= 0 && t < roll.seconds + 1.9;
        if (playing && t <= roll.seconds) {
            var f = roll.frames;
            double at = Math.min(t * 60, f.size() - 1);
            int i = (int) at, j = Math.min(i + 1, f.size() - 1);
            float w = (float) (at - i);
            float[] a = f.get(i), b = f.get(j);
            if (a[2] < 50) sphere(pose, out, film.shot.n % 2 == 0 ? "boccia_blu" : "boccia_rossa", mix(a[0], b[0], w), mix(a[1], b[1], w), -(b[2] > 50 ? a[2] : mix(a[2], b[2], w)), BowlingPhysics.BALL, new Quaternionf().rotationX(-mix(a[3], b[3], w)).rotateZ(.6f), light);
            for (int p = 0; p < 10; p++) { int o = 4 + p * 5; if ((film.shot.standing >> p & 1) != 0 && a[o + 1] > -.55) pin(pose, out, mix(a[o], b[o], w), mix(a[o + 1], Math.max(b[o + 1], -.6f), w), mix(a[o + 2], b[o + 2], w), a[o + 3], mix(a[o + 4], b[o + 4], w), light); }
        } else if (playing) {
            // the machine: pins that stood are lifted, the bar sweeps, then they (or a fresh rack) come down
            double u = t - roll.seconds, drop = ease(u / .35), sweep = ease((u - .4) / .55), back = ease((u - 1.25) / .4);
            barY = .95 * (1 - drop) + .95 * back; barD = 17.62 + 2.1 * sweep * (1 - back);
            double up = u < 1.05 ? ease(u / .38) * .95 : (1 - ease((u - 1.1) / .65)) * .95;
            int show = u < 1.05 ? roll.standing : film.after;
            for (int p = 0; p < 10; p++) if ((show >> p & 1) != 0) pin(pose, out, BowlingPhysics.pinX(p), up, BowlingPhysics.pinD(p), 0, 0, light);
            var end = roll.frames.getLast();
            if (u < 1) for (int p = 0; p < 10; p++) { int o = 4 + p * 5; if ((film.shot.standing >> p & 1) != 0 && (roll.standing >> p & 1) == 0 && end[o + 1] > -.55) { double d = Math.max(end[o + 2], barD + .06); if (d < 19.6) pin(pose, out, end[o], end[o + 1], d, end[o + 3], end[o + 4], light); } }
        } else {
            int show = shown.phase == GameTable.SHOT ? film.after : shown.standing;
            for (int p = 0; p < 10; p++) if ((show >> p & 1) != 0) pin(pose, out, BowlingPhysics.pinX(p), 0, BowlingPhysics.pinD(p), 0, 0, light);
        }
        double[] held = GameScreen.laneBall(s.table);
        if (held != null) sphere(pose, out, film.shot.n % 2 == 0 ? "boccia_rossa" : "boccia_blu", held[0], BowlingPhysics.BALL, .15, BowlingPhysics.BALL, new Quaternionf().rotationZ(.6f), light);
        bar.y += (float) barY * 16;
        bar.z -= (float) (barD - 17.62) * 16;
        // the monitor over the line
        write(pose, out, s.table.label(), 0, 3.68, -1.03, .1, 0xffffd34d, true);
        for (int i = 0; i < shown.who.length && i < 2; i++) {
            boolean on = shown.turn == i && shown.phase != GameTable.OVER;
            write(pose, out, (on ? "> " : "  ") + shown.who[i], -.56, 3.5 - i * .17, -1.03, .11, on ? 0xffffffff : 0xff9fb3c4, false);
            if (shown.phase >= GameTable.PLAY) write(pose, out, String.valueOf(shown.score[i]), .48, 3.5 - i * .17, -1.03, .12, 0xff7fe0a0, true);
        }
        write(pose, out, shown.note.isEmpty() ? shown.who.length == 0 ? "PISTA LIBERA" : "" : shown.note.length() > 26 ? shown.note.substring(0, 26) : shown.note, 0, 3.14, -1.03, .1, 0xffff9d3c, true);
    }
    private void pin(PoseStack pose, SubmitNodeCollector out, double x, double y, double d, double way, double lean, int light) {
        pose.pushPose();
        pose.translate(x, y + (lean > 0 ? Math.sin(lean) * .05 : 0), -d);
        if (lean > 0) pose.rotate(new Quaternionf().rotationAxis((float) lean, (float) -Math.cos(way), 0, (float) -Math.sin(way)));
        pin.submit(pose, out, skin("birillo"), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
    private static double ease(double v) { v = Math.clamp(v, 0, 1); return v * v * (3 - 2 * v); }
    private static float mix(float a, float b, float k) { return a + (b - a) * k; }

    // ---------------------------------------------------------------- billiards
    private void pool(State s, GameFilm film, MeshModel mesh, PoseStack pose, SubmitNodeCollector out, int light, boolean mine) {
        part(mesh, "lampada").visible = !mine;
        var shown = s.table.shown();
        double t = film.time(s.delta), y = .79 + PoolPhysics.R;
        boolean running = film.pool != null && t >= 0 && t < film.pool.seconds && shown.phase == GameTable.SHOT;
        double[] at = shown.balls;
        float[] turn = film.pool != null ? film.pool.turns.getLast() : null;
        float[] a = null, b = null, ta = null;
        float w = 0;
        if (film.pool != null && shown.phase == GameTable.SHOT) {
            var f = film.pool.frames;
            double when = Math.clamp(t * 60, 0, f.size() - 1);
            int i = (int) when;
            a = f.get(i); b = f.get(Math.min(i + 1, f.size() - 1)); ta = film.pool.turns.get(i); w = (float) (when - i);
        }
        if (a == null && at.length < 32) {
            // an idle table: the balls racked and waiting
            at = REST;
            turn = null;
        }
        double[] own = GameScreen.cueBall(s.table);
        for (int i = 0; i < 16; i++) {
            double x, z;
            if (a != null) { if (a[i * 2] > 50) continue; x = b[i * 2] > 50 ? a[i * 2] : mix(a[i * 2], b[i * 2], w); z = b[i * 2] > 50 ? a[i * 2 + 1] : mix(a[i * 2 + 1], b[i * 2 + 1], w); }
            else { if (PoolPhysics.down(at, i)) continue; x = at[i * 2]; z = at[i * 2 + 1]; if (i == 0 && own != null) { x = own[0]; z = own[1]; } }
            var q = ta != null ? new Quaternionf(ta[i * 4], ta[i * 4 + 1], ta[i * 4 + 2], ta[i * 4 + 3]) : turn != null ? new Quaternionf(turn[i * 4], turn[i * 4 + 1], turn[i * 4 + 2], turn[i * 4 + 3]) : new Quaternionf();
            // each ball starts turned its own way
            q.mul(new Quaternionf().rotationYXZ(i * 1.7f, i * .9f - 1.2f, 0));
            sphere(pose, out, i == 0 ? "bianca" : String.valueOf(i), x, y, z, PoolPhysics.R, q, light);
        }
        double[] aim = GameScreen.cueAim(s.table);
        if (aim == null && shown.phase == GameTable.PLAY) aim = GameTable.aimed(s.table.live());
        double push = 0;
        if (running && t < .22) { aim = new double[] {film.shot.p[0], 0}; push = .05 - t * .3; at = film.shot.before; own = null; }
        if (aim != null && at.length >= 32 && !PoolPhysics.down(at, 0)) {
            double x = own != null ? own[0] : at[0], z = own != null ? own[1] : at[1], back = PoolPhysics.R + .012 + aim[1] * .26 - push;
            pose.pushPose();
            pose.translate(x, y + .004, z);
            pose.rotate(Axis.YP.rotation((float) -aim[0]));
            pose.rotate(Axis.XP.rotationDegrees(-5));
            pose.translate(0, 0, back);
            cue.submit(pose, out, skin("stecca"), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
    private static final double[] REST = PoolPhysics.rack(new Random(11));
    static { REST[0] = .1; REST[1] = .7; }

    // ---------------------------------------------------------------- the cage
    private static final float BAT = 1.32f;
    private static final double[] SWING_AT = {0, .3, .5, .75, 1}, TURN = {82, 76, 48, 14, -4};

    /** 0 waiting, .5 on the ball, 1 all the way round */
    private static double swing(GameFilm film, float delta) {
        double own = GameScreen.swinging(film.table, delta) / 2;
        if (film.hit == null) return own;
        double since = GameFilm.now(film.table, delta) - film.hitStart + BattingPhysics.SWING;
        return since > .9 ? Math.max(0, 1 - (since - .9) * 3) : Math.clamp(since / (BattingPhysics.SWING * 2), 0, 1);
    }
    /** degrees to the right of the machine: side-on while waiting, the hips open with the bat */
    static float batterTurn(GameFilm film, float delta) {
        double p = swing(film, delta);
        int k = 0;
        while (k < 3 && p > SWING_AT[k + 1]) k++;
        return (float) (TURN[k] + (TURN[k + 1] - TURN[k]) * Math.min(1, (p - SWING_AT[k]) / (SWING_AT[k + 1] - SWING_AT[k])));
    }
    private void cage(State s, GameFilm film, MeshModel mesh, PoseStack pose, SubmitNodeCollector out, int light, boolean mine) {
        double now = GameFilm.now(s.table, s.delta), t = film.time(s.delta);
        boolean live = film.pitch != null && t < BattingPhysics.WINDUP + film.pitch.flight();
        part(mesh, "retro").visible = !(mine && GameView.on(s.table));
        part(mesh, "verde").visible = live; part(mesh, "rosso").visible = !live;
        // the display of the machine: the speed in play, or the three to choose from
        var shown = s.table.shown();
        if (shown.phase >= GameTable.PLAY && shown.phase != GameTable.OVER) {
            write(pose, out, "" + BattingPhysics.SPEEDS[shown.level], 1.15, 1.215, 1.064, .15, 0xffff9d3c, true);
            write(pose, out, "km/h", 1.15, 1.03, 1.064, .06, 0xffff9d3c, true);
        } else write(pose, out, "75 100 125", 1.15, 1.12, 1.064, .05, 0xffff9d3c, true);
        var b = film.baseball(s.delta);
        if (b != null) sphere(pose, out, "baseball", b[0], b[1], b[2], .0365, new Quaternionf().rotationXYZ((float) t * 21, (float) t * 6, 0), light);
        if (s.table.shown().phase < GameTable.PLAY || s.table.shown().phase == GameTable.OVER) return;
        // the bat: over the shoulder, level at the plate, round the other side
        double[] aim = mine ? GameScreen.batAim() : film.bat;
        double p = swing(film, s.delta), turn = Math.toRadians(batterTurn(film, s.delta)), fx = Math.sin(turn), fz = -Math.cos(turn);
        // hands and direction of the bat at five moments of the swing, the middle one on the ball
        double hx = -1.1 + fx * .42, hz = .1 + fz * .42, hy = Math.clamp(1.15 + (aim[1] - 1.15) * .4, .9, 1.2), cx = hx + aim[0] * .35;
        double[][] at = {{hx - fz * .1, 1.34, hz + fx * .1, -.12, .9, .36}, {hx - fz * .1, 1.18, hz + fx * .1, .15, .2, .95}, {cx, hy, hz, aim[0] - cx, aim[1] - hy, -hz}, {hx, 1.2, hz, -.2, .2, -.95}, {hx, 1.36, hz, -.85, .45, .3}};
        double[] when = SWING_AT;
        int k = 0;
        while (k < 3 && p > when[k + 1]) k++;
        float w = (float) ((p - when[k]) / (when[k + 1] - when[k]));
        var v = new float[6];
        for (int i = 0; i < 6; i++) v[i] = mix((float) at[k][i], (float) at[k + 1][i], w);
        double l = Math.sqrt(v[3] * v[3] + v[4] * v[4] + v[5] * v[5]);
        // left hand at the knob, right hand above it
        film.hands = new double[] {v[0] + v[3] / l * .06, v[1] + v[4] / l * .06, v[2] + v[5] / l * .06, v[0] + v[3] / l * .2, v[1] + v[4] / l * .2, v[2] + v[5] / l * .2};
        pose.pushPose();
        pose.translate(v[0], v[1], v[2]);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, v[3], v[4], v[5]));
        // arms here are a quarter of a metre thick: a bat true to size looks like a stick in them
        pose.scale(2, BAT, 2);
        bat.submit(pose, out, skin("mazza"), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** the batter holds the bat with both hands, wherever the swing is */
    public static void pose(net.minecraft.client.model.player.PlayerModel model, net.minecraft.client.renderer.entity.state.AvatarRenderState s) {
        var film = GameFilm.batter(s.id);
        if (film == null) return;
        double b = Math.toRadians(s.bodyRot), fx = -Math.sin(b), fz = Math.cos(b), rx = -Math.cos(b), rz = -Math.sin(b);
        for (int side = -1; side <= 1; side += 2) {
            int o = side > 0 ? 3 : 0;
            var hand = film.table.toWorld(film.hands[o], film.hands[o + 1], film.hands[o + 2]);
            double vx = hand.x - s.x - rx * .293 * side, vy = hand.y - s.y - 1.289, vz = hand.z - s.z - rz * .293 * side, l = Math.max(.01, Math.sqrt(vx * vx + vy * vy + vz * vz));
            double x = -(vx * rx + vz * rz) / l, y = -vy / l, z = -(vx * fx + vz * fz) / l;
            var arm = side > 0 ? model.rightArm : model.leftArm;
            arm.xRot = (float) -Math.acos(Math.clamp(y, -1, 1)); arm.yRot = (float) Math.atan2(-x, -z); arm.zRot = 0;
        }
    }

    // ---------------------------------------------------------------- darts
    private void darts(State s, GameFilm film, PoseStack pose, SubmitNodeCollector out, int light) {
        var shown = s.table.shown();
        var skin = skin(shown.turn == 0 ? "freccia_rossa" : "freccia_blu");
        for (int i = 0; i + 1 < shown.balls.length; i += 2) dart(pose, out, skin, shown.balls[i], DartRules.HEIGHT + shown.balls[i + 1], -.012, 4 + i * 1.5, light);
        double t = film.time(s.delta) / .34;
        if (shown.phase == GameTable.SHOT && film.shot.p.length > 1 && t >= 0 && film.shot.n == s.table.last().n && t < 2.2 && (t < 1 || shown.balls.length < 2 || shown.balls[shown.balls.length - 2] != film.shot.p[0])) {
            double k = Math.min(1, t), x = .12 * (1 - k) + film.shot.p[0] * k, y = 1.6 * (1 - k) + (DartRules.HEIGHT + film.shot.p[1]) * k + .28 * k * (1 - k), z = 2.1 * (1 - k) - .012 * k;
            dart(pose, out, skin, x, y, z, -8 + 14 * k, light);
        }
        for (int i = 0; i < shown.who.length && i < 2; i++) {
            write(pose, out, String.valueOf(shown.score[i]), (i == 0 ? -.56 : .56), 1.86, .012, .13, shown.turn == i ? 0xffffe08a : 0xffcfd8d0, true);
            write(pose, out, shown.who[i], (i == 0 ? -.56 : .56), 1.96, .012, Math.min(.05, .26 / Math.max(1, font.width(shown.who[i])) * 8), 0xffcfd8d0, true);
        }
    }
    private void dart(PoseStack pose, SubmitNodeCollector out, Identifier skin, double x, double y, double z, double down, int light) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.rotate(Axis.XP.rotationDegrees((float) -down));
        dart.submit(pose, out, skin, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    // ---------------------------------------------------------------- table football
    private void foosball(State s, GameFilm film, MeshModel mesh, PoseStack pose, SubmitNodeCollector out, int light) {
        var shown = s.table.shown();
        float[] a = film.was, b = film.is;
        boolean on = shown.phase >= GameTable.PLAY;
        for (int side = 0; side < 2; side++) {
            float slide = on ? mix(a[2 + side], b[2 + side], s.delta) : 0, kick = on ? mix(a[4 + side], b[4 + side], s.delta) : 0;
            float swing = (float) (Math.sin(kick * Math.PI) * 1.25 - (kick > .75 ? (kick - .75) * 3 : 0));
            for (int r = 0; r < 4; r++) {
                var rod = part(mesh, "asta" + side + r);
                rod.x += (float) ((FoosballPhysics.man(side, r, 0, slide) - FoosballPhysics.man(side, r, 0, 0)) * 16);
                rod.xRot = side == 0 ? swing : -swing;
            }
        }
        if (on && shown.phase != GameTable.OVER) sphere(pose, out, "biliardino", mix(a[0], b[0], s.delta), .79 + FoosballPhysics.R, mix(a[1], b[1], s.delta), FoosballPhysics.R, new Quaternionf().rotationXYZ(b[1] * 40, 0, b[0] * -40), light);
    }

    // ---------------------------------------------------------------- the basketball machine
    private void hoop(State s, GameFilm film, PoseStack pose, SubmitNodeCollector out, int light) {
        double now = GameFilm.now(s.table, s.delta);
        for (var b : film.balls) {
            double t = (now - b.start()) * 60;
            var f = b.toss().frames;
            if (t < 0 || t >= f.size() - 1) continue;
            int i = (int) t;
            float w = (float) (t - i);
            float[] p = f.get(i), q = f.get(i + 1);
            sphere(pose, out, "basket", mix(p[0], q[0], w), mix(p[1], q[1], w), -mix(p[2], q[2], w), HoopPhysics.BALL, new Quaternionf().rotationX((float) (t * .12)), light);
        }
        var shown = s.table.shown();
        boolean on = shown.phase == GameTable.PLAY;
        long left = Math.clamp((shown.until - s.table.level().getGameTime() + 19) / 20, 0, HoopPhysics.SECONDS);
        write(pose, out, on ? "TEMPO" : "RECORD", -.17, .43, .005, .05, 0xffff9d3c, true); write(pose, out, on ? "PUNTI" : "GETTONE", .17, .43, .005, .05, 0xffff9d3c, true);
        write(pose, out, on ? String.valueOf(left) : "60 s", -.17, .35, .005, .1, 0xffff5a3c, true); write(pose, out, on ? String.valueOf(shown.score[0]) : "€1", .17, .35, .005, .1, 0xff49e06a, true);
    }
}
