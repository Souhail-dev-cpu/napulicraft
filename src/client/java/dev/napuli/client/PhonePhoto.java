package dev.napuli.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.napuli.Napuli;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** One portrait viewfinder whose texture is also the source of the saved photo. */
public final class PhonePhoto {
    static final int FRAME_X = 25, FRAME_Y = 102, FRAME_WIDTH = 198, FRAME_HEIGHT = 264;
    private static final int SENSOR_WIDTH = 3, SENSOR_HEIGHT = 4;
    private static final double SENSOR_FOV = 56;

    private final PhoneScreen screen;
    private TextureTarget preview;
    private boolean requested, saving;

    PhonePhoto(PhoneScreen screen) { this.screen = screen; }

    public static PhonePhoto active(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.gameRenderer.mainCamera().entity() == mc.player
                && mc.gui.screen() instanceof PhoneScreen phone && phone.app().equals("camera") ? phone.camera() : null;
    }

    private static int sensorSize(int width, int height) {
        return Math.min(width / SENSOR_WIDTH, height / SENSOR_HEIGHT);
    }

    public static float lensFov(int width, int height) {
        int cropHeight = sensorSize(width, height) * SENSOR_HEIGHT;
        if (cropHeight == 0) return (float) SENSOR_FOV;
        double halfAngle = Math.tan(Math.toRadians(SENSOR_FOV / 2)) * height / cropHeight;
        return (float) Math.toDegrees(2 * Math.atan(halfAngle));
    }

    void request() {
        if (!saving) requested = true;
    }

    void extractPreview(Minecraft mc, GuiGraphicsExtractor g) {
        int size = sensorSize(mc.getWindow().getWidth(), mc.getWindow().getHeight());
        if (size == 0) return;
        int width = size * SENSOR_WIDTH, height = size * SENSOR_HEIGHT;
        if (preview == null) preview = new TextureTarget("Napulicraft phone viewfinder", width, height, GpuFormat.RGBA8_UNORM, null);
        else if (preview.width != width || preview.height != height) preview.resize(width, height);

        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        g.blit(preview.getColorTextureView(), sampler, FRAME_X, FRAME_Y, FRAME_X + FRAME_WIDTH, FRAME_Y + FRAME_HEIGHT, 0, 1, 1, 0);
    }

    public void copyWorldFrame(Minecraft mc, RenderTarget world) {
        if (preview == null || preview.width > world.width || preview.height > world.height) return;
        int left = (world.width - preview.width) / 2, bottom = (world.height - preview.height) / 2;
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(world.getColorTexture(),
                preview.getColorTexture(), 0, 0, 0, left, bottom, preview.width, preview.height);
        if (!requested) return;

        requested = false;
        saving = true;
        Path directory = mc.gameDirectory.toPath().resolve("screenshots");
        Screenshot.takeScreenshot(preview, pixels -> Util.ioPool().execute(() -> {
            boolean success = save(directory, pixels);
            mc.execute(() -> {
                saving = false;
                if (mc.gui.screen() == screen) screen.photoSaved(success);
            });
        }));
    }

    private static boolean save(Path directory, NativeImage pixels) {
        try (pixels) {
            Files.createDirectories(directory);
            Path pending = Files.createTempFile(directory, "telefono-", ".tmp");
            try {
                pixels.writeToFile(pending);
                Files.move(pending, directory.resolve("telefono-" + System.currentTimeMillis() + ".png"));
            } finally {
                Files.deleteIfExists(pending);
            }
            return true;
        } catch (IOException | RuntimeException error) {
            Napuli.LOGGER.warn("Could not save phone photo", error);
            return false;
        }
    }

    void close() {
        requested = false;
        if (preview == null) return;
        preview.destroyBuffers();
        preview = null;
    }

    static void openFolder(Minecraft mc) {
        Thread.ofVirtual().name("Napuli photos folder").start(() -> {
            try {
                var directory = mc.gameDirectory.toPath().resolve("screenshots");
                Files.createDirectories(directory);
                java.awt.Desktop.getDesktop().open(directory.toFile());
            } catch (Exception ignored) {
                mc.execute(() -> {
                    if (mc.player != null) mc.player.sendSystemMessage(dev.napuli.CityText.t("phone.photos_help"));
                });
            }
        });
    }
}
