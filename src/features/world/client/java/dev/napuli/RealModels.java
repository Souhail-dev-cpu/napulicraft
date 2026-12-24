package dev.napuli;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;

/** Keep the same city blocks and map data for both rendering styles. */
public final class RealModels {
    private RealModels() {}

    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(mc -> RealMap.warm());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != null && mc.player != null && mc.player.tickCount % 20 == 3 && mc.level.dimension() == RealNaples.LEVEL) RealMap.get().ahead(mc.player.getX(), mc.player.getZ(), 620);
        });
        ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) -> {
            var block = context.state().getBlock();
            if (!RealNaples.SMOOTH) return CityBlockModel.bake(model, context.state(), context.baker());
            if (block == RealFacadeBlock.BLOCK) {
                for (var t : RealPen.T.values()) t.sprite = sprite(context.baker(), t.file());
                return new RealFacadeModel(model);
            }
            int row = RealShutterModel.row(block);
            if (row >= 0) return new RealShutterModel(model, row);
            if (block == StreetFurniture.BLOCKS.get("targa_via")) return new RealPlateModel(model, false);
            if (block == StreetFurniture.BLOCKS.get("insegna_negozio")) return new RealPlateModel(model, true);
            if (block == RealGround.DOME || block == RealGround.GLASSROOF || block == RealGround.COLUMN) {
                for (var t : RealPen.T.values()) t.sprite = sprite(context.baker(), t.file());
                return new RealMonumentModel(model, block == RealGround.COLUMN);
            }
            var cover = RealGround.COVERS.get(block);
            if (cover == null) return RealSettledModel.stands(context.state()) ? new RealSettledModel(model) : model;
            var top = block == RealGround.LAWN.getBlock() ? vanilla(context.baker(), cover.texture()) : sprite(context.baker(), cover.texture());
            return new RealGroundModel(model, top, cover.metres(), cover.tint()).with(vanilla(context.baker(), "block/dirt"), sprite(context.baker(), "block/facciata/pietra"));
        }));
    }
    private static TextureAtlasSprite vanilla(ModelBaker baker, String file) { return baker.materials().get(new Material(net.minecraft.resources.Identifier.withDefaultNamespace(file)), () -> "Napoli 1:1").sprite(); }
    private static TextureAtlasSprite sprite(ModelBaker baker, String file) { return baker.materials().get(new Material(Napuli.id(file)), () -> "Napoli 1:1").sprite(); }
}
