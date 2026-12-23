package dev.napuli;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A cat of the alley. The saddle of a parked scooter is warm, and it is his. */
public final class Gatto extends Cat {
    private Motorino perch; private int rests;
    public Gatto(EntityType<? extends Gatto> type, Level level) { super(type, level); setPersistenceRequired(); }
    void kind(int k) { var all = level().registryAccess().lookupOrThrow(Registries.CAT_VARIANT).listElements().toList(); setComponent(DataComponents.CAT_VARIANT, all.get(Math.floorMod(k, all.size()))); }
    boolean perched() { return perch != null; }
    @Override public void aiStep() {
        super.aiStep(); if (!(level() instanceof ServerLevel city)) return; Animali.live(this, city); if (!Animali.stray(this)) return;
        if (perch == null) {
            if (rests > 0) { rests--; return; } if (tickCount % 40 != 9 || random.nextInt(3) != 0) return;
            for (var m : city.getEntitiesOfClass(Motorino.class, getBoundingBox().inflate(9, 2, 9), m -> parked(m) && city.getEntitiesOfClass(Gatto.class, m.getBoundingBox().inflate(1), g -> g.perch == m).isEmpty())) { getNavigation().moveTo(m, 1); if (distanceToSqr(m) < 3.6) perch(m); return; }
            return;
        }
        if (!parked(perch) || rests-- <= 0 || city.getNearestPlayer(this, 1.7) instanceof ServerPlayer p && !p.isShiftKeyDown() && !p.isSpectator()) { down(); return; }
        getNavigation().stop(); setDeltaMovement(Vec3.ZERO); var f = Vec3.directionFromRotation(0, perch.getYRot()); setPos(perch.getX() - f.x * .22, perch.getY() + .93, perch.getZ() - f.z * .22); setYRot(perch.getYRot() + 70); setYBodyRot(getYRot()); setInSittingPose(true);
    }
    void perch(Motorino m) { perch = m; rests = 1200 + random.nextInt(2400); setNoGravity(true); }
    private void down() { var f = Vec3.directionFromRotation(0, getYRot() + 90); perch = null; rests = 400; setNoGravity(false); setInSittingPose(false); setDeltaMovement(f.x * .25, .2, f.z * .25); }
    private static boolean parked(Motorino m) { return m.isAlive() && !m.isVehicle() && !m.isPassenger() && m.getDeltaMovement().horizontalDistanceSqr() < .0004; }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) { return Animali.touch(this, player, hand); }
    @Override public boolean isFood(ItemStack s) { return s.is(Animali.KIBBLE) || super.isFood(s); }
    @Override public boolean canBeLeashed() { return isTame(); }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount); }
    @Override public boolean shouldBeSaved() { return !Animali.stray(this) && super.shouldBeSaved(); }
}
