package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The two newsrooms: they take the same facts and tell them in their own way. Pure text, the same on every computer. */
public final class PressWriter {
    public static final int GOLFO = 0, VICOLO = 1;
    public static final String[] NAMES = {"Il Golfo", "Il Vicolo"};
    public static final String[] MOTTOS = {"Quotidiano indipendente di Napoli e del suo mare", "'A voce d''o popolo, ogni matina"};

    public record Story(String desk, String stamp, String title, String where, boolean located, int x, int z) {
        static Story of(String line) {
            var p = line.split("[|]", 4);
            if (p.length < 4) return null;
            var at = p[3].replace("X", "").replace("Z", "").trim().split("\\s+");
            if (p[3].startsWith("X ") && at.length == 2) try {
                int x = Integer.parseInt(at[0]), z = Integer.parseInt(at[1]);
                return new Story(p[0], p[1], p[2], near(x, z), true, x, z);
            } catch (NumberFormatException ignored) {}
            return new Story(p[0], p[1], p[2], p[3], false, 0, 0);
        }
    }
    /** kicker = the line above the title, summary = the lines below it */
    public record Article(String desk, String stamp, String kicker, String title, String summary, List<String> body, String photo, String caption, String by, Story story) {}

    static String near(int x, int z) {
        String name = "Napoli";
        double best = Double.MAX_VALUE;
        for (var p : NapoliAtlas.PLACES) {
            double d = Math.hypot(p.x() - x, p.z() - z);
            if (d < best) { best = d; name = p.name().split(" · ")[0]; }
        }
        return name;
    }

    private static int pick(long seed, int salt, int n) {
        long h = (seed * 31 + salt) * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        return (int) Math.floorMod(h ^ h >>> 32, (long) n);
    }
    private static final String[][] SIGNATURES = {{"di Livia Serra", "di Corrado Amitrano", "di Ottavia Ruocco", "di Fabio Di Meglio"}, {"'e Peppino 'o Lungo", "'e Donna Carmela", "'e Totonno d''a Sanità", "'e Nunzia Capuozzo"}};

    /** all the articles of an edition, the most important first */
    public static List<Article> articles(int paper, CityPress news) {
        var out = new ArrayList<Article>();
        for (var line : news.stories()) {
            var s = Story.of(line);
            if (s != null) out.add(write(paper, s, news.seed() + s.title().hashCode() * 7L + s.x()));
        }
        out.sort(java.util.Comparator.comparingInt((Article a) -> weight(paper, a.story())));
        int fresh = 0;
        for (var a : out) if (!a.desk().equals("Quartieri") && !a.desk().equals("Comune")) fresh++;
        int slot = 0;
        for (var a : daily(paper, news.seed(), news.day(), fresh > 4 ? 3 : 5)) {
            out.add(Math.min(out.size(), fresh == 0 && slot == 0 ? 0 : Math.max(2, fresh) + slot * 2), a);
            slot++;
        }
        return List.copyOf(out);
    }

    /** the big match, when there is one today */
    public static Article match(int paper, CityPress news) {
        String s = news.sport();
        if (!s.startsWith("Napoli - ")) return new Article("Sport", news.clock(), "Serie A", paper == VICOLO ? "Oggi nun se joca: che ce mettimmo a ffà?" : "Giornata di riposo per gli azzurri",
                paper == VICOLO ? "'O divano è pronto, manca sulo 'a partita." : "Allenamento al mattino, squadra al completo.", List.of(paper == VICOLO ? "Senza partita 'a città pare cchiù granna. 'E mugliere so' cuntente, 'e mariti guardano 'o muro." : "Il gruppo lavora in vista della prossima gara. La classifica e i risultati sono in questa pagina."), "stadio", "Il Maradona a porte chiuse", SIGNATURES[paper][1], null);
        String[] p = s.substring(9).split("  ", 2);
        String rival = p[0], state = p.length > 1 ? p[1] : "";
        boolean pop = paper == VICOLO, over = state.startsWith("finale");
        String title, sum;
        if (over) {
            var goals = state.replace("finale ", "").split(" - ");
            int a = Integer.parseInt(goals[0].trim()), b = Integer.parseInt(goals[1].trim());
            title = a > b ? (pop ? "Azzurre 'e core: " + a + " a " + b + ", " + rival + " a casa cu 'o mandulino" : "Il Napoli vince: " + a + "-" + b + " contro " + rival) : a == b ? (pop ? "Pareggio! 'O palo ce deve ancora 'na spiegazione" : "Napoli e " + rival + " si dividono la posta: " + a + "-" + b) : pop ? "Avimmo perzo, ma ll'arbitro steva guardanno 'o Vesuvio" : "Serata amara: " + rival + " passa " + b + "-" + a;
            sum = a > b ? (pop ? "Clacson, bandiere e nu motorino cu quatto perzone." : "Festa al Maradona e nelle piazze fino a tarda sera.") : pop ? "Dimane se ne parla d''o barbiere." : "Le parole del dopo gara: «Ripartiamo dal gioco».";
        } else if (state.equals("in corso")) { title = pop ? "Zitte tutte quante: sta jucanno 'o Napule!" : "Napoli - " + rival + ", si gioca adesso"; sum = pop ? "Si sentite nu strillo, è gol. Si sentite dduje, è traversa." : "Diretta in televisione e per radio."; }
        else { title = pop ? "Stasera " + rival + ": mettite 'e birre 'nfrisco" : "Il Napoli ospita " + rival; sum = (pop ? "Se joca " : "Calcio d'inizio ") + state + "."; }
        return new Article("Sport", news.clock(), "Stadio Maradona", title, sum, List.of(pop ? "'A curva canta 'a tre ore primma. Chi tene 'o core debole se vedesse 'e cartune animate." : "Fuorigrotta si riempie già dal pomeriggio. Bar e circoli trasmettono la partita, la radio racconta ogni azione minuto per minuto.",
                pop ? "'O mister nun ha ditto niente, ma 'o cugino d''o magazziniere ha ditto tutto cose." : "La formazione sarà annunciata poco prima del fischio d'inizio. Attesi rallentamenti intorno a Piazzale Tecchio."), "stadio", "Il Maradona", SIGNATURES[paper][1], null);
    }

    private static int weight(int paper, Story s) {
        String t = s.title();
        if (t.startsWith("Incendio")) return 1;
        if (t.startsWith("In volo")) return 0;
        if (t.startsWith("Rogo spento")) return 2;
        if (s.desk().equals("Meteo")) return 3;
        if (t.startsWith("Fermat")) return paper == VICOLO ? 1 : 4;
        if (t.startsWith("Record")) return 5;
        if (s.desk().equals("Strade")) return paper == VICOLO ? 4 : 7;
        if (s.desk().equals("Comune")) return paper == VICOLO ? 8 : 6;
        return 9;
    }

    static Article write(int paper, Story s, long seed) {
        boolean pop = paper == VICOLO;
        String t = s.title(), where = s.where(), photo = "vicoli", caption = where;
        String kicker = s.desk(), title = t, summary = "";
        var body = new ArrayList<String>();
        if (t.startsWith("Incendio")) {
            photo = "incendio"; kicker = "Emergenza a " + where; caption = "Le squadre al lavoro in zona " + where;
            title = pop ? "'O ffuoco! Paura " + at(where) : "Incendio " + at(where) + ", scattano i soccorsi";
            summary = pop ? "Fumo 'a tutte parte e sirene ca nun fernesceno cchiù. 'E pumpiere stanno arrivanno." : "L'allarme alle " + hour(s) + ". I Vigili del fuoco raggiungono la zona, area da evitare.";
            body.add(pop ? "'A primma a vedé 'o ffummo è stata 'na signora affacciata 'o balcone. Doppo tre minute 'a strada era chiena 'e gente c''o telefono mmano." : "La segnalazione è partita da alcuni passanti che hanno visto il fumo alzarsi oltre i tetti. La sala operativa ha inviato subito un'autopompa con due uomini a bordo.");
            body.add(pop ? "«Stàteve luntano e facite passà 'o camion», allucca 'o capo squadra. E pe' na vota tutte quante stanno a sentì." : "Per fermare le fiamme sono pronti anche l'elicottero con la benna e il Canadair, che in caso di necessità pescano l'acqua direttamente dal Golfo.");
            body.add(pop ? "Si tenite 'e panne spase, trasitele. Ve ringraziate dimane." : "Si raccomanda di tenere chiuse le finestre e di lasciare libero il passaggio ai mezzi di soccorso.");
        } else if (t.startsWith("In volo")) {
            photo = "canadair"; kicker = "L'incendio visto dal cielo"; caption = "Il Canadair in azione sul Golfo";
            title = pop ? "Arriva 'o Canadair: tutta Napule cu 'e uocchie 'ncielo" : "Canadair ed elicottero in volo sul rogo";
            summary = pop ? "Se scénne dint''o mare, se regne 'e acqua e torna. 'E guagliune sbattevano 'e mmane." : "Lanci d'acqua a ripetizione " + at(where) + " mentre la squadra lavora da terra.";
            body.add(pop ? "'O rumore se senteva fino 'a Sanità. Primma l'elicottero c''o secchio appiso, doppo 'o Canadair giallo e russo, vascio vascio ncopp''e palazze." : "L'aereo ha fatto il pieno d'acqua in mare e ha scaricato sul fronte delle fiamme. L'elicottero ha continuato la spola con la benna, indicando alla squadra a terra i punti ancora caldi.");
            body.add(pop ? "«Aggio visto 'o pilota ca me salutava», giura nu criaturo 'e sett'anne. Nuje ce credimmo." : "L'operazione è coordinata dal capo squadra sul posto. L'area resta chiusa fino al termine della bonifica.");
        } else if (t.startsWith("Rogo spento")) {
            photo = "incendio"; kicker = "Pericolo scampato"; caption = "Le ultime operazioni di bonifica";
            title = pop ? "Ffuoco stutato: bravi 'e pumpiere!" : "Spento l'incendio " + at(where);
            summary = pop ? "Applause d''e balcune e cafè pavato pe' tutta 'a squadra." : "Intervento concluso alle " + hour(s) + ". Nessun ferito, in corso le ultime verifiche.";
            body.add(pop ? "Quanno l'urdema fiamma s'è stutata, d''o terzo piano hanno accumminciato a sbattere 'e mmane. 'O barista ha purtato 'e cafè 'ncopp''a guantiera." : "La squadra ha avuto ragione delle fiamme dopo l'azione combinata da terra e dal cielo. Tutti i residenti sono potuti rientrare.");
            body.add(pop ? "«È 'o mestiere nuosto», dice 'o capo. E se n'è ghiuto senza manco 'na fotografia." : "I tecnici restano sul posto per escludere nuovi focolai. Le cause sono ancora da chiarire.");
        } else if (t.startsWith("Squadra richiamata")) {
            photo = "incendio"; kicker = "Vigili del fuoco"; title = pop ? "Allarme rientrato, 'e pumpiere tornano â caserma" : "Verifica sospesa, la squadra rientra";
            summary = pop ? "Tanto fummo e poco arrusto." : "Nessun pericolo per i residenti della zona.";
            body.add(pop ? "Quaccheduno ha visto 'o fummo e ha chiammato. Meglio na telefonata 'e cchiù ca una 'e meno." : "La squadra è stata richiamata prima della fine del sopralluogo. In caso di nuove segnalazioni l'intervento riprenderà.");
        } else if (t.startsWith("Buca") ) {
            photo = "cantiere"; kicker = "Viabilità"; caption = "Transenne e operai al lavoro";
            title = pop ? "'N'ata buca! " + cap(where) + ": facite attenzione 'e rrote" : "Buca sulla carreggiata, cantiere aperto";
            summary = pop ? "Duje faticano e tre guardano. Ma stavota pare ca fernesceno ampressa." : "Transenne " + at(where) + ". Traffico rallentato fino alla riparazione.";
            body.add(pop ? "'O primmo a fernì dint''a buca è stato nu mezzo tre rote. Doppo nu motorino. Doppo 'o motorino 'e chillo ca era sciso a guardà." : "Il cedimento dell'asfalto è stato segnalato dai residenti. Gli operai del Comune hanno chiuso il tratto con le transenne e stanno ripristinando il fondo stradale.");
            body.add(pop ? "'A buca sta a " + pos(s) + ". Salutatece l'operaio c''a pala: è l'unico ca nun s'assetta maje." : "Il punto esatto è " + pos(s) + ". Si consiglia di rallentare e di scegliere un percorso alternativo.");
        } else if (t.startsWith("Fine dei lavori")) {
            photo = "cantiere"; kicker = "Viabilità"; caption = "Il tratto riaperto al traffico";
            title = pop ? "Miracolo: 'a buca nun ce sta cchiù" : "Strada riaperta, lavori conclusi";
            summary = pop ? "Aggiustata 'o stesso juorno. San Gennà, chist'è cchiù gruosso d''o sango." : "Rimosse le transenne " + at(where) + ".";
            body.add(pop ? "Sotto â casa 'e chi scrive na buca tene quinnece anne e 'o nomme suojo. Chesta no: arrivate, asfaltata, salutate." : "Il nuovo manto d'asfalto è stato steso e le transenne sono state portate via. La circolazione è tornata regolare in entrambi i sensi.");
        } else if (t.startsWith("Fermat")) {
            photo = "carabinieri"; caption = "Una pattuglia dell'Arma in servizio"; kicker = "Cronaca nera";
            String who = t.substring(t.indexOf(' ') + 1).split(":")[0], what = t.contains(": ") ? t.substring(t.indexOf(": ") + 2) : "accertamenti";
            title = pop ? "Pigliato a " + who + "! " + cap(what) : "Fermato " + who + " per " + what;
            summary = pop ? "Fujeva, fujeva, ma 'e carabiniere fujevano cchiù assaje." : "L'operazione dei Carabinieri " + at(where) + ". Per lui si aprono le porte di Poggioreale.";
            body.add(pop ? "'O quartiere già 'o ssapeva. «Chillo tene 'e mmane longhe», dice 'a signora d''o primmo piano, ca nun vò dicere 'o nomme ma s'affaccia ogni cinche minute." : "I militari sono intervenuti dopo le segnalazioni di alcuni testimoni. L'uomo è stato raggiunto, identificato e accompagnato in auto.");
            body.add(pop ? "Mo sta a Puceriale a cuntà 'e mattune. 'A mamma dice ca è nu bravo guaglione." : "La merce non dichiarata e gli oggetti pericolosi sono stati sequestrati. Il fermato dovrà scontare la pena o presentare un'istanza.");
        } else if (t.startsWith("Record")) {
            photo = t.contains("Gabbia") ? "battuta" : t.contains("Biliard") ? "biliardo" : "bowling"; kicker = "Sala giochi Oltremare"; caption = "Viale Kennedy, la sala giochi";
            String who = t.substring("Record di ".length()).split(":")[0], rest = t.contains(": ") ? t.substring(t.indexOf(": ") + 2) : "";
            title = pop ? who + " 'nfrena nun ne tene: record!" : "Nuovo record di " + who;
            summary = cap(rest);
            body.add(pop ? "Dint''a sala s'è fermato tutto quante, pure 'o frigorifero. Quanno è asciuto 'o punteggio 'o gestore ha offerto na Peroncina â salute 'e tutte." : "Il risultato è arrivato alla sala di Viale Kennedy, davanti agli altri giocatori che hanno interrotto le partite per guardare. Il nome è già sul tabellone.");
            body.add(pop ? "Chi 'o vò battere sape addò 'o trova: Viale Kennedy, addò steva 'o luna park." : "La sala è aperta a tutti: piste da bowling, biliardi, freccette e gabbie di battuta. Chi batte un record finisce su queste pagine.");
        } else if (s.desk().equals("Meteo")) {
            photo = "tempesta"; kicker = "Protezione Civile"; caption = "Nuvole basse sul Castel dell'Ovo";
            title = pop ? "Mo vene 'o ddiluvio: chiudite 'e balcune!" : "Allerta meteo su Napoli";
            summary = t;
            body.add(pop ? "Trasite 'e panne, 'e ppiante e 'o nonno. 'E barche a Mergellina so' già attaccate cu doje funi." : "Il bollettino riguarda la zona 1: Piana campana, Napoli, isole e area vesuviana. Possibili allagamenti nei punti più bassi e raffiche forti sul lungomare.");
            body.add(pop ? "Chi tene 'o motorino jesse a pede. Chi va a pede se stesse â casa." : "Si raccomanda di limitare gli spostamenti, di non sostare sotto alberi e impalcature e di seguire gli aggiornamenti nella pagina del meteo.");
        } else if (s.desk().equals("Comune")) {
            photo = "municipio"; kicker = "Palazzo San Giacomo"; caption = "Piazza Municipio";
            String event = t.split(" - ")[0];
            title = event;
            summary = pop ? "'O Comune ha ditto accussì. Vedimmo si è overo." : "L'appuntamento del giorno in città: prezzi, routine e trasporti si adeguano.";
            String e = event.toLowerCase(Locale.ROOT);
            if (e.contains("mercato")) body.add(pop ? "Oggi se sparagna: 'a rrobba custa nu poco 'e meno, ma bisogna sapé trattà. «Signò, a vuje facc''o prezzo bbuono» significa ca nun è 'o prezzo bbuono." : "I banchi del mercato di quartiere restano aperti per tutta la fascia centrale della giornata, con prezzi più bassi del solito.");
            else if (e.contains("sciopero")) body.add(pop ? "Oggi se va a pede. 'O cumpagno mio ha aspettato 'o pullman pe' n'ora: era 'o pullman 'e ajere." : "Bus e metropolitana possono subire ritardi e cancellazioni. Restano garantite le fasce di prima mattina e di fine turno.");
            else if (e.contains("concerto")) body.add(pop ? "Stasera se canta. Purtateve 'a seggia e 'o maglione, ca doppo 'e diece mena viento." : "Musica dal vivo e strade chiuse intorno al palco. L'ingresso è libero fino a esaurimento dei posti.");
            else if (e.contains("festa")) body.add(pop ? "Luminarie, zeppole e 'o santo ncuollo. 'A banda sape sulo tre canzone, ma 'e ssona bbone." : "Luminarie, banda e bancarelle per la festa patronale. La processione attraversa le strade del centro nel pomeriggio.");
            else if (e.contains("lavori")) body.add(pop ? "'E lavure so' accumminciate. Quanno fernesceno nun 'o ssape manco San Gennaro." : "I tecnici sono al lavoro sulla carreggiata. Previsti rallentamenti e deviazioni segnalate.");
            else body.add(pop ? "'A piazza sta già chiena. Chi arriva tarde se mette arreto e sente lo stesso, pecché cca parlano tutte forte." : "Le attività sono in programma dalle 14:30. L'amministrazione invita i cittadini a partecipare e a seguire le indicazioni degli addetti.");
            body.add(pop ? "'A giunta se scusa pe' 'o disturbo, comme ogne semmana." : "Gli uffici comunali restano aperti secondo il normale orario di sportello.");
        } else if (t.contains("scacco matto") || t.contains("Scopa")) {
            photo = "circolo"; kicker = "Circoli di quartiere"; caption = t.split(" - ")[0];
            boolean chess = t.contains("scacco");
            title = pop ? (chess ? "Scacco matto: Antonio s''a tira, Rosa vò 'a rivincita" : "Scopa a denare: " + t.substring(t.indexOf(" - ") + 3)) : (chess ? "Scacchi, Antonio vince ancora" : "Scopa, finisce la partita al circolo");
            summary = t.contains(" - ") ? cap(t.substring(t.indexOf(" - ") + 3)) : t;
            body.add(pop ? "Don Gino ha tenuto 'o punteggio e ha tenuto pure 'o vino. Doppo 'a partita s'è discusso n'ora p''a primiera." : "Pochi tavoli, molte voci intorno: al circolo la partita si gioca davanti a un pubblico che commenta ogni mossa.");
            body.add(pop ? "Dimane se joca n'ata vota. Purtateve 'e mazze 'e carte bbone, ca chelle tenono 'o sette bello segnato." : "Gli incontri riprendono domani mattina. L'ingresso è libero, il silenzio è facoltativo.");
        } else {
            photo = pick(seed, 3, 2) == 0 ? "piazza" : "vicoli"; kicker = pop ? "Mmiez''a via" : "Vita di quartiere"; caption = where;
            summary = pop ? "Se tratta 'e na cosa bella e gratis: è 'a primma vota 'e stu mese." : "L'incontro è aperto a tutti, dalle " + s.stamp() + ", " + at(where) + ".";
            body.add(pop ? "'A gente s'è fermata, doppo s'è assettata, doppo ha accumminciato a cunziglià comme se fa. Napule è chesta cca." : "Un piccolo appuntamento di strada, di quelli che non finiscono sui manifesti ma che il quartiere conosce bene. Basta avvicinarsi e parlare con chi organizza.");
            body.add(pop ? "Pigliateve 'o tiempo: chi va 'e pressa cca se perde 'o mmeglio." : "Chi partecipa può ricevere un piccolo dono o rispondere a una domanda sulla città.");
        }
        return new Article(s.desk(), s.stamp(), kicker, title, summary, List.copyOf(body), photo, caption, SIGNATURES[paper][pick(seed, 1, 4)], s);
    }

    private static String at(String where) {
        String w = where.toLowerCase(Locale.ROOT);
        return w.startsWith("piazz") ? "in " + where : w.startsWith("parco") || w.startsWith("pontile") || w.startsWith("museo") || w.startsWith("duomo") || w.startsWith("centro") || w.startsWith("teatro") || w.startsWith("cimitero") || w.startsWith("corso") || w.startsWith("palazzo") || w.startsWith("real ") ? "vicino al " + where
                : w.startsWith("villa") || w.startsWith("certosa") || w.startsWith("galleria") || w.startsWith("basilica") || w.startsWith("mostra") || w.startsWith("porta") || w.startsWith("città") ? "vicino alla " + where
                : w.startsWith("albergo") || w.startsWith("orto") ? "vicino all'" + where : w.startsWith("stadio") ? "vicino allo " + where : "a " + where;
    }
    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    private static String hour(Story s) { int i = s.stamp().indexOf(' '); return i < 0 ? s.stamp() : s.stamp().substring(i + 1); }
    private static String pos(Story s) { return "X " + s.x() + ", Z " + s.z(); }

    // ------------------------------------------------------------------ the stories of a normal day
    private record Tale(String desk, String where, String photo, String kicker, String[] titles, String[] summaries, String[] first, String[] second) {}
    private static final List<Tale> TALES = List.of(
        new Tale("Cultura", "Galleria Umberto I", "galleria", "Restauri", new String[]{"La cupola della Galleria torna a brillare", "'A Galleria è turnata nova, ma 'e guagliune ce jocano ancora a pallone"},
            new String[]{"Conclusa la pulizia dei vetri: luce naturale fino al pavimento di marmo.", "Vetre pulite e luce ca ceca. 'O pallone, chillo, resta."},
            new String[]{"I tecnici hanno lavorato di notte, sospesi a più di cinquanta metri. Oggi chi attraversa la Galleria vede di nuovo i colori dello zodiaco sotto i piedi.", "Pe' nu mese hanno faticato 'e notte. 'A matina truvavano 'e segne d''o pallone ncopp''o marmo e nisciuno sapeva niente."},
            new String[]{"I negozianti sperano in un aumento delle visite. L'ingresso resta libero a ogni ora.", "'O guardiano dice: «Je nun aggio visto a nisciuno». E intanto teneva 'o pallone sott''o vraccio."}),
        new Tale("Sport", "Stadio Diego Armando Maradona", "stadio", "Verso la partita", new String[]{"Fuorigrotta si prepara: curva esaurita", "Biglietti fernute: ce sta chi venne pure 'o posto d''o nonno"},
            new String[]{"File ai botteghini dal primo mattino. Metro e bus rinforzati nel giorno di gara.", "A fila è accumminciata 'e notte, cu 'e ffrittate 'e maccarune."},
            new String[]{"La squadra ha svolto una seduta a porte aperte davanti a centinaia di tifosi. In tribuna famiglie, scuole calcio e qualche ex giocatore del rione.", "'O mister ha ditto ca stanno tutte bbuono. 'A curva ha ditto ca a decidere simmo nuje."},
            new String[]{"Per chi non trova posto, la partita si vede in televisione nei bar e nei circoli.", "Si nun tenite 'o biglietto, 'a televisione d''o barbiere se vede bbona e se paga sulo 'o cafè."}),
        new Tale("Mare", "Mergellina", "porto", "Dal porto", new String[]{"Buona pesca nella notte, prezzi giù al mercato", "Alice a tre sorde: currite!"},
            new String[]{"I pescherecci sono rientrati all'alba con le reti piene.", "'O mare stanotte è stato galantomo. Sbrigateve ca fernesceno."},
            new String[]{"Alici, triglie e polpi sono sui banchi dalle prime ore. Secondo i pescatori la corrente tiepida ha portato i banchi vicino alla costa.", "«Signò, so' vive, guardate comme me guardano». Accussì venneno 'o ppesce a Mergellina, e fanno buono."},
            new String[]{"La Capitaneria ricorda che la pesca dal molo è consentita, ma non davanti agli approdi dei traghetti.", "'O purpo se coce dint''a ll'acqua soja. Chi ce mette ll'acqua d''o rubinetto s'adda mettere scuorno."}),
        new Tale("Città", "Piazza Dante", "metro", "Trasporti", new String[]{"Metro dell'Arte, passeggeri in crescita", "'A metro passa! Testimone: «L'aggio vista cu 'e ccuorne mieje»"},
            new String[]{"La stazione Toledo resta la più fotografata della linea.", "Treno arrivato ncopp''o minuto. 'A gente nun ce credeva e s'è fatta 'a foto."},
            new String[]{"Mosaici, luce e scale mobili profonde: ogni giorno migliaia di persone scendono sotto la città anche solo per guardare. Le corse seguono l'orario esposto in banchina.", "Doje minute 'e silenzio, doppo 'o treno s'è fermato overamente. Na signora ha abbracciato 'o macchinista."},
            new String[]{"L'azienda ricorda di convalidare il biglietto prima di scendere.", "'O biglietto se timbra. Dicere «scendo â prossima» nun è nu biglietto."}),
        new Tale("Gusto", "San Lorenzo", "pizza", "A tavola", new String[]{"La margherita perfetta secondo i pizzaioli", "Ananas ncopp''a pizza: scatta 'a denunzia morale"},
            new String[]{"Novanta secondi di forno, cornicione alto e basilico messo alla fine.", "'O cliente era frustiero. È stato perdunato, ma 'a pizza no."},
            new String[]{"Il segreto, dicono i maestri, è il tempo: l'impasto riposa anche ventiquattro ore. Poi forno a legna, pomodoro, fior di latte e un filo d'olio.", "'O pizzaiuolo s'è fatto janco comm''a farina. Doppo ha ditto: «Je tengo na famiglia» e ha chiuso 'o furno pe' diece minute."},
            new String[]{"In città i forni restano accesi fino a tarda sera.", "'A pizza bbona se magna a quatte, all'erta e senza parlà."}),
        new Tale("Città", "Castel dell'Ovo", "lungomare", "Passeggiate", new String[]{"Lungomare, la domenica più lunga dell'anno", "Tutte ncopp''o lungomare: struscio, gelate e ammore"},
            new String[]{"Migliaia di persone tra Via Partenope e Mergellina.", "'E coppiette so' cchiù d''e gabbiane."},
            new String[]{"Biciclette, pattini e tavolini all'aperto: la strada sul mare resta il salotto preferito dai napoletani e dai turisti in arrivo dal porto.", "Se cammina chiano, se guarda 'o mare e se parla 'e chi passa. È sport pure chesto."},
            new String[]{"La vista migliore, dicono i fotografi, è un'ora prima del tramonto.", "'O gelato se scioglie, 'o panorama no."}),
        new Tale("Storie", "Quartieri Spagnoli", "vicoli", "La storia", new String[]{"Il paniere scende ancora dal quarto piano", "'O panaro d''a nonna batte 'a consegna a domicilio"},
            new String[]{"Una corda, un cesto e un fischio: la spesa si fa come cent'anni fa.", "Tempo medio: quaranta seconde. E nun ce sta manco 'a mancia."},
            new String[]{"La signora ha ottantun anni e non prende l'ascensore. Dal balcone cala il paniere, il salumiere lo riempie, lei controlla il resto prima di tirarlo su.", "«'O telefonino s'è scaricato, 'a corda maje», dice 'a nonna. E ha tirato ncoppa ppane, latte e quatto pettegulezze."},
            new String[]{"Nel vicolo nessuno ricorda un solo furto dal paniere.", "Chi tocca 'o panaro 'e nonna Titina adda cagnà quartiere."}),
        new Tale("Città", "Vesuvio", "vesuvio", "Osservatorio", new String[]{"Vesuvio, giornata tranquilla", "'O Vesuvio dorme. Parlate chiano"},
            new String[]{"Il bollettino dell'Osservatorio: nessuna variazione significativa.", "Tutto a posto, dice 'o prufessore. E nuje tuccammo fierro 'o stesso."},
            new String[]{"I sensori intorno al cratere registrano i valori abituali. I sentieri restano percorribili con le guide e la vista arriva fino a Capri.", "Sta llà, guarda e nun dice niente: comm''a mio suocero â tavula 'e Natale."},
            new String[]{"In città la montagna resta il primo sguardo del mattino.", "'E napulitane 'o salutano ogne matina, accussì s''o ricorda."}),
        new Tale("Cultura", "Duomo di Napoli", "duomo", "Tradizioni", new String[]{"Il Duomo apre le sale del Tesoro", "'O tesoro 'e San Gennaro vale cchiù d''a curona d''a riggina"},
            new String[]{"Visite guidate tra argenti, mitre e reliquiari.", "'A guida l'ha ditto, 'a zia Cuncetta l'ha cunfermato."},
            new String[]{"Il percorso attraversa la cappella e i depositi. I gruppi entrano pochi alla volta, in silenzio.", "«Faccia gialluta, fance 'a grazia»: 'e pparente d''o santo stanno sempe 'nprimma fila."},
            new String[]{"I biglietti si acquistano all'ingresso.", "Purtateve 'e sorde spicce, ca 'o resto è 'o vero miracolo."}),
        new Tale("Quartieri", "Bagnoli", "pontile", "Il pontile", new String[]{"Al Pontile di Bagnoli si corre all'alba", "Se fujeno 'e panze: tutta Bagnoli mette 'e scarpette"},
            new String[]{"Un chilometro sul mare, andata e ritorno.", "Primma se corre, doppo cornetto e cappuccino. È scienza."},
            new String[]{"Il lungo molo della vecchia acciaieria è diventato la palestra all'aperto del quartiere. Chi corre qui ha Nisida da un lato e la città dall'altro.", "«Aggio perzo duje chile», dice Gennaro. 'A mugliera ride 'a lontano."},
            new String[]{"L'accesso è libero tutti i giorni.", "Chi arriva p''o primmo se piglia 'o panorama tutto pe' isso."}),
        new Tale("Città", "Fuorigrotta", "bowling", "Tempo libero", new String[]{"Viale Kennedy, la sala giochi è piena ogni sera", "Bowling, bigliardo e mazzate â palla: Viale Kennedy è n'ata cosa"},
            new String[]{"Piste, biliardi, freccette e due gabbie di battuta accanto a Edenlandia.", "Pure 'o nonno ha fatto strike. Po' s'è fermato pe' na semmana."},
            new String[]{"La sala è diventata il punto d'incontro del quartiere. Si gioca da soli, contro i clienti abituali o contro un amico, e i risultati migliori finiscono sul giornale.", "'E scarpe d''o bowling so' brutte assaje, ma 'e record so' belle. 'O gestore ha ditto: «Chi perde pava 'a birra»."},
            new String[]{"Apertura continuata, si paga a partita.", "'O bigliardo d''o funno penne nu poco a destra. Nuje v''avimmo ditto."}),
        new Tale("Storie", "Napoli Sotterranea", "sotterranea", "Sotto la città", new String[]{"Quaranta metri sotto, un'altra Napoli", "'O Munaciello ha fatto n'ata vota 'e dispiette"},
            new String[]{"Cunicoli, cisterne e scritte lasciate nei rifugi.", "Sparute 'e chiave, nu calzino e nu piezzo 'e furmaggio."},
            new String[]{"Le guide accompagnano i visitatori lungo gli antichi acquedotti scavati nel tufo. La temperatura resta la stessa tutto l'anno: si consiglia una giacca.", "«Era piccerillo e teneva 'o cappuccio», dice 'a famiglia. Doppo tre juorne 'e chiave stevano dint''o frigorifero."},
            new String[]{"Tra le storie più richieste resta quella del Munaciello.", "Nun ce tuccate 'e zeppole ca ce lassammo 'a sera: so' p''isso."})
    );
    private static List<Article> daily(int paper, long seed, long day, int count) {
        var out = new ArrayList<Article>();
        int start = pick(seed, 77, TALES.size());
        for (int i = 0; i < count; i++) {
            var t = TALES.get((int) Math.floorMod(start + day * 5 + i, (long) TALES.size()));
            String stamp = Hud.date(day).substring(0, 5);
            var s = new Story(t.desk, stamp, t.titles[0], t.where, false, 0, 0);
            out.add(new Article(t.desk, stamp, t.kicker, t.titles[paper], t.summaries[paper], List.of(t.first[paper], t.second[paper]), t.photo, t.where, SIGNATURES[paper][pick(seed + day, 40 + i, 4)], s));
        }
        return out;
    }

    // ------------------------------------------------------------------ the last page
    public static final String[] SIGNS = {"Ariete", "Toro", "Gemelli", "Cancro", "Leone", "Vergine", "Bilancia", "Scorpione", "Sagittario", "Capricorno", "Acquario", "Pesci"};
    private static final String[][] STARS = {
        {"Giornata piena di energia: usatela per una cosa sola.", "Una telefonata vi rimette in moto.", "In amore parlate meno e ascoltate di più.", "Soldi in arrivo, ma non diteli a nessuno.", "Meglio a piedi: l'incontro giusto è per strada.", "La fortuna passa dal numero di casa vostra.", "Una cena in famiglia chiarisce un vecchio malinteso.", "Il lavoro chiede pazienza, la sera ripaga.", "Occhio alle promesse fatte in fretta.", "Un amico lontano torna a farsi sentire.", "Evitate le discussioni sul parcheggio.", "Sfida vinta al gioco: fermatevi in tempo."},
        {"Oggi site nu treno. Attenzione 'e passaggi a livello.", "'A suocera chiamma: nun rispunnite.", "Ammore: ce sta chi ve guarda d''o balcone 'e rimpetto.", "Sorde: trasono d''a porta e se ne esceno d''a fenesta.", "Nun ve mettite 'e russo, ca 'o tauro sta nervuso.", "Jucateve 'o nummero d''o purtone.", "Chi ve deve 'e sorde cagna marciapiede. Cagnate pure vuje.", "'A fatica stracqua, 'o divano sana.", "Nun prumettite niente primma d''o cafè.", "N'amico viecchio torna: vò nu favore.", "'O parcheggio sotto casa oggi è d''o vuosto. Curaggio.", "Vincite a scopa, ma nun ve ne vantate."}};
    public static String stars(int paper, int sign, long seed, long day) { return STARS[paper][(int) Math.floorMod(pick(seed + day, 5, 12) + sign * 5L, 12L)]; }
    public static int luck(int sign, long seed, long day) { return 1 + pick(seed + day * 13, 200 + sign, 5); }

    private static final String[] SMORFIA = {"1 - L'Italia", "2 - 'A piccerella", "3 - 'A gatta", "4 - 'O puorco", "5 - 'A mano", "7 - 'O vasetto", "8 - 'A Maronna", "9 - 'A figliata", "10 - 'E fasule", "11 - 'E suricille", "13 - Sant'Antonio", "14 - 'O mbriaco", "15 - 'O guaglione", "17 - 'A disgrazzia", "18 - 'O sanghe", "19 - 'A resata",
        "20 - 'A festa", "22 - 'O pazzo", "23 - 'O scemo", "24 - 'E gguardie", "25 - Natale", "27 - 'O cantero", "30 - 'E ppalle d''o tenente", "32 - 'O capitone", "33 - Ll'anne 'e Cristo", "34 - 'A capa", "36 - 'E castagnelle", "37 - 'O monaco", "38 - 'E mmazzate", "40 - 'A paposcia", "41 - 'O curtiello", "42 - 'O ccafè", "44 - 'E ccancelle",
        "45 - 'O vino buono", "46 - 'E denare", "47 - 'O muorto", "48 - 'O muorto che parla", "50 - 'O ppane", "52 - 'A mamma", "55 - 'A museca", "57 - 'O scartellato", "60 - 'O lamento", "61 - 'O cacciatore", "65 - 'O chianto", "71 - L'ommo 'e merda", "72 - 'A maraviglia", "75 - Pulecenella", "77 - 'E riavulille", "80 - 'A vocca", "81 - 'E sciure", "84 - 'A chiesa", "85 - Ll'anime 'o priatorio", "88 - 'E casecavalle", "89 - 'A vecchia", "90 - 'A paura"};
    public static List<String> smorfia(long seed, long day) {
        var out = new ArrayList<String>();
        for (int i = 0; out.size() < 3; i++) { var n = SMORFIA[pick(seed + day * 7, 300 + i, SMORFIA.length)]; if (!out.contains(n)) out.add(n); }
        return out;
    }
    private static final String[] SAYINGS = {"Chi va 'e pressa, cade pe' terra.", "'O cane mozzeca 'o stracciato.", "Ogne scarrafone è bello 'a mamma soja.", "Dicette 'o pappice vicino â noce: damme 'o tiempo ca te spertoso.", "Chi tene mamma nun chiagne.", "'A gallina fa ll'uovo e 'o gallo s'abbruscia 'o culo.", "Chi nasce tunno nun po' murì quatrato.", "Aiutate ca Dio t'aiuta.", "'O purpo se coce cu ll'acqua soja.", "Tre so' 'e putiente: 'o papa, 'o rre e chi nun tene niente.", "'A bona parola ammolla 'a preta.", "Nun sputà ncielo ca nfaccia te torna.", "'A meglia parola è chella ca nun se dice.", "Addò magnano duje, magnano pure tre."};
    public static String saying(long seed, long day) { return SAYINGS[pick(seed + day, 400, SAYINGS.length)]; }
    private static final String[][] ADS = {
        {"CERCASI fattorino con motorino proprio. Presentarsi all'ufficio impieghi, orario di sportello.", "AFFITTASI bilocale luminoso, due passi da Piazza Dante. Le chiavi si chiedono all'agenzia.", "SALA GIOCHI Viale Kennedy: bowling, biliardo, battuta. Aperta anche la sera.", "VENDESI utilitaria sempre in garage, un solo proprietario. Prova su strada.", "CORSO di cucina: ragù in sole sei ore. Portare pazienza.", "SMARRITO pallone Super Santos zona Galleria. Valore affettivo.", "SCONTI di fine stagione sui banchi di Piazza Mercato, solo al mattino.", "CLUB MERGELLINA cerca giocatori di scacchi, anche scarsi."},
        {"SI REGALA suocera, ottimo stato, voce potente. Si paga il trasporto.", "CERCASI compagno di scopa che non segna le carte.", "VENDO motorino, frena quasi sempre.", "'O BOWLING 'e Viale Kennedy: chi fa strike se sente nu dio.", "AFFITTASI basso con vista sul basso di fronte.", "SMARRITO calzino sinistro. Sospettato: 'o Munaciello.", "LEZIONI di clacson, livello avanzato. Piazza Garibaldi, tutti i giorni.", "SCAMBIO capitone vivo con qualunque cosa morta."}};
    public static List<String> ads(int paper, long seed, long day) {
        var out = new ArrayList<String>();
        int s = pick(seed + day, 500, 8);
        for (int i = 0; i < 4; i++) out.add(ADS[paper][(s + i * 3) % 8]);
        return out;
    }
    private PressWriter() {}
}
