package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** The two sides of the entrance share the same coordinates and walking direction. */
final class PrisonCampus {
    static final ResourceKey<Level> LEVEL=ResourceKey.create(Registries.DIMENSION,Napuli.id("poggioreale"));
    static final BlockPos THRESHOLD=new BlockPos(136,64,10);
    private static final AttachmentType<Boolean> GATEHOUSE=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("prison_gatehouse"));
    private static final AttachmentType<Boolean> GATEHOUSE_DOOR=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("prison_gatehouse_door"));
    private static final AttachmentType<Boolean> EXPANDED=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("prison_campus"));
    private static final AttachmentType<Boolean> PUBLIC_GALLERY=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("prison_public_gallery"));

    static void initialize() { PrisonLife.initialize(); PrisonVisits.initialize(); }
    static boolean inside(ServerLevel level) { return level.dimension()==LEVEL; }
    static boolean gatehouse(ServerLevel city) { return city.getAttachedOrElse(GATEHOUSE,false); }
    static boolean entrance(BlockPos pos) {
        return pos.getX()>=129 && pos.getX()<=143 && pos.getZ()>=8 && pos.getZ()<=15
                && pos.getY()>=63 && pos.getY()<=73;
    }

    static boolean installEntrance(ServerLevel city) {
        if (city.getAttachedOrElse(GATEHOUSE_DOOR,false)) return true;
        if (city.dimension()!=NapoliMap.LEVEL || city.getServer().getLevel(LEVEL)==null
                || CityLifeConfig.settings.preserveExistingMap) return gatehouse(city);
        var architecture=new PrisonArchitecture(city);
        if (!gatehouse(city)) {
            architecture.gatehouse();
            city.setAttached(NapoliPrison.BUILT,true);
            city.setAttached(NapoliPrison.DOOR_FRAMES,true);
            city.setAttached(NapoliPrison.GALLERIES,true);
            city.setAttached(GATEHOUSE,true);
        }
        architecture.gatehouseDoor();
        city.setAttached(GATEHOUSE_DOOR,true);
        return true;
    }

    static void ensure(ServerLevel prison) {
        if (!inside(prison) || prison.getAttachedOrElse(PUBLIC_GALLERY,false)) return;
        if (!prison.getAttachedOrElse(EXPANDED,false)) {
            NapoliPrison.upgrade(prison);
            new PrisonArchitecture(prison).build();
            prison.setAttached(EXPANDED,true);
        }
        new PrisonArchitecture(prison).publicGallery();
        prison.setAttached(PUBLIC_GALLERY,true);
    }

    static ServerLevel tick(ServerLevel city) {
        var prison=city.getServer().getLevel(LEVEL);
        if (prison==null) return null;
        if (gatehouse(city)) for (var p:List.copyOf(city.players())) {
            if (visitor(p) && !Carabinieri.isWanted(p) && Math.abs(p.getBlockX()-136)<=1 && p.getBlockY()==64 && p.getBlockZ()==10) enter(city,p);
        }
        PrisonVisits.tick(prison);
        if (!prison.players().isEmpty()) {
            ensure(prison);
            for (var p:List.copyOf(prison.players()))
                if (visitor(p) && p.getBlockZ()<=9 && Math.abs(p.getBlockX()-136)<=1) exitVisitor(p);
            PrisonLife.tick(prison);
        }
        return prison;
    }

    static boolean visitor(ServerPlayer p) {
        return p.isAlive() && !p.isPassenger() && !Carabinieri.isJailed(p) && !Carabinieri.restrained(p);
    }

    static void enter(ServerLevel city,ServerPlayer p) {
        var prison=city.getServer().getLevel(LEVEL);
        if (prison==null) return;
        ensure(prison);
        var cell=PrisonEscort.assignedCell(p);
        if (cross(p,prison,THRESHOLD,0)) {
            PrisonEscort.finish(city,p);
            if (cell!=null) p.setAttached(PrisonEscort.CELL,cell);
            if (visitor(p)) PrisonVisitorDesk.welcome(p);
        }
    }

    /** Restore the same cell address for existing saves and dimension recovery. */
    static void resume(ServerLevel city,ServerPlayer p,BlockPos cell) {
        var prison=city.getServer().getLevel(LEVEL);
        if (prison==null) return;
        ensure(prison);
        if (cross(p,prison,cell,p.getYRot())) {
            PrisonExercise.finish(prison,p);
            PrisonRelease.finish(prison,p);
            PrisonLife.begin(p);
        }
    }

    static boolean exitVisitor(ServerPlayer p) {
        var city=p.level().getServer().getLevel(NapoliMap.LEVEL);
        if (city==null || !visitor(p)) return false;
        var prison=p.level();
        if (!cross(p,city,Carabinieri.RELEASE,180)) return false;
        PrisonVisits.depart(prison,p);
        return true;
    }

    static boolean cross(ServerPlayer p,ServerLevel world,BlockPos target,float yaw) {
        world.getChunkAt(target);
        p.stopRiding();
        return p.teleportTo(world,target.getX()+.5,target.getY(),target.getZ()+.5,Set.of(),yaw,0,true);
    }

    static boolean common(BlockPos pos) {
        int x=pos.getX(),z=pos.getZ();
        if (pos.getY()<64 || pos.getY()>68 || x<41 || x>231 || z<26 || z>127) return false;
        if (x<=119 || x>=153 || z>=78 || z==49 && (x<=121 || x>=151)) return true;
        if (z<50) return false;
        return x<=121 || x>=151 || z<=62 || x>=125 && x<=149 && z<=74;
    }

    /** Short legs keep the next waypoint in loaded chunks, even at low view distance. */
    static void returnFromRooms(ServerLevel city,ServerPlayer p) {
        int x=p.getBlockX(), z=p.getBlockZ();
        int side=x<136 ? 120 : 152;
        BlockPos target;
        if (z>=78) {
            if (z>103) target=new BlockPos(x<95 ? x<70 ? 45 : 95 : x>177 ? x>202 ? 227 : 177 : side,64,99);
            else if (Math.abs(x-side)>32) target=new BlockPos(x<136 ? x<75 ? 78 : 101 : x>197 ? 194 : 171,64,85);
            else target=new BlockPos(side,64,75);
        } else if (z>=54 && (x==120 || x==121 || x==151 || x==152)) {
            target=new BlockPos(side,64,51);
        } else if (x<=119 || x>=153) {
            var room=PrisonRoom.at(p.blockPosition());
            if (room!=null) {
                PrisonSecurity.openForPassage(city,room.door());
                target=new BlockPos(room.x,64,51);
            } else {
                int distance=Math.abs(x-136);
                int step=distance>60 ? 56 : distance>30 ? 27 : 0;
                target=new BlockPos(136+Integer.signum(x-136)*step,64,51);
            }
        } else {
            for (var door:List.of(NapoliPrison.CANTEEN_DOOR,NapoliPrison.INFIRMARY_DOOR))
                if (z>=63 && Math.abs(x-136)>1) PrisonSecurity.openForPassage(city,door);
            target=new BlockPos(136,64,51);
        }
        PrisonEscort.accompany(city,p,target);
    }

    private PrisonCampus() {}
}
