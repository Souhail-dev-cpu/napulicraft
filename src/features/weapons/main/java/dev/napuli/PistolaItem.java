package dev.napuli;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Server-side ammunition, aim and damage for the fictional city weapons. */
public final class PistolaItem extends Item {
    public enum Profile {
        PISTOL("pistol", 8, 11, 23, 24, 6, 7),
        REVOLVER("revolver", 6, 18, 30, 30, 9, 10),
        CARBINE("carbine", 12, 9, 34, 42, 7, 8);

        final int capacity, shotDelay, reloadDelay, range, recoilTicks;
        final float damage;
        final SoundEvent shotSound, reloadSound;

        Profile(String sound, int capacity, int shotDelay, int reloadDelay, int range, float damage, int recoilTicks) {
            this.capacity = capacity;
            this.shotDelay = shotDelay;
            this.reloadDelay = reloadDelay;
            this.range = range;
            this.damage = damage;
            this.recoilTicks = recoilTicks;
            shotSound = Napuli.sound("weapon/" + sound + "_shot");
            reloadSound = Napuli.sound("weapon/" + sound + "_reload");
        }
    }

    private static final String AMMO_KEY = "napuli_loaded_rounds";
    private final Profile profile;

    PistolaItem(Properties properties, Profile profile) {
        super(properties);
        this.profile = profile;
    }

    public Profile profile() {
        return profile;
    }

    static void registerInteractions() {
        WeaponAction.register();
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> useHeld(world, player, hand));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> useHeld(world, player, hand));
    }

    static void requestReload(ServerPlayer shooter, InteractionHand hand) {
        var stack = shooter.getItemInHand(hand);
        if (stack.getItem() instanceof PistolaItem firearm && canUse(shooter, stack)) {
            firearm.reload(shooter.level(), shooter, hand, stack, firearm.rounds(stack));
        }
    }

    private static boolean canUse(ServerPlayer shooter, ItemStack stack) {
        return shooter.isAlive() && !shooter.isSpectator() && !shooter.getCooldowns().isOnCooldown(stack)
                && !Carabinieri.isJailed(shooter) && !Carabinieri.restrained(shooter);
    }

    private static InteractionResult useHeld(Level world, Player player, InteractionHand hand) {
        return player.getItemInHand(hand).getItem() instanceof PistolaItem firearm
                ? firearm.use(world, player, hand) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isSpectator()) return InteractionResult.PASS;
        var stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
        if (level instanceof ServerLevel world && player instanceof ServerPlayer shooter) {
            if (!canUse(shooter, stack)) return InteractionResult.FAIL;
            int loaded = rounds(stack);
            if (shooter.isSecondaryUseActive()) {
                reload(world, shooter, hand, stack, loaded);
            } else if (loaded == 0) {
                shooter.sendOverlayMessage(Component.translatable("napuli.weapon.empty", Component.keybind("key.napuli.weapon.reload")));
                CityEffects.sound(world, null, shooter.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, .45f, .8f);
                shooter.getCooldowns().addCooldown(stack, 6);
            } else {
                storeRounds(stack, loaded - 1);
                shooter.getCooldowns().addCooldown(stack, profile.shotDelay);
                shoot(world, shooter);
                WeaponAction.send(shooter, hand, false, profile.recoilTicks, profile);
                showRounds(shooter, loaded - 1);
                stack.hurtAndBreak(1, shooter, hand);
            }
        }
        return InteractionResult.SUCCESS;
    }

    int rounds(ItemStack stack) {
        return Math.clamp(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getIntOr(AMMO_KEY, 0), 0, profile.capacity);
    }

    private static void storeRounds(ItemStack stack, int loaded) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.putInt(AMMO_KEY, loaded);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    private void reload(ServerLevel world, ServerPlayer shooter, InteractionHand hand, ItemStack stack, int loaded) {
        if (loaded == profile.capacity) {
            showRounds(shooter, loaded);
            return;
        }
        int needed = profile.capacity - loaded;
        int moved = 0;
        var inventory = shooter.getInventory();
        if (shooter.getAbilities().instabuild) {
            moved = needed;
        } else {
            for (int slot = 0; slot < inventory.getContainerSize() && moved < needed; slot++) {
                var rounds = inventory.getItem(slot);
                if (!rounds.is(Napuli.AMMO)) continue;
                int count = Math.min(needed - moved, rounds.getCount());
                rounds.shrink(count);
                moved += count;
            }
        }
        if (moved == 0) {
            shooter.sendOverlayMessage(Component.translatable("napuli.weapon.no_reserve"));
            return;
        }
        storeRounds(stack, loaded + moved);
        inventory.setChanged();
        shooter.getCooldowns().addCooldown(stack, profile.reloadDelay);
        CityEffects.sound(world, null, shooter.blockPosition(), profile.reloadSound, SoundSource.PLAYERS, .75f, 1);
        WeaponAction.send(shooter, hand, true, profile.reloadDelay, profile);
        showRounds(shooter, loaded + moved);
    }

    private void shoot(ServerLevel world, ServerPlayer shooter) {
        Vec3 start = shooter.getEyePosition();
        Vec3 direction = shooter.getLookAngle();
        Vec3 aim = start.add(direction.scale(profile.range));
        Vec3 end = world.clip(new ClipContext(start, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter)).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(shooter, start, end,
                shooter.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
                entity -> entity.isAlive() && !entity.isSpectator()
                        && (RoadTraffic.vehicle(entity) || entity instanceof LivingEntity && entity.isPickable())
                        && (entity.getBoundingBox().contains(start) || entity.getBoundingBox().clip(start, end).isPresent()),
                start.distanceToSqr(end));
        Vec3 impact = hit == null ? end : hit.getLocation();
        if (hit != null && hit.getEntity() instanceof LivingEntity target && !RoadTraffic.vehicle(target)
                && (!(target instanceof Player other) || shooter.canHarmPlayer(other))
                && target.hurtServer(world, world.damageSources().playerAttack(shooter), profile.damage)) {
            CityEffects.particles(world, ParticleTypes.CRIT, impact.x, impact.y, impact.z, 5, .12, .12, .12, .05);
        }
        CityEffects.sound(world, null, shooter.blockPosition(), profile.shotSound, SoundSource.PLAYERS, 1.15f, 1);
        Vec3 tip = start.lerp(impact, Math.min(1, .7 / Math.max(.001, start.distanceTo(impact))));
        CityEffects.particles(world, ParticleTypes.FLAME, tip.x, tip.y, tip.z, 1, 0, 0, 0, 0);
        for (int i = 1; i <= 4; i++) {
            Vec3 dust = tip.lerp(impact, i / 5.0);
            CityEffects.particles(world, ParticleTypes.SMOKE, dust.x, dust.y, dust.z, 1, 0, 0, 0, 0);
        }
        Carabinieri.crime(shooter, Carabinieri.Crime.SHOOTING);
    }

    private void showRounds(ServerPlayer player, int loaded) {
        player.sendOverlayMessage(Component.translatable("napuli.weapon.rounds", loaded, profile.capacity));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("napuli.weapon.rounds", rounds(stack), profile.capacity));
        lines.accept(Component.translatable("napuli.weapon.controls", Component.keybind("key.napuli.weapon.aim"),
                Component.keybind("key.napuli.weapon.reload")));
    }
}
