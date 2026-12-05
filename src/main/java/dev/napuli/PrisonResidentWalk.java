package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Resident custody uses the same physical doors and interlock as the player escort. */
final class PrisonResidentWalk {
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
        if (inWing(pos)) {
            PrisonSecurity.endTransfer(city,npc);
            if(close(npc,front) || npc.position().distanceToSqr(Vec3.atBottomCenterOf(NapoliPrison.cellDoor(cell)))<1) {
                if(PrisonSecurity.cellDoor(city,cell))move(city,npc,cell);
            } else move(city,npc,front);
            return false;
        }
        if(inChamber(pos) && pos.getZ()>=NapoliPrison.VESTIBULE.getZ()){
            if(PrisonSecurity.transfer(city,npc,NapoliPrison.INNER_GATE))move(city,npc,NapoliPrison.WING);
        }else if(close(npc,NapoliPrison.LOBBY)||inChamber(pos)){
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
        }else if(inWing(pos)&&!close(npc,NapoliPrison.WING)){
            move(city,npc,NapoliPrison.WING);
        }else if(close(npc,NapoliPrison.WING)||inChamber(pos)&&pos.getZ()>NapoliPrison.VESTIBULE.getZ()){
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

    private static void move(ServerLevel city,NapoliResident npc,BlockPos goal) {
        if(!(npc.getNavigation() instanceof ResidentNavigation navigation))return;
        var target = npc.blockPosition().distSqr(goal)<32*32 && city.hasChunkAt(goal)
                ? goal : CityRoutines.localGoal(city,npc,goal);
        if(city.hasChunkAt(target))navigation.moveSmart(target,1);
    }

    private PrisonResidentWalk() {}
}
