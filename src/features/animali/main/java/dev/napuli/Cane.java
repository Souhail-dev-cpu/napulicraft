package dev.napuli;

import java.util.EnumSet;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.*;

/** A dog of the street or of the house: he does not bite, he walks on the lead and brings the stick back. */
public final class Cane extends Wolf {
    public static final String[] KINDS = {"fulvo", "focato", "pezzato", "volpino", "bassotto", "lupo"};
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Cane.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> STICK = SynchedEntityData.defineId(Cane.class, EntityDataSerializers.ITEM_STACK);
    public Cane(EntityType<? extends Cane> type, Level level) { super(type, level); setPersistenceRequired(); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(KIND, 0); b.define(STICK, ItemStack.EMPTY); }
    public int kind() { return Math.floorMod(entityData.get(KIND), KINDS.length); }
    void kind(int k) { entityData.set(KIND, k); }
    public ItemStack stick() { return entityData.get(STICK); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this)); goalSelector.addGoal(2, new SitWhenOrderedToGoal(this)); goalSelector.addGoal(3, new Fetch()); goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.15, 8, 2.2f));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, .8)); goalSelector.addGoal(9, new BegGoal(this, 8)); goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 8)); goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() { super.aiStep(); if (level() instanceof ServerLevel city) Animali.live(this, city); }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) { return Animali.touch(this, player, hand); }
    @Override public boolean isFood(ItemStack s) { return s.is(Animali.KIBBLE) || super.isFood(s); }
    @Override public boolean canBeLeashed() { return isTame(); }
    @Override public boolean wantsToAttack(LivingEntity target, LivingEntity owner) { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount); }
    @Override public boolean shouldBeSaved() { return !Animali.stray(this) && super.shouldBeSaved(); }
    @Override protected void addAdditionalSaveData(ValueOutput out) { super.addAdditionalSaveData(out); out.putInt("kind", kind()); }
    @Override protected void readAdditionalSaveData(ValueInput in) { super.readAdditionalSaveData(in); kind(in.getIntOr("kind", 0)); }

    /** the stick thrown by the owner: run, take, bring back, wait for the next one */
    private final class Fetch extends Goal {
        private ItemEntity thrown; private int late;
        Fetch() { setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK)); }
        private ServerPlayer owner() { return getOwner() instanceof ServerPlayer p && p.level() == level() && distanceToSqr(p) < 40 * 40 ? p : null; }
        @Override public boolean canUse() {
            if (!isTame() || isOrderedToSit() || owner() == null) return false; if (!stick().isEmpty()) return true; if (tickCount % 5 != 0) return false; var who = owner();
            for (var i : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(18), i -> i.isAlive() && i.onGround() && i.getItem().is(Items.STICK) && i.getOwner() == who && i.distanceToSqr(who) > 9)) { thrown = i; return true; } return false;
        }
        @Override public boolean canContinueToUse() { return owner() != null && !isOrderedToSit() && late < 400 && (!stick().isEmpty() || thrown != null && thrown.isAlive()); }
        @Override public void start() { late = 0; if (stick().isEmpty()) playSound(SoundEvents.WOLF_STEP, 1, 1); }
        @Override public void stop() { thrown = null; if (!stick().isEmpty() && late >= 400) drop(); getNavigation().stop(); }
        private void drop() { if (level() instanceof ServerLevel l) spawnAtLocation(l, stick()); entityData.set(STICK, ItemStack.EMPTY); }
        @Override public void tick() {
            late++; var p = owner(); if (p == null) return;
            if (stick().isEmpty()) { getLookControl().setLookAt(thrown); if (late % 5 == 1) getNavigation().moveTo(thrown, 1.6); if (distanceToSqr(thrown) < 2.4) { entityData.set(STICK, thrown.getItem().copyWithCount(1)); thrown.discard(); thrown = null; late = 0; } return; }
            getLookControl().setLookAt(p); if (late % 5 == 1) getNavigation().moveTo(p, 1.45); if (distanceToSqr(p) < 5) { NapoliKitchen.give(p, stick().copy()); entityData.set(STICK, ItemStack.EMPTY); level().broadcastEntityEvent(Cane.this, (byte) 7); Animali.played(p, Cane.this); }
        }
    }
}
