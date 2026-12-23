package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.*;
import java.util.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;

/** Boats and bicycles for hire: the model lies on the water or on the street, its wheels turn and its bars steer. */
final class MezzoRenderer<T extends Entity & Mezzo> extends EntityRenderer<T, MezzoRenderer.State> {
    static final class State extends EntityRenderState { String mesh, look; float yaw, turned, steering; float[] lies; }
    private static final Map<String, MeshModel> MESHES = new HashMap<>();
    MezzoRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius = .5f; }
    @Override public State createRenderState() { return new State(); }
    @Override protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(T e, float part) { return e.getBoundingBox().inflate(2); }
    @Override public void extractRenderState(T e, State s, float part) {
        super.extractRenderState(e, s, part); s.mesh = e.mesh(); s.look = e.look(); s.yaw = e.getYRot(part); s.turned = e.turned(part); s.steering = e.steering(part); s.lies = e.lies(part);
    }
    @Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        var m = MESHES.computeIfAbsent(s.mesh, id -> { var n = new MeshModel(id, false); n.bright("luci"); return n; }); for (var p : m.root.getAllParts()) p.resetPose();
        for (var n : new String[] {"ruota_d", "ruota", "pedali"}) if (m.root.hasChild(n)) m.root.getChild(n).xRot = -s.turned * (n.equals("pedali") ? .45f : 1);
        if (m.root.hasChild("manubrio")) { var bars = m.root.getChild("manubrio"); bars.yRot = s.steering; if (bars.hasChild("ruota_a")) bars.getChild("ruota_a").xRot = -s.turned; }
        pose.pushPose(); pose.translate(0, s.lies[2], 0); pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw)); pose.rotate(Axis.XP.rotation(s.lies[0])); pose.rotate(Axis.ZP.rotation(s.lies[1]));
        m.submit(pose, out, Napuli.id("textures/entity/mezzi/" + s.look + ".png"), s.lightCoords, OverlayTexture.NO_OVERLAY); pose.popPose(); super.submit(s, pose, out, camera);
    }
}
