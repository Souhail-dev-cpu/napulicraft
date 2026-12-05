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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

	public enum Crime {
		THEFT(1, 28), ROBBERY(3, 52), PIZZO(2, 40), SHOOTING(2, 56), ASSAULT(3, 64), CASCO(1, 20), VANDALISM(1, 32), TRESPASS(1, 32), HOMICIDE(4, 72), CONTRABAND(2, 8);
		final int gravity, witnessRange;
		Crime(int gravity, int witnessRange) { this.gravity = gravity; this.witnessRange = witnessRange; }
		String id() { return name().toLowerCase(); }
	}

	static final BlockPos POST = NapoliDistrict.COMANDO_DOOR;    // in front of the Comando
	static final BlockPos PIAZZA = new BlockPos(0, 64, 22);
	static final List<BlockPos> CELLS = NapoliPrison.CELLS;
	static final BlockPos RELEASE = NapoliDistrict.PRISON_GATE;
	static final int JAIL_SECONDS = 90, FINE = 15;
	private static final int YARD_OPEN_LEFT = 45 * 20, YARD_CLOSE_LEFT = 25 * 20;
    private static final int CUSTODY_PICKUP_TICKS = 400, CUSTODY_STALL_TICKS = 240;

	private static final class Wanted {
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
	private static final AttachmentType<Boolean> IN_YARD = AttachmentRegistry.create(Napuli.id("prison_yard"));

	private static final Map<UUID, Wanted> WANTED = new HashMap<>();
	private static final AttachmentType<Integer> CUSTODY = AttachmentRegistry.<Integer>builder()
            .persistent(com.mojang.serialization.Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("custody_seconds"));
    private static final AttachmentType<Boolean> AT_STATION = AttachmentRegistry.<Boolean>builder()
            .persistent(com.mojang.serialization.Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("custody_at_station"));
    private static final AttachmentType<CustodyProgress> CUSTODY_PROGRESS =
            AttachmentRegistry.create(Napuli.id("custody_progress"));
    private static final class CustodyProgress {
        long lastAdvance;
        long lastCloser;
        double closest = Double.POSITIVE_INFINITY;
        net.minecraft.world.phys.Vec3 observedPosition;

        CustodyProgress(long now) { lastAdvance = lastCloser = now; }
    }
    private static final AttachmentType<Jail> JAIL = AttachmentRegistry.<Jail>builder()
			.persistent(Jail.CODEC).copyOnDeath().buildAndRegister(Napuli.id("jail"));
	private static int nextCell;

	public static void register() {
		PolicePatrols.register();
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player,world,hand,entity,hit)->
            player.hasAttached(CUSTODY)||player.hasAttached(JAIL)?InteractionResult.FAIL:InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player,world,hand,pos,face)->
            player.hasAttached(CUSTODY)||player.hasAttached(JAIL)?InteractionResult.FAIL:InteractionResult.PASS);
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
                if(victim instanceof NapoliResident npc){CityResidentSafety.attacked(npc,attacker);if(carabinieri(attacker.level(),attacker.blockPosition(),32).stream().anyMatch(cc->cc.hasLineOfSight(attacker)&&cc.hasLineOfSight(npc)))denounce(attacker,Crime.ASSAULT,attacker.blockPosition());}
                else reportViolence(attacker, Crime.ASSAULT);
            }
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer attacker && punishable(attacker, victim))
				reportViolence(attacker, Crime.HOMICIDE);
		});
	}

	private static boolean punishable(ServerPlayer attacker, net.minecraft.world.entity.LivingEntity victim) {
		if (attacker == victim || attacker.level() != victim.level() || attacker.level().dimension() != NapoliMap.LEVEL
				|| attacker.isSpectator() || isJailed(attacker)) return false;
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
		if (!(p.level() instanceof ServerLevel level) || level.dimension() != NapoliMap.LEVEL || isJailed(p)) return;
		long now = level.getGameTime();
		boolean seen = !witnesses(level, p, c.witnessRange).isEmpty();
		boolean called = !seen && p.getRandom().nextFloat() < 0.3f; // "na vecchia ha chiammato 'o 112"
		if (!seen && !called) return;
		Wanted w = WANTED.get(p.getUUID());
		if (w == null) {
			WANTED.put(p.getUUID(), new Wanted(c, now,p.blockPosition()));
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
		if (now % 40 == 0 && !city.players().isEmpty()) NapoliMap.upgradeIfBuilt(city);
		// A logout, death, server restart or dimension change must not erase a prison sentence.
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) tickPrisoner(city, p, now);
		PrisonSecurity.tick(city);
		boolean removed=WANTED.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null
				|| server.getPlayerList().getPlayer(id).level() != city || !server.getPlayerList().getPlayer(id).isAlive());
		if(removed)PoliceDispatch.invalidate(city);
		for (ServerPlayer p : List.copyOf(city.players())) {
			PoliceInspection.tick(p, now);
			if (restrained(p) || isJailed(p)) continue;
            Wanted w = WANTED.get(p.getUUID());
			if (w != null) chase(city, p, w, now);
		}
		for (var entity : city.getAllEntities()) if (entity instanceof NapoliResident cc && cc.role() == NapoliResident.Role.CARABINIERE) {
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
		else if (restrained(p) && (p.getAttachedOrElse(AT_STATION, false) || now % 20 == 0)) tickCustody(city, p);
	}

	private static void chase(ServerLevel city, ServerPlayer p, Wanted w, long now) {
        // Sample sight together with cover, then share only confirmed sightings by radio.
        if(now>=w.nextSight){var observers=carabinieri(city,p.blockPosition(),160).stream().filter(cc->!cc.isSleeping()&&!npcJailed(cc)).toList();w.visible=observers.stream().anyMatch(cc->PoliceSearch.sees(cc,p));w.covered=!w.visible&&PoliceSearch.covered(p,observers,w.position);w.nextSight=now+5;
            if(w.visible){w.lastSeen=now;w.position=p.blockPosition();w.velocity=p.getDeltaMovement();PoliceManhunt.observe(p);}
        }
        w.hidden=PoliceSearch.advance(w.hidden,w.visible,w.covered);
		List<NapoliResident> near = PoliceDispatch.team(p);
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
		if (w.grip >= 25) { arrest(city, p, w.crime, w.gravity); return; }
		if (w.hidden>=PoliceSearch.HIDE_TICKS) {
			endPursuit(p);
			title(p, "napuli.cc.lost.title", "napuli.cc.lost");
		}
	}

    static boolean restrained(ServerPlayer player) { return player.hasAttached(CUSTODY); }

    static void tickCustody(ServerLevel city, ServerPlayer p) {
        if (p.level() != city || p.getAttachedOrElse(AT_STATION, false)) {
            arriveAtPrison(city, p);
            PrisonEscort.walk(city, p);
            return;
        }
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 35, 1));
        long now = city.getGameTime();
        var progress = p.getAttachedOrCreate(CUSTODY_PROGRESS, () -> new CustodyProgress(now));
        var ride = p.getAttached(PhoneServices.TAXI);
        if (ride != null && !ride.label().equals(PhoneServices.ESCORT)) {
            PhoneServices.cancel(p, "taxi");
            ride = null;
        }
        boolean aboard = ride != null && p.getVehicle() instanceof CityVehicle vehicle && ride.id().equals(vehicle.taxiId());
        if (aboard) {
            var position = p.getVehicle().position();
            if (progress.observedPosition == null || position.subtract(progress.observedPosition).horizontalDistanceSqr() >= .5 * .5) {
                progress.observedPosition = position;
                progress.lastAdvance = now;
            }
            double distance = Math.sqrt(ride.goal().distToCenterSqr(position));
            if (distance + 1 <= progress.closest) {
                progress.closest = distance;
                progress.lastCloser = now;
            }
        }
        long timeout = Double.isInfinite(progress.closest) ? CUSTODY_PICKUP_TICKS : CUSTODY_STALL_TICKS;
        if ((now - progress.lastAdvance >= timeout && (!aboard || !RoadDriving.resolvingTraffic(p.getVehicle(), now)))
                || now - progress.lastCloser >= 1200) {
            arriveAtPrison(city, p);
            return;
        }
        if (ride == null) {
            PhoneServices.serviceRide(p, PhoneServices.ESCORT, RELEASE);
            return;
        }
        if (aboard) return;
        if (p.isPassenger()) p.stopRiding();
        if (city.getEntity(ride.id()) instanceof CityVehicle vehicle) {
            if (PhoneServices.boardTaxi(p, vehicle)) return;
            p.sendOverlayMessage(Component.literal("Raggiungi la pattuglia · " + vehicle.blockPosition().toShortString()));
        } else {
            p.sendOverlayMessage(Component.literal("Pattuglia in arrivo"));
        }
    }

    static void arriveAtPrison(ServerLevel city, ServerPlayer p) {
        if (p.getAttachedOrElse(AT_STATION, false)) return;
        var officer = PhoneServices.dismountEscort(p);
        if (p.isPassenger()) p.stopRiding();
        p.setAttached(AT_STATION, true);
        PrisonEscort.start(city, p, officer);
    }

    static void finishCustody(ServerLevel city, ServerPlayer p, BlockPos cell) {
        Integer seconds = p.getAttached(CUSTODY);
        if (seconds == null) return;
        if (!imprison(city, p, seconds, cell)) return;
        PrisonEscort.finish(city, p);
        p.removeAttached(CUSTODY);
        p.removeAttached(CUSTODY_PROGRESS);
        p.removeAttached(AT_STATION);
        title(p, "napuli.cc.jail.title", "napuli.cc.jail");
    }

    static void beginCustody(ServerPlayer p, int seconds) {
        p.setAttached(CUSTODY, seconds);
        PhoneServices.cancel(p, "taxi");
        if (p.isPassenger()) p.stopRiding();
        p.sendSystemMessage(Component.literal("Sei in manette. Raggiungi la pattuglia per il trasferimento."));
        tickCustody(p.level(), p);
    }

    static void endPursuit(ServerPlayer player) {
		WANTED.remove(player.getUUID());
        PoliceVehicles.finish(player);
		PoliceDispatch.invalidate(player.level());
	}

	static void completeInspection(ServerPlayer player) {
		arrest(player.level(), player, Crime.CONTRABAND, Crime.CONTRABAND.gravity);
	}

	private static void arrest(ServerLevel city, ServerPlayer p, Crime crime, int gravity) {
        CityCrimeEvidence.confiscate(p);
		WANTED.remove(p.getUUID());
        PoliceVehicles.finish(p);
		PoliceDispatch.invalidate(city);
		for (NapoliResident cc : carabinieri(city, p.blockPosition(), 36)) cc.getNavigation().stop();
		NapoliNotice.show(p, Component.translatable("napuli.cc.reason", Component.translatable("napuli.cc.crime." + crime.id())));
		if (gravity <= 1 && NapoliStreet.cash(p) >= FINE) {
			NapoliStreet.credit(p, -FINE,"fine");
			title(p, "napuli.cc.fine.title", "napuli.cc.fine");
			NapoliNotice.show(p, Component.translatable("napuli.cc.fine.reason", Component.translatable("napuli.cc.crime." + crime.id()), FINE));
			return;
		}
		// Confiscate weapons before the ride; the sentence starts inside the intake cell.
		for (Item weapon : new Item[] {Napuli.PISTOL, Napuli.KNIFE, Napuli.KNUCKLES, Napuli.CLUB, Napuli.SABRE, Napuli.BATON})
			for (int i = 0; i < p.getInventory().getContainerSize(); i++)
				if (p.getInventory().getItem(i).is(weapon)) { p.getInventory().setItem(i, ItemStack.EMPTY); }
        beginCustody(p, JAIL_SECONDS * Math.max(1, gravity - 1));
	}

	/** Tax refusal is explicit, and never confiscates weapons, armor or tools. */
	static boolean jailForTaxEvasion(ServerPlayer p) {
		ServerLevel city = p.level().getServer().getLevel(NapoliMap.LEVEL);
		if (city == null) {
			NapoliNotice.show(p, Component.translatable("napuli.city.unavailable"));
			return false;
		}
		NapoliMap.ensureBuilt(city);
		if (!imprison(city, p, JAIL_SECONDS)) return false;
		WANTED.remove(p.getUUID());
		title(p, "napuli.cc.jail.title", "napuli.tax.evasion");
		PoliceDispatch.invalidate(city);
		NapoliNotice.show(p, Component.translatable("napuli.tax.jailed", JAIL_SECONDS));
		return true;
	}

	private static boolean imprison(ServerLevel city, ServerPlayer p, int seconds) {
		return imprison(city, p, seconds, assignCell(city, p));
	}

	static BlockPos assignCell(ServerLevel city, ServerPlayer player) {
		var available = NapoliPrison.cells(city);
		if (!NapoliPrison.installed(city)) return available.get(player.getRandom().nextInt(available.size()));
		var usage = new HashMap<BlockPos, Integer>();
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
		for (var incident : city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of()).values()) {
			if (incident.release() != 0) usage.merge(incident.cell(), 1, Integer::sum);
		}
		var choices = new ArrayList<>(available);
		java.util.Collections.rotate(choices, player.getRandom().nextInt(choices.size()));
		choices.sort(Comparator.comparingInt(cell -> usage.getOrDefault(cell, 0)));
		for (var cell : choices) {
			city.getChunkAt(cell);
			if (PlayerNavigator.free(city, cell)) return cell;
		}
		return choices.getFirst();
	}

	private static boolean imprison(ServerLevel city, ServerPlayer p, int seconds, BlockPos cell) {
		var existing = p.getAttached(JAIL);
		GameType previous = existing == null ? p.gameMode() : existing.previous();
		if (!prisonTeleport(city, p, cell, cell.getX() < NapoliPrison.CENTER ? -90 : 90)) return false;
		long until = city.getGameTime() + 20L * seconds;
		var reservations = new HashMap<>(city.getAttachedOrElse(RESERVATIONS, Map.of()));
		reservations.values().removeIf(booking -> booking.until() <= city.getGameTime());
		reservations.put(p.getStringUUID(), new Reservation(cell, until));
		city.setAttached(RESERVATIONS, Map.copyOf(reservations));
		p.setAttached(JAIL, new Jail(until, previous, cell, seconds >= 60));
		p.removeAttached(IN_YARD);
		p.setGameMode(GameType.ADVENTURE);
		return true;
	}

	private static boolean prisonTeleport(ServerLevel city, ServerPlayer p, BlockPos pos, float yaw) {
		city.getChunkAt(pos);
		p.stopRiding();
		return p.teleportTo(city, pos.getX() + .5, pos.getY(), pos.getZ() + .5, Set.of(), yaw, 0, true);
	}

	private static void serve(ServerLevel city, ServerPlayer p, Jail j, long now) {
		if (now >= j.until()) {
			release(city, p, j);
			return;
		}
		if (p.gameMode() != GameType.ADVENTURE) p.setGameMode(GameType.ADVENTURE);
		if (p.isPassenger()) p.stopRiding();
		long left = j.until() - now;
		boolean installed = NapoliPrison.installed(city);
		boolean yard = installed && j.exercise() && left > YARD_CLOSE_LEFT && left <= YARD_OPEN_LEFT;
		if (yard) {
			if (p.level() != city || !NapoliPrison.inYard(p.blockPosition())) {
				city.getChunkAt(NapoliPrison.YARD);
				yard = PlayerNavigator.free(city, NapoliPrison.YARD) && prisonTeleport(city, p, NapoliPrison.YARD, 180);
			}
			if (yard && !p.getAttachedOrElse(IN_YARD, false)) {
				p.setAttached(IN_YARD, true);
				p.sendSystemMessage(Component.translatable("napuli.prison.yard", (left - YARD_CLOSE_LEFT + 19) / 20));
			}
		}
		if (!yard) {
			boolean inCell = installed ? NapoliPrison.inCell(j.cell(), p.blockPosition()) : p.blockPosition().distSqr(j.cell()) <= 9;
			if (p.level() != city || !inCell) prisonTeleport(city, p, j.cell(), p.getYRot());
			if (p.removeAttached(IN_YARD) != null) p.sendSystemMessage(Component.translatable("napuli.prison.roll_call"));
		}
		if (now % 20 == 0) p.sendOverlayMessage(Component.translatable(yard ? "napuli.prison.yard_time" : "napuli.cc.jail.left", (left + 19) / 20));
	}

	private static boolean release(ServerLevel city, ServerPlayer p, Jail j) {
		if (!prisonTeleport(city, p, RELEASE, 180)) return false;
		p.removeAttached(JAIL);
		p.removeAttached(IN_YARD);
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
		return release(city, p, j);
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

	/** the boys get off the scooter and end up in the cells of the Comando; the scooter is seized */
	static void jailRiders(ServerLevel level, Motorino bike, NapoliResident cc) {
		int jailed = 0;
		for (net.minecraft.world.entity.Entity e : List.copyOf(bike.getPassengers())) {
			e.stopRiding();
			if (!(e instanceof NapoliResident npc)) continue;
			var cells = NapoliPrison.cells(level);
			BlockPos cell = cells.get(Math.floorMod(nextCell++, cells.size()));
			npc.setNoAi(false);
			CityPublicOrder.detain(level,npc,"CASCO",cell);
			jailed++;
		}
		cc.getNavigation().stop();
		for (ServerPlayer p : level.getPlayers(pl -> pl.distanceToSqr(bike) < 48 * 48)) {
			NapoliNotice.show(p, Component.translatable("napuli.casco.carcere", jailed));
			title(p, "napuli.casco.carcere.title", "napuli.casco.carcere.sub");
		}
		CityEffects.sound(level,null, bike.getX(), bike.getY(), bike.getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.5f, 0.8f);
		Napuli.LOGGER.info("[cc] {} scooter boys jailed", jailed);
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
