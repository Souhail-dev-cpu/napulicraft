package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

/** Tanks of the players' own vehicles. Nobody is ever stranded: with a dry tank you crawl to the next pump. */
public final class Fuel {
    static final float BIKE_TANK = 6, CAR_TANK = 20, RESERVE = .15f, DRY_SPEED = .22f, CAN = 5;
    static final double BIKE_RANGE = 9000, CAR_RANGE = 15000;
    static Item CAN_ITEM;
    private static final AttachmentType<Map<String, Float>> PARKED = AttachmentRegistry.<Map<String, Float>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.FLOAT)).buildAndRegister(Napuli.id("scooter_fuel"));

    public static float tank(Mob v) { return v instanceof Motorino ? BIKE_TANK : CAR_TANK; }
    static double range(Mob v) { return v instanceof Motorino ? BIKE_RANGE : CAR_RANGE; }
    /** taxis, police cars, stolen cars and the scooters of the parade look after themselves */
    static boolean uses(Mob v) { return CityLifeConfig.settings.fuelEnabled && own(v); }
    static boolean own(Mob v) {
        return (v instanceof CityVehicle c ? c.personalCar() : v instanceof Motorino m && !m.inParade() && !m.deliveryScooter()
                && !VehicleTheft.taken(m) && !CityMobility.managed(m) && !PoliceVehicles.managed(m));
    }
    /** what the tank holds after that many metres */
    static float after(Mob v, float fuel, double metres) { return (float) Math.clamp(fuel - metres / range(v), 0, 1); }

    static void drive(ServerPlayer driver, Mob v, float before, float now) {
        if (before > RESERVE && now <= RESERVE) {
            driver.level().playSound(null, v.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.NEUTRAL, .5f, .7f);
            var pump = PetrolStations.nearest(v.blockPosition());
            NapoliNotice.show(driver, DailyLife.line("Sei in riserva." + (pump == null ? "" : " Benzinaio più vicino: " + DailyLife.away(v.blockPosition(), pump.stand()) + ".")));
        } else if (before > 0 && now <= 0)
            NapoliNotice.show(driver, DailyLife.line("A secco! Si va avanti a singhiozzo: cerca un benzinaio col telefono (Servizi › Città) o usa una tanica."));
    }
    static void keep(ServerLevel level, UUID bike, float fuel) {
        var world = level.getServer().overworld();
        var all = new HashMap<>(world.getAttachedOrElse(PARKED, Map.of()));
        all.put(bike.toString(), fuel);
        world.setAttached(PARKED, Map.copyOf(all));
    }
    /** the tank of a scooter taken out of the pocket again */
    static float take(ServerLevel level, UUID bike) {
        var world = level.getServer().overworld();
        var all = new HashMap<>(world.getAttachedOrElse(PARKED, Map.of()));
        var fuel = all.remove(bike.toString());
        if (fuel == null) return -1;
        world.setAttached(PARKED, Map.copyOf(all));
        return fuel;
    }
    /** a jerrycan emptied into the tank */
    static boolean pour(Player p, Mob v, ItemStack held) {
        if (!held.is(CAN_ITEM) || !uses(v)) return false;
        if (!(p instanceof ServerPlayer player)) return true;
        var m = VehicleMechanics.of(v);
        if (!m.stationary()) return true;
        if (m.fuel() > .98f) { NapoliNotice.show(player, DailyLife.line("Il serbatoio è già pieno.")); return true; }
        m.fuel(m.fuel() + CAN / tank(v));
        if (!p.getAbilities().instabuild) held.shrink(1);
        v.level().playSound(null, v.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, .8f, .8f);
        NapoliNotice.show(player, DailyLife.line("Serbatoio al " + Math.round(m.fuel() * 100) + "%."));
        return true;
    }
    static void register() {
        CAN_ITEM = DailyLife.item("tanica", Item::new, new Item.Properties().stacksTo(4).component(DataComponents.LORE, new ItemLore(List.of(DailyLife.lore(net.minecraft.network.chat.Component.translatable("napuli.tanica.hint"))))));
    }
    private Fuel() {}
}
