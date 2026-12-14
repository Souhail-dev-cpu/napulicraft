package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Resident custody uses the same physical doors and interlock as the player escort. */
final class PrisonResidentWalk {
    private static final AttachmentType<PrisonWalk> CUSTODY_PATH = AttachmentRegistry.create(Napuli.id("prison_resident_escort_path"));

    static boolean enter(ServerLevel city, NapoliResident npc, BlockPos cell) {
        if (PrisonCampus.gatehouse(city)) {
            var desk=new BlockPos(cell.getX()<136 ? 132 : 140,64,11+NapoliPrison.CELLS.indexOf(cell)%3);
            move(city,npc,desk);
            return close(npc,desk);
        }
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
        if (inWing(pos)) {
            if (pos.equals(NapoliPrison.WING) && npc.getZ() < NapoliPrison.WING.getZ() + .38) {
                if (PrisonSecurity.transfer(city, npc, NapoliPrison.INNER_GATE)) move(city, npc, NapoliPrison.WING);
                return false;
            }
            PrisonSecurity.endTransfer(city,npc);
            var door = NapoliPrison.cellDoor(cell);
            boolean aligned = Math.abs(npc.getZ() - door.getZ() - .5) < .02;
            boolean atFront = PrisonWalk.near(npc,front);
            if(aligned && (atFront || npc.position().distanceToSqr(Vec3.atBottomCenterOf(door))<1)) {
                if(PrisonSecurity.cellDoor(city,cell))move(city,npc,cell);
            } else move(city,npc,front);
            return false;
        }
        // Keep the previous gate open until the detainee's body, rather than only their feet, clears it.
        double clearance = .38;
        if(inChamber(pos) && npc.getZ()>=NapoliPrison.VESTIBULE.getZ()+clearance){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.INNER_GATE))move(city,npc,NapoliPrison.WING);
        }else if(approachingGate(npc,NapoliPrison.LOBBY,1)||inChamber(pos)){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.OUTER_GATE))move(city,npc,NapoliPrison.VESTIBULE);
        }else move(city,npc,NapoliPrison.LOBBY);
        return false;
    }

    static boolean leave(ServerLevel city, NapoliResident npc, BlockPos cell) {
        if (PrisonCampus.gatehouse(city)) {
            move(city,npc,Carabinieri.RELEASE);
            return close(npc,Carabinieri.RELEASE);
        }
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
        var offset = npc.position().subtract(Vec3.atBottomCenterOf(pos));
        double advance = offset.z * direction;
        return Math.abs(offset.x) < .09 && Math.abs(offset.y) < .35 && advance >= -.10 && advance < .8;
    }

    private static void move(ServerLevel city,NapoliResident npc,BlockPos goal) {
        if (ParadeCustody.detainee(npc) || NapoliPrison.grounds(npc.blockPosition())) {
            npc.getNavigation().stop();
            npc.getAttachedOrCreate(CUSTODY_PATH, PrisonWalk::new).step(city,npc,goal);
        } else if (npc.getNavigation() instanceof ResidentNavigation navigation) {
            var target = CityRoutines.localGoal(city,npc,goal);
            if (city.hasChunkAt(target)) navigation.moveSmart(target,1);
        }
    }

    private PrisonResidentWalk() {}
}
