import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Slice the furniture material reference into the block atlas at Minecraft's texture scale. */
public final class ImportFurnitureMaterials {
    private static final String[] MATERIALS = {
            "noce", "tessuto_petrolio", "ceramica",
            "rovere", "acciaio", "vetro_fume",
            "travertino", "lino", "smalto_antracite"
    };

    public static void main(String[] args) throws IOException {
        var source = Path.of("tools/art/napulicraft-furniture-materials.png");
        var atlas = ImageIO.read(source.toFile());
        if (atlas == null || atlas.getWidth() != atlas.getHeight() || atlas.getWidth() % 3 != 0
                || atlas.getWidth() < 3 * 72) {
            throw new IllegalArgumentException("Expected a square atlas with three equal rows and columns");
        }
        var destination = Path.of("src/features/homes/main/resources/assets/napuli/textures/block/arredo");
        Files.createDirectories(destination);
        int side = atlas.getWidth() / 3;
        int inset = 6;

        for (int index = 0; index < MATERIALS.length; index++) {
            int x = index % 3 * side;
            int y = index / 3 * side;
            var tile = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
            var graphics = tile.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.drawImage(atlas, 0, 0, 64, 64,
                        x + inset, y + inset, x + side - inset, y + side - inset, null);
            } finally {
                graphics.dispose();
            }
            ImageIO.write(tile, "PNG", destination.resolve(MATERIALS[index] + ".png").toFile());
        }
    }
}
