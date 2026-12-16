package dev.napuli;

import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class WeaponGameTest {
    @GameTest
    public void firearmValidatesAmmoCooldownCoverAndDamage(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var world = h.getLevel();
            var player = players.getFirst();
            player.setGameMode(GameType.SURVIVAL);
            var origin = h.absolutePos(new BlockPos(0, 100, 0));
            for (int z = 0; z <= 9; z++) world.setBlockAndUpdate(origin.south(z).below(), Blocks.STONE.defaultBlockState());
            var stand = Vec3.atBottomCenterOf(origin);
            player.teleportTo(world, stand.x, stand.y, stand.z, Set.of(), 0, 0, true);
            var target = EntityTypes.ZOMBIE.create(world, EntitySpawnReason.EVENT);
            var targetPos = Vec3.atBottomCenterOf(origin.south(8));
            target.snapTo(targetPos.x, targetPos.y, targetPos.z, 0, 0);
            target.setNoAi(true);
            world.addFreshEntity(target);
            try {
                var weapon = (PistolaItem) Napuli.PISTOL;
                var gun = new ItemStack(weapon);
                var data = new CompoundTag();
                data.putString("test_provenance", "preserve");
                gun.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
                player.setItemInHand(InteractionHand.MAIN_HAND, gun);

                use(player, weapon, false);
                h.assertTrue(weapon.rounds(gun) == 0 && gun.getDamageValue() == 0
                        && target.getHealth() == target.getMaxHealth(), "An empty weapon cannot inflict damage or wear");
                resetCooldown(player, gun);

                player.getInventory().setItem(9, new ItemStack(Napuli.AMMO, 2));
                player.getInventory().setItem(10, new ItemStack(Napuli.AMMO, 9));
                PistolaItem.requestReload(player, InteractionHand.OFF_HAND);
                h.assertTrue(weapon.rounds(gun) == 0 && player.getInventory().countItem(Napuli.AMMO) == 11,
                        "A reload request for the empty hand cannot load the other hand");
                PistolaItem.requestReload(player, InteractionHand.MAIN_HAND);
                PistolaItem.requestReload(player, InteractionHand.MAIN_HAND);
                h.assertTrue(weapon.rounds(gun) == 8 && player.getInventory().countItem(Napuli.AMMO) == 3,
                        "A reload takes only the necessary ammunition from the inventory");
                var saved = gun.copy().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                h.assertTrue(weapon.rounds(gun.copy()) == 8 && saved.getStringOr("test_provenance", "").equals("preserve"),
                        "The loaded rounds stay with the stack and preserve existing item data");
                resetCooldown(player, gun);

                var wall = origin.south(4).above();
                world.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                use(player, weapon, false);
                use(player, weapon, false);
                h.assertTrue(weapon.rounds(gun) == 7 && target.getHealth() == target.getMaxHealth(),
                        "A wall blocks the shot and the cooldown rejects repeated use");
                world.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                resetCooldown(player, gun);

                var car = Napuli.CITY_VEHICLE.create(world, EntitySpawnReason.EVENT);
                var cover = Vec3.atBottomCenterOf(origin.south(4));
                car.snapTo(cover.x, cover.y, cover.z, 0, 0);
                world.addFreshEntity(car);
                try {
                    use(player, weapon, false);
                    h.assertTrue(weapon.rounds(gun) == 6 && car.getHealth() == car.getMaxHealth()
                            && target.getHealth() == target.getMaxHealth(), "Vehicles shield targets without taking weapon damage");
                } finally {
                    car.discard();
                }
                resetCooldown(player, gun);

                use(player, weapon, false);
                h.assertTrue(weapon.rounds(gun) == 5 && target.getHealth() < target.getMaxHealth(),
                        "A clear shot consumes one round and damages the aimed-at entity, health "
                                + target.getHealth() + ", rounds " + weapon.rounds(gun));
            } finally {
                target.discard();
            }
        });
        h.succeed();
    }

    private static void use(ServerPlayer player, PistolaItem gun, boolean reload) {
        player.setShiftKeyDown(reload);
        gun.use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    private static void resetCooldown(ServerPlayer player, ItemStack stack) {
        player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(stack));
    }
}
