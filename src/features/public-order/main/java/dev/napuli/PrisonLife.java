package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

final class PrisonLife {
    private static final AttachmentType<Long> START=AttachmentRegistry.<Long>builder()
            .persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("prison_day_start"));
    private static final AttachmentType<Integer> DONE=AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("prison_jobs_paid"));
    private static final AttachmentType<Shift> WORK=AttachmentRegistry.create(Napuli.id("prison_work"));
    private static final AttachmentType<Long> CARE=AttachmentRegistry.create(Napuli.id("prison_care"));
    private static final AttachmentType<PrisonWalk> STAFF_EXIT=AttachmentRegistry.create(Napuli.id("prison_staff_exit"));
    private record Shift(PrisonRoom room,int next,long ready) {}

    static void initialize() { PrisonRoster.initialize(); }

    static void begin(ServerPlayer p) {
        p.getAttachedOrCreate(START,()->p.level().getGameTime());
    }

    static boolean freeTime(ServerPlayer p,long now) {
        return now>=p.getAttachedOrElse(START,0L)+80;
    }

    static void end(ServerPlayer p) {
        p.removeAttached(START);
        p.removeAttached(DONE);
        p.removeAttached(WORK);
        p.removeAttached(CARE);
        p.removeAttached(STAFF_EXIT);
    }

    static void tick(ServerLevel city) {
        PrisonRoster.tick(city);
        if (city.getGameTime()%5!=0) return;
        for (var p:city.players()) {
            if (!PrisonExercise.onBreak(p) && !p.isCreative()) continue;
            var current=PrisonRoom.at(p.blockPosition());
            if (current!=null && current.staff && !p.isCreative()) {
                if (!p.hasAttached(STAFF_EXIT)) say(p,"Zona riservata. Torna in galleria.");
                PrisonSecurity.openForPassage(city,current.door());
                p.getAttachedOrCreate(STAFF_EXIT,PrisonWalk::new).step(city,p,current.at(0,-2));
            } else p.removeAttached(STAFF_EXIT);
            for (var r:PrisonRoom.values()) {
                if (r.door().distToCenterSqr(p.position())>5) continue;
                if (!r.staff || p.isCreative() || current==r)
                    PrisonSecurity.openForPassage(city,r.door());
            }
            for (var door:List.of(NapoliPrison.CANTEEN_DOOR,NapoliPrison.INFIRMARY_DOOR))
                if (door.distToCenterSqr(p.position())<=5) PrisonSecurity.openForPassage(city,door);
        }
    }

    static boolean use(ServerLevel city,ServerPlayer p,BlockPos pos,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || pos.distToCenterSqr(p.position())>36) return false;
        boolean inmate=Carabinieri.isJailed(p) && PrisonExercise.onBreak(p);
        if (!inmate && !p.isCreative()) return false;
        var r=PrisonRoom.at(pos);
        var lower=pos.atY(64);
        if (lower.equals(NapoliPrison.CANTEEN_DOOR) || lower.equals(NapoliPrison.INFIRMARY_DOOR))
            return PrisonSecurity.openForPassage(city,lower);
        if (r!=null && r.door().equals(lower)) {
            if (r.staff && !p.isCreative() && PrisonRoom.at(p.blockPosition())!=r)
                say(p,"Accesso riservato al personale di turno.");
            else {
                PrisonSecurity.openForPassage(city,lower);
                say(p,r.name+" · "+help(r));
            }
            return true;
        }
        if (!inmate || !PrisonCampus.common(p.blockPosition())) return false;
        if (r==null) {
            if (pos.getZ()>=64 && pos.getZ()<=73 && pos.getX()>=125 && pos.getX()<=149) {
                if (pos.getX()<134 && p.getBlockX()<134) care(p,true);
                else if (pos.getX()>140 && p.getBlockX()>140) care(p,false);
                else say(p,"Infermeria a est, distribuzione pasti a ovest.");
                return true;
            }
            return false;
        }
        if (r.staff || PrisonRoom.at(p.blockPosition())!=r) return false;
        if (r.stations.length!=0) {
            work(p,r,pos);
            return true;
        }
        switch(r) {
            case DINING -> care(p,true);
            case LIBRARY -> say(p,List.of("Dante · Nel mezzo del cammin di nostra vita mi ritrovai per una selva oscura.",
                    "Leopardi · Sempre caro mi fu quest’ermo colle, e questa siepe…",
                    "Manzoni · Quel ramo del lago di Como, che volge a mezzogiorno…").get(Math.floorMod(pos.getX()+pos.getZ(),3)));
            case MUSIC -> CityEffects.sound(city,null,pos,net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP.value(),
                    net.minecraft.sounds.SoundSource.BLOCKS,.8f,(float)Math.pow(2,(pos.getX()-r.x)/12.0));
            case RECREATION -> say(p,pos.getX()<r.x ? "Scacchi · Come si muove il cavallo? Controlla il tavolo di fronte."
                    : "Scacchi · Due caselle in linea e una di lato. Il cavallo può saltare gli altri pezzi.");
            case FITNESS -> {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED,200,0));
                say(p,"Riscaldamento completato · 10 secondi di corsa.");
            }
            default -> say(p,help(r));
        }
        return true;
    }

    private static void care(ServerPlayer p,boolean food) {
        long now=p.level().getGameTime();
        if (now<p.getAttachedOrElse(CARE,0L)) { say(p,"Attendi il prossimo turno di servizio."); return; }
        if (food) p.getFoodData().eat(8,.7f);
        else p.heal(6);
        p.setAttached(CARE,now+200);
        say(p,food ? "Pasto del giorno · Pasta e fagioli, pane e frutta." : "Visita completata · Medicazione e riposo.");
    }

    static String help(PrisonRoom r) {
        return switch (r) {
            case KITCHEN -> "Lava gli ingredienti, cuoci il pasto e consegnalo al barile.";
            case WORKSHOP -> "Prendi il legno dal barile, usa il banco e raccogli gli scarti nella compostiera.";
            case LAUNDRY -> "Lava nel calderone, usa il telaio e riponi la biancheria nel barile.";
            case DINING -> "Chiedi il pasto al banco.";
            case LIBRARY -> "Scegli un volume dagli scaffali per leggerne un passo.";
            case SCHOOL -> "Lezione di oggi · Orientamento al lavoro. Puoi provare tre mestieri nell’ala ovest.";
            case CHAPEL -> "Un momento di silenzio prima dell’appello.";
            case VISITS -> "I colloqui si svolgono ai due lati del vetro.";
            case ART -> "Laboratorio di disegno · Prova a riprodurre la pianta del cortile.";
            case MUSIC -> "Suona le note lungo la tastiera.";
            case FITNESS -> "Usa la panca per il riscaldamento.";
            case RECREATION -> "Partita di scacchi ai tavoli.";
            default -> "Riservato al personale.";
        };
    }

    private static void work(ServerPlayer p,PrisonRoom r,BlockPos at) {
        int mask=1<<r.ordinal(),done=p.getAttachedOrElse(DONE,0);
        if ((mask&done)!=0) { say(p,"Hai già concluso questo turno."); return; }
        var task=p.getAttached(WORK);
        int next=task!=null && task.room==r ? task.next : 0;
        long now=p.level().getGameTime();
        if (task!=null && now<task.ready) { say(p,"Lavorazione in corso…"); return; }
        if (!p.level().getBlockState(at).is(r.stations[next])) { say(p,help(r)); return; }
        if (++next<r.stations.length) {
            p.setAttached(WORK,new Shift(r,next,now+30));
            say(p,next+"/3 · "+help(r));
        } else {
            p.removeAttached(WORK);
            p.setAttached(DONE,done|mask);
            NapoliStreet.credit(p,5,"income",r.name);
            say(p,"Turno concluso · "+r.name+" · Compenso 5 €");
        }
    }

    static void say(ServerPlayer p,String line) { p.sendSystemMessage(Component.literal(line)); }
    private PrisonLife() {}
}
