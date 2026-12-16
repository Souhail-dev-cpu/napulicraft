package dev.napuli.client;

import dev.napuli.Napuli;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Ground at y=24, front at negative z. UV layout is painted by GenNewTextures. */
public class MotorinoModel extends EntityModel<MotorinoModel.State> {
    public static final class State extends LivingEntityRenderState {
        dev.napuli.RealSlope.Lean lean = dev.napuli.RealSlope.Lean.LEVEL;
        boolean police, headlights, delivery;
        float lidProgress, rotation, steering, roll, pitch;
    }
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Napuli.id("motorino"), "main");
    private final ModelPart frontWheel;
    private final ModelPart rearWheel;

    public MotorinoModel(ModelPart root) {
        super(root);
        frontWheel = root.getChild("front_wheel");
        rearWheel = root.getChild("rear_wheel");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("front_wheel", wheel(), PartPose.offset(0, 20, -12));
        root.addOrReplaceChild("rear_wheel", wheel(), PartPose.offset(0, 20, 13));
        box(root, "deck", 0, 18, -5, 17, -11, 10, 2, 16);
        box(root, "body", 54, 18, -6, 9, 1, 12, 9, 18);
        box(root, "driver_seat", 0, 40, -4, 7, -3, 8, 2, 10);
        box(root, "passenger_seat", 0, 40, -4, 7, 7, 8, 2, 11);
        box(root, "shield", 76, 0, -6, 4, -12, 12, 14, 3);
        box(root, "fork", 24, 0, -2, 13, -14, 4, 6, 3);
        box(root, "column", 40, 0, -1, 0, -12, 2, 5, 3);
        var bars = root.addOrReplaceChild("bars",CubeListBuilder.create(),PartPose.offset(0,0,-12));
        box(bars, "handlebar", 40, 12, -8, 0, -1, 16, 2, 2);
        box(bars, "headlight", 108, 0, -2.5f, 2, -2, 5, 4, 2);
        box(bars, "headlight_housing", 0, 40, -2.5f, 2, -1, 5, 4, 1);
        box(root, "tail_light", 108, 8, -2.5f, 11, 19, 5, 2, 1);
        box(root, "grab_rail", 72, 54, -4, 6, 18, 8, 3, 2);
        box(root, "exhaust", 72, 62, 5, 15, 6, 2, 3, 13);
        box(bars, "left_mirror_stem", 40, 0, -8, -4, 0, 1, 5, 1);
        box(bars, "right_mirror_stem", 40, 0, 7, -4, 0, 1, 5, 1);
        box(bars, "left_mirror", 108, 0, -10, -5, -1, 4, 2, 1);
        box(bars, "right_mirror", 108, 0, 6, -5, -1, 4, 2, 1);
        box(root, "front_fender", 76, 0, -3, 15, -17, 6, 1, 10);
        box(root, "rear_fender", 54, 18, -3, 15, 9, 6, 1, 10);
        box(root, "plate", 108, 0, -3, 14, 20, 6, 3, 1);
        box(root, "beacon", 54, 18, -2, -2, 15, 4, 4, 4);
        root.addOrReplaceChild("delivery_box", CubeListBuilder.create()
                .texOffs(54, 18).addBox(-6, 6, 10, 12, 1, 11)
                .texOffs(54, 18).addBox(-6, 0, 10, 1, 6, 11)
                .texOffs(54, 18).addBox(5, 0, 10, 1, 6, 11)
                .texOffs(54, 18).addBox(-5, 0, 10, 10, 6, 1)
                .texOffs(54, 18).addBox(-5, 0, 20, 10, 6, 1), PartPose.ZERO);
        root.addOrReplaceChild("delivery_lid", CubeListBuilder.create().texOffs(0, 40)
                .addBox(-6.5f, -2, 0, 13, 2, 12), PartPose.offset(0, 0, 10));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static CubeListBuilder wheel() {
        return CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -4, -4, 3, 8, 8);
    }

    private static void box(PartDefinition root, String name, int u, int v, float x, float y, float z,
                            int width, int height, int depth) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, width, height, depth), PartPose.ZERO);
    }

    @Override
    public void setupAnim(State state) {
        super.setupAnim(state);
        var bars = root.getChild("bars");
        bars.getChild("headlight").visible = state.headlights;
        bars.yRot = state.steering;
        root.xScale=root.yScale=root.zScale=1.12f;
        root.y=24*(1-1.12f);
        root.zRot = state.roll;
        root.xRot = state.pitch;
        root.x = 24 * 1.12f * net.minecraft.util.Mth.sin(state.roll);
        root.z = -24 * 1.12f * net.minecraft.util.Mth.sin(state.pitch);
        var beacon=root.getChild("beacon");beacon.visible=state.police;beacon.yScale=1+(float)Math.sin(state.ageInTicks*.6)*.15f;
        root.getChild("delivery_box").visible = state.delivery;
        var lid = root.getChild("delivery_lid");
        lid.visible = state.delivery;
        lid.xRot = 1.15f * state.lidProgress;
        frontWheel.yRot = state.steering;
        frontWheel.xRot = rearWheel.xRot = state.rotation;
        frontWheel.y = 20 - 12*state.pitch;
        rearWheel.y = 20 + 13*state.pitch;
    }
}
