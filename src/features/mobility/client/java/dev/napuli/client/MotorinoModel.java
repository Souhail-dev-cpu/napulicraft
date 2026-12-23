package dev.napuli.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Poses the scooter drawn in tools/blockbench/mezzi.js. The faces are submitted by the renderer's layer. */
public class MotorinoModel extends EntityModel<MotorinoModel.State> {
    public static final class State extends LivingEntityRenderState {
        dev.napuli.RealSlope.Lean lean = dev.napuli.RealSlope.Lean.LEVEL;
        boolean police, headlights, delivery;
        int color;
        float lidProgress, rotation, steering, roll, pitch;
    }
    final MeshModel mesh;
    private final ModelPart frontWheel, rearWheel, bars, headlight, beacon, box, lid;

    MotorinoModel(MeshModel mesh) {
        super(mesh.root);
        this.mesh = mesh;
        frontWheel = root.getChild("front_wheel");
        rearWheel = root.getChild("rear_wheel");
        bars = root.getChild("bars");
        headlight = bars.getChild("headlight");
        beacon = root.getChild("beacon");
        box = root.getChild("delivery_box");
        lid = root.getChild("delivery_lid");
    }

    @Override
    public void setupAnim(State state) {
        super.setupAnim(state);
        headlight.visible = state.headlights;
        bars.yRot = state.steering;
        root.zRot = state.roll;
        root.xRot = state.pitch;
        root.x = 24 * net.minecraft.util.Mth.sin(state.roll);
        root.z = -24 * net.minecraft.util.Mth.sin(state.pitch);
        beacon.visible = state.police;
        box.visible = lid.visible = state.delivery;
        lid.xRot = 1.15f * state.lidProgress;
        frontWheel.yRot = state.steering;
        frontWheel.xRot = rearWheel.xRot = state.rotation;
        // The wheels stay on the ground while the body dives and squats.
        for (var wheel : new ModelPart[] {frontWheel, rearWheel}) wheel.y += state.pitch * wheel.getInitialPose().z();
    }
}
