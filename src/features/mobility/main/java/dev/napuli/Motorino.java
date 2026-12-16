package dev.napuli;

import java.util.BitSet;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 'O Motorino. Steer with the mouse, W to go. Up to THREE people on it, like in real life.
 * Boarding order determines the driver, middle seat and rear seat on both sides.
 * Sneak + right click to pick it up when empty. Riding it turns the radio on.
 */
public class Motorino extends Mob {
    private final Boarding boarding = new Boarding();
    boolean boarding() { return boarding.entering(this); }
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> MECHANICAL=net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class,net.minecraft.network.syncher.EntityDataSerializers.INT);
    private final VehicleMechanics mechanics=new VehicleMechanics(this);
    public VehicleMechanics mechanics(){return mechanics;}
    int mechanicalFlags(){return entityData.get(MECHANICAL);}
    void setMechanicalFlags(int flags){entityData.set(MECHANICAL,flags);}
    @Override public void tick(){
        super.tick();
        mechanics.tick();
        if (deliveryScooter() && level() instanceof ServerLevel city) PizzaDelivery.tick(this, city);
    }
    @Override public void move(net.minecraft.world.entity.MoverType type,Vec3 requested){var before=position();super.move(type,mechanics==null?requested:mechanics.limitMotion(requested));if(mechanics!=null)mechanics.moved(requested,position().subtract(before));}
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> CITIZEN=net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> POLICE=net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> STOLEN=net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> DELIVERY =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private int deliveryBoxChangedAt = -5;
    public boolean deliveryScooter() { return entityData.get(DELIVERY) != 0; }
    public boolean deliveryBoxOpen() { return entityData.get(DELIVERY) == 2; }
    @Override public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == DELIVERY && level().isClientSide()) deliveryBoxChangedAt = deliveryBoxOpen() || tickCount > 0 ? tickCount : -5;
    }

    public float deliveryLid(float partialTick) {
        float progress = Math.clamp((tickCount - deliveryBoxChangedAt + partialTick) / 5, 0, 1);
        progress = progress * progress * (3 - 2 * progress);
        return deliveryBoxOpen() ? progress : 1 - progress;
    }

    void deliveryBoxOpen(boolean open) { entityData.set(DELIVERY, open ? 2 : 1); }
    void configureDelivery() { deliveryBoxOpen(false); setNoAi(true); }
    public boolean stolenVehicle(){return entityData.get(STOLEN);}
    void setStolenVehicle(boolean value){entityData.set(STOLEN,value);}
    public boolean policeVehicle(){return entityData.get(POLICE);}
    void configurePolice(){entityData.set(POLICE,true);setNoAi(true);getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.2);}
    boolean residentOwned(){return entityData.get(CITIZEN);}
    void configureResident(){entityData.set(CITIZEN,true);setNoAi(true);}
    @Override public boolean shouldBeSaved(){return !deliveryScooter()&&(VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&super.shouldBeSaved();}
    @Override public boolean saveAsPassenger(net.minecraft.world.level.storage.ValueOutput out){return !deliveryScooter()&&(VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&super.saveAsPassenger(out);}
	public static final int MAX_PASSENGERS = 3;
	private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> STATION =
			net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
	private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> PARADE =
			net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class, net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
	private static final net.minecraft.network.syncher.EntityDataAccessor<Long> TALK_CUE =
			net.minecraft.network.syncher.SynchedEntityData.defineId(Motorino.class, net.minecraft.network.syncher.EntityDataSerializers.LONG);
	private final BitSet remainingCalls = new BitSet();
	private int previousTalkCall = -1;
	private int paradeTicks;
	private net.minecraft.core.BlockPos paradeGoal;
	private int lastStation = 0;

	public void startParade() {
		paradeTicks = 200;
		entityData.set(PARADE, true);
		setNoAi(true);
		setStation(Radio.PARADE);
	}

	public boolean inParade() { return entityData.get(PARADE); }
	public int station() { return this.entityData.get(STATION); }
	public long talkCue() { return entityData.get(TALK_CUE); }
	int savedStation() { return lastStation; }
	public void setStation(int s) {
		int previous = station();
		if (s >= 0 && s != Radio.PARADE) lastStation = s;
		this.entityData.set(STATION, s);
		if (!level().isClientSide() && s != previous) {
			if (s == Radio.TALK) nextTalkCall();
			else entityData.set(TALK_CUE, (long) RadioTalk.NO_CALL);
		}
	}
	public boolean radioOn() { return station() != Radio.OFF; }

	void nextTalkCall() {
		boolean newRound = remainingCalls.isEmpty();
		if (newRound) remainingCalls.set(0, RadioTalk.CALLS.size());
		boolean excludePrevious = newRound && previousTalkCall >= 0;
		if (excludePrevious) remainingCalls.clear(previousTalkCall);
		int skip = getRandom().nextInt(remainingCalls.cardinality());
		int choice = remainingCalls.nextSetBit(0);
		for (int i = 0; i < skip; i++) choice = remainingCalls.nextSetBit(choice + 1);
		if (excludePrevious) remainingCalls.set(previousTalkCall);
		remainingCalls.clear(choice);
		previousTalkCall = choice;
		entityData.set(TALK_CUE, RadioTalk.cue(level().getGameTime(), choice));
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(DELIVERY, 0);
		b.define(STATION, Radio.OFF);
		b.define(TALK_CUE, (long) RadioTalk.NO_CALL);
		b.define(PARADE, false);
		b.define(CITIZEN,false);
        b.define(POLICE,false);
        b.define(STOLEN,false);
        b.define(MECHANICAL,0);
	}

	/** every rider wears something on the head */
	boolean ridersHelmeted() {
		for (Entity e : getPassengers())
			if (e instanceof LivingEntity l && l.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) return false;
		return true;
	}

	@Override
	protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {
		super.addAdditionalSaveData(out);
        mechanics.save(out);
        out.putBoolean("npc_vehicle_stolen",stolenVehicle());out.putBoolean("npc_vehicle_police",policeVehicle());
		out.putInt("napuli_parade_ticks", paradeTicks);
		out.putInt("napuli_station", station());
		out.putInt("napuli_last_station", lastStation);
	}

	@Override
	protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
		super.readAdditionalSaveData(in);
        mechanics.load(in);
        entityData.set(STOLEN,in.getBooleanOr("npc_vehicle_stolen",false));entityData.set(POLICE,in.getBooleanOr("npc_vehicle_police",false));
		paradeTicks = in.getIntOr("napuli_parade_ticks", 0);
		entityData.set(PARADE, paradeTicks > 0);
		lastStation = in.getIntOr("napuli_last_station", 0);
		this.entityData.set(STATION, in.getIntOr("napuli_station", Radio.OFF));
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (deliveryScooter()) return;
		if (!level().isClientSide() && station() == Radio.TALK) {
			long cue = talkCue();
			int call = RadioTalk.index(cue);
			if (call < 0 || level().getGameTime() - RadioTalk.started(cue) >= RadioTalk.CALLS.get(call).length())
				nextTalkCall();
		}
        if(level() instanceof ServerLevel city&&VehicleTheft.tick(this,city))return;
        if(level() instanceof ServerLevel city&&PoliceVehicles.drive(this,city))return;
		if(level() instanceof ServerLevel city&&CityMobility.drive(this,city))return;
		if (!level().isClientSide() && !inParade() && tickCount % 20 == 0 && !ScooterGarage.observe(this, getFirstPassenger() instanceof ServerPlayer p ? p : null)) return;
		if (level().isClientSide() || paradeTicks <= 0) return;
		ServerLevel sl = (ServerLevel) level();
		if (ParadeCustody.stopped(sl, this)) {
			setDeltaMovement(Vec3.ZERO);
			return;
		}
		// three on a scooter and no helmet, right in front of a carabiniere: they get stopped
		if (tickCount % 10 == 0 && !ridersHelmeted()) {
			for (NapoliResident cc : Carabinieri.carabinieri(sl, blockPosition(), 22)) {
				if (cc.isPassenger() || cc.isSleeping() || Carabinieri.npcJailed(cc) || !cc.hasLineOfSight(this)
						|| !ParadeCustody.request(sl, this)) continue;
				Carabinieri.stopParade(sl, this, cc);
				return;
			}
		}
		if (--paradeTicks == 0) {
			// the boys are gone: the scooter takes its song with it (the sound is bound to the scooter on the clients)
			NapoliScenes.removeRiders(this);
			discard();
			return;
		}
		if (getFirstPassenger() instanceof NapoliResident driver && driver.isAlive()) {
			Vec3 direction = Vec3.directionFromRotation(0, getYRot());
			if (paradeGoal == null && paradeTicks>80) {
				var goal = net.minecraft.core.BlockPos.containing(position().add(direction.scale(paradeTicks*.19)));
				if (EmergencyTraffic.giveWay(sl,this,.19)) {
					paradeGoal=goal;
					return;
				}
			}
			if (paradeGoal == null && RoadDriving.closedAhead(sl,this,direction.scale(Math.min(5,paradeTicks*.19))))
				paradeGoal = net.minecraft.core.BlockPos.containing(position().add(direction.scale(paradeTicks*.19)));
			if (paradeGoal != null) RoadDriving.advance(this,sl,paradeGoal,.19,.4);
			else move(net.minecraft.world.entity.MoverType.SELF, direction.scale(0.19));
		} else setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
	}

	public Motorino(EntityType<? extends Motorino> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20)
				.add(Attributes.MOVEMENT_SPEED, 0.41)
				.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (deliveryScooter()) return InteractionResult.FAIL;
        if(RoadsideMechanic.onFlatbed(this))return InteractionResult.FAIL;
        var repaired=VehicleMechanics.repair(player,this,hand);if(repaired!=InteractionResult.PASS)return repaired;
        if(VehicleTheft.eligible(this))return VehicleTheft.interact(player,this,hand);
		if(CityMobility.managed(this)||PoliceVehicles.managed(this))return InteractionResult.PASS;
		if (inParade()) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p && !ScooterGarage.observe(this,p)) return InteractionResult.FAIL;
		if (player.isSecondaryUseActive()) {
			if (isVehicle()) {
				if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("napuli.motorino.occupied"));
				return InteractionResult.FAIL;
			}
			if (!this.level().isClientSide()) {
				if (!(player instanceof ServerPlayer p) || !ScooterGarage.pickup(p,this)) return InteractionResult.FAIL;
			}
			return InteractionResult.SUCCESS;
		}
		if (this.getPassengers().size() >= MAX_PASSENGERS) {
			if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("napuli.motorino.full"));
			return InteractionResult.FAIL;
		}
		if (!this.level().isClientSide()) {
			if (!player.startRiding(this)) return InteractionResult.FAIL;
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1f, 1.6f);
			if (this.getPassengers().size() == 3)
				for (Entity e : this.getPassengers())
					if (e instanceof ServerPlayer sp) NapoliNotice.show(sp, Component.translatable("napuli.motorino.tre"));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
        if (deliveryScooter()) return PizzaDelivery.mayRide(this, passenger);
        if(RoadsideMechanic.onFlatbed(this))return false;
        if(!level().isClientSide()&&CityPassengers.mayBoard(this,passenger))return true;
        if(VehicleTheft.taken(this))return passenger instanceof Player&&getPassengers().isEmpty();
        if(PoliceVehicles.managed(this))return getPassengers().isEmpty()&&PoliceVehicles.mayBoard(this,passenger);
		if(CityMobility.managed(this))return getPassengers().isEmpty()&&CityMobility.mayBoard(this,passenger);
		return getPassengers().size() < MAX_PASSENGERS && (!inParade() || !(passenger instanceof Player));
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
        boarding.begin(this,passenger,true);
		if(CityMobility.managed(this)||PoliceVehicles.managed(this))return;
		if (level().isClientSide() || inParade()) return;
		if (getPassengers().size() == 1 && getControllingPassenger() instanceof ServerPlayer) setStation(lastStation);
		ScooterGarage.observe(this,getFirstPassenger() instanceof ServerPlayer p?p:null);
		announceSeats();
	}

	private void announceSeats() {
		for (int i = 0; i < getPassengers().size(); i++) {
			if (getPassengers().get(i) instanceof ServerPlayer sp)
				sp.sendOverlayMessage(Component.translatable(switch (i) {
					case 0 -> "napuli.motorino.driver";
					case 1 -> "napuli.motorino.middle";
					default -> "napuli.motorino.rear";
				}));
		}
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return !inParade() && this.getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected void tickRidden(Player controller, Vec3 input) {
		super.tickRidden(controller, input);
		this.setRot(controller.getYRot(), controller.getXRot() * 0.5f);
		this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
	}

	@Override
	protected Vec3 getRiddenInput(Player controller, Vec3 selfInput) {
		if(mechanics.disabled())return Vec3.ZERO;
		float forward = controller.zza;
		if (forward < 0) forward *= 0.3f;
		return new Vec3(0, 0, forward);
	}

	@Override
	protected float getRiddenSpeed(Player controller) {
		double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
		// Existing scooters may have serialized the previous factory speed.
		return (float)(Math.abs(speed - .32) < .0001 ? .41 : speed) * mechanics.speedFactor();
	}

	/** how the scooter lies on the slope of the street: it climbs nose up, and is held upright sideways */
	public RealSlope.Lean lean(net.minecraft.world.phys.Vec3 at, float yaw) {
		var l = RealSlope.lean(level(), at, yaw, .05, .62);
		return l == RealSlope.Lean.LEVEL ? l : new RealSlope.Lean(l.pitch(), 0, l.lift());
	}
	@Override public net.minecraft.core.BlockPos blockPosition() { return RealSlope.feet(this, super.blockPosition()); }

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		int i = this.getPassengers().indexOf(passenger);
		double alongSeat = 0.125 - Math.max(0, i) * 0.52;
        var seat = boarding.at(this,passenger,new net.minecraft.world.phys.Vec3(0,.38,alongSeat));
        var at = VehicleCabin.world(position(),getYRot(),lean(position(),getYRot()).apply(seat));
        move.accept(passenger,at.x,at.y,at.z);
	}

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var at = VehicleAccess.dismount(this, passenger);
        return at != null ? at : super.getDismountLocationForPassenger(passenger);
    }

	@Override
	protected void removePassenger(Entity passenger) {
		boolean driverLeft = passenger == getControllingPassenger();
        int index = getPassengers().indexOf(passenger);
		super.removePassenger(passenger);
        boarding.end(passenger);
        for (int i = index; i >= 0 && i < getPassengers().size(); i++)
            boarding.begin(this,getPassengers().get(i),false);
		if (driverLeft) setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
		if(CityMobility.managed(this)||PoliceVehicles.managed(this))return;
		if (!level().isClientSide() && !inParade()) ScooterGarage.observe(this,null);
		if (level().isClientSide() || inParade()) return;
		if (getControllingPassenger() == null) setStation(Radio.OFF);
		announceSeats();
	}

	@Override public boolean isAttackable() { return false; }
	@Override public boolean canBeHitByProjectile() { return false; }
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// only /kill and the void destroy it; to take it back: sneak + right click
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
		return false;
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) { return mechanics.fall(distance); }

	@Override
	public boolean isPushable() { return false; }

	@Override
	public boolean removeWhenFarAway(double d) { return false; }

	public List<Entity> riders() { return this.getPassengers(); }
}
