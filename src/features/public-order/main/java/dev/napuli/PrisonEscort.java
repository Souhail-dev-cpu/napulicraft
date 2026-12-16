package dev.napuli;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** Walk the prisoner from the drop-off to the corridor outside their assigned cell. */
final class PrisonEscort {
    static void initialize() {} // Register persistent player data before login.
    private static final String OFFICER = "napuli_prison_escort";
    private static final int NO_PROGRESS_TICKS = 100, WALK_LIMIT_TICKS = 400, INTAKE_TICKS = 24;
    private static final AttachmentType<BlockPos> CELL = AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).copyOnDeath().buildAndRegister(Napuli.id("custody_cell"));
    private static final AttachmentType<UUID> OWNER = AttachmentRegistry.create(Napuli.id("prison_escort_owner"));
    private static final AttachmentType<Walk> WALK = AttachmentRegistry.create(Napuli.id("prison_escort_walk"));

    private static final class Walk {
        final long started;
        UUID officer;
        List<BlockPos> path = List.of();
        int next, checkpoint;
        long lastMove, nextPlan, atDoor = -1;

        Walk(long now) { started = lastMove = now; }
    }

    static BlockPos front(BlockPos cell) {
        int center = Carabinieri.RELEASE.getX();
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
        if (walk == null || !npc.getUUID().equals(walk.officer) || !Carabinieri.restrained(p) || p.level() != city || !p.isAlive())
            npc.discard();
        return true;
    }

    static void start(ServerLevel city, ServerPlayer p, NapoliResident officer) {
        var walk = p.getAttachedOrCreate(WALK, () -> new Walk(city.getGameTime()));
        if (officer != null) assign(p, walk, officer);
        p.sendSystemMessage(Component.translatable("napuli.cc.intake.follow"));
    }

    static void walk(ServerLevel city, ServerPlayer p) {
        long now = city.getGameTime();
        var walk = p.getAttachedOrCreate(WALK, () -> new Walk(now));
        var cell = p.getAttachedOrCreate(CELL, () -> Carabinieri.assignCell(city, p));
        var door = front(cell);
        if (p.isPassenger()) p.stopRiding();
        if (p.level() != city || p.blockPosition().distSqr(Carabinieri.RELEASE) > 48 * 48
                || walk.checkpoint == 0 && p.blockPosition().getZ() > NapoliPrison.LOBBY.getZ()) {
            city.getChunkAt(Carabinieri.RELEASE);
            if (!place(city, p, Vec3.atBottomCenterOf(Carabinieri.RELEASE), p.getYRot())) return;
            PrisonSecurity.endTransfer(city, p);
            walk.checkpoint = 0;
            walk.path = List.of();
            walk.lastMove = now;
        }

        if (now == walk.lastMove && walk.path.isEmpty()) city.getChunkAt(door);
        if (walk.checkpoint < 3) {
            if (now - walk.started >= WALK_LIMIT_TICKS) {
                Carabinieri.finishCustody(city, p, cell);
                return;
            }
            if (walk.checkpoint > 0) {
                city.getChunkAt(NapoliPrison.WING);
                var gate = walk.checkpoint == 1 ? NapoliPrison.OUTER_GATE : NapoliPrison.INNER_GATE;
                if (!PrisonSecurity.transfer(city, p, gate)) return;
            }
            var checkpoint = switch (walk.checkpoint) {
                case 0 -> NapoliPrison.LOBBY;
                case 1 -> NapoliPrison.VESTIBULE;
                default -> NapoliPrison.WING;
            };
            if (p.position().distanceToSqr(Vec3.atBottomCenterOf(checkpoint)) < .16) {
                walk.checkpoint++;
                walk.path = List.of();
                walk.lastMove = walk.nextPlan = now;
                if (walk.checkpoint == 3) PrisonSecurity.endTransfer(city, p);
            } else {
                follow(city, p, walk, guard(city, walk), checkpoint, 0, now);
            }
            return;
        }
        var npc = guard(city, walk);
        var atDoor = Vec3.atBottomCenterOf(door);
        float facing = cell.getX() < door.getX() ? 90 : -90;
        if (p.position().distanceToSqr(atDoor) < .35) {
            if (walk.atDoor < 0) {
                walk.atDoor = now;
                place(city, p, atDoor, facing);
                p.sendOverlayMessage(Component.translatable("napuli.cc.intake.cell"));
            }
            guideGuard(city, npc, atDoor.add(Carabinieri.RELEASE.getX() - door.getX(), 0, 0), facing);
            if (now - walk.atDoor >= INTAKE_TICKS) Carabinieri.finishCustody(city, p, cell);
            return;
        }
        int limit = WALK_LIMIT_TICKS + 220;
        if (walk.atDoor >= 0 || now - walk.lastMove >= NO_PROGRESS_TICKS || now - walk.started >= limit) {
            // Obstructions or a modified prison must not leave the player in custody indefinitely.
            if (PlayerNavigator.free(city, door) && place(city, p, atDoor, facing)) {
                if (walk.atDoor < 0 || now - walk.atDoor < INTAKE_TICKS) return;
            }
            Carabinieri.finishCustody(city, p, cell);
            return;
        }
        follow(city, p, walk, npc, door, facing, now);
    }

    private static void follow(ServerLevel city, ServerPlayer p, Walk walk, NapoliResident npc, BlockPos goal, float facing, long now) {
        if (walk.path.isEmpty() || walk.next >= walk.path.size()
                || p.blockPosition().distSqr(walk.path.get(walk.next)) > 4) {
            if (now < walk.nextPlan) return;
            walk.nextPlan = now + 12;
            var route = PlayerNavigator.search(city, p.blockPosition(), goal, 4096);
            walk.path = route.path();
            walk.next = 1;
            if (walk.next >= walk.path.size()) return;
        }
        // on the turns of the stairs the officer can be left behind: he catches up on the step just climbed
        if (npc != null && npc.distanceToSqr(p) > 3 * 3) {
            var behind = Vec3.atBottomCenterOf(walk.path.get(walk.next - 1));
            npc.setPos(behind.x, behind.y, behind.z);
        }
        var next = Vec3.atBottomCenterOf(walk.path.get(walk.next));
        var lead = Vec3.atBottomCenterOf(walk.path.get(Math.min(walk.next + 1, walk.path.size() - 1)));
        if (!guideGuard(city, npc, lead, heading(lead.subtract(next), facing))) guideGuard(city, npc, next, facing);
        if (now % 3 != 0) return;
        var step = motion(city, p, next, .58);
        if (step.lengthSqr() > 0) {
            if (!place(city, p, p.position().add(step), p.getYRot())) {
                walk.path = List.of();
                return;
            }
            walk.lastMove = now;
        }
        if (p.position().distanceToSqr(next) < .02) walk.next++;
        else if (step.lengthSqr() == 0) walk.path = List.of();
    }

    private static NapoliResident guard(ServerLevel city, Walk walk) {
        return walk.officer != null && city.getEntity(walk.officer) instanceof NapoliResident npc && npc.isAlive()
                ? npc : null;
    }

    private static void assign(ServerPlayer p, Walk walk, NapoliResident npc) {
        npc.addTag(OFFICER);
        npc.setNoAi(true);
        npc.setAttached(OWNER, p.getUUID());
        walk.officer = npc.getUUID();
    }

    private static boolean guideGuard(ServerLevel city, NapoliResident npc, Vec3 target, float facing) {
        if (npc == null) return false;
        var step = motion(city, npc, target, .22);
        float yaw = heading(step, facing);
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
        npc.move(MoverType.SELF, step);
        return step.lengthSqr() > 0 || npc.position().distanceToSqr(target) < .04;
    }

    static Vec3 motion(ServerLevel city, Entity entity, Vec3 target, double speed) {
        Vec3 offset = target.subtract(entity.position());
        double length = offset.length();
        if (length < .01) return Vec3.ZERO;
        var step = offset.scale(Math.min(speed / length, 1));
        if (free(city, entity, step)) return step;
        // the landing at the top of a ladder: first up to its level, then across; on the way down the other way round
        var first = offset.y > .02 ? new Vec3(0, Math.min(speed, offset.y), 0) : offset.y < -.02 ? new Vec3(step.x, 0, step.z) : Vec3.ZERO;
        return first.lengthSqr() > .0001 && free(city, entity, first) ? first : Vec3.ZERO;
    }

    private static boolean free(ServerLevel city, Entity entity, Vec3 step) {
        return !RealSlope.blocked(city, entity, entity.getBoundingBox().move(step));
    }

    static float heading(Vec3 movement, float defaultYaw) {
        return movement.horizontalDistanceSqr() < .0001 ? defaultYaw : (float) Math.toDegrees(Math.atan2(-movement.x, movement.z));
    }

    private static boolean place(ServerLevel city, ServerPlayer p, Vec3 target, float yaw) {
        return p.teleportTo(city, target.x, target.y, target.z, Set.of(), yaw, p.getXRot(), true);
    }

    static void finish(ServerLevel city, ServerPlayer p) {
        PrisonSecurity.endTransfer(city, p);
        var walk = p.removeAttached(WALK);
        if (walk != null && walk.officer != null && city.getEntity(walk.officer) instanceof NapoliResident npc) npc.discard();
        p.removeAttached(CELL);
    }

    private PrisonEscort() {}
}
