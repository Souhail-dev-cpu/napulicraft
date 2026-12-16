package dev.napuli;

import static dev.napuli.NapoliHouseholds.Activity.*;
import static dev.napuli.PrisonRoom.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;

/** Temporary actors have a stable identity per post. Only occupied, ticking sectors run shifts. */
final class PrisonRoster {
    private static final String TAG="napuli_prison_roster";
    private static final AttachmentType<PrisonWalk> PATH=AttachmentRegistry.create(Napuli.id("prison_staff_path"));
    static final List<BlockPos> BEDS=NapoliPrison.CELLS.subList(4,10);
    private record Stop(BlockPos at,NapoliHouseholds.Activity action) {}
    private record Job(String name,NapoliResident.Role role,int interval,int offset,List<Stop> stops,UUID id) {
        Job(String name,NapoliResident.Role role,int interval,int offset,Stop... stops) {
            this(name,role,interval,offset,List.of(stops),UUID.nameUUIDFromBytes(("napuli:prison/"+name).getBytes(StandardCharsets.UTF_8)));
        }
    }
    private static final List<Job> JOBS=roster();
    static void initialize() {}
    static boolean actor(NapoliResident npc) { return npc.entityTags().contains(TAG); }

    static java.util.Map<UUID,String> inmates() {
        var result=new java.util.LinkedHashMap<UUID,String>();
        for (var job:JOBS) if (job.role==NapoliResident.Role.PASSERBY)
            result.put(job.id,job.name.split(" · ")[0]);
        return result;
    }

    private static Stop post(int x,int z) { return new Stop(new BlockPos(x,64,z),WORK); }
    private static Stop inside(PrisonRoom r,int x,int d,NapoliHouseholds.Activity action) { return new Stop(r.at(x,d),action); }

    private static List<Job> roster() {
        var list=new ArrayList<Job>();
        var guard=NapoliResident.Role.CARABINIERE;
        var worker=NapoliResident.Role.SHIFT_WORKER;
        var inmate=NapoliResident.Role.PASSERBY;
        for(var r:PrisonRoom.values()) {
            var activity=switch(r) {
                case KITCHEN -> COOK;
                case LAUNDRY -> WASH;
                case SCHOOL, LIBRARY -> STUDY;
                case DINING, MESS -> SET_TABLE;
                case BARRACKS, LOUNGE -> REST;
                default -> WORK;
            };
            var role=r.staff ? guard : worker;
            String name=switch(r) {
                case KITCHEN -> "Rosa · Capocuoca";
                case LIBRARY -> "Anna · Bibliotecaria";
                case SCHOOL -> "Cesare · Insegnante";
                case WORKSHOP -> "Sandro · Falegname";
                case LAUNDRY -> "Nunzia · Lavanderia";
                case DINING -> "Vito · Distribuzione pasti";
                default -> (r.staff ? "Agente · " : "Addetto · ")+r.name;
            };
            list.add(new Job(name,role,180,r.ordinal(),inside(r,-3,3,activity),inside(r,3,3,activity),
                    inside(r,2,7,CLEAN),inside(r,-2,7,activity)));
        }
        // Opposite shifts leave a guard in each gallery while colleagues eat and rest.
        for(int i=0;i<2;i++) {
            list.add(new Job("Agente "+(i==0 ? "Esposito" : "Russo"),guard,1500,4*i,
                    post(54,51),post(88,51),post(105,51),post(69,51),inside(MESS,2,8,EAT),
                    inside(BARRACKS,3,8,REST),inside(BARRACKS,3,8,SLEEP),inside(MESS,-2,8,EAT)));
            list.add(new Job("Agente "+(i==0 ? "Costa" : "Romano"),guard,1500,4*i,
                    post(215,51),post(179,51),post(158,51),post(192,51),inside(OFFICE,-3,7,WORK),
                    inside(LOUNGE,2,8,EAT),inside(LOUNGE,2,8,REST),inside(OFFICE,2,8,WORK)));
        }
        list.add(new Job("Agente Ferrara · Cortili",guard,280,0,post(119,51),post(120,81),post(152,81),post(152,51)));
        list.add(new Job("Agente Vitale · Reparto",guard,240,0,post(136,20),post(136,39)));
        list.add(new Job("Lidia · Infermiera",worker,180,0,post(142,66),new Stop(new BlockPos(142,64,70),CARE)));
        list.add(new Job("Mario · Orti",worker,320,0,post(100,91),post(114,91),post(114,93),post(100,93)));
        list.add(new Job("Pietro · Manutenzione",worker,320,1,post(158,91),post(170,91),post(170,93),post(158,93)));
        for(int i=0;i<6;i++) {
            int k=i%3-1;
            var west=i<3;
            var job=west ? List.of(KITCHEN,LAUNDRY,WORKSHOP).get(i) : List.of(PrisonRoom.SCHOOL,LIBRARY,FITNESS).get(i-3);
            var breakRoom=west ? DINING : RECREATION;
            list.add(new Job(List.of("Gino","Alfredo","Vincenzo","Antonio","Bruno","Franco").get(i)+" · Detenuto",
                    inmate,1000,i,inside(job,k,7,west ? WORK : STUDY),inside(job,k,12,WORK),
                    inside(breakRoom,k,8,west ? EAT : PLAY),post(west ? 117 : 156,51+k),
                    inside(job,k,8,WORK),inside(breakRoom,k,12,SOCIAL)));
        }
        return List.copyOf(list);
    }

    static void tick(ServerLevel city) {
        long time=city.getOverworldClockTime();
        for (var job:JOBS) {
            var stop=job.stops.get(Math.floorMod(time/job.interval+job.offset,job.stops.size()));
            var cell=job.role==NapoliResident.Role.PASSERBY ? BEDS.get(job.offset) : null;
            if (cell!=null) {
                int clock=Math.floorMod(time,24000);
                if (clock>=13000 && clock<22500) stop=new Stop(cell,SLEEP);
                else if (clock>=11200 || clock>=5500 && clock<6900)
                    stop=inside(DINING,job.offset-3,job.offset<3 ? 8 : 13,EAT);
            }
            var appointment=cell==null ? null : PrisonVisits.npcSeat(city,job.id);
            if (appointment!=null) stop=new Stop(appointment,SOCIAL);
            var target=stop.at;
            var entity=city.getEntity(job.id);
            // A temporary resident in a non-ticking border chunk cannot walk into the visitor's sector.
            // Retire that representation before creating the same roster identity at the supervised entrance.
            if (appointment!=null && entity instanceof NapoliResident n && actor(n) && city.getGameTime()%20==0
                    && !city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(n.blockPosition()))
                    && city.players().stream().noneMatch(p->p.distanceToSqr(n)<48*48)) {
                n.discard();
                continue;
            }
            if (entity==null && city.getGameTime()%20==0 && city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(target))
                    && PlayerNavigator.free(city,target)) {
                var npc=NapoliResident.create(city,job.role,appointment==null ? target : VISITS.at(0,2),180);
                npc.addTag(TAG);
                npc.setUUID(job.id);
                npc.setNoAi(true);
                npc.setCustomName(Component.literal(job.name));
                if (city.addFreshEntity(npc)) entity=npc;
            }
            if (!(entity instanceof NapoliResident npc) || !npc.isAlive() || !city.hasChunkAt(target)) continue;
            if (PrisonWalk.near(npc,target)) {
                if (appointment!=null) {
                    npc.setYRot(180);
                    npc.setYBodyRot(180);
                    npc.setYHeadRot(180);
                }
                if (city.getGameTime()%20==0) {
                    npc.setActivity(stop.action);
                    if (job.role!=NapoliResident.Role.CARABINIERE) {
                        var item=switch (stop.action) {
                            case COOK,EAT,SET_TABLE -> Items.BREAD;
                            case STUDY -> Items.BOOK;
                            case WORK -> Items.PAPER;
                            default -> Items.AIR;
                        };
                        if (!npc.getMainHandItem().is(item)) npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));
                    }
                }
                continue;
            }
            var from=PrisonRoom.at(npc.blockPosition());
            var to=PrisonRoom.at(target);
            if (cell!=null && from==null && (target.equals(cell) || npc.getBlockZ()<51 && Math.abs(npc.getBlockX()-136)<12)) {
                target=cellRoute(city,npc,cell,target);
            } else if (from!=to) {
                if (from!=null) {
                    PrisonSecurity.openForPassage(city,from.door());
                    target=from.at(0,-3);
                } else if (to!=null) {
                    if (Math.abs(npc.getBlockX()-to.x)>3) target=to.at(0,-3);
                    else PrisonSecurity.openForPassage(city,to.door());
                }
            }
            if (Math.abs(npc.getBlockX()-target.getX())>40) {
                // A trip between the two outer wings can exceed the navigator's 48-block radius.
                int lane=Math.floorDiv(npc.getBlockX(),24)*24;
                target=new BlockPos(lane+(target.getX()>npc.getBlockX() ? 32 : -8),64,51);
            }
            npc.setActivity(COMMUTE);
            npc.getAttachedOrCreate(PATH,PrisonWalk::new).step(city,npc,target);
        }
    }

    /** At night the residents use their own cell doors and the same yard gate as the escort. */
    private static BlockPos cellRoute(ServerLevel city,NapoliResident npc,BlockPos cell,BlockPos target) {
        var pos=npc.blockPosition();
        var gate=NapoliPrison.YARD_GATE;
        var door=NapoliPrison.cellDoor(cell);
        boolean atCell=NapoliPrison.inCell(cell,pos) || door.equals(pos);
        if (target.equals(cell)) {
            if (pos.getZ()>=50 && Math.abs(pos.getX()-136)>2) return gate.south(2);
            if (pos.getZ()>=48) {
                PrisonSecurity.openForPassage(city,gate);
                return gate.north(3);
            }
            if (!atCell && door.distToCenterSqr(npc.position())>4) return PrisonEscort.front(cell);
            PrisonSecurity.cellDoor(city,cell);
            return cell;
        }
        if (atCell) {
            PrisonSecurity.cellDoor(city,cell);
            return PrisonEscort.front(cell);
        }
        if (pos.getZ()<47) return gate.north(2);
        PrisonSecurity.openForPassage(city,gate);
        return gate.south(3);
    }

    static void talk(ServerPlayer p,NapoliResident npc) {
        var r=PrisonRoom.at(npc.blockPosition());
        if (npc.getBlockZ()>=64 && npc.getBlockX()>=141 && npc.getBlockX()<=149) {
            PrisonLife.say(p,"Lidia · Per una medicazione usa il lettino in infermeria.");
            return;
        }
        PrisonLife.say(p,npc.getName().getString()+" · "+(r!=null ? PrisonLife.help(r)
                : "Dal cortile vai a ovest per lavorare, a est per studiare. Al richiamo segui la scorta."));
    }

    private PrisonRoster() {}
}
