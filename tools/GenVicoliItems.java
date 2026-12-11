import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Draw the inventory sprites and their Minecraft item definitions. */
public final class GenVicoliItems {
    private static final Path ASSETS = Path.of("src/features/street-life/main/resources/assets/napuli");

    public static void main(String[] args) throws Exception {
        sprite("cocaina", g -> sachet(g, 0xddd8ce, 0xe7d7a8, 41, false));
        sprite("crack", g -> sachet(g, 0xd7b99b, 0xe6b77a, 25, true));
        sprite("amfetamine", g -> blister(g, 0xe6c6ab, 0x97857d, true));
        sprite("metamfetamine", g -> sachet(g, 0xafd9df, 0x5ca4aa, 6, true));
        sprite("mdma", g -> tabletBag(g));
        sprite("khat", g -> foliage(g, 0x81914b, 0x465b34, false));
        sprite("eroina", g -> sachet(g, 0xb48b68, 0xb77760, 33, false));
        sprite("morfina", g -> vial(g, 0xbfcacc, 0x729396, 0x99b3ae, 11));
        sprite("oppio", g -> wrappedResin(g));
        sprite("fentanyl", g -> vial(g, 0xe0ce9f, 0x886b86, 0xaa9780, 7));
        sprite("metadone", g -> vial(g, 0xbd6d51, 0xe0aa80, 0x656966, 14));
        sprite("barbiturici", g -> blister(g, 0x9dabbe, 0x5c6883, false));
        sprite("benzodiazepine", g -> blister(g, 0xd0dfa9, 0x708374, false));
        sprite("ghb", g -> vial(g, 0xa2b9b2, 0xd6d2bd, 0xa9aea9, 5));
        sprite("lsd", g -> blotter(g));
        sprite("mescalina", g -> blister(g, 0xe2d6a0, 0x9c884d, true));
        sprite("psilocibina", g -> mushrooms(g));
        sprite("dmt", g -> sachet(g, 0xd79c50, 0xb27558, 12, true));
        sprite("ketamina", g -> vial(g, 0xb7d2ca, 0xb9cfd2, 0x577a84, 9));
        sprite("pcp", g -> sachet(g, 0xdac6a0, 0x887763, 7, false));
        sprite("nps", g -> vial(g, 0xb6a8ce, 0xb2a490, 0x736776, 13));
        sprite("cannabis", g -> foliage(g, 0x769857, 0x344c31, true));
        sprite("sigarette", g -> cigarettes(g));
        sprite("tabacco", g -> tobacco(g));
        sprite("lit_roll", g -> {
            poly(g, 0x645546, 5,22, 23,11, 27,11, 28,14, 8,26);
            poly(g, 0xe9e1d3, 8,22, 24,12, 26,14, 10,24);
            poly(g, 0xb48c58, 5,22, 10,19, 13,22, 8,25);
            poly(g, 0x9d4736, 23,12, 26,10, 28,12, 27,14, 25,15);
            rect(g, 0xf6a052, 26, 11, 2, 2);
            rect(g, 0xc3b9ab, 28, 10, 1, 2);
        });
        sprite("glass_pipe", g -> {
            poly(g, 0x587479, 4,21, 19,14, 21,11, 26,11, 29,14, 28,19, 24,21, 20,19, 5,24);
            poly(g, 0xa2c8ca, 5,21, 21,15, 23,12, 27,13, 27,17, 24,20, 20,18, 5,23);
            rect(g, 0xe0efea, 23, 12, 3, 1);
            rect(g, 0xb77355, 24, 16, 3, 2);
        });
        sprite("opened_packet", g -> sachet(g, 0xdfd5c8, 0x9eada5, 28, false));
        sprite("loose_tablet", g -> tablet(g, 13, 15, 0xe0d5c0));
        sprite("loose_strip", g -> {
            poly(g, 0xcbbaa4, 10,16, 19,11, 23,17, 13,22);
            poly(g, 0x9ca5c3, 12,16, 18,13, 21,17, 14,20);
            rect(g, 0xd9c4b8, 16, 15, 2, 2);
        });
        sprite("open_vial", g -> {
            vial(g, 0xc0ad8e, 0xcfcfe0, 0x9cb0b0, 8);
            g.setComposite(java.awt.AlphaComposite.Clear);
            g.fillRect(10, 3, 13, 6);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            oval(g, 0x97aaa8, 11, 7, 9, 4);
            oval(g, 0x526962, 13, 8, 5, 2);
        });
        sprite("syringe", GenVicoliItems::syringe);
        sprite("nasal_spray", g -> spray(g, 0x619ba8));
        sprite("gel_tube", g -> tube(g, 0x516a9f));
        icon("medicine_tachipirina", g -> medicineBox(g, 0xa83f3c, 0xebd2a3, false));
        icon("medicine_aspirina", g -> medicineBox(g, 0x42918b, 0xc5e0d9, false));
        icon("medicine_moment", g -> medicineBox(g, 0x4b669a, 0xe29b52, false));
        icon("medicine_oki", g -> medicineBox(g, 0x5b7954, 0xd9d58f, true));
        icon("medicine_gaviscon", g -> vial(g, 0xe2cdaa, 0x82a67e, 0x4c8270, 12));
        icon("medicine_imodium", g -> medicineBox(g, 0x59895a, 0x98c481, false));
        icon("medicine_zirtec", g -> medicineBox(g, 0x5b78a5, 0xa1c9d3, false));
        icon("medicine_buscopan", g -> medicineBox(g, 0x72799f, 0xd0a6ce, true));
        icon("medicine_rinazina", g -> spray(g, 0x5b7f9f));
        icon("medicine_voltaren", g -> tube(g, 0x5478b1));
    }

    private static void syringe(Graphics2D g) {
        poly(g, 0x586267, 3,23, 5,27, 8,25, 10,25, 22,16, 24,13, 26,11, 25,9, 23,10, 20,10, 9,19, 7,19, 6,21);
        poly(g, 0xa9bbc0, 7,22, 9,21, 10,23, 8,24);
        poly(g, 0xd0e5e3, 9,20, 20,11, 23,14, 12,23);
        poly(g, 0x8db7bb, 11,20, 20,12, 21,14, 12,22);
        rect(g, 0x57777c, 14, 18, 1, 2);
        rect(g, 0x57777c, 17, 15, 1, 2);
        rect(g, 0x57777c, 19, 13, 1, 2);
        poly(g, 0x54968b, 21,11, 24,9, 26,11, 23,14);
        poly(g, 0xc5ccce, 25,9, 30,5, 28,9, 26,11);
        poly(g, 0xa9bbc0, 4,23, 6,22, 8,25, 6,26);
    }

    private static void spray(Graphics2D g, int color) {
        vial(g, 0xcdd9d7, color, 0xd0dedc, 5);
        poly(g, 0x536769, 11,9, 11,6, 14,6, 14,2, 19,2, 20,6, 23,6, 23,9);
        poly(g, 0xdce9e7, 12,8, 12,7, 15,7, 15,3, 18,3, 19,7, 22,7, 22,8);
    }

    private static void tube(Graphics2D g, int color) {
        poly(g, 0x555867, 8,24, 13,21, 20,6, 26,3, 30,10, 26,15, 15,24, 12,29);
        poly(g, 0xdbdfdb, 12,23, 21,7, 26,5, 28,10, 25,14, 15,24);
        poly(g, color, 15,20, 19,13, 24,15, 18,21);
        poly(g, 0xaebad2, 9,24, 12,22, 15,25, 12,28);
        rect(g, 0xf1eddf, 21, 8, 3, 1);
    }

    private static void medicineBox(Graphics2D g, int color, int accent, boolean sachet) {
        poly(g, 0x4e5056, 3,12, 23,7, 29,11, 29,21, 8,27, 3,23);
        poly(g, 0xe4e1d6, 4,12, 23,8, 28,11, 8,16);
        poly(g, 0xece9df, 8,16, 28,12, 28,20, 8,25);
        poly(g, 0xa4a8a9, 4,13, 7,16, 7,25, 4,22);
        poly(g, color, 9,17, 25,13, 25,19, 9,23);
        poly(g, accent, 10,19, 21,16, 21,17, 10,21);
        if (sachet) {
            poly(g, 0xbcc7cc, 19,26, 26,22, 29,26, 23,30);
            poly(g, 0xe6e9e3, 21,26, 26,23, 27,25, 23,28);
        }
    }

    private static void sachet(Graphics2D g, int material, int strip, int seed, boolean crystals) {
        bag(g, strip);
        poly(g, mix(material, 0x33261d, .33), 7,23, 8,17, 12,14, 16,15, 20,14, 24,19, 25,24, 21,26, 10,26);
        poly(g, material, 8,22, 10,18, 12,16, 16,17, 20,16, 23,19, 24,23, 20,25, 10,25);
        var random = new Random(seed);
        for (int i = 0; i < (crystals ? 15 : 29); i++) {
            int x = 10 + random.nextInt(13), y = 18 + random.nextInt(7);
            int light = mix(material, i % 3 == 0 ? 0x443928 : 0xffffff, .18 + .12 * (i % 3));
            if (crystals && i % 3 == 0) {
                poly(g, light, x-2,y, x,y-3, x+2,y, x+1,y+2, x-1,y+1);
                rect(g, mix(light, 0xffffff, .32), x, y-2, 1, 2);
            } else rect(g, light, x, y, 1 + i % 2, 1);
        }
        seams(g);
    }

    private static void bag(Graphics2D g, int strip) {
        poly(g, 0x5e676a, 4,5, 25,3, 28,7, 27,26, 23,29, 6,28, 4,25);
        poly(g, 0xabb9b8, 5,6, 25,4, 27,7, 26,25, 23,28, 7,27, 5,24);
        poly(g, 0x879a99, 7,10, 25,8, 25,24, 22,27, 8,26);
        poly(g, 0xe1e0d1, 6,6, 25,5, 26,7, 6,9);
        poly(g, strip, 6,8, 26,6, 26,8, 6,10);
        rect(g, 0xececdf, 8, 11, 13, 1);
    }

    private static void seams(Graphics2D g) {
        poly(g, 0xdef0df, 6,13, 7,12, 8,21, 6,24);
        poly(g, 0xbcc9c1, 26,10, 26,24, 24,26, 25,18);
        rect(g, 0xd8ded2, 9, 26, 11, 1);
    }

    private static void tabletBag(Graphics2D g) {
        bag(g, 0xd695a0);
        tablet(g, 10, 18, 0xb56470);
        tablet(g, 16, 20, 0xd99584);
        tablet(g, 20, 15, 0xb981a3);
        seams(g);
    }

    private static void tablet(Graphics2D g, int x, int y, int color) {
        oval(g, mix(color, 0x38252f, .55), x-1, y+1, 8, 6);
        oval(g, color, x-1, y, 8, 6);
        rect(g, mix(color, 0xffffff, .40), x+1, y+1, 4, 1);
        rect(g, mix(color, 0x633947, .40), x+3, y+2, 1, 2);
    }

    private static void blister(Graphics2D g, int pill, int label, boolean capsule) {
        poly(g, 0x515557, 4,7, 25,4, 28,7, 25,27, 6,29, 3,26);
        poly(g, 0xbec5c8, 5,8, 25,5, 27,8, 24,26, 7,28, 4,25);
        poly(g, 0x818b93, 5,23, 25,20, 24,26, 7,28, 4,25);
        poly(g, 0xe5e8e4, 5,8, 24,6, 24,8, 7,10);
        rect(g, label, 8, 23, 11, 2);
        for (int row = 0; row < 2; row++) for (int col = 0; col < 2; col++) {
            int x = 7 + col * 9 - row, y = 10 + row * 7 - col;
            oval(g, 0x758087, x, y, 8, 6);
            oval(g, 0xe4e9e9, x, y-1, 8, 6);
            oval(g, pill, x+1, y, 6, 4);
            if (capsule) rect(g, label, x+4, y+1, 2, 2);
            else rect(g, mix(pill, 0x4d5051, .40), x+3, y+2, 3, 1);
            rect(g, mix(pill, 0xffffff, .45), x+2, y, 2, 1);
        }
    }

    private static void vial(Graphics2D g, int liquid, int label, int lid, int fill) {
        poly(g, 0x41494b, 11,3, 22,3, 22,10, 24,13, 24,27, 22,29, 9,29, 7,26, 7,13, 11,9);
        poly(g, 0x8c9fa0, 12,7, 19,7, 20,11, 23,14, 23,26, 21,28, 10,28, 8,26, 8,14, 12,10);
        poly(g, 0xbbcdce, 12,9, 18,9, 19,12, 21,14, 21,25, 19,27, 11,27, 9,25, 9,14);
        rect(g, mix(liquid, 0x525b50, .40), 9, 27-fill, 13, fill-1);
        rect(g, liquid, 10, 27-fill, 10, 1);
        poly(g, label, 10,15, 22,16, 22,23, 10,22);
        poly(g, mix(label, 0x47535d, .28), 18,16, 22,16, 22,23, 18,23);
        rect(g, 0x616d6b, 12, 18, 5, 1);
        rect(g, 0x959b91, 12, 20, 4, 1);
        rect(g, lid, 11, 4, 11, 5);
        rect(g, mix(lid, 0x303636, .38), 11, 8, 11, 1);
        rect(g, mix(lid, 0xffffff, .40), 12, 4, 7, 1);
        rect(g, 0xe3edeb, 9, 14, 1, 9);
        rect(g, 0xd6e0df, 11, 26, 6, 1);
    }

    private static void foliage(Graphics2D g, int light, int shade, boolean flower) {
        poly(g, 0x473e2b, 6,27, 22,11, 24,11, 10,29);
        poly(g, 0xa39561, 8,27, 23,11, 24,11, 10,27);
        for (int leaf = 0; leaf < 5; leaf++) {
            int x = 10+2*leaf, y = 23-3*leaf;
            poly(g, shade, x,y, x-6,y-2, x-9,y-7, x-5,y-7, x-2,y-5);
            poly(g, light, x-1,y-1, x-6,y-3, x-8,y-6, x-5,y-5);
            poly(g, shade, x,y, x+5,y+1, x+9,y-1, x+5,y-4, x+3,y-3);
            poly(g, light, x+2,y-1, x+6,y-2, x+8,y-1, x+4,y);
        }
        poly(g, shade, 16,14, 14,9, 16,4, 18,3, 19,7, 18,11);
        poly(g, light, 16,11, 16,7, 18,4, 17,10);
        if (!flower) return;
        var random = new Random(85);
        for (int i = 0; i < 38; i++) {
            int x = 14 + random.nextInt(10), y = 7 + random.nextInt(13);
            if (Math.abs(x - (24-y/3)) < 4)
                rect(g, i % 5 == 0 ? 0x9b6946 : mix(light, shade, (i % 6) / 6.0), x, y, 2, 2);
        }
    }

    private static void mushrooms(Graphics2D g) {
        mushroom(g, 18, 7, 0x947056, true);
        mushroom(g, 7, 13, 0xaf7a54, false);
        mushroom(g, 19, 18, 0x896551, false);
    }

    private static void mushroom(Graphics2D g, int x, int y, int cap, boolean tall) {
        int h = tall ? 15 : 10;
        poly(g, 0x6d594c, x+3,y+3, x+7,y+3, x+6,y+h, x+3,y+h+1, x+2,y+h-1);
        poly(g, 0xc6b399, x+4,y+4, x+6,y+4, x+4,y+h, x+3,y+h);
        poly(g, 0x5b4538, x,y+4, x+2,y, x+6,y-1, x+9,y+1, x+11,y+4, x+8,y+6, x+1,y+6);
        poly(g, cap, x+1,y+3, x+3,y, x+7,y, x+10,y+3, x+8,y+4, x+2,y+4);
        rect(g, mix(cap, 0xffffff, .27), x+3, y+1, 4, 1);
        rect(g, 0xa0917d, x+3, y+5, 5, 1);
    }

    private static void blotter(Graphics2D g) {
        poly(g, 0x634f68, 4,9, 23,4, 28,22, 9,27);
        poly(g, 0xe8dbc4, 5,9, 22,5, 27,21, 9,26);
        poly(g, 0xa27094, 8,12, 15,9, 20,11, 23,14, 19,19, 14,21, 11,17);
        poly(g, 0xc98978, 11,12, 16,12, 20,14, 18,17, 14,18);
        poly(g, 0x78979c, 7,14, 11,16, 13,22, 10,24);
        for (int i = 0; i < 8; i++) {
            rect(g, 0x997e75, 12+i/2, 8+i*2, 1, 1);
            rect(g, 0x997e75, 8+i*2, 17-i/2, 1, 1);
        }
    }

    private static void wrappedResin(Graphics2D g) {
        poly(g, 0x574737, 4,21, 7,9, 18,5, 27,11, 27,25, 22,28, 8,28);
        poly(g, 0xb89868, 5,21, 8,10, 18,6, 26,12, 26,24, 22,27, 9,27);
        poly(g, 0xd9bf8e, 6,20, 9,11, 18,8, 22,10, 17,13, 9,23);
        poly(g, 0x523528, 10,20, 12,13, 19,11, 24,15, 23,21, 18,24, 12,24);
        poly(g, 0x76513a, 12,18, 14,13, 19,12, 23,15, 20,18, 16,19);
        rect(g, 0x997452, 15, 14, 4, 1);
        poly(g, 0x967446, 6,24, 12,25, 19,25, 23,23, 26,24, 21,27, 9,27);
    }

    private static void cigarettes(Graphics2D g) {
        cigarette(g, 7, 25, 24, 7);
        cigarette(g, 3, 22, 20, 4);
    }

    private static void cigarette(Graphics2D g, int x, int y, int endX, int endY) {
        poly(g, 0x696052, x,y, x-1,y-3, endX-2,endY, endX+1,endY, endX+3,endY+2, x+3,y+2);
        poly(g, 0xd3cbbc, x,y-2, endX-2,endY+1, endX+1,endY+1, endX+2,endY+2, x+2,y+1);
        poly(g, 0xefe9dc, x+4,y-7, endX-2,endY+1, endX+1,endY+1, x+5,y-4);
        poly(g, 0xb9814e, x,y-2, x+4,y-7, x+7,y-4, x+2,y+1);
        rect(g, 0x645346, endX, endY+1, 2, 1);
    }

    private static void tobacco(Graphics2D g) {
        poly(g, 0x634c38, 6,8, 24,7, 27,11, 26,25, 23,28, 7,27, 4,24);
        poly(g, 0xb49b77, 7,9, 24,8, 26,11, 24,24, 22,27, 7,26, 5,23);
        poly(g, 0x78523a, 7,13, 24,12, 24,19, 21,23, 8,23);
        var random = new Random(80);
        for (int i = 0; i < 29; i++) {
            int x = 8+random.nextInt(15), y = 13+random.nextInt(9);
            poly(g, i % 3 == 0 ? 0xbc9361 : 0x96693f, x,y, x+2,y-1, x+3,y, x+1,y+1);
        }
        poly(g, 0xd4b990, 6,10, 23,9, 25,11, 8,13);
        rect(g, 0x6c513a, 8, 24, 14, 1);
    }

    private static void sprite(String name, java.util.function.Consumer<Graphics2D> draw) throws Exception {
        icon("vicoli_" + name, draw);
    }

    private static void icon(String id, java.util.function.Consumer<Graphics2D> draw) throws Exception {
        var image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            draw.accept(graphics);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "PNG", ASSETS.resolve("textures/item/" + id + ".png").toFile());
        String display = switch (id) {
            case "vicoli_lit_roll" -> thirdPerson(0, 0.39);
            case "vicoli_syringe" -> thirdPerson(180, 0.47);
            default -> "";
        };
        Files.writeString(ASSETS.resolve("models/item/" + id + ".json"),
                "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": { \"layer0\": \"napuli:item/" + id + "\" }" + display + "\n}\n");
        Files.writeString(ASSETS.resolve("items/" + id + ".json"),
                "{\n  \"model\": { \"type\": \"minecraft:model\", \"model\": \"napuli:item/" + id + "\" }\n}\n");
    }

    private static String thirdPerson(int angle, double scale) {
        return ",\n  \"display\": { \"thirdperson_righthand\": { \"rotation\": [0, 0, " + angle
                + "], \"translation\": [0, 3, 1], \"scale\": [" + scale + ", " + scale + ", " + scale + "] } }";
    }

    private static void poly(Graphics2D g, int color, int... coordinates) {
        var shape = new Polygon();
        for (int i = 0; i < coordinates.length; i += 2) shape.addPoint(coordinates[i], coordinates[i + 1]);
        g.setColor(new Color(color));
        g.fillPolygon(shape);
    }

    private static void rect(Graphics2D g, int color, int x, int y, int w, int h) {
        g.setColor(new Color(color));
        g.fillRect(x, y, w, h);
    }

    private static void oval(Graphics2D g, int color, int x, int y, int w, int h) {
        g.setColor(new Color(color));
        g.fillOval(x, y, w, h);
    }

    private static int mix(int source, int target, double strength) {
        int result = 0;
        for (int shift : new int[]{0, 8, 16}) {
            double channel = (source >> shift & 255) * (1 - strength) + (target >> shift & 255) * strength;
            result |= (int) Math.round(channel) << shift;
        }
        return result;
    }
}
