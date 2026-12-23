import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;

/** The photos of the newspapers: our own pictures of the mod, printed in grey ink on transparent paper. java PressPhotos.java <pictures folder> <output folder> */
public class PressPhotos {
    record Shot(String id, String file, double x, double y, double w) {}
    static final List<Shot> ALL = List.of(
        new Shot("porto", "modelli-traghetto_mare", .3, .22, .66), new Shot("incendio", "modelli-autopompa", .19, .36, .47), new Shot("canadair", "reale-news735", .1, 0, .86),
        new Shot("stadio", "reale-l_maradona_campo", .02, .1, .9), new Shot("piazza", "reale-plebiscito", .16, .08, .72), new Shot("lungomare", "reale-lungomare", 0, .02, .92),
        new Shot("cantiere", "reale-cantiere", .16, .22, .62), new Shot("circolo", "reale-gioco2-164", .1, .12, .8), new Shot("vicoli", "reale-quartieri", .06, .02, .9),
        new Shot("galleria", "reale-galleria_dentro", .06, .02, .92), new Shot("duomo", "reale-duomo", .1, 0, .88), new Shot("metro", "reale-l_banchina_toledo_metro", .06, .04, .9),
        new Shot("pizza", "reale-n_brandi", .24, .1, .76), new Shot("municipio", "reale-maschio_angioino", .04, .02, .92), new Shot("tempesta", "reale-castel_ovo", .3, .22, .62),
        new Shot("vesuvio", "reale-press_vesuvio", .1, .06, .84), new Shot("pontile", "reale-press_pontile2", .04, .04, .92), new Shot("carabinieri", "reale-press_carabinieri", .2, .2, .62),
        new Shot("sotterranea", "reale-l_sotterranea_cisterna", .06, .04, .9), new Shot("bowling", "reale-press_bowling", .04, .04, .92), new Shot("biliardo", "reale-press_biliardo", .04, .04, .92), new Shot("battuta", "reale-press_battuta", .04, .04, .92));
    static final int W = 300, H = 188;

    /** the mountain stands beyond the edge of the map: drawn in the sky of the picture, behind everything else. Monte Somma on the left, the cone on the right */
    static void volcano(BufferedImage in) {
        double[][] line = {{.26, .0}, {.34, .035}, {.40, .075}, {.445, .118}, {.47, .122}, {.50, .108}, {.525, .112}, {.56, .15}, {.585, .178}, {.60, .172}, {.615, .176}, {.65, .135}, {.70, .085}, {.77, .04}, {.87, .0}};
        int w = in.getWidth(), h = in.getHeight(), sea = (int) (h * .47);
        for (int x = (int) (line[0][0] * w); x < line[line.length - 1][0] * w; x++) {
            int k = 0;
            while (k < line.length - 2 && x > line[k + 1][0] * w) k++;
            double t = (x - line[k][0] * w) / ((line[k + 1][0] - line[k][0]) * w), top = sea - h * 1.35 * (line[k][1] + (line[k + 1][1] - line[k][1]) * t) + Math.sin(x * .11) * 1.5;
            for (int y = (int) top; y < sea; y++) {
                int c = in.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                if (b < 225 || b < r + 12) continue;
                double haze = .3 + .5 * (y - top) / Math.max(1, sea - top), ridge = Math.sin(x * .05 + (y - top) * .03) * 10;
                in.setRGB(x, y, (int) (r * haze + (74 + ridge) * (1 - haze)) << 16 | (int) (g * haze + (84 + ridge) * (1 - haze)) << 8 | (int) (b * haze + (112 + ridge) * (1 - haze)));
            }
        }
    }

    public static void main(String[] a) throws Exception {
        new File(a[1]).mkdirs();
        for (var s : ALL) {
            var f = new File(a[0], s.file + ".png");
            if (!f.exists()) { System.out.println("no picture for " + s.id + ": " + s.file); continue; }
            var in = ImageIO.read(f);
            if (s.id.equals("vesuvio")) volcano(in);
            int cw = Math.min((int) (in.getWidth() * s.w), in.getHeight() * W / H), ch = cw * H / W, cx = (int) (in.getWidth() * s.x), cy = Math.clamp((int) (in.getHeight() * s.y), 0, Math.max(0, in.getHeight() - ch));
            var small = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            // average whole blocks of pixels: a clean print from a large picture
            double[][] grey = new double[H][W];
            double lo = 255, hi = 0;
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                double sum = 0; int n = 0;
                int x1 = cx + x * cw / W, x2 = Math.max(x1 + 1, cx + (x + 1) * cw / W), y1 = cy + y * ch / H, y2 = Math.max(y1 + 1, cy + (y + 1) * ch / H);
                for (int j = y1; j < Math.min(y2, in.getHeight()); j++) for (int i = x1; i < Math.min(x2, in.getWidth()); i++) { int c = in.getRGB(i, j); sum += .3 * (c >> 16 & 255) + .59 * (c >> 8 & 255) + .11 * (c & 255); n++; }
                grey[y][x] = n == 0 ? 128 : sum / n;
                lo = Math.min(lo, grey[y][x]); hi = Math.max(hi, grey[y][x]);
            }
            boolean storm = s.id.equals("tempesta");
            var out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                double v = Math.pow((grey[y][x] - lo) / Math.max(1, hi - lo), storm ? 1.6 : .92);
                if (storm) v *= .55 + .3 * Math.abs(Math.sin(x * .013 + Math.sin(y * .05) * 1.2)) + .15 * y / H;
                // the screen of the press: a fine dot pattern at 45 degrees, softer in the lights
                double dot = (((x + y) & 1) == 0 ? .035 : -.035) + (((x >> 1) + (y >> 1) & 1) == 0 ? .025 : -.025);
                int ink = (int) Math.clamp(Math.round((1 - v + dot) * 11) / 11. * 246, 0, 246);
                out.setRGB(x, y, ink << 24 | 0x1d1b20);
            }
            ImageIO.write(out, "png", new File(a[1], s.id + ".png"));
        }
    }
}
