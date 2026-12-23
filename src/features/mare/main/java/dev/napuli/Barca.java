package dev.napuli;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** A pedal boat or a small wooden boat with its engine, hired on the beach and brought back in time. */
public final class Barca extends Boat implements Mezzo {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Barca.class, EntityDataSerializers.INT);
    static final String[] LOOKS = {"pedalo_rosso", "pedalo_blu", "gozzo_azzurro", "gozzo_verde"};
    UUID renter; long until; private boolean told; private float turn, turnWas; private Vec3 last;
    public Barca(EntityType<? extends Barca> type, Level level) { super(type, level, () -> Items.AIR); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(KIND, 0); }
    void kind(int k) { entityData.set(KIND, Math.floorMod(k, LOOKS.length)); }
    public boolean pedals() { return entityData.get(KIND) < 2; }
    @Override public String mesh() { return pedals() ? "pedalo" : "gozzo_noleggio"; }
    @Override public String look() { return LOOKS[entityData.get(KIND)]; }
    @Override public float turned(float part) { return Mth.lerp(part, turnWas, turn); }
    @Override public float[] lies(float part) { float t = (tickCount + part) * .05f + getId(); double v = getDeltaMovement().horizontalDistance(); return new float[] {(float) (Mth.sin(t) * .025 + Math.min(.09, v * .28)), Mth.sin(t * .77f) * .035f, .30f + Mth.sin(t * .9f) * .03f}; }
    @Override protected int getMaxPassengers() { return pedals() ? 2 : 4; }
    private static final double[][] BENCH = {{0, 1.42}, {.38, .28}, {-.38, .28}, {0, -.82}}; // from the bow side: x, z in the model
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider, EntityDimensions size, float scale) {
        int i = Math.max(0, getPassengers().indexOf(rider)); double x = pedals() ? i == 0 ? .4 : -.4 : BENCH[i & 3][0], z = pedals() ? -.18 : -BENCH[i & 3][1], y = pedals() ? .62 : .5; double a = -getYRot() * Mth.DEG_TO_RAD; return new Vec3(x, y, z).yRot((float) a);
    }
    @Override public void tick() {
        super.tick(); turnWas = turn; var now = position(); if (last != null) { var d = now.subtract(last); var f = Vec3.directionFromRotation(0, getYRot()); turn += (float) (d.dot(f) * 2.6); } last = now;
        boolean goes = getPaddleState(0) && getPaddleState(1);
        // the small engine pushes harder than two oars, two pairs of legs a little less
        if (goes && isLocalInstanceAuthoritative() && isInWater()) { var f = Vec3.directionFromRotation(0, getYRot()); setDeltaMovement(getDeltaMovement().add(f.scale(pedals() ? -.012 : .022))); }
        if (!(level() instanceof ServerLevel city)) { if (goes && !pedals() && tickCount % 3 == 0) { var f = Vec3.directionFromRotation(0, getYRot()).scale(-2.7); level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH, getX() + f.x, getY() + .4, getZ() + f.z, 0, .1, 0); } return; }
        if (goes && pedals() && tickCount % 20 == 0) for (var p : getPassengers()) if (p instanceof ServerPlayer s) Physique.extra(s, 1.7f);
        if (goes && !pedals() && tickCount % 5 == 0) city.playSound(null, this, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), SoundSource.NEUTRAL, .18f, .52f + (float) getDeltaMovement().horizontalDistance() * .5f);
        if (renter == null || tickCount % 20 != 0) return; long left = until - city.getGameTime(); var who = city.getServer().getPlayerList().getPlayer(renter);
        if (left < 1200 && !told) { told = true; if (who != null) NapoliNotice.show(who, DailyLife.line("Il noleggio scade tra un minuto: torna verso la spiaggia.")); }
        if (left <= 0) Mare.returned(city, this, who, false);
    }
    @Override public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) { if (level().isClientSide()) return InteractionResult.SUCCESS; if (player.isSecondaryUseActive() && player.getUUID().equals(renter) && !isVehicle()) { Mare.returned((ServerLevel) level(), this, (ServerPlayer) player, true); return InteractionResult.SUCCESS; } return getPassengers().size() < getMaxPassengers() && player.startRiding(this) ? InteractionResult.SUCCESS : InteractionResult.PASS; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override protected void addAdditionalSaveData(ValueOutput out) { super.addAdditionalSaveData(out); out.putInt("kind", entityData.get(KIND)); out.putLong("until", until); out.storeNullable("renter", UUIDUtil.CODEC, renter); }
    @Override protected void readAdditionalSaveData(ValueInput in) { super.readAdditionalSaveData(in); kind(in.getIntOr("kind", 0)); until = in.getLongOr("until", 0); renter = in.read("renter", UUIDUtil.CODEC).orElse(null); }
}
