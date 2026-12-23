package dev.napuli.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/**
 * Free-form model painted and exported by tools/blockbench/mesh.js (metres, x right, y up, front = -z).
 * The parts are ordinary empty ModelParts, so renderers pose them as usual; the faces are drawn here.
 */
public final class MeshModel {
    private static final int STRIDE = 8;
    private record Spin(ModelPart part, char axis, float turns) {}
    private record Drawn(PoseStack.Pose pose, float[] data, boolean bright) {}
    private final java.util.Set<ModelPart> bright = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    public final ModelPart root;
    private final Map<ModelPart, float[]> solid = new IdentityHashMap<>(), glass = new IdentityHashMap<>();
    private final Map<ModelPart, List<ModelPart>> kids = new IdentityHashMap<>();
    private final List<Spin> spins = new ArrayList<>();
    private final float[] low = {99, 99, 99}, high = {-99, -99, -99};

    /** entity: model space of living entities (16 per metre, upside down, ground at 24). Otherwise plain metres. */
    MeshModel(String id, boolean entity) {
        JsonObject json;
        try (var in = MeshModel.class.getResourceAsStream("/assets/napuli/meshes/" + id + ".json")) {
            json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        float size = json.get("size").getAsFloat();
        // ModelPart divides its own offsets by 16.
        float sx = entity ? -16 : 16, sy = entity ? -16 : 16, oy = entity ? 24 : 0;
        Map<String, JsonObject> source = new LinkedHashMap<>();
        for (var e : json.getAsJsonArray("parts")) source.put(e.getAsJsonObject().get("name").getAsString(), e.getAsJsonObject());
        Map<String, Map<String, ModelPart>> children = new HashMap<>();
        Map<String, ModelPart> built = new LinkedHashMap<>(), top = new LinkedHashMap<>();
        for (var name : source.keySet()) if (!name.contains(":")) {
            var kids = new LinkedHashMap<String, ModelPart>();
            children.put(name, kids);
            built.put(name, new ModelPart(List.of(), kids));
        }
        for (var entry : source.entrySet()) {
            var name = entry.getKey();
            var part = entry.getValue();
            // "door1:vetri" holds the see-through faces of "door1"
            boolean clear = name.contains(":");
            var target = built.get(clear ? name.substring(0, name.indexOf(':')) : name);
            var pivot = part.getAsJsonArray("pivot");
            float px = pivot.get(0).getAsFloat(), py = pivot.get(1).getAsFloat(), pz = pivot.get(2).getAsFloat();
            (clear ? glass : solid).put(target, faces(part.getAsJsonArray("q"), px, py, pz, entity ? -1 : 1, size));
            if (clear) continue;
            float dx = px, dy = py, dz = pz;
            boolean nested = part.has("parent");
            if (nested) {
                var from = source.get(part.get("parent").getAsString()).getAsJsonArray("pivot");
                dx -= from.get(0).getAsFloat(); dy -= from.get(1).getAsFloat(); dz -= from.get(2).getAsFloat();
            }
            var pose = PartPose.offset(dx * sx, (nested ? 0 : oy) + dy * sy, dz * 16);
            target.setInitialPose(pose);
            target.loadPose(pose);
            (nested ? children.get(part.get("parent").getAsString()) : top).put(name, target);
            if (part.has("spin")) spins.add(new Spin(target, part.get("spin").getAsString().charAt(0), part.get("turns").getAsFloat()));
        }
        root = new ModelPart(List.of(), top);
        kids.put(root, List.copyOf(top.values()));
        built.forEach((name, part) -> kids.put(part, List.copyOf(children.get(name).values())));
    }

    /** x y z u v and the outward normal, four corners per face, relative to the part's pivot. */
    private float[] faces(JsonArray q, float px, float py, float pz, int flip, float size) {
        int corners = q.size() / 5;
        var out = new float[corners * STRIDE];
        for (int i = 0; i < corners; i++) {
            float x = q.get(i * 5).getAsFloat(), y = q.get(i * 5 + 1).getAsFloat(), z = q.get(i * 5 + 2).getAsFloat();
            low[0] = Math.min(low[0], x); low[1] = Math.min(low[1], y); low[2] = Math.min(low[2], z);
            high[0] = Math.max(high[0], x); high[1] = Math.max(high[1], y); high[2] = Math.max(high[2], z);
            int o = i * STRIDE;
            out[o] = (x - px) * flip; out[o + 1] = (y - py) * flip; out[o + 2] = z - pz;
            out[o + 3] = q.get(i * 5 + 3).getAsFloat() / size; out[o + 4] = q.get(i * 5 + 4).getAsFloat() / size;
        }
        Vector3f a = new Vector3f(), b = new Vector3f();
        for (int o = 0; o < out.length; o += 4 * STRIDE) {
            int p1 = o + STRIDE, p2 = p1 + STRIDE, p3 = p2 + STRIDE;
            a.set(out[p3] - out[p1], out[p3 + 1] - out[p1 + 1], out[p3 + 2] - out[p1 + 2]);
            b.set(out[p2] - out[o], out[p2 + 1] - out[o + 1], out[p2 + 2] - out[o + 2]);
            a.cross(b).normalize();
            for (int c = o; c < o + 4 * STRIDE; c += STRIDE) { out[c + 5] = a.x; out[c + 6] = a.y; out[c + 7] = a.z; }
        }
        return out;
    }

    /** lamps and lit windows: always at full light */
    void bright(String... parts) { for (var name : parts) if (root.hasChild(name)) bright.add(root.getChild(name)); }
    void show(String part, boolean visible) { if (root.hasChild(part)) root.getChild(part).visible = visible; }

    /** rotors and propellers of the scenery turn by themselves */
    void spin() {
        double seconds = System.nanoTime() / 1e9;
        for (var s : spins) {
            float angle = (float) (seconds * s.turns % 1 * 2 * Math.PI);
            if (s.axis == 'x') s.part.xRot = angle; else if (s.axis == 'y') s.part.yRot = angle; else s.part.zRot = angle;
        }
    }

    void extents(java.util.function.Consumer<org.joml.Vector3fc> out) {
        for (int i = 0; i < 8; i++) out.accept(new Vector3f((i & 1) == 0 ? low[0] : high[0], (i & 2) == 0 ? low[1] : high[1], (i & 4) == 0 ? low[2] : high[2]));
    }

    /** The current pose is copied: the same parts are posed again for the next vehicle before anything is drawn. */
    void submit(PoseStack stack, SubmitNodeCollector out, Identifier texture, int light, int overlay) {
        List<Drawn> opaque = new ArrayList<>(), clear = new ArrayList<>();
        stack.pushPose();
        collect(root, stack, opaque, clear);
        stack.popPose();
        if (!opaque.isEmpty()) out.submitCustomGeometry(stack, RenderTypes.entityCutout(texture), (pose, to) -> draw(opaque, to, light, overlay));
        if (!clear.isEmpty()) out.submitCustomGeometry(stack, RenderTypes.entityTranslucent(texture), (pose, to) -> draw(clear, to, light, overlay));
    }

    private void collect(ModelPart part, PoseStack stack, List<Drawn> opaque, List<Drawn> clear) {
        if (!part.visible) return;
        stack.pushPose();
        part.translateAndRotate(stack);
        float[] body = solid.get(part), panes = glass.get(part);
        if (body != null && body.length > 0) opaque.add(new Drawn(stack.last().copy(), body, bright.contains(part)));
        if (panes != null) clear.add(new Drawn(stack.last().copy(), panes, false));
        for (var child : kids.getOrDefault(part, List.of())) collect(child, stack, opaque, clear);
        stack.popPose();
    }

    private static void draw(List<Drawn> parts, VertexConsumer to, int light, int overlay) {
        Vector3f p = new Vector3f(), n = new Vector3f();
        for (var part : parts) {
            var d = part.data;
            var matrix = part.pose.pose();
            // the corners go round the other way: the game lights the side it sees turning left, and roofs were dark
            for (int k = 0; k < d.length; k += STRIDE) {
                int o = k / (4 * STRIDE) * 8 * STRIDE + 3 * STRIDE - k;
                if (k % (4 * STRIDE) == 0) part.pose.transformNormal(n.set(d[o + 5], d[o + 6], d[o + 7]), n);
                matrix.transformPosition(d[o], d[o + 1], d[o + 2], p);
                to.addVertex(p.x, p.y, p.z, -1, d[o + 3], d[o + 4], overlay, part.bright ? 0xf000f0 : light, n.x, n.y, n.z);
            }
        }
    }
}
