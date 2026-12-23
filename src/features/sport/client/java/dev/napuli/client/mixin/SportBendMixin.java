package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.napuli.client.SportActionClient;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Knees and elbows on the one-piece limbs of the vanilla figure: the box is cut at the joint and the two halves meet on the bisector, still square. */
@Mixin(ModelPart.class)
abstract class SportBendMixin implements SportActionClient.Bend {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Unique private float napuli$angle, napuli$joint;

    @Override public void napuli$bend(float angle, float joint) { napuli$angle = angle; napuli$joint = joint; }
    @Override public float napuli$angle() { return napuli$angle; }
    @Override public float napuli$joint() { return napuli$joint; }

    @Inject(method = "resetPose", at = @At("HEAD"))
    private void napuli$straight(CallbackInfo callback) { napuli$angle = 0; }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void napuli$bent(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo callback) {
        if (napuli$angle == 0) return;
        callback.cancel();
        float cos = (float) Math.cos(napuli$angle), sin = (float) Math.sin(napuli$angle), half = napuli$angle / 2;
        float ringY = (float) -Math.sin(half), ringZ = (float) Math.cos(half), stretch = Math.min(1 / Math.max(.2f, ringZ), 1.75f);
        var normal = new Vector3f(); var at = new Vector3f();
        for (var cube : cubes) for (var polygon : cube.polygons) {
            var v = polygon.vertices();
            float low = Math.min(Math.min(v[0].y(), v[1].y()), Math.min(v[2].y(), v[3].y())), high = Math.max(Math.max(v[0].y(), v[1].y()), Math.max(v[2].y(), v[3].y()));
            boolean cut = low < napuli$joint - .01f && high > napuli$joint + .01f;
            for (int part = 0; part < (cut ? 2 : 1); part++) {
                boolean lower = cut ? part == 1 : low >= napuli$joint - .01f;
                float nx = polygon.normal().x(), ny = polygon.normal().y(), nz = polygon.normal().z();
                if (lower) { float y = ny * cos - nz * sin; nz = ny * sin + nz * cos; ny = y; }
                pose.transformNormal(normal.set(nx, ny, nz), normal);
                for (int i = 0; i < 4; i++) {
                    float x = v[i].x(), y = v[i].y(), z = v[i].z(), u = v[i].u(), w = v[i].v();
                    boolean ring = false;
                    if (cut && lower != y > napuli$joint) {
                        // slide along the vertical edge to the joint
                        var other = Math.abs(v[(i + 1) & 3].y() - y) > .01f ? v[(i + 1) & 3] : v[(i + 3) & 3];
                        float k = (napuli$joint - y) / (other.y() - y);
                        u += (other.u() - u) * k; w += (other.v() - w) * k; y = napuli$joint; ring = true;
                    }
                    if (ring) { float d = z; y = napuli$joint + d * ringY * stretch; z = d * ringZ * stretch; }
                    else if (lower) { float d = y - napuli$joint, e = z; y = napuli$joint + d * cos - e * sin; z = d * sin + e * cos; }
                    pose.pose().transformPosition(x / 16, y / 16, z / 16, at);
                    buffer.addVertex(at.x, at.y, at.z, color, u, w, overlay, light, normal.x, normal.y, normal.z);
                }
            }
        }
    }
}
