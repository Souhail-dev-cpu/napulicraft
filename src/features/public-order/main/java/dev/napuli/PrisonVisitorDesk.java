package dev.napuli;

import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

final class PrisonVisitorDesk {
    static final BlockPos VIEW=new BlockPos(136,72,52);
    private static final String PREFIX="napoli prigione ";

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root=Commands.literal("prigione").executes(c->tour(c.getSource().getPlayerOrException()));
        for (String action:List.of("visite","portineria","esci","fine","parla")) {
            root.then(Commands.literal(action).executes(c->{
                var p=c.getSource().getPlayerOrException();
                return switch (action) {
                    case "esci" -> PrisonCampus.inside(p.level()) && PrisonCampus.exitVisitor(p) ? 1
                            : CityCompanion.fail(p,"Puoi uscire dalla portineria solo da visitatore.");
                    case "fine" -> {
                        var v=PrisonVisits.find(p.level(),p.getUUID());
                        yield v==null ? CityCompanion.fail(p,"Non hai colloqui in corso.") : v.close(p.level(),"Colloquio terminato.");
                    }
                    case "parla" -> talk(p);
                    case "portineria" -> {
                        var level=destination(p);
                        if (level==null || !receive(p,level)) yield 0;
                        welcome(p);
                        yield 1;
                    }
                    default -> menu(p);
                };
            }));
        }
        for (boolean accept:new boolean[]{true,false}) {
            root.then(Commands.literal(accept ? "accetta" : "rifiuta")
                    .executes(c->PrisonVisits.answer(c.getSource().getPlayerOrException(),null,accept))
                    .then(Commands.argument("invito",StringArgument.word())
                            .executes(c->PrisonVisits.answer(c.getSource().getPlayerOrException(),StringArgument.getString(c,"invito"),accept))));
        }
        root.then(Commands.literal("visita").executes(c->menu(c.getSource().getPlayerOrException()))
                .then(Commands.argument("nome",StringArgument.word())
                        .suggests(SuggestionProviders.serverOnly((server,c,builder)->SuggestionContext.suggest(
                                Stream.concat(server.getPlayerList().getPlayers().stream().filter(PrisonVisits::available)
                                        .map(p->p.getGameProfile().name()), PrisonRoster.inmates().values().stream().map(n->"NPC_"+n)),builder)))
                        .executes(c->{
                            var p=c.getSource().getPlayerOrException();
                            var level=destination(p);
                            return level==null ? 0 : PrisonVisits.request(p,level,StringArgument.getString(c,"nome"));
                        })));
        dispatcher.register(Commands.literal("napoli").then(root));
    }

    static boolean civilian(ServerPlayer p) { return PrisonCampus.visitor(p) && !Carabinieri.isWanted(p); }

    private static ServerLevel destination(ServerPlayer p) {
        if (!civilian(p)) {
            CityCompanion.fail(p,"Per entrare come visitatore devi essere libero, a piedi e senza segnalazioni.");
            return null;
        }
        var server=p.level().getServer();
        var prison=server.getLevel(PrisonCampus.LEVEL);
        var city=server.getLevel(NapoliMap.LEVEL);
        if (prison==null || city==null) {
            CityCompanion.fail(p,"Poggioreale non è disponibile in questo mondo.");
            return null;
        }
        if (PrisonVisits.find(prison,p.getUUID())!=null) {
            CityCompanion.fail(p,"Termina prima il colloquio con /napoli prigione fine.");
            return null;
        }
        if (!PrisonCampus.inside(p.level())) NapoliMap.ensureBuilt(city);
        PrisonCampus.ensure(prison);
        return prison;
    }

    private static int tour(ServerPlayer p) {
        var prison=destination(p);
        if (prison==null || !PrisonCampus.cross(p,prison,VIEW,180)) return 0;
        p.sendSystemMessage(Component.literal("Poggioreale · Galleria panoramica. Segui il ponte per vedere le ali e il cortile."));
        welcome(p);
        return 1;
    }

    static boolean receive(ServerPlayer p,ServerLevel prison) {
        return civilian(p) && PrisonCampus.cross(p,prison,PrisonCampus.THRESHOLD,0);
    }

    static Component button(String text,String action) {
        return Component.literal("["+text+"]").withStyle(s->s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/"+(PREFIX+action).trim())));
    }

    static void welcome(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("Portineria · ").append(button("Visite","visite"))
                .append(" ").append(button("Panorama","")).append(" ").append(button("Esci","esci")));
    }

    private static int menu(ServerPlayer p) {
        if (!civilian(p)) return CityCompanion.fail(p,"Il registro delle visite è riservato ai civili.");
        var prison=p.level().getServer().getLevel(PrisonCampus.LEVEL);
        if (prison==null) return CityCompanion.fail(p,"Carcere non disponibile.");
        var rows=new ArrayList<CompanionBoard.Entry>();
        var v=PrisonVisits.find(prison,p.getUUID());
        if (v!=null) {
            if (v.met() && v.npc) rows.add(new CompanionBoard.Entry("Parla con "+v.name,"Chiedi come sta.",PREFIX+"parla"));
            rows.add(new CompanionBoard.Entry(v.pending() ? "Annulla richiesta" : "Termina colloquio",v.name,PREFIX+"fine"));
        } else {
            for (var target:prison.players()) {
                if (!PrisonVisits.available(target) || PrisonVisits.find(prison,target.getUUID())!=null) continue;
                String name=target.getGameProfile().name();
                rows.add(new CompanionBoard.Entry(name,"Amici e familiari · Invia una richiesta di visita.",PREFIX+"visita "+name));
            }
            if (rows.isEmpty()) rows.add(new CompanionBoard.Entry("Visite a giocatori","Nessun giocatore disponibile al momento.",""));
            PrisonRoster.inmates().forEach((id,name)->{
                if (PrisonVisits.find(prison,id)==null)
                    rows.add(new CompanionBoard.Entry(name+" · Detenuto NPC","Prenota un posto in sala colloqui.",PREFIX+"visita NPC_"+name));
            });
            rows.add(new CompanionBoard.Entry("Galleria panoramica","Osserva i reparti, il cortile e i laboratori.",PREFIX.trim()));
        }
        if (p.level()==prison) rows.add(new CompanionBoard.Entry("Esci","Ritorna al portone di Napoli.",PREFIX+"esci"));
        return CityCompanion.show(p,"prigione","Poggioreale · Visite",rows);
    }

    private static int talk(ServerPlayer p) {
        var v=PrisonVisits.find(p.level(),p.getUUID());
        if (v==null || !v.npc || !v.met() || !inBooths(p.blockPosition()) || !v.visitor.equals(p.getUUID()))
            return CityCompanion.fail(p,"Attendi il detenuto davanti al vetro.");
        var actor=p.level().getEntity(v.inmate);
        if (actor==null || actor.distanceToSqr(p)>36) return CityCompanion.fail(p,"Avvicinati al tuo posto.");
        var lines=List.of("Grazie di essere venuto. Mi mancavano le notizie di casa.",
                "Oggi ho dato una mano in refettorio. Mi tiene occupato fino all’appello.",
                "In biblioteca mi hanno consigliato un libro su Napoli. Quando esco ci facciamo un giro sul lungomare?",
                "Salutami tutti a casa. La prossima volta raccontami del quartiere.");
        p.sendSystemMessage(Component.literal(v.name+" · "+lines.get(v.nextLine(lines.size()))+" ")
                .append(button("Continua","parla")).append(" ").append(button("Saluta","fine")));
        return 1;
    }

    static boolean interact(ServerPlayer p,BlockPos pos,InteractionHand hand) {
        if (!civilian(p) || hand!=InteractionHand.MAIN_HAND || pos.distToCenterSqr(p.position())>36) return false;
        if (inBooths(p.blockPosition()) && pos.getZ()==37) {
            var v=PrisonVisits.find(p.level(),p.getUUID());
            if (v!=null && v.npc) talk(p);
            else menu(p);
            return true;
        }
        if (pos.getZ()==12 && pos.getY()==66 && (pos.getX()==131 || pos.getX()==141)
                || pos.getZ()==50 && pos.getY()==73 && (pos.getX()==131 || pos.getX()==141)) {
            if (pos.getY()==66 && pos.getX()==141) tour(p);
            else menu(p);
            return true;
        }
        return false;
    }

    static boolean inBooths(BlockPos pos) {
        return PrisonRoom.at(pos)==PrisonRoom.VISITS && pos.getZ()<37 && pos.getY()>=64 && pos.getY()<=68;
    }

    static boolean publicArea(ServerPlayer p) {
        var pos=p.blockPosition();
        int x=pos.getX(), y=pos.getY(), z=pos.getZ();
        if (y>=72 && y<=76 && x>=44 && x<=228 && z>=42 && z<=61) return true;
        if (x>=125 && x<=147 && y>=64 && y<=68 && z>=9 && z<=12) return true;
        var v=PrisonVisits.find(p.level(),p.getUUID());
        return v!=null && !v.pending() && v.visitor.equals(p.getUUID()) && inBooths(pos);
    }

    private PrisonVisitorDesk() {}
}
