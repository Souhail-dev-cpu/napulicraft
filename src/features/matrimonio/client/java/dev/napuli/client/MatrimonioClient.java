package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.*;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** The clothes of the day: the suit or the white dress over the player's own skin, whatever arms it has. */
final class MatrimonioClient {
    private static final Identifier[] SUITS = {Napuli.id("textures/entity/nozze/abito_scuro.png"), Napuli.id("textures/entity/nozze/abito_scuro_sottile.png"), Napuli.id("textures/entity/nozze/abito_bianco.png"), Napuli.id("textures/entity/nozze/abito_bianco_sottile.png")};
    private static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
        Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }
        @Override public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot) {
            var mc = Minecraft.getInstance(); var e = s.isInvisible || mc.level == null ? null : mc.level.getEntity(s.id); int suit = e == null ? 0 : e.getAttachedOrElse(Amore.SUIT, 0); if (suit == 0) return;
            boolean slim = s.skin.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM; out.order(1).submitModel(getParentModel(), s, pose, RenderTypes.entityCutout(SUITS[(suit - 1) * 2 + (slim ? 1 : 0)]), light, OverlayTexture.NO_OVERLAY, -1, null, s.outlineColor);
        }
    }
    static void register() { LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> { if (renderer instanceof AvatarRenderer<?> a) helper.register(new Layer(a)); }); }
    private MatrimonioClient() {}
}
