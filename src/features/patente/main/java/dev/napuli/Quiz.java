package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** True or false: ten statements instead of the thirty of the real exam, one mistake allowed instead of three, five minutes. */
public final class Quiz {
    static final int QUESTIONS = 10, ERRORS = 1, SECONDS = 300;
    record Q(String text, boolean yes) {}
    private static Q v(String t) { return new Q(t, true); } private static Q f(String t) { return new Q(t, false); }
    static final List<Q> ALL = List.of(
        v("Il triangolo con la punta in basso obbliga a dare la precedenza."), v("Allo STOP ci si ferma sempre, anche se non arriva nessuno."), v("Con il giallo fisso ci si ferma, se si riesce a farlo in sicurezza."), v("In città il limite è di norma 50 km/h."), v("In autostrada, quando piove, il limite scende da 130 a 110 km/h."), v("Sulle strade extraurbane secondarie il limite è di norma 90 km/h."),
        v("Un neopatentato in autostrada non può superare i 100 km/h per i primi tre anni."), v("Chi ha la patente da meno di tre anni non può bere neanche un bicchiere prima di guidare."), v("Per gli altri conducenti il tasso alcolemico deve restare sotto 0,5 grammi per litro... o meglio zero."), v("Sull'asfalto bagnato bisogna aumentare la distanza di sicurezza."), v("Se la velocità raddoppia, lo spazio di frenata diventa circa quattro volte più lungo."), v("A un incrocio senza segnali si dà la precedenza a chi viene da destra."),
        v("Il casco va allacciato anche per tragitti brevissimi."), v("Ai pedoni che attraversano sulle strisce si dà la precedenza."), v("Le cinture sono obbligatorie anche per chi siede dietro."), v("La prima revisione dell'auto si fa dopo quattro anni, poi ogni due."), v("Sul ghiaccio conviene frenare dolcemente e usare marce alte."), v("Quando arriva un'ambulanza con la sirena bisogna lasciarle libero il passaggio."), v("L'assicurazione di responsabilità civile è obbligatoria per circolare."), v("Le strisce blu indicano la sosta a pagamento."), v("Le strisce gialle indicano posti riservati."),
        v("Un segnale tondo con il bordo rosso di solito indica un divieto."), v("Un segnale tondo blu con la freccia indica un obbligo di direzione."), v("Un triangolo con la punta in alto segnala un pericolo."), v("In una rotatoria con il dare precedenza all'ingresso, passa prima chi è già dentro."), v("Di notte le luci si accendono anche nelle strade illuminate."), v("Il veicolo fermo per guasto fuori città si segnala con il triangolo."), v("Prima di aprire la portiera si guarda se arriva qualcuno."),
        f("Con il rosso si può svoltare a destra se non arriva nessuno."), f("In doppia fila si può sostare, basta mettere le quattro frecce."), f("Si può tenere il telefono in mano se si va piano."), f("In città il clacson si può usare per salutare gli amici."), f("A un incrocio passa per primo chi suona per primo."), f("La freccia serve solo se dietro c'è qualcuno."), f("Si può sorpassare in curva su una strada stretta a doppio senso, se si va veloci."), f("Quando c'è traffico, la corsia dei bus la possono usare tutti."), f("In retromarcia bastano i sensori: non serve guardare."), f("Il passeggero del motorino può stare senza casco."),
        f("Chi ha fretta può superare la striscia continua per sorpassare."), f("Il limite di 50 km/h in città di notte non vale."), f("Su un cinquantino si può andare in tre se il terzo è un bambino."), f("Se si accende la spia rossa dell'olio si può arrivare comodamente a casa."), f("Con la nebbia gli abbaglianti fanno vedere meglio."), f("Le gomme lisce tengono di più sul bagnato."), f("Nella ZTL attiva si può entrare se il giro è breve."), f("Il giallo lampeggiante obbliga sempre a fermarsi."), f("La domenica si può parcheggiare davanti a un passo carrabile."), f("L'alcol migliora i riflessi di chi è abituato."),
        f("Un bambino piccolo può viaggiare in braccio sul sedile davanti."), f("Se il passaggio a livello si sta chiudendo, conviene accelerare."), f("Sul marciapiede si può parcheggiare se resta lo spazio per una persona."), f("Il giubbotto catarifrangente serve soltanto agli operai."));

    // ---------------------------------------------------------------- the sheet
    /** marks: 0 to come, 1 right, 2 wrong; result 0 going on, 1 passed, 2 failed */
    public record View(int at, int wrong, int seconds, int result, String text, String remark, List<Integer> marks) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("quiz_patente"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.at); b.writeVarInt(v.wrong); b.writeVarInt(v.seconds); b.writeVarInt(v.result); b.writeUtf(v.text); b.writeUtf(v.remark); b.writeVarInt(v.marks.size()); for (int i : v.marks) b.writeVarInt(i); }, b -> { int at = b.readVarInt(), wrong = b.readVarInt(), left = b.readVarInt(), result = b.readVarInt(); var text = b.readUtf(); var remark = b.readUtf(); int n = Math.min(40, b.readVarInt()); var l = new ArrayList<Integer>(); for (int i = 0; i < n; i++) l.add(b.readVarInt()); return new View(at, wrong, left, result, text, remark, l); });
        @Override public Type<View> type() { return TYPE; }
    }
    public record Answer(boolean yes) implements CustomPacketPayload { public static final Type<Answer> TYPE = new Type<>(Napuli.id("quiz_risposta")); static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.of((b, v) -> b.writeBoolean(v.yes), b -> new Answer(b.readBoolean())); @Override public Type<Answer> type() { return TYPE; } }
    static final class Sheet {
        final List<Q> asked = new ArrayList<>(); final List<Integer> marks = new ArrayList<>(); final long from; int at, wrong, result; String remark = "";
        Sheet(Random dice, long now) { from = now; var yes = new ArrayList<>(ALL.stream().filter(Q::yes).toList()); var no = new ArrayList<>(ALL.stream().filter(q -> !q.yes()).toList()); Collections.shuffle(yes, dice); Collections.shuffle(no, dice); int k = 4 + dice.nextInt(3); asked.addAll(yes.subList(0, k)); asked.addAll(no.subList(0, QUESTIONS - k)); Collections.shuffle(asked, dice); for (int i = 0; i < QUESTIONS; i++) marks.add(0); }
        int left(long now) { return (int) Math.max(0, SECONDS - (now - from) / 20); }
        void answer(boolean yes, long now) {
            if (result != 0) return; if (left(now) == 0) { result = 2; remark = "Tempo scaduto."; return; } var q = asked.get(at); boolean ok = q.yes == yes; marks.set(at, ok ? 1 : 2); if (!ok) wrong++; remark = ok ? "Giusto." : "Sbagliato: era " + (q.yes ? "vero" : "falso") + ".";
            if (wrong > ERRORS) { result = 2; return; } if (++at >= QUESTIONS) { at = QUESTIONS - 1; result = 1; }
        }
        View view(long now) { return new View(at, wrong, left(now), result, asked.get(at).text, remark, List.copyOf(marks)); }
    }
    static final Map<UUID, Sheet> OPEN = new HashMap<>();
    static void start(ServerPlayer p) { var s = new Sheet(new Random(p.getRandom().nextLong()), p.level().getGameTime()); OPEN.put(p.getUUID(), s); show(p, s); }
    private static void show(ServerPlayer p, Sheet s) { if (ServerPlayNetworking.canSend(p, View.TYPE)) ServerPlayNetworking.send(p, s.view(p.level().getGameTime())); }
    static void answer(ServerPlayer p, boolean yes) { var s = OPEN.get(p.getUUID()); if (s == null) return; s.answer(yes, p.level().getGameTime()); if (s.result != 0) { OPEN.remove(p.getUUID()); Patente.theory(p, s.result == 1); } show(p, s); }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC); PayloadTypeRegistry.serverboundPlay().register(Answer.TYPE, Answer.CODEC); ServerPlayNetworking.registerGlobalReceiver(Answer.TYPE, (a, c) -> answer(c.player(), a.yes));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> OPEN.remove(h.player.getUUID()));
    }
    private Quiz() {}
}
