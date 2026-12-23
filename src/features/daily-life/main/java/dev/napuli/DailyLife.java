package dev.napuli;

import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** The small things of every day: where the car is, petrol, fines, the lottery and a rod on the seafront. */
public final class DailyLife {
    public static final List<Item> ITEMS = new ArrayList<>();

    static void register() {
        MyVehicles.register();
        Fuel.register();
        PetrolStations.register();
        SpeedCameras.register();
        GulfFishing.register();
        ScratchCard.register();
        ShopKeepers.register();
        Lotto.register();
        NearMe.register();
    }
    static Item item(String name, Function<Item.Properties, Item> make, Item.Properties p) {
        var key = ResourceKey.create(Registries.ITEM, Napuli.id(name));
        var item = Registry.register(BuiltInRegistries.ITEM, key, make.apply(p.setId(key)));
        ITEMS.add(item);
        return item;
    }

    private static final String[] WINDS = {"a sud", "a sud-ovest", "a ovest", "a nord-ovest", "a nord", "a nord-est", "a est", "a sud-est"};
    /** "340 m a nord-est" */
    static String away(BlockPos from, BlockPos to) {
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        int metres = (int) Math.round(Math.hypot(dx, dz));
        if (metres < 4) return "qui";
        String wind = WINDS[Math.floorMod((int) Math.round(Mth.atan2(-dx, dz) / (Math.PI / 4)), 8)];
        return (metres < 1000 ? metres + " m" : String.format(Locale.ITALY, "%.1f km", metres / 1000.)) + " " + wind;
    }
    /** the nearest street plate, or an empty text */
    static String street(BlockPos at) {
        String best = ""; double distance = 130 * 130;
        for (int x = at.getX() - 130 >> 4; x <= at.getX() + 130 >> 4; x++) for (int z = at.getZ() - 130 >> 4; z <= at.getZ() + 130 >> 4; z++)
            for (var i : RealMap.get().items(x, z)) {
                if (!i.kind().equals("targa_via") || i.text().isBlank()) continue;
                double d = Mth.square(i.x() - at.getX()) + Mth.square(i.z() - at.getZ());
                if (d < distance) { distance = d; best = i.text(); }
            }
        return best;
    }
    /** how a prop must turn for its +z side to look along (x, z) */
    static float facing(double x, double z) { return (float) Math.toDegrees(Math.atan2(x, -z)); }
    /** the first free height over the paving, or null when somebody has built there */
    static boolean free(ServerLevel city, BlockPos p) {
        var b = city.getBlockState(p);
        return b.isAir() || b.is(Blocks.BARRIER) || b.canBeReplaced() && b.getFluidState().isEmpty();
    }
    static BlockPos ground(int x, int z) { return new BlockPos(x, RealNaplesGenerator.SEA + RealMap.get().ground(x, z) + 1, z); }
    static void solid(ServerLevel city, BlockPos p) { if (city.getBlockState(p).isAir()) city.setBlock(p, Blocks.BARRIER.defaultBlockState(), 2 | 16); }
    static void write(net.minecraft.network.FriendlyByteBuf b, List<Integer> v) { b.writeVarIntArray(v.stream().mapToInt(i -> i).toArray()); }
    static List<Integer> read(net.minecraft.network.FriendlyByteBuf b) { return Arrays.stream(b.readVarIntArray(64)).boxed().toList(); }
    static Component line(String text) { return Component.literal(text); }
    /** a line under the name of an item */
    static Component lore(Component text) { return text.copy().withStyle(s -> s.withItalic(false).withColor(net.minecraft.ChatFormatting.GRAY)); }
    private DailyLife() {}
}
