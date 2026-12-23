package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.napuli.Napuli;
import java.util.function.Consumer;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

/** Shows a free-form model as an item, for the ships and aircraft placed with item displays. */
final class MeshItem implements NoDataSpecialModelRenderer {
    private final MeshModel model;
    private final Identifier texture;

    private MeshItem(String mesh, String look) {
        model = new MeshModel(mesh, false);
        model.bright("luci", "notte");
        texture = Napuli.id("textures/entity/mezzi/" + look + ".png");
    }

    static void register() {
        Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, Napuli.id("mezzo"), Unbaked.CODEC);
    }

    @Override public void submit(PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
        pose.pushPose();
        pose.translate(.5f, .5f, .5f);
        model.spin();
        var level = net.minecraft.client.Minecraft.getInstance().level;
        // garlands and flood lights are drawn only when somebody would switch them on
        if (level != null) { long t = Math.floorMod(level.getOverworldClockTime(), 24000); model.show("notte", t > 11400 && t < 23600); }
        model.submit(pose, out, texture, light, overlay);
        pose.popPose();
    }
    @Override public void getExtents(Consumer<Vector3fc> out) { model.extents(out); }

    record Unbaked(String mesh, java.util.Optional<String> look) implements NoDataSpecialModelRenderer.Unbaked {
        static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("mesh").forGetter(Unbaked::mesh), Codec.STRING.optionalFieldOf("look").forGetter(Unbaked::look)).apply(i, Unbaked::new));
        @Override public MeshItem bake(SpecialModelRenderer.BakingContext context) { return new MeshItem(mesh, look.orElse(mesh)); }
        @Override public MapCodec<Unbaked> type() { return CODEC; }
    }
}
