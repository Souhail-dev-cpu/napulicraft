package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * 'E Carabiniere. They patrol the city; if they see (or hear) you stealing, collecting the pizzo, shooting or hitting
 * one of them, they come after you. Lose them for 20 s and it's over. If they catch you: a fine for small things,
 * the cell in the caserma (and your weapons confiscated) for the serious ones.
 */
public final class Carabinieri {
	private Carabinieri() {}
    private static final TagKey<Item> CONFISCABLE = TagKey.create(Registries.ITEM, Napuli.id("confiscable_weapons"));

	public enum Crime {
		THEFT(1, 28), ROBBERY(3, 52), PIZZO(2, 40), SHOOTING(2, 56), ASSAULT(3, 64), CASCO(1, 20), VANDALISM(1, 32), TRESPASS(1, 32), HOMICIDE(4, 72), CONTRABAND(2, 8);
		final int gravity, witnessRange;
		Crime(int gravity, int witnessRange) { this.gravity = gravity; this.witnessRange = witnessRange; }
		String id() { return name().toLowerCase(); }
	}

	static final BlockPos POST = RealPlaces.point("comando");    // in front of the Comando
	static final BlockPos PIAZZA = RealPlaces.point("piazza");
	static final List<BlockPos> CELLS = NapoliPrison.CELLS;
	/** the pavement in front of Poggioreale, in the city */
	static final BlockPos RELEASE = PrisonCampus.GATE;
	static final int JAIL_SECONDS = 90, FINE = 42;
	private static final int YARD_OPEN_LEFT = 52 * 20, YARD_CLOSE_LEFT = 24 * 20;
    private static final int CUSTODY_PICKUP_TICKS = 400, CUSTODY_STALL_TICKS = 240;

	private static final class Wanted {
        final PoliceResponse response=new PoliceResponse();
		int gravity; long lastSeen; int grip; Crime crime;
        int hidden;boolean visible,covered;long nextSight;
		BlockPos position; net.minecraft.world.phys.Vec3 velocity=net.minecraft.world.phys.Vec3.ZERO;
		Wanted(Crime c, long now, BlockPos position) { crime = c; gravity = c.gravity; lastSeen = now; this.position=position.immutable(); }
	}
	private record Jail(long until, GameType previous, BlockPos cell, boolean exercise) {
		static final Codec<Jail> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.LONG.fieldOf("until").forGetter(Jail::until),
				GameType.CODEC.fieldOf("previous").forGetter(Jail::previous),
				BlockPos.CODEC.fieldOf("cell").forGetter(Jail::cell),
				Codec.BOOL.optionalFieldOf("exercise", false).forGetter(Jail::exercise)).apply(i, Jail::new));
	}

	private record Reservation(BlockPos cell, long until) {
		static final Codec<Reservation> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("cell").forGetter(Reservation::cell),
				Codec.LONG.fieldOf("until").forGetter(Reservation::until)).apply(i, Reservation::new));
	}

	private static final AttachmentType<Map<String, Reservation>> RESERVATIONS =
			AttachmentRegistry.<Map<String, Reservation>>builder().persistent(Codec.unboundedMap(Codec.STRING, Reservation.CODEC))
					.buildAndRegister(Napuli.id("prison_reservations"));

	private static final Map<UUID, Wanted> WANTED = new HashMap<>();
	private static final AttachmentType<Integer> CUSTODY = AttachmentRegistry.<Integer>builder()
            .persistent(com.mojang.serialization.Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("custody_seconds"));
    private static final AttachmentType<Boolean> AT_STATION = AttachmentRegistry.<Boolean>builder()
            .persistent(com.mojang.serialization.Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("custody_at_station"));
    private static final AttachmentType<CustodyProgress> CUSTODY_PROGRESS =
            AttachmentRegistry.create(Napuli.id("custody_progress"));
    private static final class CustodyProgress {
        UUID patrol;
        boolean aboard, replacementSent;
        BlockPos rendezvous;
        long walkUntil;
        long lastAdvance;
        long lastCloser;
        double closest = Double.POSITIVE_INFINITY;
        net.minecraft.world.phys.Vec3 observedPosition;

        CustodyProgress(long now) { lastAdvance = lastCloser = now; }
    }
    private static final AttachmentType<Jail> JAIL = AttachmentRegistry.<Jail>builder()
			.persistent(Jail.CODEC).copyOnDeath().buildAndRegister(Napuli.id("jail"));
	public static void register() {
		PolicePatrols.register();
        PoliceResponse.initialize();
        PoliceRescue.initialize();
        PoliceManhunt.initialize();
        PrisonEscort.initialize();
        PrisonCampus.initialize();
        ParadeCustody.register();
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player,world,hand,entity,hit)->
            player.hasAttached(CUSTODY)||player.hasAttached(JAIL)||player instanceof ServerPlayer p && PoliceResponse.stunned(p) ?InteractionResult.FAIL:InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player,world,hand,pos,face)->
            player.hasAttached(CUSTODY)||player.hasAttached(JAIL)||player instanceof ServerPlayer p && PoliceResponse.stunned(p) ?InteractionResult.FAIL:InteractionResult.PASS);
		PoliceDispatch.register();
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s->WANTED.clear());
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof NapoliResident npc && npc.role() == NapoliResident.Role.CARABINIERE) {
				PoliceInspection.unload(npc);
				PoliceTactics.unload(npc);
			}
		});
		// no zombies, skeletons, creepers, phantoms... in the city: dark rooms in palaces and churches spawned them.
		// Only our own creatures (Munaciello, the giant) may haunt Naples.
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (level.dimension() == NapoliMap.LEVEL && entity instanceof net.minecraft.world.entity.monster.Enemy
					&& !"napuli".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace()))
				entity.discard();
		});
		// opening the residents' chests and barrels = stealing
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer p && level.dimension() == NapoliMap.LEVEL && !p.isCreative()
					&& level.getBlockEntity(hit.getBlockPos()) instanceof BaseContainerBlockEntity&&!CityProperty.storageAllowed(p,hit.getBlockPos()))
				crime(p, Crime.THEFT);
			return InteractionResult.PASS;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, dealt, blocked) -> {
			if (dealt > 0 && source.getEntity() instanceof ServerPlayer attacker && punishable(attacker, victim)) {
                if(victim instanceof NapoliResident npc) {
                    CityResidentSafety.attacked(npc,attacker);
                    if (npc.role()==NapoliResident.Role.CARABINIERE) officerHit(attacker,source);
                    else if(carabinieri(attacker.level(),attacker.blockPosition(),32).stream()
                            .anyMatch(cc->cc.hasLineOfSight(attacker)&&cc.hasLineOfSight(npc)))
                        denounce(attacker,Crime.ASSAULT,attacker.blockPosition());
                }
                else reportViolence(attacker, Crime.ASSAULT);
            }
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer attacker && punishable(attacker, victim)) {
				reportViolence(attacker, Crime.HOMICIDE);
                if (victim instanceof NapoliResident npc && npc.role()==NapoliResident.Role.CARABINIERE)
                    officerHit(attacker,source);
            }
		});
	}

    private static void officerHit(ServerPlayer attacker,net.minecraft.world.damagesource.DamageSource source) {
        denounce(attacker,Crime.ASSAULT,attacker.blockPosition());
        var w=WANTED.get(attacker.getUUID());
        if (w!=null) w.response.officerHit(attacker.level().getGameTime(),source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE));
    }

	private static boolean punishable(ServerPlayer attacker, net.minecraft.world.entity.LivingEntity victim) {
		if (attacker == victim || attacker.level() != victim.level() || attacker.level().dimension() != NapoliMap.LEVEL
				|| attacker.isSpectator() || isJailed(attacker) || restrained(attacker)) return false;
		return (victim instanceof ServerPlayer || victim instanceof NapoliResident
				|| victim instanceof net.minecraft.world.entity.npc.villager.Villager)
				&& !victim.entityTags().contains("napuli_practice_actor") && !FootballPractice.isPlaying(attacker);
	}

	private static void reportViolence(ServerPlayer attacker, Crime crime) {
		var wanted = WANTED.get(attacker.getUUID());
		if (wanted == null) report(attacker, crime);
		else {
			wanted.lastSeen = attacker.level().getGameTime();
            wanted.hidden=0;wanted.nextSight=0;
			if (crime.gravity > wanted.gravity) {
				wanted.gravity = crime.gravity;
				wanted.crime = crime;
				PoliceDispatch.invalidate(attacker.level());
				NapoliNotice.show(attacker, Component.translatable("napuli.cc.worse"));
			}
		}
	}

	public static boolean isWanted(ServerPlayer p) { return WANTED.containsKey(p.getUUID()); }
    static void denounce(ServerPlayer player,Crime crime,BlockPos seen){
        if(player.level().dimension()!=NapoliMap.LEVEL||isJailed(player)||player.isSpectator())return;
        var existing=WANTED.get(player.getUUID());long now=player.level().getGameTime();
        if(existing==null){WANTED.put(player.getUUID(),new Wanted(crime,now,seen));title(player,"napuli.cc.title","napuli.cc.called");siren(player.level(),player);}
        else{existing.lastSeen=now;existing.position=seen.immutable();existing.velocity=net.minecraft.world.phys.Vec3.ZERO;existing.hidden=0;existing.nextSight=0;if(crime.gravity>existing.gravity){existing.gravity=crime.gravity;existing.crime=crime;NapoliNotice.show(player,Component.translatable("napuli.cc.worse"));}}
        PoliceDispatch.invalidate(player.level());
    }
	static BlockPos lastKnown(ServerPlayer p){var w=WANTED.get(p.getUUID());return w==null?p.blockPosition():w.position;}

	/** for the HUD: 0 = not wanted, else the gravity (stars) */
	static int wantedStars(ServerPlayer p) { Wanted w = WANTED.get(p.getUUID()); return w == null ? 0 : w.gravity; }
	/** Remaining continuous seconds in cover; running in the open never advances this timer. */
	static int wantedSecondsLeft(ServerPlayer p) {
		Wanted w = WANTED.get(p.getUUID());
		return w == null ? 0 : (PoliceSearch.HIDE_TICKS-w.hidden+19)/20;
	}
	static int jailSecondsLeft(ServerPlayer p) {
		Jail j = p.getAttached(JAIL);
		return j == null ? 0 : (int) Math.max(0, (j.until() - p.level().getGameTime()) / 20);
	}

	/** is this carabiniere busy chasing someone (then he doesn't wander around) */
	static boolean chasing(ServerLevel level, NapoliResident cc) {
		if (PoliceTactics.active(cc) || PoliceInspection.holds(cc)) return true;
		var order=PoliceDispatch.order(cc);
		if(order!=null)for(var p:level.players())if(p.getUUID().equals(order.suspect())&&isWanted(p)&&p.isAlive()&&!p.isSpectator()&&!isJailed(p))return true;
		return false;
	}
	public static boolean isJailed(ServerPlayer p) { return p.hasAttached(JAIL); }

	/** A crime happened. Was it seen? Then they're coming. */
	public static void crime(ServerPlayer p, Crime c) {
		if (!(p.level() instanceof ServerLevel level) || level.dimension() != NapoliMap.LEVEL || isJailed(p) || restrained(p)) return;
		long now = level.getGameTime();
        var current=WANTED.get(p.getUUID());
        if (current!=null && c==Crime.SHOOTING) current.response.shooting(now);
		boolean seen = !witnesses(level, p, c.witnessRange).isEmpty();
		boolean called = !seen && p.getRandom().nextFloat() < 0.3f; // "na vecchia ha chiammato 'o 112"
		if (!seen && !called) return;
		Wanted w = WANTED.get(p.getUUID());
		if (w == null) {
			WANTED.put(p.getUUID(), new Wanted(c, now,p.blockPosition()));
            if (c==Crime.SHOOTING) WANTED.get(p.getUUID()).response.shooting(now);
			title(p, "napuli.cc.title", seen ? "napuli.cc.seen." + c.id() : "napuli.cc.called");
			siren(level, p);
			if (called) reinforcements(level, p);
		} else if (c.gravity > w.gravity) {
			w.gravity = c.gravity;
			w.crime = c;
			w.lastSeen = now;
			NapoliNotice.show(p, Component.translatable("napuli.cc.worse"));
		} else {
			w.lastSeen = now;
		}
		w=WANTED.get(p.getUUID());w.position=p.blockPosition();w.velocity=p.getDeltaMovement();w.hidden=0;w.nextSight=0;
		PoliceDispatch.invalidate(level);
	}

	static List<NapoliResident> carabinieri(ServerLevel level, BlockPos around, double range) {
		return level.getEntitiesOfClass(NapoliResident.class, new AABB(around).inflate(range),
				r -> r.role() == NapoliResident.Role.CARABINIERE && r.isAlive());
	}

	private static List<NapoliResident> witnesses(ServerLevel level, ServerPlayer p, int range) {
		List<NapoliResident> out = new ArrayList<>();
		for (NapoliResident cc : carabinieri(level, p.blockPosition(), range))
			if (range >= 48 || cc.hasLineOfSight(p)) out.add(cc); // gunshots are heard, everything else must be seen
		return out;
	}

	private static void reinforcements(ServerLevel level, ServerPlayer p) {
		int nearby=(int)carabinieri(level,p.blockPosition(),PoliceTactics.RANGE).stream().filter(PoliceDispatch::eligible).count();
		for (int i = nearby; i < 2; i++) {
			BlockPos at = Spawner.groundNear(level, p, 22, 30);
			if (at != null && ResidentArrival.unobserved(level, at)) NapoliResident.spawn(level, NapoliResident.Role.CARABINIERE, at, 0);
		}
	}

	// ---------------------------------------------------------------- every tick
	public static void tick(MinecraftServer server) {
		ServerLevel city = server.getLevel(NapoliMap.LEVEL);
		if (city == null) return;
		long now = city.getGameTime();
		// A logout, death, server restart or dimension change must not erase a prison sentence.
		var prison=PrisonCampus.tick(city);
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            PoliceResponse.updateStun(p,now);
			tickPrisoner(p.level()==prison ? prison : city, p, now);
        }
		PrisonSecurity.tick(city);
		if (prison!=null && !prison.players().isEmpty()) PrisonSecurity.tick(prison);
		boolean removed=WANTED.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null
				|| server.getPlayerList().getPlayer(id).level() != city || !server.getPlayerList().getPlayer(id).isAlive());
		if(removed)PoliceDispatch.invalidate(city);
		for (ServerPlayer p : List.copyOf(city.players())) {
			PoliceInspection.tick(p, now);
			if (restrained(p) || isJailed(p)) continue;
            Wanted w = WANTED.get(p.getUUID());
			if (w != null) chase(city, p, w, now);
		}
		for (var cc : CityEntities.residents(city)) if (cc.role() == NapoliResident.Role.CARABINIERE) {
			if (PoliceInspection.holds(cc)) continue;
			boolean pursuing = false;
			for (ServerPlayer player : city.players()) if (WANTED.containsKey(player.getUUID()) && PoliceTactics.assignedTo(cc, player)) { pursuing = true; break; }
			if (!pursuing) PoliceTactics.stop(cc);
		}
		if (now % 100 == 0) {PolicePatrols.maintain(city);PoliceDispatch.invalidate(city);}
		if (now % 20 == 0) helmetCheck(city);
	}

	static void tickPrisoner(ServerLevel city, ServerPlayer p, long now) {
		if (!p.isAlive()) return;
		Jail jail = p.getAttached(JAIL);
		if (jail != null) serve(city, p, jail, now);
        else if (restrained(p)) {
            boolean atStation=p.getAttachedOrElse(AT_STATION,false);
            if (!atStation && !PoliceRescue.active(p) && p.level()==city && city.dimension()==NapoliMap.LEVEL
                    && PoliceResponse.critical(p) && p.getHealth()<p.getMaxHealth()) {
                PhoneServices.endEscort(p);
                PhoneServices.cancel(p,"taxi");
                PrisonEscort.endWalk(city,p);
                p.removeAttached(CUSTODY_PROGRESS);
                PoliceRescue.start(p);
            }
            var transfer=p.getAttached(CUSTODY_PROGRESS);
            if (PoliceRescue.active(p) || atStation || transfer!=null && transfer.rendezvous!=null || now%20==0)
                tickCustody(city,p);
        }
	}

	private static void chase(ServerLevel city, ServerPlayer p, Wanted w, long now) {
        // Sample sight together with cover, then share only confirmed sightings by radio.
        if(now>=w.nextSight){var observers=carabinieri(city,p.blockPosition(),160).stream().filter(cc->!cc.isSleeping()&&!npcJailed(cc)).toList();w.visible=observers.stream().anyMatch(cc->PoliceSearch.sees(cc,p));w.covered=!w.visible&&PoliceSearch.covered(p,observers,w.position);w.nextSight=now+5;
            if(w.visible){w.lastSeen=now;w.position=p.blockPosition();w.velocity=p.getDeltaMovement();PoliceManhunt.observe(p);}
        }
        w.hidden=PoliceSearch.advance(w.hidden,w.visible,w.covered);
		List<NapoliResident> near = PoliceDispatch.team(p);
        w.response.tick(p,near,now,w.gravity);
		boolean caught = false;
		for (NapoliResident cc : near) {
			if (!PoliceTactics.assignedTo(cc, p)) continue;
            int role=PoliceDispatch.order(cc).role();
            var search=PoliceManhunt.goal(cc,p,w.position,role);
            if(!PoliceVehicles.pursue(cc,p,search,w.lastSeen,role))PoliceTactics.pursue(cc,p,now,search,w.velocity,w.lastSeen,role);
            if (PoliceTactics.canGrab(cc, p)) caught = true;
		}
        if(now%40==0){siren(city,p);p.sendOverlayMessage(Component.translatable(w.visible?"napuli.cc.search.visible":w.covered?"napuli.cc.search.hidden":"napuli.cc.search.cover",wantedSecondsLeft(p)));}
		w.grip = caught ? w.grip + 1 : Math.max(0, w.grip - 2);
		if (w.grip >= 25 && PoliceResponse.readyForCustody(p,now)) { arrest(city, p, w.crime, w.gravity); return; }
		if (w.hidden>=PoliceSearch.HIDE_TICKS) {
			endPursuit(p);
			title(p, "napuli.cc.lost.title", "napuli.cc.lost");
		}
	}

    static boolean restrained(ServerPlayer player) { return player.hasAttached(CUSTODY); }

    static void tickCustody(ServerLevel city, ServerPlayer p) {
        if (PoliceRescue.active(p)) {
            PoliceRescue.tick(city,p);
            return;
        }
        if (p.level() != city || p.getAttachedOrElse(AT_STATION, false)) {
            arriveAtPrison(city, p);
            PrisonEscort.walk(city, p);
            return;
        }
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 35, 1));
        long now = city.getGameTime();
        var progress = p.getAttachedOrCreate(CUSTODY_PROGRESS, () -> new CustodyProgress(now));
        if (progress.rendezvous!=null) {
            if (now<progress.walkUntil && !PrisonEscort.accompany(city,p,progress.rendezvous)) return;
            PrisonEscort.endWalk(city,p);
            p.removeAttached(CUSTODY_PROGRESS);
            PhoneServices.serviceRide(p,PhoneServices.ESCORT,RELEASE);
            return;
        }
        var ride = p.getAttached(PhoneServices.TAXI);
        if (ride != null && !ride.label().equals(PhoneServices.ESCORT)) {
            PhoneServices.cancel(p, "taxi");
            ride = null;
        }
        var patrol = ride != null && city.getEntity(ride.id()) instanceof CityVehicle car
                && p.getUUID().equals(car.taxiOwner()) ? car : null;
        boolean aboard = patrol != null && p.getVehicle()==patrol;
        if (patrol != null) {
            if (!ride.id().equals(progress.patrol) || aboard!=progress.aboard) {
                progress.patrol = ride.id();
                progress.aboard = aboard;
                progress.closest = Double.POSITIVE_INFINITY;
                progress.lastCloser = now;
                progress.observedPosition = null;
            }
            var position = aboard ? patrol.position() : PatrolPickup.position(patrol);
            if (progress.observedPosition == null || position.subtract(progress.observedPosition).horizontalDistanceSqr() >= .5 * .5) {
                progress.observedPosition = position;
                progress.lastAdvance = now;
            }
            double distance = aboard ? Math.sqrt(ride.goal().distToCenterSqr(position)) : p.position().distanceTo(position);
            if (distance + 1 <= progress.closest) {
                progress.closest = distance;
                progress.lastCloser = now;
            }
        }
        boolean yielding = patrol!=null && RoadDriving.resolvingTraffic(patrol,now);
        if (!aboard && patrol!=null && !progress.replacementSent && !yielding
                && (patrol.mechanics().disabled() || now-progress.lastAdvance>=160)) {
            progress.replacementSent=true;
            PhoneServices.endEscort(p);
            PhoneServices.serviceRide(p,PhoneServices.ESCORT,RELEASE);
            return;
        }
        long timeout = aboard ? CUSTODY_STALL_TICKS : CUSTODY_PICKUP_TICKS;
        if ((now - progress.lastAdvance >= timeout && !yielding)
                || !yielding && now - progress.lastAdvance >= 200 && now - progress.lastCloser >= 1200) {
            if (PrisonCampus.gatehouse(city) && PrisonCampus.ENTRANCE.distToCenterSqr(p.position()) > 32*32) {
                var officer=PhoneServices.dismountEscort(p);
                if (p.isPassenger()) p.stopRiding();
                progress.rendezvous=PrisonEscort.bypass(city,p,officer);
                progress.walkUntil=now+240;
                return;
            }
            arriveAtPrison(city, p);
            return;
        }
        if (ride == null) {
            PhoneServices.serviceRide(p, PhoneServices.ESCORT, RELEASE);
            return;
        }
        if (aboard) return;
        if (p.isPassenger()) p.stopRiding();
        p.sendOverlayMessage(Component.translatable(patrol!=null && PatrolPickup.collecting(patrol)
                ? "napuli.cc.pickup.follow" : "napuli.cc.pickup.wait"));
    }

    static void arriveAtPrison(ServerLevel city, ServerPlayer p) {
        if (p.getAttachedOrElse(AT_STATION, false)) return;
        var officer = PhoneServices.dismountEscort(p);
        if (p.isPassenger()) p.stopRiding();
        if (p.level() != city && !prisonTeleport(city,p,PrisonCampus.gate(city),0)) return;
        p.setAttached(AT_STATION, true);
        PrisonEscort.start(city, p, officer);
    }

    static void legacyAdmission(ServerLevel city, ServerPlayer p, BlockPos cell) {
        if (!NapoliPrison.installed(city) && prisonTeleport(city,p,cell,p.getYRot())) finishCustody(city,p,cell);
    }

    static boolean servedUnderGuard(ServerLevel city, ServerPlayer p, long elapsed) {
        if (elapsed < 20L * p.getAttachedOrElse(CUSTODY, JAIL_SECONDS)) return false;
        clearCustody(city,p);
        title(p,"napuli.cc.free.title","napuli.cc.free");
        return true;
    }

    static void finishCustody(ServerLevel city, ServerPlayer p, BlockPos cell) {
        Integer seconds = p.getAttached(CUSTODY);
        if (seconds == null || !p.blockPosition().equals(cell)) return;
        imprison(city, p, seconds, cell);
        clearCustody(city,p);
        title(p, "napuli.cc.jail.title", "napuli.cc.jail");
    }

    private static void clearCustody(ServerLevel city, ServerPlayer p) {
        PrisonEscort.finish(city, p);
        p.removeAttached(CUSTODY);
        p.removeAttached(CUSTODY_PROGRESS);
        p.removeAttached(AT_STATION);
    }

    static void beginCustody(ServerPlayer p, int seconds) {
        beginCustody(p,seconds,false);
    }

    private static void beginCustody(ServerPlayer p, int seconds, boolean medical) {
        PoliceResponse.clearStun(p);
        p.setAttached(CUSTODY, seconds);
        PhoneServices.cancel(p, "taxi");
        if (p.isPassenger()) p.stopRiding();
        if (medical) PoliceRescue.start(p);
        else p.sendSystemMessage(Component.translatable("napuli.cc.pickup.arrest"));
        tickCustody(p.level(), p);
        PoliceVehicles.finish(p);
    }

    static void endPursuit(ServerPlayer player) {
        PoliceResponse.clearStun(player);
		WANTED.remove(player.getUUID());
        PoliceVehicles.finish(player);
		PoliceDispatch.invalidate(player.level());
	}

	static void completeInspection(ServerPlayer player) {
		arrest(player.level(), player, Crime.CONTRABAND, Crime.CONTRABAND.gravity);
	}

	private static void arrest(ServerLevel city, ServerPlayer p, Crime crime, int gravity) {
        PoliceResponse.clearStun(p);
        CityCrimeEvidence.confiscate(p);
		var pursuit=WANTED.remove(p.getUUID());
		PoliceDispatch.invalidate(city);
		for (NapoliResident cc : carabinieri(city, p.blockPosition(), 36)) cc.getNavigation().stop();
		NapoliNotice.show(p, Component.translatable("napuli.cc.reason", Component.translatable("napuli.cc.crime." + crime.id())));
		if (gravity <= 1 && NapoliStreet.cash(p) >= FINE) {
            PoliceVehicles.finish(p);
			NapoliStreet.credit(p, -FINE,"fine");
			title(p, "napuli.cc.fine.title", "napuli.cc.fine");
			NapoliNotice.show(p, Component.translatable("napuli.cc.fine.reason", Component.translatable("napuli.cc.crime." + crime.id()), FINE));
			return;
		}
		CityPress.report(city, "Cronaca", p.blockPosition(), "Fermato " + p.getScoreboardName() + ": " + switch (crime) {
			case THEFT -> "furto"; case ROBBERY -> "rapina"; case PIZZO -> "estorsione"; case SHOOTING -> "sparatoria"; case ASSAULT -> "aggressione"; case CASCO -> "guida senza casco";
			case VANDALISM -> "vandalismo"; case TRESPASS -> "violazione di domicilio"; case HOMICIDE -> "omicidio"; case CONTRABAND -> "contrabbando";
		});
		// Confiscate weapons before the ride; the sentence starts inside the intake cell.
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(CONFISCABLE)) inventory.setItem(i, ItemStack.EMPTY);
        }
        boolean medical=PoliceResponse.critical(p) || pursuit!=null && pursuit.response.needsAmbulance();
        beginCustody(p, JAIL_SECONDS * Math.max(1, gravity - 1),medical);
	}

	/** Tax refusal is explicit, and never confiscates weapons, armor or tools. */
	static boolean jailForTaxEvasion(ServerPlayer p) {
		ServerLevel city = p.level().getServer().getLevel(NapoliMap.LEVEL);
		if (city == null) {
			NapoliNotice.show(p, Component.translatable("napuli.city.unavailable"));
			return false;
		}
		if (isJailed(p) || restrained(p)) return false;
		if (p.level()!=city && !prisonTeleport(city,p,PrisonCampus.gate(city),0)) return false;
		beginCustody(p,JAIL_SECONDS);
		WANTED.remove(p.getUUID());
		title(p, "napuli.cc.jail.title", "napuli.tax.evasion");
		PoliceDispatch.invalidate(city);
		NapoliNotice.show(p, Component.translatable("napuli.tax.jailed", JAIL_SECONDS));
		return true;
	}

	static BlockPos assignCell(ServerLevel city, ServerPlayer player) {
		return alternateCell(city, player, Set.of());
	}

	static BlockPos alternateCell(ServerLevel city, ServerPlayer player, Set<BlockPos> excluded) {
		return assignCell(city, player, player.getRandom(), false, excluded);
	}

	static BlockPos assignCell(ServerLevel city, NapoliResident resident) {
		return assignCell(city, null, resident.getRandom(), true, Set.of());
	}

	private static BlockPos assignCell(ServerLevel city, ServerPlayer player, net.minecraft.util.RandomSource random, boolean groundFirst, Set<BlockPos> excluded) {
		var available = NapoliPrison.cells(city);
		if (!NapoliPrison.installed(city) && !groundFirst) return available.get(random.nextInt(available.size()));
		var usage = new HashMap<BlockPos, Integer>();
		if (PrisonCampus.inside(city) || PrisonCampus.gatehouse(city))
			for (var bed:PrisonRoster.BEDS) usage.put(bed,1);
		long now = city.getGameTime();
		var reservations = city.getAttachedOrElse(RESERVATIONS, Map.of());
		reservations.values().stream().filter(booking -> booking.until() > now)
				.forEach(booking -> usage.merge(booking.cell(), 1, Integer::sum));
		for (var other : city.getServer().getPlayerList().getPlayers()) {
			if (other == player) continue;
			var jail = other.getAttached(JAIL);
			var cell = jail == null ? PrisonEscort.assignedCell(other)
					: reservations.containsKey(other.getStringUUID()) ? null : jail.cell();
			if (cell != null) usage.merge(cell, 1, Integer::sum);
		}
		var district=PrisonCampus.inside(city) ? city.getServer().getLevel(NapoliMap.LEVEL) : city;
		if (district!=null) for (var incident : district.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of()).values()) {
			if (incident.release() != 0) usage.merge(incident.cell(), 1, Integer::sum);
		}
		var choices = new ArrayList<>(available);
		java.util.Collections.rotate(choices, random.nextInt(choices.size()));
		var byUsage = Comparator.<BlockPos>comparingInt(cell -> usage.getOrDefault(cell, 0));
		choices.sort(groundFirst ? byUsage.thenComparingInt(BlockPos::getY) : byUsage);
		for (var cell : choices) {
			if (excluded.contains(cell)) continue;
			if (PrisonCampus.gatehouse(city)) return cell;
			city.getChunkAt(cell);
			if (!PlayerNavigator.free(city, cell)) continue;
			if (NapoliPrison.installed(city) && !city.getBlockState(NapoliPrison.cellDoor(cell)).is(net.minecraft.world.level.block.Blocks.IRON_DOOR)) continue;
			return cell;
		}
		return excluded.isEmpty() ? choices.getFirst() : null;
	}

	private static void imprison(ServerLevel city, ServerPlayer p, int seconds, BlockPos cell) {
		var existing = p.getAttached(JAIL);
		GameType previous = existing == null ? p.gameMode() : existing.previous();
		long until = city.getGameTime() + 20L * seconds;
		var reservations = new HashMap<>(city.getAttachedOrElse(RESERVATIONS, Map.of()));
		reservations.values().removeIf(booking -> booking.until() <= city.getGameTime());
		reservations.put(p.getStringUUID(), new Reservation(cell, until));
		city.setAttached(RESERVATIONS, Map.copyOf(reservations));
		p.setAttached(JAIL, new Jail(until, previous, cell, seconds >= 60));
		if (PrisonCampus.inside(city)) PrisonLife.begin(p);
		if (p.getFoodData().getFoodLevel() < 20) {
			p.getFoodData().eat(6,.6f);
			p.sendSystemMessage(Component.translatable("napuli.prison.meal"));
		}
		PrisonExercise.finish(city,p);
		p.setGameMode(GameType.ADVENTURE);
	}

	private static boolean prisonTeleport(ServerLevel city, ServerPlayer p, BlockPos pos, float yaw) {
		city.getChunkAt(pos);
		p.stopRiding();
		return p.teleportTo(city, pos.getX() + .5, pos.getY(), pos.getZ() + .5, Set.of(), yaw, 0, true);
	}

	private static void serve(ServerLevel city, ServerPlayer p, Jail j, long now) {
		var cell = NapoliPrison.known(j.cell());
		if (!cell.equals(j.cell())) {
			j = new Jail(j.until(), j.previous(), cell, j.exercise());
			p.setAttached(JAIL, j);
		}
		if (PrisonCampus.gatehouse(city)) {
			PrisonCampus.resume(city,p,cell);
			return;
		}
		if (p.gameMode() != GameType.ADVENTURE) p.setGameMode(GameType.ADVENTURE);
		if (p.isPassenger()) p.stopRiding();
		long left = j.until() - now;
		boolean installed = NapoliPrison.installed(city);
		boolean campus=PrisonCampus.inside(city);
		boolean visit=campus && PrisonVisits.visiting(p);
		boolean yard = visit || installed && j.exercise() && left > YARD_CLOSE_LEFT
				&& (campus ? PrisonLife.freeTime(p,now) : left <= YARD_OPEN_LEFT);
		boolean inCell = installed ? NapoliPrison.inCell(j.cell(), p.blockPosition()) : p.blockPosition().distSqr(j.cell()) <= 9;
		boolean common=campus && PrisonCampus.common(p.blockPosition());
		if (left<=0 && p.level()==city) {
			if (!installed) { release(city,p,j,true); return; }
			if (PrisonExercise.active(p) || !PrisonRelease.active(p) && (NapoliPrison.inYard(p.blockPosition()) || common)) {
				PrisonExercise.tick(city,p,j.cell(),false,0);
				return;
			}
			if (PrisonRelease.tick(city,p,j.cell())) release(city,p,j,false);
			return;
		}
		if (p.level() != city || !inCell && !common && (!installed || !NapoliPrison.grounds(p.blockPosition())
				|| p.getBlockZ() < NapoliPrison.WING.getZ() || p.getBlockZ() > 62)) {
			// Emergency recovery only for escape or dimension changes.
			prisonTeleport(city,p,j.cell(),p.getYRot());
			PrisonExercise.finish(city,p);
			return;
		}
		if (yard || !inCell || PrisonExercise.active(p)) {
			PrisonExercise.tick(city,p,j.cell(),yard,visit ? left : left-YARD_CLOSE_LEFT);
		}
		if (now % 20 == 0) p.sendOverlayMessage(Component.translatable(yard && NapoliPrison.inYard(p.blockPosition())
				? "napuli.prison.yard_time" : "napuli.cc.jail.left", (left + 19) / 20));
	}

	private static boolean release(ServerLevel city, ServerPlayer p, Jail j, boolean immediate) {
		var street=PrisonCampus.inside(city) ? city.getServer().getLevel(NapoliMap.LEVEL) : city;
		if (street==null || (immediate || street!=city) && !prisonTeleport(street, p, PrisonCampus.gate(street), 180)) return false;
		p.removeAttached(JAIL);
		PrisonExercise.finish(city,p);
		PrisonRelease.finish(city,p);
		PrisonLife.end(p);
		var reservations = new HashMap<>(city.getAttachedOrElse(RESERVATIONS, Map.of()));
		reservations.remove(p.getStringUUID());
		city.setAttached(RESERVATIONS, Map.copyOf(reservations));
		p.setGameMode(j.previous());
		title(p, "napuli.cc.free.title", "napuli.cc.free");
		return true;
	}

	/** for /napuli libera: out of the cell now */
	public static boolean release(ServerPlayer p) {
		Jail j = p.getAttached(JAIL);
		ServerLevel city = p.level().getServer().getLevel(NapoliMap.LEVEL);
		if (j == null || city == null) return false;
		return release(PrisonCampus.inside(p.level()) ? p.level() : city, p, j,true);
	}

	/** for /napuli carabinieri: get yourself reported */
	public static void report(ServerPlayer p, Crime c) {
		long now = p.level().getGameTime();
		WANTED.put(p.getUUID(), new Wanted(c, now,p.blockPosition()));
		PoliceDispatch.invalidate(p.level());
		title(p, "napuli.cc.title", "napuli.cc.seen." + c.id());
		if (p.level() instanceof ServerLevel level) { siren(level, p); reinforcements(level, p); }
	}

	// ---------------------------------------------------------------- 'o casco
	/** a player riding a motorino without a helmet under the eyes of a carabiniere: that's a (small) crime */
	private static void helmetCheck(ServerLevel city) {
		for (ServerPlayer p : city.players()) {
			if (isWanted(p) || isJailed(p) || p.isSpectator() || !(p.getVehicle() instanceof Motorino bike) || bike.getFirstPassenger() != p) continue;
			if (!p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) continue;
			boolean seen = false;
			for (NapoliResident cc : carabinieri(city, p.blockPosition(), Crime.CASCO.witnessRange)) if (cc.hasLineOfSight(p)) seen = true;
			if (seen) crime(p, Crime.CASCO);
		}
	}

	/** the parade boys have no helmet and a carabiniere saw them: whistle, the scooter stops, the music dies */
	static void stopParade(ServerLevel level, Motorino bike, NapoliResident cc) {
		CityEffects.sound(level,null, bike.getX(), bike.getY(), bike.getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.HOSTILE, 3f, 2f);
		CityEffects.sound(level,null, bike.getX(), bike.getY(), bike.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 2f, 1.6f);
		for (ServerPlayer p : level.getPlayers(pl -> pl.distanceToSqr(bike) < 48 * 48)) {
			p.sendSystemMessage(Component.translatable("napuli.casco.alt"));
			p.sendOverlayMessage(Component.translatable("napuli.casco.alt.bar"));
		}
		Napuli.LOGGER.info("[cc] parade stopped: riders without a helmet, carabiniere at {}", cc.blockPosition());
	}

	public static boolean npcJailed(NapoliResident npc) {
		return npc.level() instanceof ServerLevel city && CityPublicOrder.jailed(city,npc.getUUID());
	}

	private static void siren(ServerLevel level, ServerPlayer p) {
		CityEffects.sound(level,null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 1.4f, 1.6f);
		CityEffects.sound(level,null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 1.4f, 1.2f);
	}

	static void title(ServerPlayer p, String title, String sub) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(title)));
		p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(sub)));
	}

	@SuppressWarnings("unused") private static Player unused;
}
