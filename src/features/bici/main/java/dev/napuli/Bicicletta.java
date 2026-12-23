package dev.napuli;

import java.util.UUID;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A bicycle or an electric scooter of the city service: pedals push the first, a battery the second, and hills are hills. */
public final class Bicicletta extends Mob implements Mezzo {
    static final String[] LOOKS = {"bici_noleggio", "bici_azzurra", "monopattino", "monopattino_giallo"};
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Bicicletta.class, EntityDataSerializers.INT), CHARGE = SynchedEntityData.defineId(Bicicletta.class, EntityDataSerializers.INT);
    UUID renter; String rack = ""; int still; private float turn, turnWas, bars, barsWas, lean, leanWas, yawWas; private double wasX, wasZ, run; private boolean moved;
    public Bicicletta(EntityType<? extends Bicicletta> type, Level level) { super(type, level); setPersistenceRequired(); }
    static AttributeSupplier.Builder attributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, .26).add(Attributes.STEP_HEIGHT, 1.0); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(KIND, 0); b.define(CHARGE, 100); }
    void kind(int k) { entityData.set(KIND, k & 3); }
    public int kind() { return entityData.get(KIND); }
    public boolean stands() { return kind() > 1; }
    public int charge() { return entityData.get(CHARGE); }
    void charge(int c) { entityData.set(CHARGE, Math.clamp(c, 0, 100)); }
    @Override public String mesh() { return stands() ? "monopattino" : "bici_noleggio"; }
    @Override public String look() { return LOOKS[kind()]; }
    @Override public float turned(float part) { return Mth.lerp(part, turnWas, turn); }
    @Override public float steering(float part) { return Mth.lerp(part, barsWas, bars); }
    @Override public float[] lies(float part) { var l = RealSlope.lean(level(), getPosition(part), getYRot(part), .05, .56); boolean parked = !isVehicle(); return new float[] {l == RealSlope.Lean.LEVEL ? 0 : l.pitch() * Mth.DEG_TO_RAD, parked ? .12f : Mth.lerp(part, leanWas, lean), l == RealSlope.Lean.LEVEL ? 0 : l.lift()}; }
    @Override public net.minecraft.core.BlockPos blockPosition() { return RealSlope.feet(this, super.blockPosition()); }

    @Override public void tick() {
        super.tick(); turnWas = turn; barsWas = bars; leanWas = lean; var f = Vec3.directionFromRotation(0, getYRot()); double dx = getX() - wasX, dz = getZ() - wasZ, along = moved ? dx * f.x + dz * f.z : 0; wasX = getX(); wasZ = getZ(); moved = true; if (Math.abs(along) > 4) along = 0;
        turn += (float) (along / (stands() ? .11 : .335)); float bend = Mth.wrapDegrees(getYRot() - yawWas); yawWas = getYRot(); bars += (Math.clamp(-bend * .055f, -.6f, .6f) - bars) * .35f; lean += (Math.clamp(bend * .035f * (float) Math.min(1, Math.abs(along) * 5), -.32f, .32f) - lean) * .3f;
        if (!(level() instanceof ServerLevel city)) return; run += Math.abs(along);
        if (getControllingPassenger() instanceof ServerPlayer p) {
            still = 0; if (along > .04 && !stands() && tickCount % 10 == 0) Physique.extra(p, hill() > 3 ? 2.7f : 1.9f); if (stands() && run > 42) { run = 0; charge(charge() - 1); if (charge() == 15) NapoliNotice.show(p, DailyLife.line("Batteria al 15%: parcheggialo e prendine un altro.")); }
            if (along > .1 && !stands() && tickCount % 22 == 0) city.playSound(null, this, SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.chain.step")), SoundSource.NEUTRAL, .12f, 1.8f);
        } else still++;
        if (tickCount % 20 == 0) Biciclette.watch(this, city);
    }
    /** degrees of climb under the wheels, positive uphill */
    float hill() { var l = RealSlope.lean(level(), position(), getYRot(), .05, .56); return l == RealSlope.Lean.LEVEL ? 0 : l.pitch(); }
    @Override public LivingEntity getControllingPassenger() { return getFirstPassenger() instanceof Player p ? p : null; }
    @Override protected void tickRidden(Player p, Vec3 input) { super.tickRidden(p, input); double v = getDeltaMovement().horizontalDistance(); float to = Mth.rotLerp((float) Math.clamp(.10 + v * 1.1, .1, .34), getYRot(), p.getYRot()); setRot(to, 0); yRotO = yBodyRot = yHeadRot = getYRot(); }
    @Override protected Vec3 getRiddenInput(Player p, Vec3 self) { float forward = p.zza; if (stands() && charge() <= 0) forward = Math.clamp(forward, -.2f, .25f); return new Vec3(0, 0, forward < 0 ? forward * .3f : forward); }
    @Override protected float getRiddenSpeed(Player p) { float hill = Math.clamp(hill(), -8, 14), slow = stands() ? 1 - Math.max(0, hill) * .018f : 1 - hill * (hill > 0 ? .042f : .02f); return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * slow * (stands() ? .92f : p.isSprinting() ? 1.14f : 1); }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider, EntityDimensions size, float scale) { var at = stands() ? new Vec3(0, .82, .12) : new Vec3(0, 1.06, -.26); var l = lies(1); return at.xRot(-l[0]).yRot(-getYRot() * Mth.DEG_TO_RAD).add(0, l[2], 0); }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) { if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS; return player instanceof ServerPlayer p ? Biciclette.touch(p, this) : InteractionResult.SUCCESS; }
    @Override protected boolean canAddPassenger(Entity e) { return e instanceof Player && getPassengers().isEmpty(); }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity e) { var at = VehicleAccess.dismount(this, e); return at != null ? at : super.getDismountLocationForPassenger(e); }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount); }
    @Override public boolean causeFallDamage(double distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
}
