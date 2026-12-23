package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.*;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/** Six dogs out of the same boxes: ears up or down, long and low, small and fluffy. */
final class CaneRenderer extends MobRenderer<Cane, CaneRenderer.State, CaneRenderer.Shape> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Napuli.id("cane"), "main");
    private static final Identifier[] COATS = java.util.Arrays.stream(Cane.KINDS).map(k -> Napuli.id("textures/entity/cane/" + k + ".png")).toArray(Identifier[]::new);
    static final class State extends LivingEntityRenderState { int kind; boolean sits, tame, wants; float tail, roll; final ItemStackRenderState stick = new ItemStackRenderState(); }

    static final class Shape extends EntityModel<State> {
        final ModelPart head, body, tail, floppyR, floppyL, pointR, pointL, mane, curl, collar; final ModelPart[] legs = new ModelPart[4];
        Shape(ModelPart root) {
            super(root); head = root.getChild("head"); body = root.getChild("body"); tail = root.getChild("tail"); floppyR = head.getChild("floppy_r"); floppyL = head.getChild("floppy_l"); pointR = head.getChild("point_r"); pointL = head.getChild("point_l"); mane = body.getChild("mane"); collar = body.getChild("collar"); curl = tail.getChild("curl"); for (int i = 0; i < 4; i++) legs[i] = root.getChild("leg" + i);
        }
        static LayerDefinition layer() {
            var mesh = new MeshDefinition(); var root = mesh.getRoot(); var none = CubeDeformation.NONE;
            var head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3, -3.5f, -4, 6, 6, 5, none).texOffs(24, 0).addBox(-1.5f, -.6f, -7, 3, 3, 3, none).texOffs(38, 0).addBox(-1, -.9f, -7.3f, 2, 1, 1, new CubeDeformation(-.12f)), PartPose.offset(0, 11.5f, -6));
            head.addOrReplaceChild("floppy_r", CubeListBuilder.create().texOffs(46, 0).addBox(-1, 0, -1.5f, 1, 4, 3, none), PartPose.offsetAndRotation(-2.9f, -3.2f, -.9f, 0, 0, .18f)); head.addOrReplaceChild("floppy_l", CubeListBuilder.create().texOffs(46, 0).mirror().addBox(0, 0, -1.5f, 1, 4, 3, none), PartPose.offsetAndRotation(2.9f, -3.2f, -.9f, 0, 0, -.18f));
            head.addOrReplaceChild("point_r", CubeListBuilder.create().texOffs(38, 3).addBox(-1, -3, 0, 2, 3, 1, none), PartPose.offsetAndRotation(-1.9f, -3.3f, -1.2f, 0, 0, -.08f)); head.addOrReplaceChild("point_l", CubeListBuilder.create().texOffs(38, 3).mirror().addBox(-1, -3, 0, 2, 3, 1, none), PartPose.offsetAndRotation(1.9f, -3.3f, -1.2f, 0, 0, .08f));
            var body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 12).addBox(-3, -3, -6.5f, 6, 6, 13, none), PartPose.offset(0, 13.4f, .5f)); body.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(0, 32).addBox(-4, -4, -7.2f, 8, 8, 6, none), PartPose.ZERO); body.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(0, 48).addBox(-3.5f, -3.5f, -6.2f, 7, 7, 1, new CubeDeformation(-.2f)), PartPose.ZERO);
            for (int i = 0; i < 4; i++) root.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(40, 12).mirror(i % 2 == 1).addBox(-1, 0, -1, 2, 8, 2, none), PartPose.offset(i % 2 == 0 ? -1.9f : 1.9f, 16, i < 2 ? -4.6f : 5.6f));
            var tail = root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(40, 23).addBox(-1, -1, 0, 2, 2, 7, none), PartPose.offset(0, 11.4f, 6.4f)); tail.addOrReplaceChild("curl", CubeListBuilder.create().texOffs(30, 33).addBox(-2, -4.6f, -1.5f, 4, 5, 4, none), PartPose.ZERO); return LayerDefinition.create(mesh, 64, 64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s); boolean spitz = s.kind == 3, sausage = s.kind == 4, point = spitz || s.kind == 5; floppyR.visible = floppyL.visible = !point; pointR.visible = pointL.visible = point; mane.visible = curl.visible = spitz; tail.skipDraw = spitz; collar.visible = s.tame && !spitz; float low = 0;
            if (sausage) { low = 4; for (var l : legs) { l.y += low; l.yScale = .5f; } body.zScale = 1.24f; legs[0].z -= 1.4f; legs[1].z -= 1.4f; legs[2].z += 1.4f; legs[3].z += 1.4f; head.z -= 1.5f; tail.z += 1.5f; floppyR.yScale = floppyL.yScale = 1.3f; body.y += low; head.y += low; tail.y += low; }
            head.xRot = s.xRot * Mth.DEG_TO_RAD; head.yRot = s.yRot * Mth.DEG_TO_RAD; head.zRot = s.roll; float w = s.walkAnimationPos * .8f, a = Math.min(1, s.walkAnimationSpeed) * 1.1f; for (int i = 0; i < 4; i++) legs[i].xRot = Mth.cos(w + (i == 0 || i == 3 ? 0 : Mth.PI)) * a; body.y += Mth.sin(w * 2) * a * .35f; head.y += Mth.sin(w * 2 + .5f) * a * .5f;
            // glad when he sees somebody he likes: the tail says it
            float glad = s.tame ? .55f : .22f; tail.yRot = Mth.sin(s.ageInTicks * (s.tame ? .55f : .18f)) * glad; tail.xRot = s.tame ? .75f + s.tail * .2f : -.25f;
            floppyR.zRot += Mth.sin(w) * a * .12f; floppyL.zRot -= Mth.sin(w) * a * .12f;
            if (s.sits) { body.xRot = -.72f; body.y += 1.9f * (sausage ? .55f : 1); body.z += .6f; head.y -= sausage ? .5f : 1.5f; head.z += 1.3f; float sit = 22.6f; for (int i = 2; i < 4; i++) { legs[i].y = sit; legs[i].z -= 1.3f; legs[i].xRot = -1.5f; } legs[0].xRot = legs[1].xRot = -.06f; tail.y = 21.6f; tail.z -= .8f; tail.xRot = -.1f; }
        }
    }
    CaneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Shape(ctx.bakeLayer(LAYER)), .42f); addLayer(new RenderLayer<>(this) {
            @Override public void submit(PoseStack pose, SubmitNodeCollector out, int light, State s, float yRot, float xRot) { if (s.stick.isEmpty()) return; pose.pushPose(); getParentModel().root().translateAndRotate(pose); getParentModel().head.translateAndRotate(pose); pose.translate(0, .1, -.4); pose.rotate(Axis.ZP, Mth.HALF_PI * .5f); pose.rotate(Axis.XP, Mth.HALF_PI); s.stick.submit(pose, out, light, OverlayTexture.NO_OVERLAY, s.outlineColor); pose.popPose(); }
        });
    }
    @Override public State createRenderState() { return new State(); }
    @Override public void extractRenderState(Cane d, State s, float part) { super.extractRenderState(d, s, part); s.kind = d.kind(); s.sits = d.isInSittingPose(); s.tame = d.isTame(); s.roll = d.getHeadRollAngle(part); s.tail = (float) Math.sin(d.getId()); itemModelResolver.updateForLiving(s.stick, d.stick(), ItemDisplayContext.GROUND, d); }
    @Override public Identifier getTextureLocation(State s) { return COATS[s.kind]; }
    @Override protected void scale(State s, PoseStack pose) { float k = s.kind == 3 ? .68f : s.kind == 4 ? .82f : s.kind == 5 ? 1.12f : .95f; pose.scale(k, k, k); }
}
