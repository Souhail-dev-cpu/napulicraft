package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A reservation belongs to this server and expires on disconnect. The sentence always keeps running. */
final class PrisonVisits {
    private static final AttachmentType<List<PrisonVisits>> BOOKINGS=AttachmentRegistry.create(Napuli.id("prison_visits"));
    private static final AttachmentType<Long> NEXT_REQUEST=AttachmentRegistry.create(Napuli.id("prison_visit_request"));
    private static final int REQUEST=30*20, TRAVEL=90*20, MEETING=60*20;
    private static final PrisonRoom ROOM=PrisonRoom.VISITS;

    final UUID visitor,inmate;
    final String name;
    final boolean npc;
    final UUID token=UUID.randomUUID();
    private int booth=-1;
    private long expires;
    private boolean met;
    private int line;
    int nextLine(int count) { return Math.floorMod(line++,count); }

    private PrisonVisits(ServerPlayer guest,UUID inmate,String name,boolean npc) {
        this.visitor=guest.getUUID();
        this.inmate=inmate;
        this.name=name;
        this.npc=npc;
        expires=guest.level().getGameTime()+REQUEST;
    }

    static void initialize() {}
    boolean pending() { return booth<0; }
    boolean met() { return met; }
    private BlockPos seat(boolean publicSide) { return ROOM.at(2*booth-2,publicSide ? 13 : 9); }

    static PrisonVisits find(ServerLevel prison,UUID person) {
        for (var v:prison.getAttachedOrElse(BOOKINGS,List.of()))
            if (v.visitor.equals(person) || v.inmate.equals(person)) return v;
        return null;
    }

    static boolean available(ServerPlayer p) {
        return PrisonCampus.inside(p.level()) && p.isAlive() && Carabinieri.isJailed(p)
                && Carabinieri.jailSecondsLeft(p)>24 && !PrisonRelease.active(p);
    }

    static boolean visiting(ServerPlayer p) {
        var v=find(p.level(),p.getUUID());
        return v!=null && !v.pending() && p.getUUID().equals(v.inmate);
    }

    static BlockPos npcSeat(ServerLevel prison,UUID npc) {
        var v=find(prison,npc);
        return v==null || !v.npc || v.pending() ? null : v.seat(false);
    }

    static int request(ServerPlayer guest,ServerLevel prison,String choice) {
        var players=prison.getServer().getPlayerList();
        var target=players.getPlayerByName(choice);
        var resident=PrisonRoster.inmates().entrySet().stream()
                .filter(e->choice.equalsIgnoreCase(e.getValue()) || choice.equalsIgnoreCase("NPC_"+e.getValue()))
                .findFirst().orElse(null);
        boolean npc=resident!=null && (target==null || choice.startsWith("NPC_"));
        if (!npc && (target==null || target==guest || !available(target)))
            return CityCompanion.fail(guest,"Il detenuto non è disponibile. Controlla l’elenco dei colloqui.");
        var id=npc ? resident.getKey() : target.getUUID();
        if (find(prison,guest.getUUID())!=null || find(prison,id)!=null)
            return CityCompanion.fail(guest,"C’è già una richiesta o un colloquio in corso.");
        if (!npc && guest.getAttachedOrElse(NEXT_REQUEST,0L)>prison.getGameTime())
            return CityCompanion.fail(guest,"Attendi qualche secondo prima di inviare un’altra richiesta.");
        var v=new PrisonVisits(guest,id,npc ? resident.getValue() : target.getGameProfile().name(),npc);
        if (!PrisonVisitorDesk.receive(guest,prison)) return 0;
        prison.getAttachedOrCreate(BOOKINGS,ArrayList::new).add(v);
        if (npc) return v.start(prison,guest);
        guest.setAttached(NEXT_REQUEST,prison.getGameTime()+100);
        target.sendSystemMessage(Component.literal(guest.getGameProfile().name()+" è in portineria e vorrebbe vederti. Hai 30 secondi. ")
                .append(PrisonVisitorDesk.button("Accetta","accetta "+v.token)).append(" ")
                .append(PrisonVisitorDesk.button("Rifiuta","rifiuta "+v.token)));
        guest.sendSystemMessage(Component.literal("Richiesta inviata a "+v.name+". Attendi la risposta in portineria. ")
                .append(PrisonVisitorDesk.button("Annulla","fine")));
        return 1;
    }

    static int answer(ServerPlayer p,String token,boolean accept) {
        var prison=p.level();
        var v=find(prison,p.getUUID());
        if (v==null || !v.pending() || !v.inmate.equals(p.getUUID()) || token!=null && !v.token.toString().equals(token)
                || prison.getGameTime()>=v.expires) return CityCompanion.fail(p,"Nessuna richiesta valida.");
        if (!accept) return v.close(prison,"Richiesta di colloquio rifiutata.");
        var guest=prison.getServer().getPlayerList().getPlayer(v.visitor);
        if (!available(p) || guest==null || guest.level()!=prison || !PrisonVisitorDesk.civilian(guest))
            return v.close(prison,"Colloquio non più disponibile.");
        return v.start(prison,guest);
    }

    private int start(ServerLevel prison,ServerPlayer guest) {
        var occupied=new boolean[3];
        for (var other:prison.getAttachedOrElse(BOOKINGS,List.of())) if (!other.pending()) occupied[other.booth]=true;
        for (int i=0;i<occupied.length;i++) if (!occupied[i]) { booth=i; break; }
        if (pending() || !PrisonCampus.cross(guest,prison,seat(true),0)) {
            close(prison,"Nessuna postazione disponibile. Riprova tra poco.");
            return 0;
        }
        expires=prison.getGameTime()+TRAVEL;
        guest.sendSystemMessage(Component.literal("Posto "+(booth+1)+" · Attendi "+name+" davanti al vetro. ")
                .append(PrisonVisitorDesk.button("Termina","fine")));
        var target=prison.getServer().getPlayerList().getPlayer(inmate);
        if (target!=null) target.sendSystemMessage(Component.literal("Segui l’agente fino alla sala colloqui. ")
                .append(PrisonVisitorDesk.button("Termina","fine")));
        return 1;
    }

    /** Once the yard gate has been crossed, take the inmate to the secure side on foot. */
    static void guide(ServerLevel prison,ServerPlayer p) {
        var v=find(prison,p.getUUID());
        if (v==null || v.pending() || v.met || !v.inmate.equals(p.getUUID())) return;
        var pos=p.blockPosition();
        int x=pos.getX(),z=pos.getZ();
        if (ROOM==PrisonRoom.at(pos) || Math.abs(x-ROOM.x)<=1 && z>=49 && z<=53) {
            PrisonSecurity.openForPassage(prison,ROOM.door());
            if (PrisonEscort.accompany(prison,p,v.seat(false))) {
                PrisonEscort.finish(prison,p);
                v.arrived(prison);
            }
        } else if (z>=49 && z<=53 || NapoliPrison.inYard(pos)) {
            int waypoint=x<73 ? 77 : x<91 ? 95 : x<131 ? 136 : x<165 ? 170 : ROOM.x;
            PrisonEscort.accompany(prison,p,new BlockPos(waypoint,64,51));
        } else if (PrisonRoom.at(pos)!=null) {
            var room=PrisonRoom.at(pos);
            PrisonSecurity.openForPassage(prison,room.door());
            PrisonEscort.accompany(prison,p,room.at(0,-3));
        } else PrisonCampus.returnFromRooms(prison,p);
    }

    private void arrived(ServerLevel prison) {
        met=true;
        expires=prison.getGameTime()+MEETING;
        var players=prison.getServer().getPlayerList();
        var guest=players.getPlayer(visitor);
        if (guest==null) return;
        var message=Component.literal("Colloquio iniziato · ")
                .append(npc ? "Clicca sul vetro per parlare con "+name+". " : "Parlate con la chat di prossimità. ")
                .append(PrisonVisitorDesk.button("Termina","fine"));
        guest.sendSystemMessage(message);
        var target=players.getPlayer(inmate);
        if (target!=null) target.sendSystemMessage(message);
    }

    static void tick(ServerLevel prison) {
        var entries=prison.getAttached(BOOKINGS);
        if (entries==null || entries.isEmpty()) return;
        var players=prison.getServer().getPlayerList();
        for (var v:List.copyOf(entries)) {
            var guest=players.getPlayer(v.visitor);
            var target=players.getPlayer(v.inmate);
            if (guest==null || guest.level()!=prison || !PrisonVisitorDesk.civilian(guest)
                    || !v.npc && (target==null || target.level()!=prison || !target.isAlive() || !Carabinieri.isJailed(target)
                    || Carabinieri.jailSecondsLeft(target)<=0 || v.pending() && !available(target))) {
                v.close(prison,"Colloquio annullato. Uno dei partecipanti non è più disponibile.");
            } else if (prison.getGameTime()>=v.expires) {
                v.close(prison,v.pending() ? "Richiesta scaduta." : v.met ? "Tempo di visita terminato." : "Tempo di attesa terminato.");
            } else if (!v.pending()) {
                if (!PrisonVisitorDesk.inBooths(guest.blockPosition()) || v.met && target!=null && PrisonRoom.at(target.blockPosition())!=ROOM)
                    v.close(prison,"Colloquio terminato.");
                else if (v.npc && !v.met && prison.getEntity(v.inmate) instanceof NapoliResident n && PrisonWalk.near(n,v.seat(false)))
                    v.arrived(prison);
                else if (v.met && prison.getGameTime()%20==0) {
                    long left=(v.expires-prison.getGameTime()+19)/20;
                    if (target!=null) left=Math.min(left,Carabinieri.jailSecondsLeft(target));
                    guest.sendOverlayMessage(Component.literal("Colloquio con "+v.name+" · "+left+" s"));
                }
            }
        }
    }

    int close(ServerLevel prison,String reason) {
        prison.getAttached(BOOKINGS).remove(this);
        var players=prison.getServer().getPlayerList();
        var guest=players.getPlayer(visitor);
        var target=players.getPlayer(inmate);
        if (target!=null) {
            if (!pending() && !met && PrisonExercise.onBreak(target)) PrisonEscort.finish(prison,target);
            target.sendSystemMessage(Component.literal(reason));
        }
        if (guest!=null) {
            if (!pending() && guest.level()==prison && PrisonCampus.visitor(guest))
                PrisonVisitorDesk.receive(guest,prison);
            var message=Component.literal(reason);
            if (guest.level()==prison) message.append(" ").append(PrisonVisitorDesk.button("Portineria","visite"))
                    .append(" ").append(PrisonVisitorDesk.button("Esci","esci"));
            guest.sendSystemMessage(message);
        }
        if (prison.getAttached(BOOKINGS).isEmpty()) prison.removeAttached(BOOKINGS);
        return 1;
    }

    static void depart(ServerLevel prison,ServerPlayer p) {
        var v=find(prison,p.getUUID());
        if (v!=null) v.close(prison,"Il visitatore ha lasciato il carcere.");
    }
}
