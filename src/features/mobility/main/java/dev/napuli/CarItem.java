package dev.napuli;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;

import static dev.napuli.CityText.t;

/** Place a personal car and pack it back into an item with its current condition. */
final class CarItem extends Item {
    private static final String CONDITION = "napuli_car_condition", FUEL = "napuli_car_fuel";

    CarItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel city)) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || !canUse(player)) return InteractionResult.FAIL;

        var item = context.getItemInHand();
        var data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var at = context.getClickedPos().above();
        var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.SPAWN_ITEM_USE);
        if (car == null) return InteractionResult.FAIL;
        float condition = data.getFloatOr(CONDITION, 1);
        car.configurePersonal(player.getUUID());
        car.setHealth(car.getMaxHealth() * (Float.isFinite(condition) ? Math.clamp(condition, .05f, 1f) : 1f));
        car.mechanics().fuel(data.getFloatOr(FUEL, 1));
        float yaw = player.getYRot();
        car.snapTo(at.getX()+.5, at.getY(), at.getZ()+.5, yaw, 0);
        if (!RealSlope.here(city) && RealGround.street(city.getBlockState(context.getClickedPos()))) {
            double y = RoadContact.support(city,car.getBoundingBox());
            if (Math.abs(y-at.getY())<=1) car.snapTo(car.getX(), y, car.getZ(), yaw, 0);
        }
        car.setYBodyRot(yaw);
        car.setYHeadRot(yaw);
        if (!RealSlope.room(city,car) || !RoadContact.parkingSpace(car) || !city.getEntities(car, car.getBoundingBox(), RoadTraffic::obstacle).isEmpty()
                || !city.addFreshEntity(car)) {
            player.sendOverlayMessage(t("car.clear_space"));
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild || data.contains(CONDITION)) item.shrink(1);
        return InteractionResult.SUCCESS;
    }

    /** a car back from the pound, as it was */
    static ItemStack packed(float condition, float fuel) { var item = new ItemStack(Napuli.CAR_ITEM); var data = new CompoundTag(); data.putFloat(CONDITION, condition); data.putFloat(FUEL, fuel); item.set(DataComponents.CUSTOM_DATA, CustomData.of(data)); item.set(DataComponents.LORE, new ItemLore(List.of(t("car.controls"), t("car.condition", Math.round(condition * 100)), t("car.fuel", Math.round(fuel * 100))))); return item; }

    static boolean canUse(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !Carabinieri.isJailed(player) && !Carabinieri.restrained(player);
    }

    static boolean pack(ServerPlayer player, CityVehicle car) {
        if (car.hasAttached(Patente.SCHOOL) || !canUse(player) || car.level() != player.level() || !car.isAlive() || player.distanceToSqr(car)>16) return false;
        if (!car.isOwner(player)) {
            player.sendOverlayMessage(t("car.owner_only"));
            return false;
        }
        if (car.isVehicle() || car.isPassenger() || !car.mechanics().stationary()) {
            player.sendOverlayMessage(t("car.park_first"));
            return false;
        }

        var item = new ItemStack(Napuli.CAR_ITEM);
        var data = new CompoundTag();
        float condition = car.mechanics().condition();
        data.putFloat(CONDITION, condition);
        data.putFloat(FUEL, car.mechanics().fuel());
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        item.set(DataComponents.LORE, new ItemLore(List.of(t("car.controls"), t("car.condition", Math.round(condition * 100)), t("car.fuel", Math.round(car.mechanics().fuel() * 100)))));
        var inventory = PlayerInventoryPlan.copy(player);
        if (!PlayerInventoryPlan.add(inventory, item)) {
            player.sendOverlayMessage(t("scooter.full"));
            return false;
        }
        PlayerInventoryPlan.apply(player, inventory);
        MyVehicles.forget(player.level(), car.getUUID());
        car.discard();
        return true;
    }
}
