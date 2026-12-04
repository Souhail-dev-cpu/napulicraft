import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Rebuild the 16-pixel inventory sprites and their Minecraft item definitions. */
public final class GenVicoliItems {
    private static final Path ASSETS = Path.of("src/main/resources/assets/napuli");
    private static final String[] PACKET = {
        "................", "................", "....oooooooo....", "...ohhhhhhhoo...",
        "...ohsmssmbo...", "...ohslsslbo...", "...ohpppppbo...", "...ohphhppbo...",
        "...ohphhppbo...", "...ohpppppbo...", "...ohsssssbo...", "...obbbbbbbo...",
        "....ooooooo.....", "................", "................", "................"
    };
    private static final String[] BLISTER = {
        "................", "................", "...ooooooooo....", "...ohhhhhhbo....",
        "...ohllshlbo....", "...ohmmshmbo....", "...ohslsslbo....", "...ohlmshmbo....",
        "...ohssshsbo....", "...ohllshlbo....", "...ohmmshmbo....", "...obbbbbbbo....",
        "...ooooooooo....", "................", "................", "................"
    };
    private static final String[] VIAL = {
        "................", "......oooo......", "......olmo......", "......obbo......",
        ".....ohhboo.....", ".....ohlsbo.....", ".....ohpmbo.....", ".....ohpmbo.....",
        ".....ohhhbo.....", ".....ohmlbo.....", ".....ohppbo.....", ".....ohppbo.....",
        ".....obbbbo.....", "......oooo......", "................", "................"
    };
    private static final String[] TIN = {
        "................", "................", "................", "....oooooooo....",
        "...ohhhhhllbo...", "..ohllhmmlmboo..", "..ohmmhmmlmboo..", "..ohmmmmmmmboo..",
        "..ohsssssssboo..", "..ohppphpbpboo..", "..obbbbbbboooo..", "...oooooooooo...",
        "................", "................", "................", "................"
    };
    private static final String[] LEAF = {
        "................", "................", ".......oo.......", ".......olo......",
        "....o..olo.o....", "....olooloomo...", "....olmolomo....", "..o..oplmopo.o..",
        "..oloolmlmoolo..", "...ololmlmolo...", "....oommmoo.....", ".....omloo......",
        ".....obo........", "......o.........", "................", "................"
    };
    private static final String[] STICK = {
        "................", "................", "...........oo...", "..........olbo..",
        ".........ohmbo..", "........ohmbo...", ".......ohhbo....", "......ohhbo.....",
        ".....ohhbo......", "....ohhbo.......", "...ohhbo........", "..ophbo.........",
        "..opbo..........", "...oo...........", "................", "................"
    };

    public static void main(String[] args) throws Exception {
        sprite("cocaina", PACKET, 0xead8b9);
        sprite("crack", TIN, 0xe59a50);
        sprite("amfetamine", BLISTER, 0xe3aa64);
        sprite("metamfetamine", PACKET, 0x72cee1);
        sprite("mdma", BLISTER, 0xe285ab);
        sprite("khat", LEAF, 0xb9c36b);
        sprite("eroina", PACKET, 0xb59bed);
        sprite("morfina", VIAL, 0x89b2eb);
        sprite("oppio", TIN, 0xa0606d);
        sprite("fentanyl", VIAL, 0x9d8bd4);
        sprite("metadone", VIAL, 0x76b8a9);
        sprite("barbiturici", BLISTER, 0x929ede);
        sprite("benzodiazepine", BLISTER, 0xa67ab2);
        sprite("ghb", VIAL, 0xb7d2ec);
        sprite("lsd", PACKET, 0xd890e8);
        sprite("mescalina", BLISTER, 0x63c7ba);
        sprite("psilocibina", TIN, 0xc98eab);
        sprite("dmt", PACKET, 0xe0a1a1);
        sprite("ketamina", VIAL, 0x66ccdd);
        sprite("pcp", TIN, 0x94a2bc);
        sprite("nps", VIAL, 0xe4c56f);
        sprite("cannabis", LEAF, 0x6ab67c);
        sprite("sigarette", STICK, 0xcb9058);
        sprite("tabacco", TIN, 0xba6a45);
    }

    private static void sprite(String name, String[] shape, int accent) throws Exception {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int detail = shade(accent, 0x171d2d, 38);
        for (int y = 0; y < shape.length; y++) {
            for (int x = 0; x < shape[y].length(); x++) {
                int color = switch (shape[y].charAt(x)) {
                    case 'o' -> 0x1b1825;
                    case 'b' -> 0x544e66;
                    case 's' -> 0x9d94a4;
                    case 'h' -> 0xf2e5d6;
                    case 'm' -> accent;
                    case 'l' -> shade(accent, 0xffffff, 42);
                    case 'p' -> detail;
                    default -> -1;
                };
                if (color != -1) image.setRGB(x, y, 0xff000000 | color);
            }
        }
        String id = "vicoli_" + name;
        var texture = ASSETS.resolve("textures/item/" + id + ".png");
        ImageIO.write(image, "PNG", texture.toFile());
        Files.writeString(ASSETS.resolve("models/item/" + id + ".json"),
                "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": { \"layer0\": \"napuli:item/" + id + "\" }\n}\n");
        Files.writeString(ASSETS.resolve("items/" + id + ".json"),
                "{\n  \"model\": { \"type\": \"minecraft:model\", \"model\": \"napuli:item/" + id + "\" }\n}\n");
    }

    private static int shade(int source, int target, int strength) {
        int result = 0;
        for (int shift : new int[]{0, 8, 16}) {
            int channel = (source >> shift & 255) * (100 - strength) + (target >> shift & 255) * strength;
            result |= (channel / 100) << shift;
        }
        return result;
    }
}
