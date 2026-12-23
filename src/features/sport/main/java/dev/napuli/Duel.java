package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.function.BiConsumer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.phys.Vec3;

/** Two people face to face, players or residents: what every fighting sport has in common. Nobody loses a heart of his own here. */
abstract class Duel {
    enum Art {
        BOXE("Boxe"), KICKBOXING("Kickboxing"), JUDO("Judo"), KARATE("Karate"), KATA("Kata");
        final String title;
        Art(String title) { this.title = title; }
        boolean ring() { return this == BOXE || this == KICKBOXING; }
        String id() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    /** what a fighter asks for */
    static final int LIGHT = 0, HEAVY = 1, GUARD = 2, OPEN = 3, DODGE = 4;
    /** where he pushes while he asks */
    static final int STILL = 0, AHEAD = 1, BACK = 2, LEFT = 3, RIGHT = 4;
    /** what the screen shows */
    static final int WAIT = 0, FIGHT = 1, DOWN = 2, COUNT = 3, OVER = 4, APART = 5, GRIP = 6;

    static final class Fighter {
        NapoliResident npc; ServerPlayer player;
        Vec3 at = Vec3.ZERO, motion = Vec3.ZERO, push = Vec3.ZERO, before;
        float skill = .45f;
        /** the body behind the blow, and how much he likes to come forward */
        float power = .55f, press;
        double hp = 100, stamina = 100, balance = 100;
        int points, busy, stun, safe, guard = -1, guardTill, counter, combo, comboTill, downs, rise, next, side = 1, sideTill, seen, tired;
        Bout.Strike strike; int landsAt, buffer = -1, bufferDir, chainTill; String chain = "", plan = "";
        Move pose; int poseAt;
        String said = ""; int saidAt = -99;
        /** he stands there: for the tests */
        boolean idle;
        LivingEntity body() { return player != null ? player : npc; }
        String name() { return player != null ? player.getGameProfile().name() : npc == null ? "" : npc.getName().getString(); }
    }

    final ServerLevel city;
    final Vec3 centre;
    final double half;
    final Art art;
    final Fighter[] f = {new Fighter(), new Fighter()};
    final RandomSource random = RandomSource.create();
    int ticks, over;
    BiConsumer<Fighter, Boolean> finished = (s, w) -> {};

    Duel(ServerLevel city, Vec3 centre, double half, Art art) { this.city = city; this.centre = centre; this.half = half; this.art = art; }

    abstract void act(int who, int what, int dir);
    /** art, phase, rival, my and his strength, my and his breath, points, round, seconds, combo, count, balance, marker */
    abstract int[] view(int who);
    boolean between() { return f[0].player != null || f[1].player != null; }

    void tick() {
        ticks++;
        for (var s : f) {
            if (s.body() == null) continue;
            s.at = s.body().position();
            if (s.player != null) { s.motion = s.before == null ? Vec3.ZERO : flat(s.at.subtract(s.before)); s.before = s.at; }
            if (s.busy > 0) s.busy--;
            if (s.stun > 0) s.stun--;
            if (s.safe > 0) s.safe--;
            if (s.counter > 0) s.counter--;
        }
    }
    static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    double gap() { return flat(f[0].at.subtract(f[1].at)).horizontalDistance(); }
    /** from this one to the other, one metre long */
    Vec3 to(int who) { var d = flat(f[1 - who].at.subtract(f[who].at)); return d.horizontalDistance() < .01 ? new Vec3(1, 0, 0) : d.normalize(); }
    static Vec3 right(Vec3 way) { return new Vec3(-way.z, 0, way.x); }
    boolean faces(int who) { var p = f[who].player; return p == null || flat(p.getLookAngle()).normalize().dot(to(who)) > .5; }
    static float yaw(Vec3 way) { return (float) Math.toDegrees(Math.atan2(-way.x, way.z)); }

    void face(Fighter s, Vec3 way, float most) {
        s.npc.setYRot(s.npc.getYRot() + Math.clamp(Mth.wrapDegrees(yaw(way) - s.npc.getYRot()), -most, most));
        s.npc.setYBodyRot(s.npc.getYRot()); s.npc.setYHeadRot(s.npc.getYRot());
    }
    /** one step of a resident: inside the ropes, never through the other */
    void step(int who, Vec3 wanted, double close) {
        var s = f[who];
        s.motion = s.motion.lerp(wanted, .35);
        var to = s.at.add(s.motion).add(s.push);
        s.push = s.push.scale(.7);
        var gap = flat(to.subtract(f[1 - who].at));
        double d = gap.horizontalDistance();
        if (d < close) to = to.add(d < .01 ? new Vec3(.1, 0, 0) : gap.scale((close - d) / d));
        to = new Vec3(Math.clamp(to.x, centre.x - half, centre.x + half), centre.y, Math.clamp(to.z, centre.z - half, centre.z + half));
        s.npc.setPos(to); s.at = to;
    }
    void walk(int who, Vec3 to, double speed) {
        var d = flat(to.subtract(f[who].at));
        step(who, d.horizontalDistance() < .06 ? Vec3.ZERO : d.normalize().scale(Math.min(speed, d.horizontalDistance() * .3)), .9);
    }
    void shove(int who, Vec3 v) {
        var s = f[who];
        if (s.player == null) { s.push = s.push.add(v); return; }
        s.player.setDeltaMovement(flat(s.player.getDeltaMovement()).add(v).add(0, s.player.getDeltaMovement().y, 0));
        s.player.syncVelocity = true;
    }
    void play(int who, Move move, boolean left) { f[who].pose = null; SportAction.play(f[who].body(), move, left); }
    /** a gesture that goes on until something else happens */
    void pose(int who, Move loop) {
        var s = f[who];
        if (s.pose == loop && ticks - s.poseAt < loop.ticks) return;
        s.pose = loop; s.poseAt = ticks;
        SportAction.play(s.body(), loop, false);
    }
    void say(int who, String what) { f[who].said = what; f[who].saidAt = ticks; }
    void sound(Vec3 at, SoundEvent sound, float volume, float pitch) { CityEffects.sound(city, null, net.minecraft.core.BlockPos.containing(at), sound, SoundSource.PLAYERS, volume, pitch); }

    private static final net.minecraft.resources.Identifier PACE = Napuli.id("duel_pace");
    /** how fast a player moves his feet: 1 = as always, 0 = not at all */
    static void pace(ServerPlayer p, double k) {
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED); var old = speed.getModifier(PACE);
        if (old == null ? k == 1 : old.amount() == k - 1) return;
        if (k == 1) speed.removeModifier(PACE); else speed.addOrUpdateTransientModifier(new AttributeModifier(PACE, k - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    void place(int who, Vec3 at) {
        var s = f[who]; float yaw = yaw(centre.subtract(at));
        if (s.player != null) { s.player.stopRiding(); s.player.teleportTo(city, at.x, at.y, at.z, java.util.Set.of(), yaw, 8, true); s.before = null; }
        else if (s.npc != null) { s.npc.setPos(at); s.npc.setYRot(yaw); s.npc.setYBodyRot(yaw); s.npc.setYHeadRot(yaw); }
        s.at = at; s.motion = s.push = Vec3.ZERO;
    }
    Vec3 corner(int who) { double k = who == 0 ? -.62 : .62; return centre.add(half * k, 0, half * k); }
}
