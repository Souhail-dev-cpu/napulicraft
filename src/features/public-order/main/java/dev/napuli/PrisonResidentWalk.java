package dev.napuli;

import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/** Resident custody uses the same physical doors and interlock as the player escort. */
final class PrisonResidentWalk {
    private static final AttachmentType<Path> CUSTODY_PATH = AttachmentRegistry.create(Napuli.id("prison_resident_escort_path"));

    private static final class Path {
        BlockPos goal;
        List<BlockPos> steps = List.of();
        int next;
        long retryAt;
    }

    static boolean enter(ServerLevel city, NapoliResident npc, BlockPos cell) {
        if (!NapoliPrison.installed(city)) {
            move(city,npc,Carabinieri.RELEASE);
            return close(npc,Carabinieri.RELEASE);
        }
        var pos=npc.blockPosition();
        if(NapoliPrison.inCell(cell,pos)){
            npc.getNavigation().stop();
            return true;
        }
        var front=PrisonEscort.front(cell);
        boolean escorted = ParadeCustody.detainee(npc);
        if (inWing(pos)) {
            if (escorted && pos.equals(NapoliPrison.WING) && npc.getZ() < NapoliPrison.WING.getZ() + .38) {
                if (PrisonSecurity.transfer(city, npc, NapoliPrison.INNER_GATE)) move(city, npc, NapoliPrison.WING);
                return false;
            }
            PrisonSecurity.endTransfer(city,npc);
            var door = NapoliPrison.cellDoor(cell);
            boolean aligned = !escorted || Math.abs(npc.getZ() - door.getZ() - .5) < .02;
            boolean atFront = escorted ? npc.position().distanceToSqr(Vec3.atBottomCenterOf(front)) < .01 : close(npc, front);
            if(aligned && (atFront || npc.position().distanceToSqr(Vec3.atBottomCenterOf(door))<1)) {
                if(PrisonSecurity.cellDoor(city,cell))move(city,npc,cell);
            } else move(city,npc,front);
            return false;
        }
        // Keep the previous gate open until the detainee's body, rather than only their feet, clears it.
        double clearance = escorted ? .38 : 0;
        if(inChamber(pos) && npc.getZ()>=NapoliPrison.VESTIBULE.getZ()+clearance){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.INNER_GATE))move(city,npc,NapoliPrison.WING);
        }else if(approachingGate(npc,NapoliPrison.LOBBY,1)||inChamber(pos)){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.OUTER_GATE))move(city,npc,NapoliPrison.VESTIBULE);
        }else move(city,npc,NapoliPrison.LOBBY);
        return false;
    }

    static boolean leave(ServerLevel city, NapoliResident npc, BlockPos cell) {
        if (!NapoliPrison.installed(city) || close(npc,Carabinieri.RELEASE)) {
            PrisonSecurity.endTransfer(city,npc);
            npc.getNavigation().stop();
            return true;
        }
        var pos=npc.blockPosition();
        if(NapoliPrison.inCell(cell,pos) || pos.equals(NapoliPrison.cellDoor(cell))){
            if(PrisonSecurity.cellDoor(city,cell))move(city,npc,PrisonEscort.front(cell));
        }else if(inWing(pos)&&!approachingGate(npc,NapoliPrison.WING,-1)){
            move(city,npc,NapoliPrison.WING);
        }else if(approachingGate(npc,NapoliPrison.WING,-1)||inChamber(pos)&&pos.getZ()>NapoliPrison.VESTIBULE.getZ()){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.INNER_GATE))move(city,npc,NapoliPrison.VESTIBULE);
        }else if(inChamber(pos)){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.OUTER_GATE))move(city,npc,NapoliPrison.LOBBY);
        }else{
            PrisonSecurity.endTransfer(city,npc);
            move(city,npc,Carabinieri.RELEASE);
        }
        return false;
    }

    private static boolean inChamber(BlockPos pos) {
        return pos.getX()==NapoliPrison.CENTER && pos.getY()==NapoliPrison.GROUND
                && pos.getZ()>=NapoliPrison.OUTER_GATE.getZ() && pos.getZ()<=NapoliPrison.INNER_GATE.getZ();
    }

    private static boolean inWing(BlockPos pos) {
        return pos.getX()>=126&&pos.getX()<=146&&pos.getZ()>=NapoliPrison.WING.getZ()&&pos.getZ()<49
                && pos.getY()>=NapoliPrison.GROUND&&pos.getY()<=NapoliPrison.UPPER+4;
    }

    private static boolean close(NapoliResident npc, BlockPos pos) {
        return npc.position().distanceToSqr(Vec3.atBottomCenterOf(pos))<.45;
    }

    private static boolean approachingGate(NapoliResident npc, BlockPos pos, int direction) {
        if (!ParadeCustody.detainee(npc)) return close(npc, pos);
        var offset = npc.position().subtract(Vec3.atBottomCenterOf(pos));
        double advance = offset.z * direction;
        return Math.abs(offset.x) < .09 && Math.abs(offset.y) < .35 && advance >= -.10 && advance < .8;
    }

    private static void move(ServerLevel city,NapoliResident npc,BlockPos goal) {
        if (ParadeCustody.detainee(npc)) {
            step(city, npc, goal);
            return;
        }
        if(!(npc.getNavigation() instanceof ResidentNavigation navigation))return;
        var target = npc.blockPosition().distSqr(goal)<32*32 && city.hasChunkAt(goal)
                ? goal : CityRoutines.localGoal(city,npc,goal);
        if(city.hasChunkAt(target))navigation.moveSmart(target,1);
    }

    private static void step(ServerLevel city, NapoliResident npc, BlockPos goal) {
        var path = npc.getAttachedOrCreate(CUSTODY_PATH, Path::new);
        long now = city.getGameTime();
        if (!goal.equals(path.goal)) {
            path.goal = goal;
            path.steps = List.of();
            path.retryAt = now;
        }
        if (path.steps.isEmpty() || path.next >= path.steps.size()
                || npc.blockPosition().distSqr(path.steps.get(path.next)) > 4) {
            if (now < path.retryAt) return;
            path.retryAt = now + 10;
            path.steps = PlayerNavigator.search(city, npc.blockPosition(), goal, 4096).path();
            // Center on the current block first when changing direction into a narrow doorway.
            path.next = 0;
        }
        if (path.steps.isEmpty()) return;
        var target = Vec3.atBottomCenterOf(path.steps.get(path.next));
        var motion = PrisonEscort.motion(city, npc, target, .22);
        if (motion.lengthSqr() > 0) {
            float yaw = PrisonEscort.heading(motion, npc.getYRot());
            npc.setYRot(yaw);
            npc.setYBodyRot(yaw);
            npc.setYHeadRot(yaw);
            npc.move(MoverType.SELF, motion);
            npc.setDeltaMovement(Vec3.ZERO);
        }
        if (npc.position().distanceToSqr(target) <= .0001) path.next++;
        else if (motion.lengthSqr() == 0) path.steps = List.of();
    }

    private PrisonResidentWalk() {}
}
