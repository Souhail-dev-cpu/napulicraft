package dev.napuli;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Custody advances only when the player physically reaches the next checkpoint. */
final class PrisonEscort {
    static void initialize() { EscortStep.register(); }
    private static final String OFFICER = "napuli_prison_escort";
    private static final int INTAKE_TICKS = 24;
    static final AttachmentType<BlockPos> CELL = AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).copyOnDeath().buildAndRegister(Napuli.id("custody_cell"));
    private static final AttachmentType<UUID> OWNER = AttachmentRegistry.create(Napuli.id("prison_escort_owner"));
    private static final AttachmentType<Walk> WALK = AttachmentRegistry.create(Napuli.id("prison_escort_walk"));

    private static final class Walk {
        UUID officer;
        final PrisonWalk path = new PrisonWalk(), guard = new PrisonWalk();
        final Set<BlockPos> unavailable = new HashSet<>();
        int checkpoint;
        long lastMove, pauseUntil, stalledSince = -1, waitingForOfficer = -1;
        BlockPos previous, approach;
        Walk(long now) { lastMove = now; }
    }

    static BlockPos front(BlockPos cell) {
        int center = NapoliPrison.CENTER;
        return new BlockPos(center + Integer.signum(cell.getX() - center), cell.getY(), cell.getZ());
    }

    static boolean officer(NapoliResident npc) { return npc.entityTags().contains(OFFICER); }

    static BlockPos assignedCell(ServerPlayer p) { return p.getAttached(CELL); }

    static boolean inWing(ServerPlayer p) {
        var walk = p.getAttached(WALK);
        return Carabinieri.restrained(p) && walk != null && walk.checkpoint >= 3;
    }

    static boolean tickOfficer(NapoliResident npc, ServerLevel city) {
        if (!officer(npc)) return false;
        var owner = npc.getAttached(OWNER);
        var p = owner == null ? null : city.getServer().getPlayerList().getPlayer(owner);
        var walk = p == null ? null : p.getAttached(WALK);
        if (walk == null || !npc.getUUID().equals(walk.officer) || !(Carabinieri.restrained(p) || Carabinieri.isJailed(p))
                || p.level() != city || !p.isAlive())
            release(npc);
        return true;
    }

    /** Walk a short section past a blocked road before calling another patrol. Keep the assigned cell. */
    static BlockPos bypass(ServerLevel city, ServerPlayer p, NapoliResident officer) {
        var walk=p.getAttachedOrCreate(WALK, () -> new Walk(city.getGameTime()));
        if (officer!=null) assign(p,walk,officer);
        var here=PrisonWalk.floor(city,p);
        var gate=PrisonCampus.ENTRANCE;
        var ahead=CityRoutes.streets(here,gate,null).stream()
                .filter(at -> at.distSqr(here)>=16*16 && at.distSqr(here)<=40*40)
                .findFirst().orElse(gate);
        var path=PlayerNavigator.walking(city,here,ahead,2048).path();
        p.sendSystemMessage(Component.translatable("napuli.cc.intake.bypass"));
        return path.isEmpty() ? here : path.get(Math.min(path.size()-1,24));
    }

    static void start(ServerLevel city, ServerPlayer p, NapoliResident officer) {
        var walk = p.getAttachedOrCreate(WALK, () -> new Walk(city.getGameTime()));
        if (officer != null) assign(p, walk, officer);
        p.sendSystemMessage(Component.translatable("napuli.cc.intake.follow"));
    }

    static void walk(ServerLevel city, ServerPlayer p) {
        long now = city.getGameTime();
        var walk = p.getAttachedOrCreate(WALK, () -> new Walk(now));
        if (PrisonCampus.gatehouse(city)) {
            if (follow(city,p,walk,guard(city,p,walk),PrisonCampus.ENTRANCE)) PrisonCampus.enter(city,p);
            return;
        }
        var cell = p.getAttachedOrCreate(CELL, () -> Carabinieri.assignCell(city, p));
        if (p.isPassenger()) p.stopRiding();
        boolean installed = NapoliPrison.installed(city);
        if (!installed && (p.level() != city || p.blockPosition().distSqr(PrisonCampus.gate(city)) > 48*48)) {
            // Old maps without a detention wing still use the original holding cells.
            Carabinieri.legacyAdmission(city,p,cell);
            return;
        }
        if (p.level() != city) return;
        var pos = p.blockPosition();
        if (walk.previous == null) {
            city.getChunkAt(cell);
            city.getChunkAt(front(cell));
            if (installed) {
                for (int x : new int[]{129,143}) for (int z : new int[]{16,32,48})
                    city.getChunk(x>>4,z>>4);
                if (NapoliPrison.inCell(cell,pos) || pos.equals(NapoliPrison.cellDoor(cell))) walk.checkpoint = 5;
                else if (NapoliPrison.grounds(pos) && pos.getZ() >= NapoliPrison.WING.getZ()) walk.checkpoint = 3;
                else if (pos.getX()==NapoliPrison.CENTER && pos.getZ()>=NapoliPrison.OUTER_GATE.getZ())
                    walk.checkpoint = pos.getZ() >= NapoliPrison.VESTIBULE.getZ() ? 2 : 1;
            } else walk.checkpoint = 3;
        }
        if (!pos.equals(walk.previous)) {
            walk.previous = pos;
            walk.lastMove = now;
            walk.stalledSince = -1;
        }
        if (installed && now-walk.lastMove > 100) {
            // A damaged door or a builder's obstruction must never cause a jump through a wall.
            if (walk.checkpoint >= 3 && !pos.equals(NapoliPrison.cellDoor(cell))) {
                walk.unavailable.add(cell);
                var other = Carabinieri.alternateCell(city,p,walk.unavailable);
                if (other != null) {
                    p.setAttached(CELL,other);
                    walk.checkpoint = 3;
                    walk.lastMove = now;
                    return;
                }
            }
            if (walk.stalledSince < 0) walk.stalledSince = now;
            if (now%40==0) p.sendOverlayMessage(Component.translatable("napuli.prison.blocked"));
            if (Carabinieri.servedUnderGuard(city,p,now-walk.stalledSince)) return;
        }
        var guard = guard(city,p,walk);
        if (walk.checkpoint < 3) {
            if (walk.checkpoint > 0) {
                var gate = walk.checkpoint == 1 ? NapoliPrison.OUTER_GATE : NapoliPrison.INNER_GATE;
                if (!PrisonSecurity.transfer(city,p,gate)) return;
            }
            var goal = switch (walk.checkpoint) {
                case 0 -> NapoliPrison.LOBBY;
                case 1 -> NapoliPrison.VESTIBULE;
                default -> NapoliPrison.WING;
            };
            if (walk.checkpoint == 0 && pos.distSqr(goal) > 40*40) {
                // A failed ride can continue on foot in loaded, walkable sections.
                if (walk.approach == null || PrisonWalk.near(p,walk.approach) || now-walk.lastMove > 60 && now%40==0) {
                    var path = PlayerNavigator.walking(city,PrisonWalk.floor(city,p),goal,2500).path();
                    walk.approach = path.size()>1 ? path.get(Math.min(path.size()-1,24)) : null;
                }
                if (walk.approach != null) follow(city,p,walk,guard,walk.approach);
                return;
            }
            if (now < walk.pauseUntil || !follow(city,p,walk,guard,goal)) return;
            walk.checkpoint++;
            walk.lastMove = now;
            if (walk.checkpoint == 1) {
                walk.pauseUntil = now+INTAKE_TICKS;
                p.sendSystemMessage(Component.translatable("napuli.prison.booking",NapoliPrison.number(cell)));
            }
            if (walk.checkpoint == 3) PrisonSecurity.endTransfer(city,p);
            return;
        }
        var front = front(cell);
        if (walk.checkpoint == 3) {
            if (!installed && !PlayerNavigator.free(city,front)) {
                Carabinieri.legacyAdmission(city,p,cell);
                return;
            }
            if (!follow(city,p,walk,guard,front)) return;
            walk.checkpoint++;
            walk.pauseUntil = now + INTAKE_TICKS;
            p.sendOverlayMessage(Component.translatable("napuli.cc.intake.cell"));
        }
        if (now < walk.pauseUntil) return;
        if (!installed && !PlayerNavigator.free(city,cell)) {
            Carabinieri.legacyAdmission(city,p,cell);
            return;
        }
        if (installed && !PrisonSecurity.cellDoor(city,cell)) return;
        walk.checkpoint = 5;
        if (enterCell(city,p,cell)) Carabinieri.finishCustody(city,p,cell);
    }

    private static boolean follow(ServerLevel city,ServerPlayer p,Walk walk,NapoliResident guard,BlockPos goal) {
        var arrived = walk.path.step(city,p,goal);
        if (guard == null) return arrived;
        // The driver can get out on the opposite side of the car. Never close an intake gate behind them.
        var target = arrived || goal.distToCenterSqr(p.position())<16 ? goal : walk.path.lead();
        boolean together = walk.guard.step(city,guard,target);
        if (!arrived || together || !NapoliPrison.installed(city) && guard.distanceToSqr(p)<9) {
            walk.waitingForOfficer=-1;
            return arrived;
        }
        long now = city.getGameTime();
        if (walk.waitingForOfficer<0) walk.waitingForOfficer=now;
        if (now-walk.waitingForOfficer>60) {
            // A stranded temporary escort is relieved by a local officer on the next tick.
            release(guard);
            walk.officer=null;
            walk.waitingForOfficer=-1;
        }
        return false;
    }

    static boolean accompany(ServerLevel city, ServerPlayer player, BlockPos goal) {
        var walk = player.getAttachedOrCreate(WALK, () -> new Walk(city.getGameTime()));
        return follow(city,player,walk,guard(city,player,walk),goal);
    }

    static boolean fetch(ServerLevel city,ServerPlayer p,BlockPos cell) {
        var walk=p.getAttachedOrCreate(WALK,()->new Walk(city.getGameTime()));
        var front=front(cell);
        if (walk.officer==null || !(city.getEntity(walk.officer) instanceof NapoliResident current && current.isAlive())) {
            var post=front.south(5);
            if (!PlayerNavigator.free(city,post)) post=front.north(3);
            if (!PlayerNavigator.free(city,post)) post=front.relative(net.minecraft.core.Direction.SOUTH);
            if (!PlayerNavigator.free(city,post)) return false;
            var agent=NapoliResident.create(city,NapoliResident.Role.CARABINIERE,post,180);
            agent.setCustomName(Component.translatable("napuli.prison.guard"));
            assign(p,walk,agent);
            if (!city.addFreshEntity(agent)) return false;
        }
        var agent=(NapoliResident)city.getEntity(walk.officer);
        if (!walk.guard.step(city,agent,front)) return false;
        agent.getLookControl().setLookAt(p,40,40);
        return true;
    }

    static boolean leaveCell(ServerLevel city,ServerPlayer p,BlockPos cell) {
        var walk=p.getAttached(WALK);
        return walk!=null && walk.path.step(city,p,front(cell));
    }

    static boolean enterCell(ServerLevel city,ServerPlayer p,BlockPos cell) {
        var walk=p.getAttachedOrCreate(WALK,()->new Walk(city.getGameTime()));
        var agent=guard(city,p,walk);
        if (agent!=null) walk.guard.step(city,agent,front(cell));
        return walk.path.step(city,p,cell);
    }

    private static NapoliResident guard(ServerLevel city, ServerPlayer p, Walk walk) {
        if (walk.officer != null && city.getEntity(walk.officer) instanceof NapoliResident npc && npc.isAlive()) return npc;
        if (!NapoliPrison.installed(city)) return null;
        var at = p.blockPosition();
        for (var option : java.util.List.of(at.south(),at.north(),at.west(),at.east())) {
            if (!PlayerNavigator.free(city,option)) continue;
            var npc = NapoliResident.create(city,NapoliResident.Role.CARABINIERE,option,180);
            npc.setCustomName(Component.translatable("napuli.prison.guard"));
            assign(p,walk,npc);
            if (city.addFreshEntity(npc)) return npc;
        }
        return null;
    }

    private static void assign(ServerPlayer p, Walk walk, NapoliResident npc) {
        npc.addTag(OFFICER);
        npc.setNoAi(true);
        npc.setAttached(OWNER, p.getUUID());
        walk.officer = npc.getUUID();
    }

    private static void release(NapoliResident npc) {
        npc.removeTag(OFFICER);
        npc.removeAttached(OWNER);
        if (!ServiceReturn.recall(npc)) npc.discard();
    }

    static void endWalk(ServerLevel city, ServerPlayer p) {
        var walk = p.removeAttached(WALK);
        if (walk != null && walk.officer != null && city.getEntity(walk.officer) instanceof NapoliResident npc) release(npc);
    }

    static void finish(ServerLevel city, ServerPlayer p) {
        PrisonSecurity.endTransfer(city, p);
        endWalk(city,p);
        p.removeAttached(CELL);
    }

    private PrisonEscort() {}
}
