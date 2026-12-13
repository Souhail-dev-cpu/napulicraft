package dev.napuli;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.util.RandomSource;

/** Each exchange works with or without the optional middle pair of lines. */
final class StreetDialogue {
    record Exchange(String opening, String reply, String guest, String welcome, String followUp, String ending) {}
    enum Topic {
        PHONE(
                new Exchange(
                        "Uè, hai visto il mio iPhone nuovo?", "È perfetto, pure il colore! Come si chiama?",
                        "Borgogna! Ce l'ha pure mia sorella.", "Allora tua sorella tiene gusto.",
                        "Al sole diventa rosso come il tramonto.", "Girati verso il mare, ti faccio una foto!"),
                new Exchange(
                        "Guarda che foto ho fatto a Mergellina!", "Ma è una cartolina! Con che l’hai fatta?",
                        "Aspetta, quello in fondo sono io?", "Sì, con la graffa in mano!",
                        "Col mio iPhone. Fa foto fantastiche.", "Mandamela, questa la metto come sfondo."),
                new Exchange(
                        "Per me l’iPhone è il telefono migliore del mondo.", "Siamo in due. Il mio non lo cambio con niente.",
                        "E se ti offro il motorino mio?", "Quello che si ferma in salita? Tienitelo!",
                        "Mi sono fatta pure la cover col mio nome.", "Fammi vedere… uà, la voglio anch’io!"),
                new Exchange(
                        "Con l’iPhone ho fotografato la luna dal balcone.", "Uà, sembra che ce l’hai sul terrazzo!",
                        "E la macchia nera che cos’è?", "Un pipistrello. È passato proprio là!",
                        "La cosa bella è che non ho messo filtri.", "Questa la devi stampare, è perfetta."),
                new Exchange(
                        "Guarda il video della festa sul mio iPhone.", "Si vede pure nonna che balla dietro!",
                        "Fammelo vedere, io stavo alla torta.", "Eccoti là, col cucchiaino già pronto.",
                        "Senti come si sente bene la musica!", "Mandalo nel gruppo, ci facciamo due risate."),
                new Exchange(
                        "Il mio iPhone? Amò, è una meraviglia.", "Il ritratto di ieri me lo chiedono tutti.",
                        "Mi fate una foto pure a me?", "Mettiti qua, con i panni stesi dietro.",
                        "Ti avevo detto che questa luce era perfetta.", "E tu dicevi che non eri fotogenica!"),
                new Exchange(
                        "Ho fatto il video dal traghetto con l’iPhone.", "Tutto quel mare e non si muove di un millimetro!",
                        "Io invece mi muovevo assai, che mal di mare.", "Ti abbiamo lasciato fuori dal video, tranquillo!",
                        "Quando si vede Capri mi vengono i brividi.", "Rimetti dall’inizio, voglio farlo vedere a mamma."),
                new Exchange(
                        "Il mio iPhone riconosce pure il gatto di nonna.", "Gli ha fatto un album tutto suo?",
                        "Quello arancione che dorme sul motorino?", "Proprio lui, si chiama Totò.",
                        "Trecento foto, e in ogni foto dorme.", "La bella vita! Fammene vedere un’altra."),
                new Exchange(
                        "Col mio iPhone la pizza sembra ancora calda.", "Che colori! Mi hai fatto venire fame.",
                        "Scusate, dov’è che fanno quel cornicione?", "Due vicoli più giù, cerca la tenda verde.",
                        "Mi piace troppo come viene il basilico.", "Mo’ posa il telefono e andiamo a mangiare!"),
                new Exchange(
                        "Ho messo il Vesuvio sulla Home dell’iPhone.", "Aspetta, la foto l’hai fatta tu?",
                        "Da dove si vede così tutta Napoli?", "Dal belvedere, proprio vicino alla curva.",
                        "Sì, alle sei di mattina. Ne valeva la pena!", "Perfetta. Domani svegliami e vengo con te."),
                new Exchange(
                        "Amò, guarda il rallentatore del mio iPhone.", "La pallonata si vede arrivare piano piano!",
                        "Ecco perché avete riso tutta la partita.", "Il bello è la faccia del portiere!",
                        "L’ho rivisto venti volte, è troppo bello.", "Aspetta che lo faccio vedere a lui!"),
                new Exchange(
                        "Ho provato la modalità notte dell’iPhone.", "Ma si leggono pure i numeri sulle barche!",
                        "Quella blu è la barca di zio Peppe.", "Allora digli che gli mando la foto!",
                        "Non potevo scegliere un telefono migliore.", "Stasera proviamo coi fuochi sul mare.")
        ),
        KIDS(
                new Exchange(
                        "Facciamo che le mattonelle scure sono lava?", "E dal marciapiede al portone come ci arrivo?",
                        "Io ho tre vite, posso fare da ponte!", "Allora dammi la mano.",
                        "Con un salto lungo ci arrivi. Guarda!", "Aspetta, prima mi allaccio le scarpe."),
                new Exchange(
                        "Mi manca solo il portiere per finire l’album.", "Io ce l’ho doppio. Tu che mi dai?",
                        "Ho pure la figurina luccicante!", "Quella la tengo già, grazie.",
                        "Due attaccanti e lo stemma del Napoli.", "Affare fatto. Però lo stemma lo attacco io!"),
                new Exchange(
                        "Ho visto una coda sotto la panchina.", "Un drago piccolissimo?",
                        "Ha pure due baffi lunghi lunghi.", "Allora è un drago coi baffi!",
                        "È il gattino della signora del piano di sopra.", "Shh, sta dormendo. Facciamo piano."),
                new Exchange(
                        "Vuoi vedere la barchetta che ho fatto?", "Ma questo era il foglio dei compiti!",
                        "Io so fare l’aereo, volete provare?", "Sì, però usiamo un foglio bianco!",
                        "I compiti stanno dall’altro lato.", "Quando la apri, hai pure la mappa del tesoro."),
                new Exchange(
                        "Conto fino a venti e vi vengo a cercare.", "L’ultima volta hai saltato dal sei al diciotto.",
                        "Posso contare io? So pure il trenta!", "Vai, ma senza guardare tra le dita.",
                        "Stavolta conto piano, promesso.", "Allora parti quando arrivo dietro la fontana!"),
                new Exchange(
                        "Se fossi un supereroe, che potere vorresti?", "Far arrivare il gelato senza farlo sciogliere.",
                        "Io vorrei parlare coi piccioni.", "Chiedi se mi ridanno il pezzo di pane!",
                        "Io vorrei volare sopra al Vesuvio.", "Portami con te, ma dopo la merenda!")
        ),
        TEENS(
                new Exchange(
                        "Domani interroga in storia, hai studiato?", "So tutto fino a pagina quaranta.",
                        "La prof ha detto fino a sessanta!", "Allora abbiamo un problema.",
                        "Facciamo dieci pagine a testa e ci aiutiamo?", "Alle quattro in biblioteca, portati gli appunti."),
                new Exchange(
                        "Per la gita a Pompei dove ti siedi?", "In fondo, ma stavolta vicino al finestrino.",
                        "Tenetemi un posto, porto le patatine.", "Allora sei ospite d’onore.",
                        "Io porto la cassa per la musica.", "A volume basso però, l’altra volta ci hanno diviso."),
                new Exchange(
                        "Ho finito il pezzo che suonavo ieri.", "Quello col ritornello in napoletano?",
                        "Vi serve una voce per il coro?", "Sì, ci vediamo dopo scuola!",
                        "Esatto. Ho registrato pure il rumore del treno.", "Fammelo sentire, ho le cuffiette."),
                new Exchange(
                        "Abbiamo il campo libero fino alle sei.", "Facciamo tre contro tre?",
                        "Io sto in porta, ma cambio a metà.", "Va bene, stavolta porto i guanti.",
                        "Chi perde offre il succo.", "E chi vince si porta il pallone a casa."),
                new Exchange(
                        "La prof ci ha chiesto un corto sul quartiere.", "Giriamo tutto dal punto di vista di un gatto!",
                        "Mio zio ha un microfono, lo chiedo?", "Sì, ci serve per i rumori del vicolo.",
                        "Partiamo dalla pescheria e finiamo sui tetti.", "Prima scriviamo il finale, sennò facciamo notte."),
                new Exchange(
                        "Ti sei iscritto al torneo di videogiochi?", "Sì, ma mi manca il nome della squadra.",
                        "Chiamatevi Gli Ultimi del Registro!", "Così ci riconosce pure la preside.",
                        "Che ne dici di Pizza e Pixel?", "Va bene, disegno io lo stemma."),
                new Exchange(
                        "Hai capito il problema di geometria?", "Ho disegnato un triangolo e ho sperato.",
                        "Il trucco è tracciare l’altezza.", "Ah, ecco che mi mancava!",
                        "Passiamo da me e lo rifacciamo insieme?", "Sì, ma prima una fetta di pizza."),
                new Exchange(
                        "Il laboratorio di robotica apre alle tre.", "Ci portiamo quello che segue la linea?",
                        "Avete aggiustato la ruota di sinistra?", "Sì, ora gira pure troppo!",
                        "Sì, gli ho messo pure due occhi.", "Se vince lo chiamiamo Maradona.")
        ),
        SENIORS(
                new Exchange(
                        "Te la ricordi la bottega che stava qua?", "Come no! Il profumo di pane arrivava al terzo piano.",
                        "Facevano le rosette con la crosta scura?", "Quelle! Le portavo a casa ancora calde.",
                        "A me davano sempre il pezzetto di prova.", "Perciò ci passavi tre volte al giorno!"),
                new Exchange(
                        "Una volta su questa piazza si ballava.", "Con la radio sul davanzale del primo piano.",
                        "E perché non lo rifacciamo domenica?", "Tu porta la radio, alle sedie penso io.",
                        "Bastava che partisse una canzone.", "E le signore scendevano ancora col grembiule."),
                new Exchange(
                        "Quest’anno sul balcone ho messo i pomodori.", "Io il basilico. Facciamo cambio?",
                        "A me avanza una piantina di menta.", "Portala, facciamo un orto intero.",
                        "Ti tengo da parte i più rossi.", "Passo domani col cestino."),
                new Exchange(
                        "Mio nipote mi ha insegnato le videochiamate.", "E hai imparato subito?",
                        "Attenzione che ti vedono pure in pigiama!", "Ormai in famiglia mi conoscono.",
                        "Sì, ma lui vede sempre il lampadario.", "Abbassa un poco la mano e salutamelo!"),
                new Exchange(
                        "Stamattina ho ritrovato il vecchio giradischi.", "Funziona ancora dopo tutti questi anni?",
                        "Se manca la puntina, ne ho una a casa.", "Tienimela da parte, grazie!",
                        "Gira un poco lento, ma suona.", "Pure noi andiamo più piano e cantiamo ancora.")
        ),
        RAIN(
                new Exchange(
                        "Un attimo fa c’era il sole, mo’ guarda qua.", "Sotto questa tenda ci stiamo in due.",
                        "Mi fate un po’ di spazio? Ho il pane!", "Salviamo prima il pane, vieni!",
                        "Aspettiamo che passa la nuvola.", "Già si vede un pezzo di cielo azzurro."),
                new Exchange(
                        "Te l’avevo detto di prendere l’ombrello.", "L’ho preso. L’ho lasciato sul bus.",
                        "Ne ho uno grande, dove andate?", "Fino alla fermata, grazie!",
                        "Come fai a perderne uno a settimana?", "Secondo me si incontrano tutti al deposito."),
                new Exchange(
                        "Hai visto che riflessi sui basoli bagnati?", "Sembra che ci siano due file di lampioni.",
                        "Una macchina mi ha appena lavato le scarpe.", "Stai più dentro, qua c’è una pozzanghera.",
                        "Ci manca solo una barchetta.", "Con quest’acqua ci passa il traghetto!"),
                new Exchange(
                        "Ho steso i panni cinque minuti fa.", "Ecco perché è cominciato il diluvio.",
                        "Dite che li ritiro pure io?", "Se vuoi far tornare il sole, sì!",
                        "Quasi quasi li lascio, faccio il risciacquo.", "Brillante. Mo’ ci pensa il vento.")
        ),
        EVENING(
                new Exchange(
                        "Guarda quante luci si vedono sul golfo.", "Quella che si muove è una nave?",
                        "Parte per Palermo, l’ho presa l’anno scorso.", "E quanto ci mette ad arrivare?",
                        "Sì, domattina sta già in Sicilia.", "Prima o poi un viaggio così lo facciamo."),
                new Exchange(
                        "Stasera il vicolo profuma di pizza fritta.", "È la signora del piano di sotto.",
                        "Ha messo un tavolo fuori, venite!", "Ci mancava solo l’invito.",
                        "Dice sempre che ne fa giusto due.", "Due a testa per tutto il palazzo!"),
                new Exchange(
                        "Hai sentito che voce da quella finestra?", "È il ragazzo che prova per il concerto.",
                        "Suona domani in piazza, gratis!", "Allora ci ritroviamo sotto al palco.",
                        "Questa canzone la so tutta.", "Aspetta il ritornello e cantiamo pure noi."),
                new Exchange(
                        "Facciamo un giro prima di tornare a casa?", "Fino al mare e poi risaliamo.",
                        "Passate per la gelateria? Vengo anch’io.", "Certo. Scegli tu la strada.",
                        "Quando c’è quest’arietta camminerei per ore.", "Sì, però in salita facciamo con calma.")
        ),
        CITY(
                new Exchange(
                        "Secondo te la sfogliatella vera qual è?", "Riccia. Deve fare rumore in tutto il bar.",
                        "Io voto frolla, senza discussione.", "Finalmente qualcuno dalla mia parte!",
                        "Per me la frolla vince col caffè.", "Per sicurezza ne prendiamo una per tipo."),
                new Exchange(
                        "Sta passando il pullman o è un miraggio?", "Se corre, è quello che abbiamo appena perso.",
                        "Il prossimo arriva tra cinque minuti.", "Allora facciamo in tempo a prenderlo.",
                        "Guarda, sta mettendo la freccia!", "E noi stavamo ancora qua a discutere."),
                new Exchange(
                        "Hai visto il murale nuovo ai Quartieri?", "Quello con il mare dentro la finestra?",
                        "L’ha dipinto una ragazza del mio palazzo.", "Ma davvero? Falle i complimenti!",
                        "Sì, ogni volta scopro un dettaglio diverso.", "Io solo ieri ho visto il pesciolino."),
                new Exchange(
                        "Mi dici il segreto del ragù di casa tua?", "Cominciare quando il resto del palazzo dorme.",
                        "E non girarlo col mestolo di metallo!", "Il cucchiaio di legno è sacro.",
                        "Quindi domani metto la sveglia alle sei?", "Alle sei? Hai già perso mezz’ora!"),
                new Exchange(
                        "Quel cane conosce tutti i negozianti.", "Si siede appena vede una vetrina.",
                        "Dal fornaio ha pure la ciotola col nome.", "Allora è cliente fisso!",
                        "Secondo me ci fa da guida.", "Seguiamolo, vediamo dove si mangia bene."),
                new Exchange(
                        "Si sente il profumo dei limoni da qua.", "Vengono dalla Costiera, li ho visti scaricare.",
                        "A me servono per la torta.", "Prendi quelli con le foglie verdi.",
                        "Con una scorza ci profumi tutta la cucina.", "E col resto facciamo una granita."),
                new Exchange(
                        "Chi si porta il pallone domenica?", "Quello vecchio ha il buco, ti ricordi?",
                        "Ne ho uno nuovo, lo porto io.", "Perfetto, ci vediamo al campetto.",
                        "E per le porte come facciamo?", "Due zaini per lato, come sempre."),
                new Exchange(
                        "Quante scale mancano per arrivare su?", "Se le conti ti stanchi il doppio.",
                        "Io mi fermo ogni volta che vedo il mare.", "Bella scusa, la uso pure io.",
                        "Il panorama vale tutta la salita.", "Sì, ma al ritorno prendiamo la funicolare."),
                new Exchange(
                        "Ho trovato un disco che cercavo da anni.", "Alla bancarella di Port’Alba?",
                        "Quella accanto ai libri usati?", "Proprio quella, vicino all’arco.",
                        "Sì, due euro e la copertina è perfetta.", "Mo’ ti manca solo il giradischi."),
                new Exchange(
                        "Che dici, il Napoli la vince la prossima?", "Se guardo la partita dal balcone sì.",
                        "E allora non ti muovere per novanta minuti!", "Gli portiamo pure la cena fuori.",
                        "Hai sempre la stessa sciarpa portafortuna?", "Dal primo gol, e guai a chi la tocca."),
                new Exchange(
                        "Il bar all’angolo ha cambiato l’insegna.", "Però la tazzina è sempre bollente.",
                        "Volete sapere il bello? Ora fanno pure le graffe.", "Questa è una notizia importante!",
                        "Il bancone è rimasto quello di marmo?", "Sì, con la stessa crepa a forma di Vesuvio."),
                new Exchange(
                        "Hai visto la stazione di Toledo?", "Mi sembra di stare sotto al mare.",
                        "Io ogni volta sbaglio uscita.", "Pure io, guardo sempre il soffitto.",
                        "Il blu cambia a ogni gradino.", "Facciamo un giro, ti mostro il mosaico."),
                new Exchange(
                        "A casa mia il citofono suona da solo.", "Da solo o è il vento?",
                        "Guarda che c’è un piccione sopra al tasto!", "E io che ci parlavo pure!",
                        "Pensavo fosse il pacco che aspetto.", "Se risponde con un verso, sai già chi è."),
                new Exchange(
                        "La fila per quella pizza arriva al vicolo.", "Ho preso il numero, siamo dopo il trentadue.",
                        "Io ho il trentuno, c’è tempo per un giro.", "Tienici il posto, per favore!",
                        "Che numero hanno chiamato adesso?", "Il dodici. Ci leggiamo un libro."),
                new Exchange(
                        "Il mare oggi sembra una tavola.", "Si vede fino a Procida, guarda!",
                        "Quella più alta in fondo è Ischia.", "Ora le distinguo, grazie!",
                        "Ogni volta che passo di qua mi fermo.", "E ogni volta dici che stai di fretta."),
                new Exchange(
                        "Mi insegni a fare il presepe piccolo?", "Portami un pezzo di sughero e una scatola.",
                        "Ho le lucine di Natale avanzate.", "Ottimo, illuminiamo le finestre!",
                        "Ci voglio mettere pure il nostro palazzo.", "Allora non ti scordare i panni stesi.")
        );

        final List<Exchange> scripts;
        Topic(Exchange... scripts) { this.scripts = List.of(scripts); }
    }

    private final EnumMap<Topic, List<Exchange>> remaining = new EnumMap<>(Topic.class);

    Exchange draw(Topic topic, RandomSource random) {
        var deck = remaining.computeIfAbsent(topic, ignored -> new ArrayList<>());
        if (deck.isEmpty()) deck.addAll(topic.scripts);
        return deck.remove(random.nextInt(deck.size()));
    }

    static Topic topic(int a, int b, boolean bothFemale, boolean raining, long time, RandomSource random) {
        int younger = Math.min(a, b), older = Math.max(a, b);
        if (bothFemale && younger >= 13 && older <= 40 && random.nextInt(4) != 0) return Topic.PHONE;
        if (older <= 12) return Topic.KIDS;
        if (younger >= 13 && older < 18) return Topic.TEENS;
        if (younger >= 60 && random.nextBoolean()) return Topic.SENIORS;
        if (raining && random.nextBoolean()) return Topic.RAIN;
        if (time >= 12000 && random.nextBoolean()) return Topic.EVENING;
        return Topic.CITY;
    }
}
