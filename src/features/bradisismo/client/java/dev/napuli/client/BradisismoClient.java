package dev.napuli.client;

import com.mojang.math.Transformation;
import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The room that shakes: the eye of the player, and the chandeliers, that keep swinging when it is over. */
public final class BradisismoClient {
    private static float strength; private static int age, length;
    /** a chandelier taken off its hook for as long as it swings; only on this screen */
    private static final class Swing { final BlockPos at; final BlockState was; final Display.BlockDisplay body; final float phase, way; Swing(BlockPos at, BlockState was, Display.BlockDisplay body, float phase, float way) { this.at = at; this.was = was; this.body = body; this.phase = phase; this.way = way; } }
    private static final List<Swing> SWINGS = new ArrayList<>(); private static final int AFTER = 140; private static int next = -770000;
    static boolean on() { return age < length; }
    /** from 0 to 1: in quickly, out slowly */
    private static float wave(float t) { if (t >= length) return 0; return Math.min(1, t / 8) * Math.min(1, (length - t) / (length * .45f)) * strength; }
    /** yaw, pitch, x, y, z to add to the camera */
    public static float[] offset(float partial) {
        float t = age + partial, w = wave(t) * Minecraft.getInstance().options.screenEffectScale().get().floatValue(); if (w <= 0) return null; double a = t * 1.9, b = t * 2.63, c = t * .71;
        return new float[] {(float) ((Math.sin(a) + .6 * Math.sin(b * 1.31 + 1)) * w * 1.5), (float) ((Math.sin(b + 2) + .5 * Math.sin(a * 1.7)) * w * 1.1), (float) (Math.sin(c * 2 + a) * w * .05), (float) (Math.sin(b * 1.2) * w * .045), (float) (Math.cos(a * .9) * w * .05)};
    }
    static void start(Minecraft mc, float k, int ticks) { strength = k; age = 0; length = ticks; hang(mc); }
    private static void hang(Minecraft mc) {
        if (!SWINGS.isEmpty()) return; var level = mc.level; var eye = mc.player.blockPosition(); int n = 0;
        for (var p : BlockPos.betweenClosed(eye.offset(-13, -5, -13), eye.offset(13, 9, 13))) {
            var s = level.getBlockState(p); var id = BuiltInRegistries.BLOCK.getKey(s.getBlock()); if (!id.getNamespace().equals(Napuli.MOD_ID) || !id.getPath().startsWith("lampadario")) continue; if (n++ > 24) break; var at = p.immutable();
            var d = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level); d.setId(next--); d.setBlockState(s); d.setPos(at.getX() + .5, at.getY() + 1, at.getZ() + .5); d.setTransformationInterpolationDuration(1); d.setViewRange(2); level.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 2 | 16); level.addEntity(d); SWINGS.add(new Swing(at, s, d, level.getRandom().nextFloat() * 6, level.getRandom().nextFloat() * 1.2f)); pose(SWINGS.getLast(), 0);
        }
    }
    private static void pose(Swing s, float angle) { var q = new Quaternionf().rotateY(s.way).rotateX(angle).rotateY(-s.way); var off = q.transform(new Vector3f(-.5f, -1, -.5f)); s.body.setTransformation(new Transformation(off, q, null, null)); s.body.setTransformationInterpolationDelay(0); }
    private static void drop(Minecraft mc) { for (var s : SWINGS) { s.body.discard(); if (mc.level != null && mc.level.getBlockState(s.at).is(Blocks.LIGHT)) mc.level.setBlock(s.at, s.was, 2 | 16); } SWINGS.clear(); }
    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Bradisismo.Shake.TYPE, (v, ctx) -> { if (ctx.client().level != null && ctx.client().player != null) start(ctx.client(), v.strength(), v.ticks()); });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) { SWINGS.clear(); length = 0; return; } if (mc.isPaused()) return; if (age < length + AFTER) age++; if (SWINGS.isEmpty()) return; if (age >= length + AFTER || SWINGS.getFirst().body.level() != mc.level) { drop(mc); return; }
            float k = strength * Math.min(1, age / 14f) * (age < length ? 1 : (float) Math.exp(-(age - length) * .028)); for (var s : SWINGS) pose(s, (float) (.62 * k * Math.sin(age * .27 + s.phase * .15)));
        });
    }
    private BradisismoClient() {}
}
