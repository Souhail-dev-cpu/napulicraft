import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Generate original voxel item models, material maps and rendered inventory sprites. */
public class GenWeapons {
	static final Path res = Path.of("src/features/weapons/main/resources/assets/napuli");
	static final int TILE = 16;
	static BufferedImage materials;
	static final Map<String, int[]> PALETTES = Map.ofEntries(
			Map.entry("pistola", new int[]{0, 1, 4, 2}),
			Map.entry("revolver", new int[]{8, 3, 6, 9}),
			Map.entry("carabina", new int[]{3, 0, 11, 5}),
			Map.entry("manganello", new int[]{3, 0, 5, 2}),
			Map.entry("coltello", new int[]{8, 8, 6, 9}),
			Map.entry("tirapugni", new int[]{9, 9, 4, 8}),
			Map.entry("mazza_da_strada", new int[]{7, 6, 5, 3}),
			Map.entry("sciabola", new int[]{8, 0, 6, 9}),
			Map.entry("spranga", new int[]{10, 8, 3, 0}),
			Map.entry("munizioni", new int[]{2, 1, 9, 10}),
			Map.entry("bomba_carta", new int[]{10, 9, 6, 4}),
			Map.entry("ciabatta", new int[]{2, 4, 5, 9}));

	public static void main(String[] a) throws Exception {
		materials = ImageIO.read(Path.of("tools/art/napulicraft-weapon-materials.png").toFile());
		if (materials == null || materials.getWidth() != 4 * TILE || materials.getHeight() != 3 * TILE)
			throw new IllegalArgumentException("Expected 4 columns by 3 rows of weapon materials");
		// ---------- 3D models (16x16x16 item space, laid out in the X/Y plane like the icon, depth in Z)
		model("pistola_3d", "pistola", List.of(
			box(3, 10, 7, 14, 12.5, 9, 0),          // slide
			box(4, 9, 7.2, 12.5, 10, 8.8, 1),       // frame
			box(14, 10.4, 7.4, 15.2, 12, 8.6, 1),   // muzzle
			rot(box(3.2, 4, 7.1, 6.2, 9.5, 8.9, 2), 4.5, 9, 8, -22.5), // grip, angled back
			box(6.2, 7, 7.6, 9.6, 7.6, 8.4, 1),     // trigger guard bottom
			box(9.0, 7.6, 7.6, 9.6, 9, 8.4, 1),     // trigger guard front
			box(7.2, 7.6, 7.8, 7.8, 9, 8.2, 3),     // trigger
			box(13, 12.5, 7.7, 13.7, 13.1, 8.3, 3), // front sight
			box(3.4, 12.5, 7.5, 4.6, 13.1, 8.5, 3), // rear sight
			box(5, 11.6, 6.9, 9, 12.2, 7.0, 3)),    // slide serrations highlight
			"pistol");
		model("manganello_3d", "manganello", List.of(
			rot(box(7.2, 4, 7.2, 8.8, 15.5, 8.8, 0), 8, 8, 8, -45),   // rod
			rot(box(7.0, 0.8, 7.0, 9.0, 4.6, 9.0, 2), 8, 8, 8, -45),  // rubber grip
			rot(box(6.9, 4.6, 6.9, 9.1, 5.2, 9.1, 3), 8, 8, 8, -45),  // collar
			rot(box(7.4, 15.5, 7.4, 8.6, 16, 8.6, 3), 8, 8, 8, -45),  // end cap
			rot(box(9.0, 0.2, 7.9, 10.0, 1.6, 8.1, 3), 8, 8, 8, -45)), // wrist strap ring
			"sword");
		model("coltello_3d", "coltello", List.of(
			rot(box(7.3, 7.6, 7.8, 8.9, 14.2, 8.2, 0), 8, 8, 8, -45), // blade
			rot(box(8.9, 7.6, 7.85, 9.3, 13.6, 8.15, 1), 8, 8, 8, -45), // sharpened edge
			rot(box(7.6, 14.2, 7.85, 8.7, 15.4, 8.15, 0), 8, 8, 8, -45), // tip
			rot(box(6.6, 6.9, 7.4, 9.8, 7.6, 8.6, 3), 8, 8, 8, -45),    // guard
			rot(box(7.4, 1.6, 7.4, 8.8, 6.9, 8.6, 2), 8, 8, 8, -45)),   // handle
			"sword");
		model("tirapugni_3d", "tirapugni", List.of(
			box(2.5, 9, 7.4, 13.5, 10.2, 8.6, 0),   // top bar over the fingers
			box(2.5, 5.6, 7.4, 13.5, 6.6, 8.6, 1),  // bottom bar
			box(2.5, 6.6, 7.4, 3.3, 9, 8.6, 0), box(5.1, 6.6, 7.4, 5.8, 9, 8.6, 0),
			box(7.7, 6.6, 7.4, 8.4, 9, 8.6, 0), box(10.2, 6.6, 7.4, 10.9, 9, 8.6, 0),
			box(12.7, 6.6, 7.4, 13.5, 9, 8.6, 0),   // the finger holes
			box(4, 3, 7.6, 12, 5.6, 8.4, 2),        // palm grip
			box(3, 10.2, 7.6, 13, 10.6, 8.4, 3)),   // shine along the top
			"fist");

		model("revolver_3d", "revolver", List.of(
				box(4, 10, 7.1, 8.5, 12.6, 8.9, 0),
				box(8.2, 10.4, 7.5, 14.8, 11.9, 8.5, 1),
				box(5.1, 9.7, 6.7, 8.8, 12.1, 9.3, 0),
				rot(box(3, 4.2, 7, 6.1, 9.9, 9, 2), 5, 9, 8, -22.5),
				box(5.5, 7.2, 7.4, 8.5, 7.9, 8.6, 0),
				box(8, 7.7, 7.4, 8.6, 10, 8.6, 0),
				box(12.8, 11.8, 7.8, 13.8, 12.4, 8.2, 1)), "pistol");
		model("carabina_3d", "carabina", List.of(
				box(1.2, 8.3, 7.25, 4.45, 10.6, 8.75, 2),
				box(4.35, 9, 7.2, 10.4, 11.3, 8.8, 1),
				box(9.4, 9.2, 7.1, 13.4, 10.9, 8.9, 2),
				box(13.3, 10, 7.7, 15.5, 10.8, 8.3, 0),
				rot(box(5.3, 5.2, 7.3, 6.8, 9.1, 8.7, 3), 6, 9, 8, -22.5),
				rot(box(7.5, 6, 7.4, 9.25, 9.2, 8.6, 0), 8, 9, 8, 22.5),
				box(5.7, 11.3, 7.5, 6.8, 12.05, 8.5, 0),
				box(11.25, 10.9, 7.7, 12, 11.6, 8.3, 0)), "pistol");
		model("mazza_da_strada_3d", "mazza_da_strada", List.of(
				rot(box(6.7, 5.8, 6.8, 9.3, 15.3, 9.2, 0), 8, 8, 8, -45),
				rot(box(7.2, 1.1, 7.3, 8.8, 6, 8.7, 1), 8, 8, 8, -45),
				rot(box(7.05, 1.6, 7.15, 8.95, 4.4, 8.85, 2), 8, 8, 8, -45)), "sword");
		model("sciabola_3d", "sciabola", List.of(
				rot(box(7.5, 4.5, 7.7, 8.9, 12.4, 8.3, 0), 8, 8, 8, -45),
				rot(box(7.85, 12.3, 7.7, 9.15, 14.4, 8.3, 0), 8, 8, 8, -45),
				rot(box(8.5, 14.3, 7.78, 9.35, 15.55, 8.22, 0), 8, 8, 8, -45),
				rot(box(6.3, 4.05, 7.2, 9.8, 4.8, 8.8, 3), 8, 8, 8, -45),
				rot(box(7.45, 1.05, 7.45, 8.85, 4.1, 8.55, 2), 8, 8, 8, -45),
				rot(box(7.15, .55, 7.25, 9.15, 1.2, 8.75, 3), 8, 8, 8, -45)), "sword");
		model("spranga_3d", "spranga", List.of(
				rot(box(7.35, 1.1, 7.4, 8.65, 14.4, 8.6, 0), 8, 8, 8, -45),
				rot(box(5.9, 13.4, 7.4, 8.65, 14.7, 8.6, 0), 8, 8, 8, -45),
				rot(box(5.55, 12.65, 7.55, 6.65, 14.45, 8.45, 1), 8, 8, 8, -45),
				rot(box(7.55, .6, 7.45, 8.45, 2.3, 8.55, 1), 8, 8, 8, -45)), "sword");
		model("munizioni_3d", "munizioni", List.of(
				box(3.2, 4, 6, 11.1, 9.35, 10.4, 0),
				box(3.25, 6.8, 10.4, 11.05, 8, 10.6, 1),
				box(4, 9.35, 6.4, 5.2, 11.9, 7.6, 2),
				box(4.2, 11.9, 6.6, 5, 12.65, 7.4, 3),
				box(6, 9.35, 7.1, 7.2, 12.35, 8.3, 2),
				box(6.2, 12.35, 7.3, 7, 13.1, 8.1, 3),
				box(8, 9.35, 8.2, 9.2, 11.7, 9.4, 2),
				box(8.2, 11.7, 8.4, 9, 12.5, 9.2, 3)), "fist");
		model("bomba_carta_3d", "bomba_carta", List.of(
				rot(box(5.6, 3.2, 6.4, 10.4, 11.4, 9.6, 0), 8, 8, 8, -22.5),
				rot(box(5.75, 4.6, 6.2, 10.25, 6.2, 9.8, 1), 8, 8, 8, -22.5),
				rot(box(6.95, 11.15, 7.5, 7.8, 13.4, 8.5, 2), 8, 8, 8, -22.5)), "fist");
		model("ciabatta_3d", "ciabatta", List.of(
				box(3.1, 4.8, 6.1, 13.4, 5.65, 9.75, 2),
				box(5.8, 5.65, 6.35, 13, 6.4, 9.5, 1),
				box(4.5, 5.65, 6.33, 8, 7.6, 9.5, 0),
				box(4.7, 5.85, 9.51, 7.8, 6.35, 9.6, 3)), "fist");
	}

	record Box(double[] from, double[] to, int swatch, double[] origin, double angle) {}
	static Box box(double x1, double y1, double z1, double x2, double y2, double z2, int swatch) {
		return new Box(new double[] {x1, y1, z1}, new double[] {x2, y2, z2}, swatch, null, 0);
	}
	static Box rot(Box b, double ox, double oy, double oz, double angle) { return new Box(b.from, b.to, b.swatch, new double[] {ox, oy, oz}, angle); }

	static void model(String name, String icon, List<Box> boxes, String hold) throws Exception {
		var surfaces = atlas(name, PALETTES.get(icon));
		renderIcon(icon, boxes, surfaces);
		StringBuilder sb = new StringBuilder();
		sb.append("{\n  \"textures\": { \"t\": \"napuli:item/").append(name).append("\", \"particle\": \"napuli:item/").append(icon).append("\" },\n");
		sb.append("  \"elements\": [\n");
		for (int i = 0; i < boxes.size(); i++) {
			Box b = boxes.get(i);
			int u = (b.swatch % 4) * 4;
			String uv = "[" + u + ", 0, " + (u + 4) + ", 4]";
			sb.append("    { \"from\": ").append(arr(b.from)).append(", \"to\": ").append(arr(b.to));
			if (b.origin != null) sb.append(", \"rotation\": { \"origin\": ").append(arr(b.origin)).append(", \"axis\": \"z\", \"angle\": ").append(b.angle).append(" }");
			sb.append(",\n      \"faces\": { ");
			String[] faces = {"north", "south", "east", "west", "up", "down"};
			for (int f = 0; f < faces.length; f++)
				sb.append("\"").append(faces[f]).append("\": { \"uv\": ").append(uv).append(", \"texture\": \"#t\" }").append(f < faces.length - 1 ? ", " : "");
			sb.append(" } }").append(i < boxes.size() - 1 ? ",\n" : "\n");
		}
		sb.append("  ],\n  \"display\": ").append(display(hold)).append("\n}\n");
		write("models/item/" + name + ".json", sb.toString());
		// item definition: 2D icon in the inventory, on the ground and in item frames; 3D in hand
		write("items/" + icon + ".json", "{\n  \"model\": {\n    \"type\": \"minecraft:select\",\n    \"property\": \"minecraft:display_context\",\n"
				+ "    \"cases\": [ { \"when\": [\"gui\", \"ground\", \"fixed\"], \"model\": { \"type\": \"minecraft:model\", \"model\": \"napuli:item/" + icon + "\" } } ],\n"
				+ "    \"fallback\": { \"type\": \"minecraft:model\", \"model\": \"napuli:item/" + name + "\" }\n  }\n}\n");
		write("models/item/" + icon + ".json", "{ \"parent\": \"minecraft:item/generated\", \"textures\": { \"layer0\": \"napuli:item/" + icon + "\" } }\n");
	}

	/** how it sits in the hand: pistol held level and pointing forward, the rest like a sword / a fist */
	static String display(String hold) {
		return switch (hold) {
			// barrel along +x: rotate like a sword blade but 45 degrees more, so it points forward
			case "pistol" -> "{\n    \"thirdperson_righthand\": { \"rotation\": [180, 90, -100], \"translation\": [0, 2.5, 1], \"scale\": [0.85, 0.85, 0.85] },\n"
					+ "    \"thirdperson_lefthand\": { \"rotation\": [180, -90, 100], \"translation\": [0, 2.5, 1], \"scale\": [0.85, 0.85, 0.85] },\n"
					+ "    \"firstperson_righthand\": { \"rotation\": [2, 82, -8], \"translation\": [1.5, 2, -1.5], \"scale\": [0.62, 0.62, 0.62] },\n"
					+ "    \"firstperson_lefthand\": { \"rotation\": [2, -82, 8], \"translation\": [1.5, 2, -1.5], \"scale\": [0.62, 0.62, 0.62] }\n  }";
			case "fist" -> "{\n    \"thirdperson_righthand\": { \"rotation\": [0, 90, -10], \"translation\": [0, 1.5, 1.5], \"scale\": [0.7, 0.7, 0.7] },\n"
					+ "    \"thirdperson_lefthand\": { \"rotation\": [0, -90, 10], \"translation\": [0, 1.5, 1.5], \"scale\": [0.7, 0.7, 0.7] },\n"
					+ "    \"firstperson_righthand\": { \"rotation\": [0, 90, -10], \"translation\": [1, 3, 1], \"scale\": [0.7, 0.7, 0.7] },\n"
					+ "    \"firstperson_lefthand\": { \"rotation\": [0, -90, 10], \"translation\": [1, 3, 1], \"scale\": [0.7, 0.7, 0.7] }\n  }";
			default -> "{\n    \"thirdperson_righthand\": { \"rotation\": [0, -90, 55], \"translation\": [0, 4, 0.5], \"scale\": [0.85, 0.85, 0.85] },\n"
					+ "    \"thirdperson_lefthand\": { \"rotation\": [0, 90, -55], \"translation\": [0, 4, 0.5], \"scale\": [0.85, 0.85, 0.85] },\n"
					+ "    \"firstperson_righthand\": { \"rotation\": [0, -90, 25], \"translation\": [1.13, 3.2, 1.13], \"scale\": [0.68, 0.68, 0.68] },\n"
					+ "    \"firstperson_lefthand\": { \"rotation\": [0, 90, -25], \"translation\": [1.13, 3.2, 1.13], \"scale\": [0.68, 0.68, 0.68] }\n  }";
		};
	}

	static String arr(double[] v) { return "[" + fmt(v[0]) + ", " + fmt(v[1]) + ", " + fmt(v[2]) + "]"; }
	static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((int) d) : String.valueOf(d); }

	private static BufferedImage[] atlas(String name, int[] palette) throws Exception {
		var image = new BufferedImage(4 * TILE, 4 * TILE, BufferedImage.TYPE_INT_RGB);
		var columns = new BufferedImage[4];
		var draw = image.createGraphics();
		try {
			for (int i = 0; i < columns.length; i++) {
				var tile = materials.getSubimage(palette[i] % 4 * TILE, palette[i] / 4 * TILE, TILE, TILE);
				columns[i] = tile;
				for (int row = 0; row < 4; row++) draw.drawImage(tile, i * TILE, row * TILE, null);
			}
		} finally {
			draw.dispose();
		}
		ImageIO.write(image, "png", res.resolve("textures/item/" + name + ".png").toFile());
		return columns;
	}

	private record Vertex(double x, double y, double z) {}
	private record Face(Vertex from, Vertex right, Vertex down, double depth, int material, double light) {}
	private static final int[][] SIDES = {{4, 5, 6}, {0, 4, 2}, {2, 3, 6}};
	private static final double[] LIGHT = {1.02, .78, 1.35};

	private static void renderIcon(String name, List<Box> boxes, BufferedImage[] materials) throws Exception {
		var faces = new ArrayList<Face>();
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
		for (var box : boxes) {
			var corners = new Vertex[8];
			for (int i = 0; i < corners.length; i++) {
				double x = (i & 1) == 0 ? box.from[0] : box.to[0];
				double y = (i & 2) == 0 ? box.from[1] : box.to[1];
				double z = (i & 4) == 0 ? box.from[2] : box.to[2];
				if (box.origin != null) {
					double angle = Math.toRadians(box.angle);
					double dx = x - box.origin[0], dy = y - box.origin[1];
					x = box.origin[0] + dx * Math.cos(angle) - dy * Math.sin(angle);
					y = box.origin[1] + dx * Math.sin(angle) + dy * Math.cos(angle);
				}
				var corner = new Vertex(x + .30 * z, -y + .24 * z, z - .3 * x + .24 * y);
				corners[i] = corner;
				minX = Math.min(minX, corner.x); minY = Math.min(minY, corner.y);
				maxX = Math.max(maxX, corner.x); maxY = Math.max(maxY, corner.y);
			}
			for (int side = 0; side < SIDES.length; side++) {
				var from = corners[SIDES[side][0]];
				var right = corners[SIDES[side][1]];
				var down = corners[SIDES[side][2]];
				faces.add(new Face(from, right, down, (right.z + down.z) / 2, box.swatch, LIGHT[side]));
			}
		}

		faces.sort(Comparator.comparingDouble(Face::depth));
		int size = 64;
		double scale = (size - 7) / Math.max(maxX - minX, maxY - minY);
		double x0 = (size - scale * (minX + maxX)) / 2, y0 = (size - scale * (minY + maxY)) / 2;
		var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var draw = image.createGraphics();
		try {
			draw.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			for (var face : faces) {
				var paint = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_RGB);
				var material = materials[face.material];
				for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++)
					paint.setRGB(x, y, scale(material.getRGB(x, y), face.light));
				draw.drawImage(paint, new AffineTransform(
						(face.right.x - face.from.x) * scale / TILE, (face.right.y - face.from.y) * scale / TILE,
						(face.down.x - face.from.x) * scale / TILE, (face.down.y - face.from.y) * scale / TILE,
						x0 + face.from.x * scale, y0 + face.from.y * scale), null);
			}
		} finally {
			draw.dispose();
		}
		ImageIO.write(image, "png", res.resolve("textures/item/" + name + ".png").toFile());
	}

	static int scale(int c, double f) {
		int r = Math.min(255, (int) (((c >> 16) & 255) * f)), g = Math.min(255, (int) (((c >> 8) & 255) * f)), b = Math.min(255, (int) ((c & 255) * f));
		return (r << 16) | (g << 8) | b;
	}
	static void write(String rel, String s) throws Exception { Path p = res.resolve(rel); Files.createDirectories(p.getParent()); Files.writeString(p, s, StandardCharsets.UTF_8); }
}
