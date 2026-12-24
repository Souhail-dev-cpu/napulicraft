package dev.napuli;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

/** Writes the real names on the marble street plates, the stop signs and the metro totems. */
public final class StreetNameRenderer implements BlockEntityRenderer<StreetFurniture.Name, StreetNameRenderer.State> {
    /** panel in model units seen from the front: centre height, usable width and height, front surface z, back surface z (or -1), colour */
    private record Panel(float y, float width, float height, float front, float back, int colour, int lines) {}
    private static final java.util.Map<String, Panel> PANELS = java.util.Map.of(
            "targa_via", new Panel(8, 21, 7, 14.4f, -1, 0xff1c1c1c, 3),
            "insegna_negozio", new Panel(8.4f, 41, 8, 14, -1, 0xfffff2cf, 2),
            "palina", new Panel(18.4f, 7.2f, 2.6f, 6.9f, 9.1f, 0xffffffff, 2),
            "pensilina", new Panel(15.6f, 36, 2.4f, 1.95f, -1, 0xffffffff, 1),
            "insegna_metro", new Panel(8.2f, 11, 2.6f, 6.9f, 9.1f, 0xffffffff, 2));

    public static final class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        Panel panel;
        List<FormattedCharSequence> lines = List.of();
        float scale, x, y, z, yaw;
        boolean onWall;
        net.minecraft.client.renderer.item.ItemStackRenderState statue;
    }

    /** the real bronze horsemen are about five metres tall, twice what a block model can be */
    private static final float STATUE = 1.9f;
    private final Font font;
    private final net.minecraft.client.renderer.item.ItemModelResolver items;
    private StreetNameRenderer(BlockEntityRendererProvider.Context context) { font = context.font(); items = context.itemModelResolver(); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        BlockEntityRenderers.register((WritableRegistry) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, StreetFurniture.NAME, StreetNameRenderer::new);
    }

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(StreetFurniture.Name name, State state, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(name, state, partial, camera, overlay);
        state.facing = name.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        state.statue = null;
        if (name.getBlockState().is(StreetFurniture.BLOCKS.get("statua_equestre"))) {
            state.statue = new net.minecraft.client.renderer.item.ItemStackRenderState();
            items.updateForTopItem(state.statue, new net.minecraft.world.item.ItemStack(name.getBlockState().getBlock()), net.minecraft.world.item.ItemDisplayContext.NONE, name.getLevel(), null, 0);
        }
        state.panel = PANELS.get(BuiltInRegistries.BLOCK.getKey(name.getBlockState().getBlock()).getPath());
        state.lines = List.of();
        state.onWall = false;
        if (state.panel == null || name.text().isEmpty()) return;
        var panel = state.panel;
        if (RealNaples.SMOOTH && panel.front >= 14) panel = onWall(name, state, panel);
        var text = Component.literal(name.text().replace("|", " · "));
        // the fewest lines that keep the letters as large as the panel allows
        float best = 0;
        for (int n = 1; n <= state.panel.lines; n++) {
            int width = Math.max(18, font.width(text) / n + (n == 1 ? 4 : 14));
            var lines = font.split(text, width);
            if (lines.size() > state.panel.lines) continue;
            int widest = lines.stream().mapToInt(font::width).max().orElse(1);
            float scale = Math.min(panel.width / 16 / widest, panel.height / 16 / (lines.size() * 9));
            if (scale > best) { best = scale; state.lines = lines; state.scale = scale; }
        }
    }

    /** shop names and street plates lie on the real, possibly slanted, wall */
    private static Panel onWall(StreetFurniture.Name name, State state, Panel panel) {
        var pos = name.getBlockPos();
        var map = RealMap.get();
        var spot = RealFacades.spot(map, pos.getX(), pos.getZ(), state.facing.getStepX(), state.facing.getStepZ());
        if (spot == null) return panel;
        var f = spot.front();
        boolean shop = panel.lines == 2 && spot.shop() >= 0;
        float s = shop ? f.at[spot.shop()] : spot.s(), d = shop ? .175f : .045f;
        state.onWall = true;
        state.x = f.x(s, d) - pos.getX(); state.z = f.z(s, d) - pos.getZ(); state.y = panel.y / 16;
        state.yaw = (float) Math.toDegrees(Math.atan2(f.nx, f.nz));
        if (!shop) return panel;
        int floor = RealFacades.street(map, f, s) + 1;
        state.y = floor + RealFacades.shopHeight(map.byId(f.id), floor) + .275f - pos.getY();
        return new Panel(panel.y, f.half[spot.shop()] * 32 - 3, 6.6f, panel.front, -1, panel.colour, 1);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (state.statue != null) {
            pose.pushPose();
            pose.translate(.5f, .5f, .5f);
            pose.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
            pose.translate(0, STATUE * 1.5f - .5f, -STATUE * .34f);
            pose.scale(STATUE, STATUE, STATUE);
            state.statue.submit(pose, out, state.lightCoords, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
            return;
        }
        if (state.panel == null || state.lines.isEmpty()) return;
        if (state.onWall) { text(state, pose, out, state.x, state.y, state.z, state.yaw, 0); return; }
        side(state, pose, out, -state.facing.toYRot(), (8 - state.panel.front) / 16);
        if (state.panel.back >= 0) side(state, pose, out, 180 - state.facing.toYRot(), (state.panel.back - 8) / 16);
    }

    private void side(State state, PoseStack pose, SubmitNodeCollector out, float yaw, float depth) {
        text(state, pose, out, .5f, state.panel.y / 16, .5f, yaw, depth);
    }

    private void text(State state, PoseStack pose, SubmitNodeCollector out, float x, float y, float z, float yaw, float depth) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.rotateDegrees(Axis.YP, yaw);
        pose.translate(0, 0, depth + .004f);
        pose.scale(state.scale, -state.scale, state.scale);
        int h = state.lines.size() * 9;
        for (int i = 0; i < state.lines.size(); i++) {
            var line = state.lines.get(i);
            out.submitText(pose, -font.width(line) / 2f, i * 9 - h / 2f + .5f, line, false, Font.DisplayMode.POLYGON_OFFSET, state.lightCoords, state.panel.colour, 0, 0);
        }
        pose.popPose();
    }

    @Override public int getViewDistance() { return 160; }
    @Override public boolean shouldRenderOffScreen() { return true; }
    @Override
    public boolean shouldRender(StreetFurniture.Name name, Vec3 camera) {
        // letters are unreadable beyond 40 blocks, statues are not
        return Vec3.atCenterOf(name.getBlockPos()).closerThan(camera, name.getBlockState().is(StreetFurniture.BLOCKS.get("statua_equestre")) ? 160 : 40);
    }
}
