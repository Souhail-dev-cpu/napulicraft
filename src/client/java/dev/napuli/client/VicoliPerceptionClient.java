package dev.napuli.client;

import dev.napuli.Napuli;
import dev.napuli.VicoliEffects.Vision;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

final class VicoliPerceptionClient {
    private static LocalPlayer viewer;
    private static Vision vision;
    private static long started;
    private static int remaining;
    private static Flight flight;

    private record Flight(Vec3 origin, Vec3 forward, Vec3 side, long from) {
        Vec3 position(double time) {
            return origin.add(forward.scale(22 + 3 * Math.cos(time * .021)))
                    .add(side.scale(10 * Math.sin(time * .025)))
                    .add(0, 5 + 2 * Math.sin(time * .032), 0);
        }
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(VicoliPerceptionClient::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(VicoliPerceptionClient::dragon);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Napuli.id("vicoli_perception"), VicoliPerceptionClient::overlay);
    }

    private static void tick(Minecraft client) {
        var player = client.player;
        if (player != null && player.isAlive() && client.level != null && client.options.screenEffectScale().get() > 0) {
            for (Vision active : Vision.values()) {
                var effect = active.active(player);
                if (effect == null) continue;
                long now = client.level.getGameTime();
                int duration = effect.getDuration();
                if (player != viewer || active != vision || duration > remaining + 2) {
                    viewer = player;
                    vision = active;
                    started = now;
                    flight = null;
                }
                remaining = duration;
                if (active == Vision.DRAGONS && (flight == null || now - flight.from() >= 180
                        || player.getEyePosition().distanceToSqr(flight.origin()) > 18 * 18)) {
                    Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
                    flight = new Flight(player.getEyePosition(), forward, new Vec3(forward.z, 0, -forward.x), now);
                    Vec3 heardAt = flight.position(0);
                    client.level.playLocalSound(heardAt.x, heardAt.y, heardAt.z, SoundEvents.ENDER_DRAGON_GROWL,
                            SoundSource.AMBIENT, .5f, .84f, false);
                }
                return;
            }
        }
        viewer = null;
        vision = null;
        flight = null;
    }

    private static void dragon(LevelRenderContext context) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.player != viewer || flight == null || Vision.DRAGONS.active(viewer) == null) return;
        var level = context.levelState();
        var camera = level.cameraRenderState;
        double age = level.gameTime - flight.from() + level.worldPartialTicks;
        double scale = Math.clamp(Math.min(age / 16, remaining / 20.0), 0, 1);
        if (scale <= 0) return;

        var state = new EnderDragonRenderState();
        state.entityType = EntityTypes.ENDER_DRAGON;
        state.lightCoords = 0x00d000d0;
        state.ageInTicks = (float) age;
        state.flapTime = (float) (age * .09);
        for (int i = 63; i >= 0; i--) {
            double sample = age - i;
            Vec3 pos = flight.position(sample);
            Vec3 motion = flight.position(sample + 1).subtract(pos);
            float yaw = (float) Math.toDegrees(Math.atan2(-motion.x, motion.z));
            state.flightHistory.record(pos.y, yaw);
        }
        if (client.getEntityRenderDispatcher().getRenderer(state) instanceof EnderDragonRenderer renderer) {
            Vec3 offset = flight.position(age).subtract(camera.pos);
            var pose = context.poseStack();
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            float size = (float) (.64 * scale);
            pose.scale(size, size, size);
            renderer.submit(state, pose, context.submitNodeCollector(), camera);
            pose.popPose();
        }
    }

    private static void overlay(GuiGraphicsExtractor graphics, DeltaTracker latency) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.player != viewer || vision == null || vision.active(viewer) == null || client.level == null) return;
        double age = client.level.getGameTime() - started + latency.getGameTimeDeltaPartialTick(false);
        double strength = client.options.screenEffectScale().get() * Math.clamp(Math.min(age / 20, remaining / 24.0), 0, 1);
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        int color = argb(vision.color(), (int) (strength * 58));
        graphics.fillGradient(0, 0, w, h / 4, color, 0);
        graphics.fillGradient(0, h * 3 / 4, w, h, 0, color);

        switch (vision) {
            case BREATHING -> {
                double swell = 1 + .18 * Math.sin(age * .055);
                orbit(graphics, w * .17, h * .36, 24 * swell, age * .023, color, 18, 2);
                orbit(graphics, w * .81, h * .68, 32 * swell, -age * .026, color, 21, 2);
            }
            case HALOS -> {
                orbit(graphics, w * .19, h * .21, 32, age * .018, color, 26, 2);
                orbit(graphics, w * .83, h * .71, 27, -age * .013, color, 25, 2);
            }
            case FRACTALS -> {
                for (int i = 0; i < 3; i++) {
                    int tint = argb(i % 2 == 0 ? 0x96a8e8 : 0x85e2ca, (int) (strength * 94));
                    orbit(graphics, w * .16, h / 2.0, 12 + i * 12, age * .025 + i, tint, 8, 3);
                    orbit(graphics, w * .85, h / 2.0, 14 + i * 13, -age * .023 + i, tint, 8, 3);
                }
            }
            case DETACHED -> graphics.fill(0, 0, w, h, argb(0x62747d, (int) (strength * 26)));
            case SHADOWS -> {
                int shadow = argb(0x12101a, (int) (strength * 82));
                int drift = (int) (Math.sin(age * .036) * 9);
                silhouette(graphics, w / 12 + drift, h * 2 / 3, shadow);
                silhouette(graphics, w * 11 / 12 - drift, h / 2 + 12, shadow);
            }
            case SOFT -> graphics.fill(0, 0, w, h, argb(0xc8bc85, (int) (strength * 17)));
            case DRAGONS -> { }
        }
    }

    private static int argb(int rgb, int alpha) { return alpha << 24 | rgb; }

    private static void orbit(GuiGraphicsExtractor graphics, double cx, double cy, double radius,
                              double direction, int color, int points, int size) {
        for (int i = 0; i < points; i++) {
            double angle = direction + (2 * Math.PI * i) / points;
            int x = (int) (cx + radius * Math.cos(angle));
            int y = (int) (cy + radius * Math.sin(angle));
            graphics.fill(x, y, x + size, y + size, color);
        }
    }

    private static void silhouette(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x - 3, y - 25, x + 3, y - 18, color);
        graphics.fill(x - 6, y - 18, x + 6, y - 12, color);
        graphics.fillGradient(x - 6, y - 12, x + 6, y + 22, color, 0);
    }

    private VicoliPerceptionClient() {}
}
