# Napulicraft

**Una Napoli da esplorare e abitare in Minecraft, con cittadini persistenti, vita di quartiere e un'identità napoletana.**

Napulicraft è una mod Fabric che unisce esplorazione, simulazione cittadina e contenuti umoristici. La città comprende monumenti e quartieri ispirati a Napoli, abitazioni arredate, negozi con scorte, lavori, servizi pubblici e trasporti utilizzabili. Gli NPC hanno famiglia, bisogni, occupazione, memoria e routine che proseguono nella simulazione anche quando sono lontani dai giocatori.

Il progetto conserva il proprio carattere parodistico: Munaciello, motorini con radio personalizzabile, cucina napoletana e situazioni comiche convivono con economia, proprietà e conseguenze delle azioni del giocatore.

La revisione delle abitazioni aggiunge intonaci ocra e corallo, maioliche, coppi costruibili, cornici, porte sui balconi e botole per le scale dei tetti. Gli aggiornamenti si applicano ai chunk caricati e rispettano le costruzioni dei giocatori. Gli NPC gestiscono letti separati, attraversamenti e code alle porte; gli spostamenti virtuali mantengono una posizione effettiva. Le texture dei telefoni sono conservate.

La vita cittadina comprende ora anche questi sistemi:

- **Amicizie e passaggi:** dal dialogo con un vicino apri «Relazioni, promesse e passaggi» (`/amicizia UUID`). Fiducia, favori, rivalità e promesse sono personali. Gli amici possono invitarti a casa o accettare un tuo invito. Al volante puoi offrire un posto a un amico vicino: conversa, reagisce a curve brusche e incidenti, chiede di fermarsi e scende quando il mezzo è fermo e l'uscita è sicura.
- **Richieste dinamiche:** **O → Richieste dei vicini** (`/incarichi`) mostra botteghe senza materie prime, vicini senza provviste o in difficoltà e oggetti realmente persi dalle loro tasche. Avvicinati al richiedente per accettare e consegnare. Il compenso viene riservato dal suo saldo; consegna, scadenza e rimborso si applicano una sola volta.
- **Casa personalizzabile:** **O → Arreda casa** (`/arreda`) permette di comprare mobili reali, selezionare e spostare sedute e tavoli della propria casa e rinnovare fino a nove piastrelle per volta. Guarda prima il mobile, poi la superficie di destinazione. Contenitori e mobili occupati sono protetti; gli ospiti riconoscono le nuove sedute e scrivanie, preferiscono quelle vicine e cambiano obiettivo quando non riescono a raggiungerle.
- **Apprendistato:** **O → Lavoro → Apprendistato e incarichi** (`/apprendistato`). Impara al banco del mestiere attraverso tre fasi distanziate nel tempo, con l'attrezzo assegnato e materiali reali. Ogni livello di abilità aggiunge **2 €/ora**; gli incarichi hanno tre difficoltà, quantità e compensi diversi e richiedono attrezzi adeguati. Il fondo cittadino riserva la paga all'accettazione.
- **Mercati e feste locali:** **O → Vita dei quartieri** (`/quartiere`). Le zone hanno calendari settimanali diversi, bancarelle temporanee, venditori abituali e incontri serali. Gli acquisti al mercato usano le scorte della bottega del quartiere. Le bancarelle vengono montate solo in spazi liberi e smontate rispettando le modifiche dei giocatori.
- **Indagini e conseguenze:** le pattuglie condividono l'ultimo avvistamento, il mezzo riconosciuto e la direzione osservata. Le unità di supporto possono predisporre un posto di blocco con una vera auto e scendere a controllare la strada. I testimoni presenti conservano una deposizione; gli oggetti rubati riportano il proprietario e possono essere restituiti o sequestrati. Le testimonianze e la reputazione influiscono sulla fiducia dei negozianti.

Le ricerche dei percorsi falliti hanno attese crescenti, i passeggeri vengono seguiti tramite un indice dedicato e richieste, testimonianze e incarichi hanno limiti e scadenze. Promesse, abilità, compensi riservati, arredi e ricordi vengono salvati. Le **57 texture dei telefoni restano invariate**.

[Scarica le beta](https://github.com/Souhail-dev-cpu/napulicraft/releases) · [Segnala un problema](https://github.com/Souhail-dev-cpu/napulicraft/issues) · [Codice sorgente](https://github.com/Souhail-dev-cpu/napulicraft) · [Novità nella 1.2.0](docs/CHANGELOG-1.2.0.md)

## Indice

- [Requisiti e installazione](#requisiti-e-installazione)
- [Primi passi](#primi-passi)
- [Menu cittadino e comodità](#menu-cittadino-e-comodità)
- [Funzionalità principali](#funzionalità-principali)
- [La città e i suoi quartieri](#la-città-e-i-suoi-quartieri)
- [Come funzionano gli NPC](#come-funzionano-gli-npc)
- [Case, proprietà e ospitalità](#case-proprietà-e-ospitalità)
- [Economia, negozi e lavoro](#economia-negozi-e-lavoro)
- [Bus, tram, metropolitana e motorini](#bus-tram-metropolitana-e-motorini)
- [Cucina napoletana](#cucina-napoletana)
- [Telefoni](#telefoni)
- [Chat di prossimità](#chat-di-prossimità)
- [Calcio, televisione ed eventi](#calcio-televisione-ed-eventi)
- [Missioni, folklore e personaggi](#missioni-folklore-e-personaggi)
- [Carabinieri, reati e tasse](#carabinieri-reati-e-tasse)
- [Musica e radio personalizzabili](#musica-e-radio-personalizzabili)
- [Comandi e controlli](#comandi-e-controlli)
- [Configurazione del server](#configurazione-del-server)
- [Multiplayer e salvataggi](#multiplayer-e-salvataggi)
- [Compilazione e verifiche](#compilazione-e-verifiche)
- [Documentazione e licenza](#documentazione-e-licenza)

## Requisiti e installazione

| Componente | Versione richiesta |
| --- | --- |
| Minecraft | **26.4** |
| Java | **25 o successiva** |
| Fabric Loader | **0.20.1 o successiva** |
| Fabric API | **0.169.3+26.4** o successiva per Minecraft 26.4 |
| Napulicraft | Lo stesso JAR sul server e su tutti i client |

1. Installa Minecraft 26.4 con Fabric Loader.
2. Scarica il JAR di Napulicraft dalle [release](https://github.com/Souhail-dev-cpu/napulicraft/releases) e [Fabric API](https://modrinth.com/mod/fabric-api) per la stessa versione di Minecraft.
3. Copia entrambi i JAR nella cartella `mods` dell'istanza di gioco.
4. Avvia Minecraft con il profilo Fabric.

Per un server dedicato, installa le stesse mod nella sua cartella `mods`. È supportato anche il multiplayer tramite **Apri alla LAN**. Le beta sono versioni preliminari: il numero completo della versione deve coincidere fra server e giocatori.

Su Minecraft 26.4 con Iris e Vulkan, Bloop 1.7.0 richiede `CLOUD_QUALITY=3` per usare alla stessa risoluzione il buffer del cielo e quello della profondità. Metti [Bloop-1.7.0.zip.txt](tools/shaders/Bloop-1.7.0.zip.txt) nella cartella `shaderpacks` accanto a `Bloop-1.7.0.zip`. Se il file delle opzioni esiste già, aggiorna la sola riga `CLOUD_QUALITY`. Ricarica lo shader dopo aver modificato il file e verifica il valore se cambi profilo Bloop dalle impostazioni di Iris.

Il codice, gli asset e i test sono organizzati per funzionalità. L'indice delle sezioni e delle rispettive risorse è in [Gestione della città](docs/GESTIONE_CITTA.md#struttura-del-progetto).

## Primi passi

Su un server dedicato con un salvataggio nuovo si entra direttamente a Napoli. Nei mondi esistenti, in giocatore singolo e in LAN, il primo ingresso accompagna il giocatore nella dimensione di Napoli. In questi mondi puoi usare `/napoli` per raggiungerla e `/napoli esci` per tornare al punto di provenienza registrato. I normali comandi di esplorazione non richiedono privilegi da operatore.

1. Apri `/napoli luoghi`, scegli una meta e segui distanza e direzione durante il cammino.
2. Usa il **tasto destro** su un cittadino per parlare e accedere ai suoi servizi. **Shift + tasto destro** su NPC o giocatori apre il loro inventario per rubare.
3. Usa `/lavoro` e `/lavoro segui` per consultare gli incarichi e raggiungere lo sportello del collocamento.
4. Consulta `/casa` e i cartelli degli immobili per acquistare, affittare o richiedere un mutuo.
5. Apri `/negozio` per una bottega di quartiere e `/trasporti` per la rete cittadina.
6. Premi **J** per aggiungere la tua musica e configurare la radio.

Per un'introduzione giocabile usa **`/inizio`**: conosci un vicino, scegli un lavoro, prendi un mezzo pubblico e compra il pranzo. La guida è facoltativa, si sospende con `/inizio pausa` e conserva le attività completate.

## Menu cittadino e comodità

Premi **O** per aprire il menu cittadino; il tasto è modificabile nei controlli di Minecraft. Sono disponibili anche **`/compagno`** e **`/citta menu`**. Dal menu raggiungi casa, lavoro, portafoglio, botteghe, trasporti, ricettario, guida e inviti.

Il menu usa schede con icone e colori distinti, una barra laterale sugli schermi ampi e navigazione compatta su quelli piccoli. **Per te** raccoglie sei scorciatoie; **Città**, **Vita**, **Amici**, **Soldi** e **Tutto** organizzano gli altri servizi. La ricerca attraversa tutte le categorie: **Ctrl+F** la mette a fuoco, **Invio** apre il risultato quando è unico ed **Esc** cancella prima una ricerca attiva. Il tasto del menu lo richiude quando non stai scrivendo. Preferenze, descrizioni, preferiti e navigazione restano disponibili anche con la GUI ingrandita.

Durante il gioco la scorciatoia del menu ha precedenza sulla schermata amici di Minecraft, anch'essa assegnata a O. Il collegamento segue il tasto scelto nei controlli e si attiva quando non ci sono altre schermate aperte.

Il menu mette in primo piano le attività quotidiane e dispone le schede su due colonne quando c'è spazio. La ricerca mantiene il testo durante il ridimensionamento; **×** la azzera. Scorri le pagine con la **rotella**, **Pag ↑ / Pag ↓** o le frecce in basso. **Indietro** risale alla sezione principale; dalle opzioni ritorni alla scheda aperta. I pulsanti ai limiti delle pagine sono disattivati e le ricerche senza risultati propongono un'azione per ripartire. Usa **Tab** e **Invio** per spostarti fra i controlli e attivarli.

Lavoro, musica, importazione audio, menu del calcio, mosse e televisione condividono colori, contrasto e pulsanti coerenti. Le offerte di lavoro mostrano paga oraria, mansione e contratto attuale. La musica spiega come aggiungere i primi brani, offre un ascolto di 12 secondi e un pulsante per interromperlo; l'importazione conserva il link quando ridimensioni la finestra e torna alla stessa schermata musicale. La radio si può scegliere anche con **frecce e Invio**. L'HUD lascia spazio ai menu mentre sono aperti.

- **Atlante:** cerca per nome, quartiere o servizio, anche senza accenti. Le destinazioni comprendono luoghi, fermate, botteghe, il lavoro e le case di cui sei proprietario o inquilino. **☆ / ★** aggiunge o rimuove fino a 32 preferiti, conservati dopo morte e riavvio. La scheda di un luogo propone indicazioni a piedi, la fermata vicina e un itinerario con le linee attualmente disponibili.
- **Navigatore:** il tracker indica le svolte lungo le strade, gli ingressi, le scale e le banchine della metro. Cerca passaggi effettivamente percorribili nei chunk caricati, controllando sostegno e spazio per la testa; ricalcola se ti allontani dal percorso o trova un ostacolo. Le zone lontane vengono esplorate normalmente durante il cammino. Se non trova un passaggio lo segnala. Le vecchie mete salvate rimangono compatibili.
- **Obiettivi e carriera:** scegli fra automatico, lavoro, missioni, primi passi, meta fissata, lista della spesa, attività del diario o nessun obiettivo. La scelta è persistente. Il lavoro mostra ore, minuti, paga maturata e materiali; un turno già pagato indica **«Turno concluso: torna domani»**. La schermata Carriera mostra XP, turni completati, requisiti e costo della prossima promozione, paga oraria, potenziamenti e riparazioni. Le operazioni continuano a richiedere il banco fisico.
- **Casa:** una schermata raccoglie proprietà, affitto, mutuo, debito, bollette, scadenze, chiavi, ospiti e cene. Acquisto, affitto, mutuo, pagamento, vendita e chiusura dell’affitto propongono un preventivo prima della conferma, con costo immediato e condizioni periodiche. Il preventivo scade dopo 60 secondi ed è utilizzabile una sola volta; se cambiano proprietà o conti occorre richiederne uno nuovo. Acquisto, affitto, mutuo e vendita conservano il requisito di presenza al cartello.
- **Ricettario:** cerca piatti e postazioni, consulta quantità richieste, ingredienti nell’inventario e combustibile. Fissa una ricetta per aggiornare la lista della spesa nell’HUD durante la raccolta. Gli ingredienti ripetuti vengono conteggiati separatamente.
- **Trasporti:** consulta direzione, attesa stimata, disservizi e posti del mezzo quando è presente. Il pannello aggiorna le partenze ogni cinque secondi e usa l’orologio effettivo delle corse, compresi i ritardi. In modalità obiettivo automatico, il viaggio mostra prossima fermata, destinazione di discesa e cambi.
- **Incontriamoci:** fissa una meta e invita un giocatore online a Napoli. Il destinatario può accettare o rifiutare entro due minuti di gioco; il mittente può annullare l’invito. Gruppi, membri, mete e arrivi sono conservati nel salvataggio del mondo. Puoi uscire dal gruppo; se esce il capogruppo, il ruolo passa a un membro rimasto. Il capogruppo può fissare una nuova meta e condividerla con tutti: chi è disconnesso la riceve al rientro. Massimo 32 membri; gli inviti scaduti non tornano validi dopo un riavvio.
- **Diario:** raccoglie mansioni lavorative, missioni di quartiere, incarichi locali, consegne, cittadini che stai aiutando, pagamenti della casa e premi del campionato da ritirare. Seleziona una voce per seguirne le indicazioni; il diario legge i progressi effettivi e rimuove le attività concluse. I punti degli incarichi locali restano rintracciabili anche quando il personaggio non è caricato.
- **Spese:** consulta gli ultimi 100 movimenti del portafoglio, con causale, giorno, ora, importo effettivo e saldo successivo. Acquisti, stipendi, trasporti, multe, tasse, casa e premi sono distinti. La cronologia persiste dopo morte e riavvio e inizia dall’aggiornamento: i movimenti precedenti non vengono ricostruiti.
- **Lingue:** menu cittadino, diario, carriera, casa, gruppi, cronologia, ricettario, trasporti e istruzioni del navigatore usano componenti tradotti dal client in italiano, inglese e napoletano. Anche su server dedicato ogni giocatore conserva la propria lingua. Le traduzioni sono mantenute in `tools/city-ui-translations.txt` e sincronizzate con `node tools/update_city_translations.mjs`.
- **Opzioni:** attiva separatamente pannello cittadino, cucina e tracker, scegli modalità compatta e dimensione del testo, oppure disattiva le notifiche. Le preferenze locali sono salvate in `config/napulicraft-interface.json`. **H** continua a mostrare o nascondere tutti i pannelli.
- **Aiuto:** i primi incontri con botteghe, fermate e postazioni di cucina mostrano un consiglio una sola volta. Dal menu puoi rileggerli, disattivarli e riprendere `/inizio`. Le notifiche uguali vengono raggruppate con un contatore.

Le nuove funzioni sono raggiungibili dallo stesso menu:

- **Lavori cooperativi** (`/compagno cooperative`): il capogruppo sceglie rifornimento del forno, consegna dei ricambi o un guasto reale dei trasporti. Servono almeno due membri. Il fondo comunale riserva il compenso all’accettazione; ogni unità consegnata sul posto viene attribuita al partecipante. La quota finale è proporzionale ai contributi e assegna tutti gli euro del fondo. Ciascuno riscuote una sola volta, anche dopo un riavvio o un cambio del gruppo. L’annullamento restituisce il fondo al comune e conserva i materiali originali per il ritiro individuale. Gli incarichi compaiono anche nel diario.
- **Scambi sicuri** (`/compagno scambi`): i giocatori restano entro sei blocchi, scelgono oggetti, quantità e denaro e controllano entrambe le offerte. Ogni modifica azzera entrambe le conferme. Il server ricontrolla componenti degli oggetti, saldi, proprietà dei motorini e spazio nei due inventari prima di trasferire tutto. Allontanamento, disconnessione, riavvio o scadenza di due minuti interrompono lo scambio senza trattenere materiali.
- **Motorini** (`/compagno motorini`): ultimo mezzo personale utilizzato, posizione, stato e parcheggi segnalati. Il proprietario può ritirare il mezzo vuoto oppure recuperarlo al garage comunale per **10 €**, dopo aver visto il costo e confermato sul posto. Sono esclusi i mezzi occupati. Il recupero invalida la vecchia entità anche nei chunk scaricati; ricevute copiate o vecchie non creano un secondo mezzo. Gli scambi trasferiscono anche la proprietà registrata e conservano la stazione radio.
- **Permessi della casa**: da Casa → Ospiti scegli ospite o coinquilino e configura separatamente porte, elettrodomestici e contenitori. I nuovi ospiti possono entrare e non possono usare elettrodomestici o aprire contenitori; i coinquilini ricevono tutti e tre i permessi, senza gestione della proprietà. Le vecchie invitazioni conservano i diritti precedenti fino a una modifica esplicita. Revoca e cambio del proprietario invalidano i diritti; una chiave non supera un divieto.
- **Economia** (`/compagno economia`): saldo, deposito, spesa settimanale con bollette e ore lavorate necessarie, calcolati dalla paga attuale. Il portafoglio iniziale predefinito passa da 8 a **16 €**; l’esempio minimo costa **15 €** fra deposito della casa più economica, prima settimana, pane e un biglietto. I saldi già salvati restano invariati. La prima riscossione richiede almeno 1000 tick in servizio, circa **50 secondi a 20 TPS**, oltre al compito e al viaggio; il primo attrezzo è incluso. Le botteghe mostrano prezzo base, variazione cittadina, effetto della reputazione e totale.
- **Prestazioni e accessibilità**: il traffico usa ricerche binarie e riutilizza le posizioni già calcolate; gli NPC usano un indice del censimento invalidato a ogni aggiornamento. La rifinitura dei chunk privilegia i quattro più vicini e interrompe il lotto dopo 6 ms fra un chunk e il successivo; il singolo chunk resta un’operazione indivisibile. Le misure opzionali vengono scritte fuori dal thread del server. In Opzioni, il preset leggero limita le particelle cittadine e riduce la distanza delle nuvolette; sono separati riduzione di particelle, lampeggi, scuotimenti, rumori e avvisi testuali equivalenti. Disattivando i modi di accessibilità vengono ripristinate le precedenti impostazioni della telecamera. Queste modifiche non costituiscono una misura del guadagno di FPS su ogni hardware.

Acquisti e prenotazioni spiegano il motivo di un rifiuto, per esempio denaro mancante, inventario pieno, bottega chiusa, fermata lontana o viaggio già prenotato.

Il **tasto destro su un cittadino** apre direttamente il dialogo, con le domande e i servizi disponibili. **Shift + tasto destro su NPC o giocatori**, da vicino e alle loro spalle, apre l'inventario per borseggiare. Un residente resta fermo finché puoi prendere oggetti e la schermata è aperta. Riprende a muoversi quando la chiudi, finisci il bottino disponibile o ti allontani. Il server ricontrolla posizione, direzione dello sguardo e distanza a ogni oggetto preso: se la vittima si gira o ti allontani, il furto viene impedito. Il clic normale sui giocatori non apre l'inventario. L'interfaccia mostra tasche o zaino, barra rapida, mano secondaria e armatura. Puoi rubare soltanto **5 oggetti singoli scelti casualmente per bersaglio e giorno di gioco**: gli slot col bordo azzurro indicano le quantità ancora disponibili; gli altri rimangono consultabili. Ogni clic trasferisce un oggetto. Il limite è condiviso fra tutti i ladri e sopravvive a chiusura della schermata, disconnessione e riavvio; riaprire non cambia la selezione. Il nuovo giorno rinnova la scelta fra gli oggetti ancora presenti. Le tasche dei residenti sono conservate nel mondo e contengono oggetti legati a mestiere, età e personaggio: per esempio pesce e attrezzi da pesca, legno per il falegname, ingredienti per il fornaio e documenti per gli impiegati. Anche persone dello stesso mestiere hanno contenuti diversi. Negli NPC gli oggetti equipaggiati restano consultabili e non si possono sottrarre. Tasche svuotate, cambi di lavoro e vecchi salvataggi non rigenerano gli oggetti già rubati. Inventario pieno, oggetto spostato, bersaglio lontano o non più disponibile impediscono il trasferimento. In città i testimoni possono allertare i Carabinieri. La fiducia del cittadino cala alla chiusura del tentativo, se hai preso qualcosa. Anche il pulsante **Parla** nella schermata delle tasche permette di tornare a dialoghi, negozi e lavori.

## Funzionalità principali

| Sistema | Contenuti |
| --- | --- |
| Città | Area di 4.096 × 1.360 blocchi, dieci volte l'area precedente; atlante con 50 mete, di cui 45 nuove |
| Popolazione | 120 cittadini iniziali nel nucleo e fino a 570 nei quartieri, secondo la configurazione |
| Quartieri abitati | 19 quartieri dell'espansione con 38 case per le famiglie e 19 botteghe |
| NPC | Identità persistenti, età, famiglie, bisogni, personalità, memoria, relazioni, gesti e routine |
| Abitare | 35 immobili acquistabili o affittabili, mutui, bollette, chiavi, campanelli, ospiti e cene |
| Lavoro | 1.000 mestieri, di cui 85 professioni originarie e 915 specializzazioni a lotto, più gli otto contratti a ore |
| Trasporti | Dieci linee di bus, tram e metro con fermate, passeggeri, capienza, biglietti e cambi |
| Cucina | 82 ricette, quattro postazioni, ingredienti rinnovabili, effetti alimentari e progressione da pizzaiolo |
| Attività | Calcio giocabile, torneo dei quartieri, TV, eventi, missioni e obiettivi personali degli abitanti |
| Contenuti caratteristici | Motorini a tre posti, radio locale, Munaciello, personaggi parodistici e sistema di polizia |

Le **38 case dell'espansione sono alloggi per le famiglie**, distinti dai **35 immobili del catalogo acquistabile** tramite `/casa`.

## La città e i suoi quartieri

Napoli si trova nella dimensione dedicata `napuli:napoli`. L'area ampliata misura **5.570.560 blocchi quadrati**, esattamente dieci volte quella precedente, e collega il nucleo originario alle nuove destinazioni.

Il centro conserva luoghi come Galleria Umberto I, Piazza del Plebiscito, Castel dell'Ovo, Borgo Marinari, Spaccanapoli, Mergellina e le pendici del Vesuvio. L'espansione aggiunge, fra gli altri:

| Zona | Luoghi rappresentati |
| --- | --- |
| Vomero e Arenella | Piazza Vanvitelli, Castel Sant'Elmo, Certosa di San Martino, Villa Floridiana, Piazza degli Artisti e Piazza Medaglie d'Oro |
| Chiaia | Piazza Amedeo, Piazza dei Martiri, Piazza Vittoria, Villa Comunale e Piazza Sannazaro |
| Posillipo | Palazzo Donn'Anna, Marechiaro, Parco Virgiliano e Pausilypon |
| Fuorigrotta | Stadio Diego Armando Maradona, Mostra d'Oltremare e Piazzale Tecchio |
| Bagnoli | Pontile nord, Città della Scienza e panorama di Nisida |
| Soccavo e Pianura | Piazza Giovanni XXIII e Piazza San Giorgio |
| Scampia e Secondigliano | Parco Ciro Esposito e Corso Secondigliano |
| Stella, Sanità e Capodimonte | MANN, Piazza Cavour, Basilica di Santa Maria della Sanità, Fontanelle, Catacombe di San Gennaro, Museo e Real Bosco di Capodimonte |
| Foria, San Lorenzo e Vicaria | Orto Botanico, Piazza Carlo III, Real Albergo dei Poveri, Duomo, Porta Capuana, Piazza Garibaldi, Napoli Centrale e Piazza Nazionale |
| Poggioreale e Mercato | Centro Direzionale, Piazza Mercato e Piazza del Carmine |
| Napoli est | Piazze di Ponticelli, Barra e San Giovanni a Teduccio e Museo Ferroviario di Pietrarsa |

La ricostruzione adatta scala, distanze e architetture a Minecraft. Nomi e riferimenti geografici seguono Napoli, mentre isolati e collegamenti sono sintetizzati per il gioco. L'atlante offre indicazioni a piedi e conserva la meta scelta: consultare un luogo non teletrasporta il giocatore.

I nuovi settori vengono generati nei chunk esplorati, con un massimo di quattro chunk per tick. Gli edifici hanno interni accessibili. Le strade collinari raccordano le quote con gradini continui e fondazioni, mantenendo le altezze degli edifici. Gli ingressi residenziali hanno porte inserite in vani con muratura completa ai lati e sopra.

L'[atlante della città](docs/MAPPA_NAPOLI.md) raccoglie dimensioni, luoghi e fonti geografiche.

Le botteghe e le case dei quartieri ricevono palette, tende, piante e dettagli diversi secondo costa, colline, centro storico e zona orientale. Il paesaggio sonoro locale segue orari e presenza dei giocatori. I percorsi distinguono il livello del terreno dal piano del pontile e del lungomare; gli accessi alla metro hanno aperture verso tutte le banchine servite.

Gli operatori possono avviare **`/citta verifica`**: controlla nei chunk reali gli accessi di case, botteghe, incroci, luoghi dell'atlante e metro. Il rapporto `napulicraft/reports/accessibilita.csv` distingue passaggi validi, blocchi e personalizzazioni. Nel mondo in uso la verifica legge i chunk caricati e segnala le altre aree come NON_CARICATO. Il task runCityAudit visita tutti i bersagli nel mondo di prova.

## Come funzionano gli NPC

### Identità e simulazione persistente

I cittadini appartengono a un'anagrafe gestita dal server. Ogni abitante conserva identità, nome, età, famiglia, indirizzo, lavoro, denaro, provviste, personalità, reputazione, relazioni ed eventi personali.

Vicino ai giocatori, l'abitante è un'entità che cammina, usa gli ambienti e svolge le proprie attività. Lontano dai giocatori continua attraverso i dati: posizione, viaggio, tempi, bisogni e progressi vengono conservati senza tenere caricata l'intera città. Quando torna visibile riprende dalla situazione registrata. L'identità viene mantenuta evitando di creare un secondo corpo dello stesso cittadino.

Il preset prevede **50.000 residenti iniziali simulati**. Fino a 690 fanno parte del censimento familiare, di cui 120 nel nucleo e 570 nei quartieri. Gli altri abitanti hanno identità, occupazioni e turni calcolati quando servono. Si alternano presso i luoghi del proprio quartiere. La città crea le entità vicine ai giocatori entro i limiti di densità configurati.

Di notte una parte degli adulti continua a passeggiare e incontrarsi vicino alle botteghe, con orari di rientro diversi, piccoli ritrovi e musica di strada. Stanchezza, salute e bisogni urgenti hanno la precedenza; i bambini mantengono i propri orari. Nei quartieri il commerciante del turno serale può servire dalle **18:00 alle 04:30**, quando è effettivamente al lavoro e restano scorte. Chi lavora di notte riposa di giorno; la gestione della scuola preferisce il genitore del turno diurno. Alcune finestre restano illuminate fino a tardi. Anche chi si trova ai piani superiori raggiunge la scala prima di uscire.

Ci sono **otto borseggiatori** per impostazione predefinita, legati a identità persistenti del censimento. Agiscono in strada la sera e la notte: cercano una vittima, si avvicinano, tentano il furto per quattro secondi e fuggono. Guardarli, allontanarsi o una pattuglia visibile interrompono il tentativo. I testimoni e le vittime NPC possono segnalarli ai Carabinieri. Il furto riguarda soltanto il denaro, al massimo **8 €** per episodio; Creativa e Spettatore sono esenti. Il denaro viene conservato come refurtiva: raggiungere il ladro e usare il **tasto destro**, oppure il suo arresto, lo restituisce al proprietario. I rimborsi offline o con portafoglio pieno restano in sospeso senza duplicare o distruggere la somma. Ladri e vittime hanno tempi di attesa fra i tentativi.

Gli abitanti lontani continuano a vivere nella simulazione senza caricare altre zone. Il server può far entrare fino a otto cittadini e quattro passanti di fondo ogni secondo. Il preset ammette nuovi arrivi fino a 112 residenti e passanti vicino a un giocatore e fino a 288 complessivi. Gli incontri nelle piazze usano punti personali diversi. Le chiacchiere richiedono vicinanza e visibilità e cedono il passo a scuola, lavoro e bisogni urgenti.

### Bisogni, orari e spostamenti

Fame, riposo, igiene, socialità, divertimento, bisogni fisiologici, salute e umore influenzano le priorità. Abitudini individuali introducono differenze negli orari; pioggia, malattia, stanchezza e impegni possono cambiare il programma.

Una giornata può comprendere scuola o lavoro, spesa, preparazione dei pasti, faccende, incontri, TV e sonno. Medici, infermieri, autisti e carabinieri possono avere turni serali. Gli abitanti usano percorsi a piedi e trasporto pubblico; se un mezzo tarda troppo o è pieno possono proseguire a piedi.

La navigazione comprende porte di legno, gradini, scale a pioli, rampicanti e alcune botole. Porte, postazioni e fermate gestiscono attese e prenotazioni; le sedute hanno un singolo occupante. Gli NPC presenti aspettano i veicoli prima di attraversare.

### Attività domestiche e mestieri visibili

I residenti usano il bagno a turno, distinguono WC, lavaggio delle mani e doccia, scelgono letti completi e posti liberi, studiano anche alle scrivanie dei piani superiori e si siedono su sedute diverse. I bisogni degli NPC visibili migliorano dopo l’uso effettivo dei mobili. Le tappe sui pianerottoli rendono affidabili salita e discesa fra le stanze. Dettagli e prove sono in [Routine domestiche](docs/ROUTINE_DOMESTICHE.md).

Un pasto segue una sequenza concreta: **frigo → preparazione → cottura → apparecchiatura → consumo → lavaggio**. Il residente raggiunge le postazioni e usa ingredienti e risorse disponibili. La fame migliora quando mangia; lavare i piatti richiede acqua. Se una postazione è occupata, può aspettare o dedicarsi a un'altra fase compatibile.

Gesti, oggetti impugnati, suoni, particelle ed espressioni rendono riconoscibili le azioni. Stanchezza e umore influenzano postura e movimento. Spesa, pacchi, piatti, bucato e rifiuti lasciano tracce persistenti; quando piove i panni bagnati vengono ritirati.

Anche alcuni lavori hanno fasi materiali: il fornaio trasforma ingredienti in pane, il barista serve clienti consumando caffè, il corriere consegna pacchi, il netturbino porta i rifiuti al bidone, il manutentore usa ricambi e il medico consuma medicine. Materiali prenotati e fasi completate vengono salvati per evitare prodotti o compensi duplicati.

Il falegname lavora legname del magazzino per produrre assi; il cameriere raggiunge il cliente con una porzione prenotata; il giardiniere pianta nelle aiuole consumando semi. Le riparazioni domestiche usano anche le assi prodotte. I manutentori possono rimettere in servizio mezzi guasti della rete pubblica.

### Memoria, dialoghi e reputazione

I cittadini ricordano incontri in giorni diversi, acquisti, favori, aggressioni e promesse. Un cliente abituale può essere riconosciuto; la fiducia modifica saluti, disponibilità commerciale e prezzi. Ripetere clic nello stesso giorno non costruisce da solo un'amicizia.

Le conversazioni contestuali tengono conto di bisogni, turno, scorte e obiettivi. Un testimone può riferire dove ha visto una persona, indicando quando: la sua conoscenza deriva da avvistamenti effettivi. Le notizie passano fra persone vicine, con una fonte e una credibilità che diminuisce nei passaggi. `/quartiere voci` mostra ciò che è stato raccontato al giocatore.

Il clic destro su un residente apre una conversazione con un campo **Scrivi una domanda**. Puoi chiedere «Come stai?», «Che lavoro fai?», «Parlami della tua famiglia», «Posso aiutarti?», «Dov'è la fermata?» o «Hai visto Ciro Romano?». **Raccontami di più** e domande come «Perché?» proseguono l'ultimo argomento. Ogni coppia cittadino/giocatore conserva il proprio argomento attraverso i salvataggi. Il pulsante **Servizi e favori** mantiene accessibili negozi e incarichi. Le frasi sono interpretate localmente in italiano con risposte legate alla simulazione; non serve un servizio di IA esterno.

Puoi anche usare `/parla` per il vicino più prossimo, `/parla "Nome Cognome"` oppure `/parla "Nome Cognome" Come stai?`. I vecchi comandi con UUID restano validi. La conversazione richiede un cittadino vivo entro sei blocchi e senza pareti fra voi; chi dorme rimanda al mattino. Gli abitanti liberi si fermano brevemente e guardano l'interlocutore, senza abbandonare lavoro o cure. I ricordi degli avvistamenti vengono aggiornati a rotazione, così anche gli ultimi NPC caricati osservano i propri vicini. Un nome ambiguo richiede una scelta esplicita.

Le preferenze personali restano legate all'identità: pietanza preferita, saluto, bottega abituale, ricerca di tranquillità e amici fidati influenzano dialoghi e tempo libero. Quando un acquisto è possibile, lo spuntino preferito consuma denaro e scorte reali; gli incontri con gli amici richiedono relazioni già costruite.

Le battute compaiono in **nuvolette sopra la testa di chi parla**. Seguono il personaggio, si orientano verso la camera, vanno a capo e scompaiono automaticamente; i testi lunghi sono suddivisi in pagine. Le conversazioni raggiungono i destinatari vicini. Avvisi di sistema e menu mantengono le proprie interfacce.

Le risposte dirette sostituiscono subito le vecchie battute dello stesso NPC, così la nuvoletta resta allineata alla domanda appena fatta. Le conversazioni ambientali mantengono la propria coda di lettura.

### Famiglie, relazioni e obiettivi

Le famiglie possono formare coppie, avere figli e cercare un'abitazione adatta. Le nascite rispettano disponibilità economica, provviste, posti in casa e limite di popolazione. I neonati rimangono a casa; i bambini crescono, frequentano la scuola e cercano lavoro da adulti. La scala iniziale è di **sette giorni Minecraft per un anno**, configurabile dal server.

Amicizie e relazioni richiedono incontri ripetuti e affinità. Compleanni, traslochi, lutti e separazioni lasciano ricordi; pensionamento ed eredità fanno parte del ciclo di vita. Le faccende familiari vengono assegnate secondo capacità e disponibilità.

Alcuni abitanti vogliono riparare un forno, trovare un impiego o risparmiare per una casa. Puoi accettare un aiuto dal dialogo e seguirlo con `/abitanti`. Consegnare materiali, accompagnare una persona al municipio o contribuire al risparmio produce conseguenze effettive; gli impegni hanno condizioni e, in alcuni casi, scadenze.

### Quartieri e servizi

Scene brevi coinvolgono cittadini esistenti: anziani al bar, conversazioni fra vicini, panari dai balconi, genitori con bambini e richieste di silenzio. Orario, meteo, età e presenza dei partecipanti determinano quando possono verificarsi.

Scuola, ambulatorio e municipio dipendono da orari, personale disponibile e risorse. Una visita richiede un medico e medicine; la scuola richiede un insegnante e presenza dell'alunno; il collocamento richiede un impiegato. `/servizi` mostra la situazione.

Nei 19 quartieri aggiuntivi le famiglie iniziali comprendono due adulti e due bambini. Ogni quartiere ha un fornaio e un secondo lavoratore fra insegnante, medico, netturbino e corriere. La seconda casa offre spazio alla crescita delle famiglie. Le routine usano gli stessi sistemi del nucleo cittadino.

## Case, proprietà e ospitalità

Il catalogo comprende **35 immobili acquistabili o affittabili**, con identificativi stabili. Le famiglie hanno anche alloggi iniziali; l'espansione aggiunge altre 38 case assegnabili agli abitanti.

Le case includono punti d'uso per cucina, bagno, soggiorno, camere, studio e lavanderia. Secondo il modello sono presenti crafting, fornace, affumicatore, forno a legna, frigo e armadi con inventario, tavolo, divano, TV, lavabo, WC, doccia, letti e scrivania. Frigoriferi e armadi usano inventari vanilla; gli alimenti conservano il normale comportamento Minecraft.

Dal cartello puoi comprare, affittare o richiedere un mutuo. Il mutuo richiede un **acconto del 20%**, applica un **interesse totale del 10%** e prevede **12 rate**. Le scadenze sono ogni sette giorni di gioco; le rate comprendono 2 € di bollette e il server tenta il pagamento automatico. Tre scadenze insolute portano alla chiusura di un affitto o di un mutuo non estinto. La rivendita avviene all'80% del prezzo, dopo il saldo del debito.

### Cinque occupanti ordinari, con ospiti autorizzati

Ogni casa ha **cinque posti ordinari complessivi per NPC e giocatori, bambini inclusi**. Il proprietario o l'inquilino può invitare amici e NPC: **gli ospiti autorizzati possono entrare e restare anche oltre il limite di cinque**, senza consumare i posti dei residenti.

Gli inviti si gestiscono dal cartello, con **Ospiti e inviti**, o tramite `/casa ospiti ID`. Sono salvati con il mondo e rimangono validi fino alla revoca; vendita, cambio di proprietario o fine dell'affitto li annullano. Un invito permette l'ospitalità e l'uso degli ambienti, mentre proprietà, costruzione, vendita e gestione degli inviti rimangono al titolare.

Il campanello permette di chiedere accesso. Le chiavi funzionano soltanto per chi possiede ancora un'autorizzazione valida: conservarne una copia non aggira una revoca. Gli NPC invitati possono venire nel tempo libero serale. Un abitante senza posto o invito aspetta all'ingresso e può proporre un incontro al bar.

### Cene organizzate

Scegli **Organizza una cena** dal cartello oppure usa `/cena organizza ID MINUTI`, con un anticipo da 1 a 30 minuti. Invita giocatori o NPC, raccogli le conferme e aggiungi pane alle porzioni condivise con `/cena cibo ID QUANTITÀ`.

Gli NPC valutano salute, fiducia e impegni prima di accettare e possono portare una razione dalla propria dispensa. Consumare una porzione richiede la presenza in casa. Il menu mostra invitati, arrivi e cibo; al termine gli ospiti tornano alle proprie attività. Il padrone può annullare la cena e ritirare gli avanzi una sola volta.

La cena concede agli ospiti confermati un accesso temporaneo anche oltre i cinque posti. Alla fine scade quel permesso; eventuali inviti permanenti rimangono validi.

## Economia, negozi e lavoro

Il denaro del giocatore è gestito dal server e consultabile con `/portafoglio`. Stipendi, acquisti, casa, trasporti, tasse e premi utilizzano il sistema economico della città.

### Botteghe e filiera alimentare

Le **19 botteghe dell'espansione** hanno scorte e cassa separate. Vendono pane, caffè, mele, pesce cotto, torce e attrezzi. Una vendita consegna oggetti reali, riduce le disponibilità e trasferisce il pagamento alla bottega. Servono un negoziante presente, un turno aperto e denaro sufficiente.

Produzione, ingredienti e consegne incidono sulle scorte. Il forno e il mercato del nucleo cittadino condividono una filiera in cui il grano diventa farina e la farina diventa pane; il mercato compra dal forno. Scioperi, guasti o lavoratori assenti possono rallentare il servizio. Fiducia, reputazione e mercato modificano i prezzi previsti dai rispettivi sistemi commerciali.

Quando manca grano puoi accettare una consegna dal dialogo del commerciante. Gli incarichi per forno e mercato richiedono otto grano e pagano 12 €, ridotti a 6 € dopo cinque minuti. La consegna entra nelle scorte e può essere riscossa una sola volta.

### Professioni NPC e contratti del giocatore

Il catalogo comprende **1.000 mestieri**. Le 85 professioni originarie determinano turni, carriere e comportamento dei residenti. Le 915 specializzazioni aggiungono lotti di fabbricazione, taglio, cottura, tintura e fornitura. I giocatori scelgono un contratto e i residenti idonei ricevono automaticamente una specializzazione della loro professione. Apri `/mestieri` oppure consulta la [guida ai lavori](docs/LAVORI_E_CARRIERE.md). Presenze, esperienza, reputazione, salute e riposo contribuiscono alle promozioni. I carabinieri hanno otto gradi.

Il giocatore dispone di **otto contratti cittadini**: fornaio, facchino, mercante, netturbino, giardiniere, pescatore, corriere e falegname. `/lavoro` mostra stato e offerte; il collocamento e i punti di lavoro guidano attraverso mansioni e pagamento.

Il primo turno assegna l'attrezzatura del mestiere. La freccia segue **raccolta → preparazione → consegna → timbratura**: per il falegname indica gli alberi, poi il banco per trasformare i tronchi in assi e infine il destinatario. Sei querce dell'area artigiana ricrescono durante la notte; il campo viene ripristinato usando semi. La ricrescita rispetta costruzioni e contenitori dei giocatori.

Le mansioni richiedono più lavoro: **16 assi** per il falegname, **4 pani**, **12 unità di grano**, **4 alberelli**, **3 merluzzi**, **3 viaggi** per facchini e corrieri oppure **8 zone da pulire con 5 passate ciascuna**. Dopo la prima ora, la paga cresce anche con i minuti aggiuntivi. Puoi continuare le attività per allungare il turno fino a otto ore; dopo due ore senza attività il conteggio si sospende.

Presso ciascun contratto trovi un **banco CARRIERA**: esperienza e turni pagati consentono di passare da Apprendista a Qualificato, Specialista e Maestro. Sono disponibili potenziamenti, riparazioni e sostituzioni dell'attrezzo. I progressi sono separati per mestiere e persistono nei salvataggi. Stipendi e interventi pubblici usano un fondo finanziato anche da tariffe, vendite e tasse; le consegne riforniscono le scorte pertinenti.

Consulta la [guida ai lavori e alle carriere](docs/LAVORI_E_CARRIERE.md) per materiali, requisiti, costi e comandi.

## Bus, tram, metropolitana e motorini

### Rete pubblica

Dieci linee collegano il centro e i nuovi quartieri:

| Linea | Collegamenti principali nel gioco |
| --- | --- |
| M1 | Scampia, Medaglie d'Oro, Vanvitelli, Museo, Dante, Municipio, Duomo, Garibaldi e Centro Direzionale |
| M6 | Mostra, Augusto, Lala, Mergellina, Arco Mirelli, San Pasquale, Chiaia e Municipio |
| B1 | Arenella, Soccavo, Pianura e Fuorigrotta |
| B2 | Mergellina, Posillipo e Bagnoli |
| B3 | Sanità, Capodimonte, Secondigliano e Scampia |
| B4 | Foria, San Lorenzo, Vicaria e Centrale |
| B5 | Centrale, Centro Direzionale, Ponticelli, Barra e San Giovanni |
| B6 | Vomero, San Martino, Floridiana e Chiaia |
| N7 | Collegamento notturno fra Secondigliano, Centrale, Municipio e Mercato |
| T1 | Tram fra Municipio, Mercato, Carmine, San Giovanni e Pietrarsa |

Bus, tram e metro hanno rispettivamente **8, 12 e 16 posti**. Le fermate distinguono direzioni, attese e code. Pioggia, ostacoli, ritardi e scioperi influiscono sul servizio. Le stazioni della metropolitana comprendono banchine, gallerie, binari, illuminazione, scale e ascensori.

I mezzi hanno carrozzerie distinte e abitacoli cavi: auto lunghe 4,6 blocchi con quattro posti, bus da 8,4, tram da 10,4 e metro da 12. Puoi vedere attraverso i vetri e guardarti intorno dall'interno, fra sedili, cruscotto, volante, pavimento e illuminazione. Le porte si animano durante salita, discesa e soste; le pattuglie e i taxi hanno allestimenti propri. Anche i motorini sono più grandi, con specchietti, parafanghi e posti riposizionati.

Sui mezzi pubblici, **Spazio** alterna sedile e corridoio; **W/S** permettono di spostarsi nel corridoio restando a bordo durante il viaggio. Un'altra pressione di Spazio occupa il sedile libero più vicino. I passeggeri hanno posti separati e non possono sovrapporsi in piedi. **Shift** fa scendere, cercando un punto libero accanto al mezzo.

Il biglietto costa **2 € di gioco**, si paga alla salita e vale 6.000 tick, includendo i cambi del viaggio. Se il mezzo è pieno non viene addebitato. Destinazione, pagamento e cambi restanti vengono salvati per riprendere dopo una riconnessione senza pagare nuovamente la stessa corsa.

Usa `/trasporti`, il cartello della fermata o `/trasporti viaggia DESTINAZIONE` da una fermata vicina. Anche gli NPC usano la rete per i tragitti lunghi e percorrono a piedi l'ultimo tratto.

Gli adulti hanno preferenze stabili fra **motorino, auto e trasporto pubblico**. Per andare al lavoro o raggiungere altre mete recuperano il proprio mezzo, guidano sulle strade, danno precedenza ai pedoni e parcheggiano prima di proseguire a piedi. Il carburante costa al residente 1 € per il motorino o 2 € per l'auto, addebitati solo dopo la salita. I minorenni usano i mezzi pubblici; con la pioggia anche chi preferisce il motorino cerca un collegamento pubblico. Nei vicoli del centro senza un itinerario stradale adatto gli NPC proseguono a piedi o usano la rete.

Anche per gli NPC il biglietto pubblico costa 2 €, comprende i cambi e viene addebitato alla salita. I passeggeri fuori vista conservano il posto e il viaggio. Percorsi, destinazioni e parcheggi sono salvati e lontano dai giocatori i viaggi continuano senza caricare nuovi chunk. Al termine di un tragitto privato, il veicolo libera la carreggiata e conserva nel registro la posizione di sosta. Prima di ogni partenza il conducente verifica che ci sia spazio nella corsia. Il limite complessivo predefinito è di **24 veicoli privati NPC visibili**, configurabile separatamente dalla popolazione.

Puoi rubare e guidare **auto e motorini dei residenti, comprese le pattuglie**, con il **tasto destro** da vicino. Se un NPC è al volante, aspetta che il mezzo sia fermo o lento: il conducente scende in un punto sicuro vicino e tu prendi i comandi. **W/S** accelerano e inseriscono la retromarcia, il **mouse** sterza e **Shift** fa scendere. In un'auto già guidata da un giocatore puoi salire come passeggero, fino a quattro persone; il conducente conserva i comandi. Quando scende, il primo passeggero rimasto prende il posto di guida.

Il proprietario fatto scendere e i testimoni che vedono la scena possono chiamare il **112**; un carabiniere presente può intervenire subito. Un furto senza testimoni non genera una segnalazione casuale. Sottrarre un mezzo parcheggiato è furto, cacciare il conducente è rapina: la denuncia avvia i normali inseguimenti, anche motorizzati. Gli osservatori devono essere vivi, svegli, vicini, rivolti verso la scena e con la visuale libera.

Il mezzo rubato conserva la propria identità e resta salvato quando lo parcheggi o ti riconnetti. Il proprietario continua a spostarsi a piedi o con i mezzi pubblici senza far apparire una copia del veicolo. I motorini rubati si guidano e si parcheggiano, senza trasformarsi in oggetti o ricevute del garage personale. Taxi, autobus, tram e metro mantengono i propri servizi di trasporto.

Auto e motorini hanno **motori udibili distinti**, con tono e volume che seguono la velocità, e un clacson utilizzabile dal conducente con **C**. **X** accende o spegne i fari: di default si accendono automaticamente durante la marcia di notte o con la pioggia. Illuminano realmente la strada e rispettano muri e costruzioni; le sorgenti temporanee vengono ripulite quando il mezzo si allontana, si spegne o il chunk viene ricaricato. I comandi si possono riassegnare nelle opzioni.

Gli **incidenti contro muri e altri veicoli** riducono la condizione in base alla forza dell'urto; le manovre lente non danneggiano il mezzo. Un veicolo danneggiato perde prestazioni, può emettere fumo e, sotto il 10%, non riesce più a muoversi. Il cruscotto mostra velocità, condizione e stato dei fari. Da fermo, **Shift + clic destro con un lingotto di ferro** ripara il 25% della condizione, consumando il lingotto in sopravvivenza. Danni e scelta dei fari vengono salvati; riporre o recuperare il motorino dal garage non lo ripara gratuitamente. Gli NPC con un mezzo guasto proseguono a piedi o con i trasporti pubblici, e i carabinieri possono continuare l'inseguimento a piedi.

`/problemi` mostra gli interventi pubblici. Un guasto ferma realmente la linea interessata; ripararlo richiede di raggiungere il punto e consegnare due lingotti di ferro. Il fondo lavori paga 20 € e il servizio riparte. Un intervento già concluso non può essere riscosso nuovamente.

Le linee sono un adattamento per Napulicraft: M1 seleziona alcune fermate principali e M6 riprende gli otto nomi della linea reale. Percorsi di superficie, frequenze, capienze e tariffe appartengono alla simulazione. La [guida ai trasporti](docs/QUARTIERI_E_TRASPORTI.md) riporta dettagli e riferimenti.

### Motorino a tre posti

Il motorino può ospitare **tre giocatori**. Il primo è il conducente; il secondo e il terzo occupano i posti successivi. Il conducente accelera con **W**, arretra con **S** e orienta il mezzo con il mouse. **Shift** fa scendere.

Se il conducente scende o si disconnette, il passeggero successivo prende il comando e mantiene la stazione radio selezionata. Solo il conducente può cambiare radio. Un quarto giocatore non può salire.

**Shift + tasto destro** raccoglie un motorino vuoto. Un mezzo occupato non può essere raccolto; se l'inventario è pieno rimane nel mondo. La radio si spegne quando il mezzo resta vuoto.

## Cucina napoletana

La cucina comprende **82 ricette** disponibili in sopravvivenza, nel ricettario e nella scheda creativa. Gli ingredienti aggiuntivi si ricavano da risorse vanilla rinnovabili; le ricette sono accessibili senza completare missioni o raggiungere una reputazione.

| Postazione | Funzione |
| --- | --- |
| Forno a Legna Portatile | Cottura di pizze, dolci e preparazioni, con tronchi come combustibile |
| Tavolo da Pizzaiolo | Ingredienti, impasti, preparazioni crude e insalate |
| Banca della Frittura | Cottura dei fritti con olio |
| Banca del Caffè | Chicchi, caffè, rum da cucina, vini, liquori e acqua di cocomero |

Le postazioni si possono costruire, piazzare, usare e trasportare. Fra le pietanze ci sono pizza margherita e a portafoglio, fritto misto, sfogliatelle, babà, pastiera, zeppole, struffoli, roccocò, mustaccioli, casatiello, lasagne, chiacchiere, spaghetti alle vongole, baccalà, capitone, minestra maritata, insalata di rinforzo, salsiccia e friarielli, gattò e sartù.

La sezione **Vini e liquori** di `/negozio` vende Amaro Napoletano, Crema di Limone, liquori di Finocchietto, Liquirizia e Mandorla, Falanghina, Aglianico, Prosecco, Spumante, Grappa e Champagne. Le 11 bevande hanno texture proprie e ricette nella crafting table e nella Banca del Caffè. Restituiscono la bottiglia vuota e condividono con il Limoncello il conteggio dell'ubriachezza: tre alcolici in un minuto, anche diversi, attivano gli effetti comici.

Gli alimenti hanno effetti differenti: cure, rigenerazione, fortuna, resistenza e bonus temporanei, talvolta seguiti da penalità. Gli struffoli curano anche i compagni della stessa squadra vanilla vicini. La pizza a portafoglio e le chiacchiere si consumano rapidamente senza interrompere la corsa.

La **Borsa del Fritto** contiene porzioni e ne rigenera una al minuto fino al limite previsto. Il **Sartù di Riso** sblocca un enigma con ricompensa unica. Preparare pizze aumenta una reputazione personale: alle soglie di 5, 15 e 30 pizze si ottiene il supporto di uno, due o tre aiutanti durante le missioni dei clan.

L'interfaccia mostra **Fame Napoletana**, che rappresenta la sazietà eccessiva, e **Calore**. Troppi fritti appesantiscono il personaggio; sole, ambienti caldi e fuoco fanno salire la temperatura. Acqua di cocomero, ombra e acqua aiutano a rinfrescarsi. **H** mostra o nasconde il pannello insieme a quello cittadino.

La [guida alla cucina](docs/CUCINA.md) e il [ricettario completo](docs/CUCINA_RICETTE.md) indicano ingredienti, quantità, effetti e durate.

## Telefoni

Da **Chiamate → Servizi cittadini** puoi ordinare una pizza, chiamare i carabinieri o prenotare un taxi. Il fattorino parte dalla pizzeria o dal forno abilitato più vicino, scende dal motorino, apre il bauletto e ti consegna la pizza con il tasto destro per **8 €**. Poi torna allo stesso punto di partenza. Il **112** trasmette le segnalazioni e il **118** invia l'ambulanza. Il taxi applica la tariffa una volta sola alla salita. Taxi e ambulanza hanno un tempo di preparazione, viaggiano sulle strade e cercano percorsi alternativi quando trovano una chiusura. [Servizi, strade e pattuglie](docs/GESTIONE_CITTA.md#servizi-e-viabilità)

**OnePlus 16, vivo X500 Pro Max, iQOO 15, iQOO 16 e OnePlus 15** sono oggetti 3D costruibili, con hardware delle versioni cinesi e interfacce ricreate di ColorOS e OriginOS. Porta un telefono nello zaino e premi **P**, usa **`/telefono`** oppure fai tasto destro con il telefono in mano.

Ogni giocatore riceve un **numero personale casuale +39**, persistente nel mondo. La rubrica è personale: salva un numero oppure scambia i contatti con chi si trova entro 8 blocchi, con accettazione del destinatario. Usa **`/telefono mio`**, **`/telefono scambia Nome`** e **`/telefono accetta Nome`**. Solo gli OP possono usare **`/telefono numero Nome +39 666 666 666`** per impostare un numero personalizzato univoco.

Le interfacce ColorOS e OriginOS hanno widget e dock distinti, badge e centro notifiche. Le app includono GPS e navigazione pedonale a Napoli, tastierino, chiamate vocali con accettazione e cronologia, messaggi privati con ricevute di lettura e invio della posizione, contatti, fotocamera, galleria fotografica, note persistenti, calcolatrice e impostazioni. Il microfono parte spento. Un caricatore USB-C e redstone ripristinano la batteria. Modelli, ricette, hardware e comandi sono nella [guida ai telefoni](docs/TELEFONI.md).

### Scorte dei vicoli

Apri **E → Scorte dei vicoli** per vedere le sostanze e il tabacco che porti con te, la quantità e gli effetti di gioco. **Usa** mette l'oggetto in mano e avvia l'animazione. Puoi usare gli stessi oggetti con il tasto destro. Alla fine viene consumata una sola unità e scatta una breve attesa condivisa. Gli acquisti e i ritiri continuano dal mercato simulato del telefono. Le vecchie scorte su carta vengono convertite quando entrano nell'inventario.

## Chat di prossimità

La chat normale raggiunge soltanto i giocatori nella **stessa dimensione, entro 15 blocchi** dal mittente. La distanza include altezza e dislivelli; il confine dei 15 blocchi è incluso. Anche il mittente vede il proprio messaggio. La selezione dei destinatari avviene sul server, mantenendo firme e filtri nativi dei messaggi.

Con **`/urlo messaggio`** raggiungi tutti i giocatori **entro 70 blocchi**, sempre nella stessa dimensione. Il messaggio appare anche al mittente ed è contrassegnato da **URLO**. Il comando è disponibile a tutti; usa la posizione effettiva del mittente al momento della consegna e include il confine dei 70 blocchi. Esempio: `/urlo La piazza è aperta a tutti!`.

Per parlare privatamente con un giocatore vicino:

| Comando | Distanza massima | Destinatari |
| --- | --- | --- |
| `/sussurro NomeGiocatore messaggio` | 5 blocchi | Solo mittente e giocatore indicato |
| `/bisbiglio NomeGiocatore messaggio` | 2 blocchi | Solo mittente e giocatore indicato, come all'orecchio |

Esempi: `/sussurro Luca Ci vediamo alla banca` e `/bisbiglio Luca Seguimi piano`. Entrambi i comandi sono disponibili a tutti i giocatori. Il completamento propone le persone vicine; se il destinatario si allontana o cambia dimensione prima della consegna, il messaggio non viene inviato e il mittente riceve un avviso. I messaggi e le chiamate dei telefoni possono raggiungere i rispettivi destinatari anche a distanza.

## Calcio, televisione ed eventi

Il centro sportivo permette di **giocare o assistere alle partite**, scegliere un ruolo, allenarsi in palestra e sviluppare la carriera calcistica. L'HUD mostra la stamina e i comandi pertinenti al possesso. Con **U** apri il selettore compatto per tiro teso, tiro a giro, pallonetto, roulette, finta di corpo e tocco laterale.

Il **torneo dei quartieri** coinvolge Partenope, Mergellina, Centro storico e Fuorigrotta, con sei partite in tre giornate, classifica e premi. I giocatori possono occupare entrambi gli schieramenti. Risultati, partecipazione e premi sono persistenti; una partita rimasta senza partecipanti può essere ripresa dopo il riavvio. `/calcio campionato` apre il torneo.

Le televisioni si accendono con il tasto destro; **Shift + tasto destro** cambia canale. Sport, notizie e meteo hanno schermate dedicate. La trasmissione sportiva mostra una partita fittizia animata con campo, giocatori, pallone e risultato. Il calendario predefinito propone Napoli–Juventus ogni sette giorni di gioco: avversario, orario e risultato sono configurabili e indipendenti dal calcio reale.

Vittorie e sconfitte influenzano umore e atmosfera del quartiere. I festeggiamenti possono includere richiami, clacson ed effetti pirotecnici. Il calendario propone anche mercati, concerti, feste, beneficenza, scioperi, assemblee, esercitazioni, allerte meteo, lavori e inaugurazioni.

Suoni domestici, serrande, traffico nelle ore di punta, TV e finestre illuminate seguono il momento della giornata. Le luci si spengono a orari differenti, accompagnando le routine degli abitanti.

## Missioni, folklore e personaggi

### Missioni e fazioni

Le **Lanterne dei Quartieri Spagnoli** e le **Maree di Borgo Marinari** sono fazioni fittizie con reputazione e incarichi. Dialoghi e missioni comprendono rifornimenti, ricognizioni, attività minerarie e altri obiettivi di quartiere. Le scelte influenzano rapporti e reazioni locali. Napoli sotterranea offre un percorso dedicato, rintracciabile con `/napoli sotterranea`.

Sono presenti equipaggiamenti e oggetti arcade, fra cui pistola, coltello, tirapugni, manganello, casco, bomba carta e la Ciabatta 'e Mammà. Alcune azioni attirano l'attenzione delle forze dell'ordine.

### Munaciello e Munaciello gigante

Il **Munaciello** può comparire al buio e sottrarre un singolo oggetto. Cerca di nasconderlo nell'ultima cassa effettivamente aperta dal giocatore, se vicina, caricata e disponibile; lascia anche Monete del Munaciello convertibili in euro. Se non trova un deposito adatto restituisce il bottino secondo le regole della mod.

Puoi renderlo amichevole offrendogli **tre dolci** con il tasto destro. Da addomesticato segue il proprietario, smette di rubare e può essere curato con altri dolci. Proprietario e fiducia vengono salvati.

Il **Munaciello gigante** appartiene agli incontri notturni: osserva il giocatore, reagisce allo sguardo e può inseguirlo. Interrompere il contatto visivo o raggiungere una zona illuminata aiuta a interrompere la caccia; all'alba si allontana.

### Commercianti e contenuti umoristici

**Peppe Fetish**, personaggio adulto di fantasia, vende su Spaccanapoli vicino a `(-4, 64, -125)`:

- **Calzini sporchi, 6 €:** riutilizzabili, richiedono 1,2 secondi d'uso e applicano nausea per 15 secondi e rigenerazione per 10, con una pausa di cinque secondi fra gli utilizzi.
- **Formaggio odor piede, 10 €:** consumabile anche a fame piena; concede Velocità II per 10 secondi e Forza V per tre, poi Lentezza I per 20 secondi e Debolezza I per sei. Le penalità in attesa sono salvate con il giocatore.

Altri venditori offrono l'**Ampolla d'aria di Napoli**, che concede fortuna, e l'**Acqua da bagno dell'influencer**, oggetto fittizio che applica Velocità I e Fame I per 30 secondi. Acquisti e disponibilità dipendono dalle condizioni del venditore e dal portafoglio.

I richiami di **Mammà**, la ciabatta volante e le scene sui motorini completano i contenuti comici della mod.

## Carabinieri, reati e tasse

### Reati e inseguimenti

Furto, aggressione, spari, rapina, pizzo e vandalismo possono attivare segnalazioni e inseguimenti. Testimoni e carabinieri presenti influiscono sull'intervento. Il sistema opera nella dimensione di Napoli e può applicare multe o detenzione secondo il reato e la situazione del giocatore.

Gli NPC umani possono essere colpiti e uccisi. Un civile aggredito cerca di allontanarsi e chiama il **112 dopo circa tre secondi**; la denuncia avvia la ricerca del responsabile a partire dal luogo dell’aggressione. Un carabiniere che assiste può intervenire subito. L’uccisione aggrava il reato.

Un residente ucciso torna **nel giorno di gioco successivo**, conservando identità, famiglia, casa e portafoglio. I personaggi fissi tornano al proprio posto; i cittadini del censimento riprendono la simulazione e riappaiono quando si visita la loro zona. Il ritorno viene salvato anche fra riavvii, senza caricare aree lontane né riempire nuovamente le tasche. Durante l’assenza il cittadino non usa mobili, non lavora e non viene trattato come un’eredità definitiva.

Gli agenti rivalutano il percorso, usano porte, scale e passaggi disponibili e devono raggiungere il sospetto con un contatto libero per arrestarlo. Se una barricata del giocatore impedisce l'inseguimento, possono usare un piccone di ferro per aprire un varco vicino, mostrando animazione, crepe e drop. Lo scavo rispetta la regola di danneggiamento dei blocchi da parte dei mob e i limiti dell'attrezzo; contenitori e strutture originali della città sono esclusi da questo comportamento.

Per gli inseguimenti più lunghi sulle strade, i carabinieri possono salire su **moto e auto**, con mezzi riconoscibili e sirene. I conducenti restano nella squadra, ricevono gli avvistamenti via radio, rispettano ostacoli e pedoni e scendono per proseguire a piedi e arrestare il sospetto. Vicoli, interni e percorsi non adatti ai veicoli vengono affrontati a piedi. Sono attivi al massimo 12 mezzi di polizia, configurabili con `policeVehicleLimit`.

Per seminarli devi **interrompere la visuale e restare nascosto per 20 secondi consecutivi**, dietro un riparo reale o in un interno. Correre lontano su una strada aperta non fa scadere la ricerca. Un nuovo avvistamento o il ritorno allo scoperto azzerano il conto alla rovescia. Gli agenti cercano attorno all’ultima posizione vista, senza conoscere i successivi spostamenti nascosti. Gli avvisi distinguono contatto visivo, esposizione e tempo ancora necessario al riparo.

Distruggere muri o arredi originali delle case può costituire **vandalismo**. I blocchi piazzati dai giocatori sono tracciati separatamente: rimuoverli non equivale a danneggiare gli arredi originali. È presente anche `/colpo`, per tentativi di rapina presso i bersagli previsti, con attesa, ricompensa e conseguenze penali.

Usare i letti delle case altrui senza permesso è **violazione di domicilio**: il riposo viene impedito e può intervenire una pattuglia. Proprietari, inquilini e ospiti con permesso di usare gli arredi possono dormire. I cittadini camminano più velocemente e cercano deviazioni quando restano bloccati; i carabinieri riprendono la pattuglia dopo la fuga del ricercato anche se sono lontani dal loro posto iniziale.

Le pattuglie aggiuntive presidiano **in coppia piazze, fermate e quartieri**, fino a 32 agenti attivi nelle aree caricate. La centrale divide gli agenti fra i ricercati, con squadre di tre o cinque secondo la gravità; gli avvistamenti vengono condivisi e i colleghi coprono i lati della fuga. Dopo aver perso il sospetto cercano presso l'ultima posizione osservata. Anche gli inseguimenti dei cittadini NPC mantengono la precedenza sul normale giro di pattuglia.

La [guida a polizia e navigazione](docs/IA_POLIZIA.md) descrive regole, limiti e verifiche.

### Visita fiscale parodistica

Un NPC fittizio ispirato a **Giorgia Meloni** visita i giocatori in Sopravvivenza o Avventura ogni **tre giorni Minecraft**. Il dialogo la presenta come tassa settimanale; l'intervallo effettivo della mod è di tre giorni.

Puoi pagare con un massimo di **15 oggetti tassabili**, oppure versare il **30% del portafoglio**, arrotondato all'euro superiore. Armi, armature, strumenti, equipaggiamento e contenitori portatili sono protetti dal prelievo. Se non possiedi né materiali tassabili né denaro è disponibile l'esenzione.

Il rifiuto comporta **90 secondi di detenzione**; anche impedire alla riscossora di raggiungerti entro due minuti può portare alla detenzione per evasione. Chiudere il dialogo lascia la richiesta in sospeso. Pagamenti pendenti e pene persistono attraverso morte e riavvio; Creativa e Spettatore sono esenti dalle visite.

## Musica e radio personalizzabili

La mod **non include canzoni**. Ogni giocatore può usare i propri file `.mp3`, `.ogg` e `.wav`:

1. Avvia il gioco almeno una volta.
2. Premi **J → Apri cartella**, oppure apri `napulicraft/canzoni/` nella cartella dell'istanza Minecraft.
3. Copia i brani e organizza eventuali sottocartelle: ognuna diventa una stazione radio, per esempio `canzoni/Radio del Vico/`.
4. Dalla schermata **Canzoni**, associa i brani alle situazioni di gioco e scegli il secondo di partenza. **Casuale** seleziona un file disponibile.

La schermata può scaricare un file da un **collegamento diretto a un audio**. I collegamenti alle pagine di servizi come YouTube, Spotify e SoundCloud non sono supportati. Usa brani che hai il diritto di utilizzare.

Sul motorino, tieni premuto **R** per aprire la ruota delle stazioni e rilascia per scegliere; un tocco passa alla stazione successiva. Le scelte sono salvate in `config/napulicraft-canzoni.json` nella stessa istanza.

In multiplayer viene sincronizzata la stazione scelta, mentre i file audio rimangono locali a ciascun giocatore.

## Comandi e controlli

### Comandi principali

Le azioni sono disponibili anche tramite dialoghi e cartelli. Gli identificativi si consultano nei menu o con i suggerimenti dei comandi; `UUID` indica l'identificativo di un cittadino.

| Comando | Funzione |
| --- | --- |
| `/napoli` · `/napoli esci` | Entra in città o torna al punto di provenienza se esiste un mondo di ritorno |
| `/napoli euro 100` | Aggiunge 100 € al proprio portafoglio. Richiede i permessi di operatore |
| `/napolihardware` | Mostra in chat CPU, RAM, GPU, dischi e memoria Java del server. Richiede i permessi di operatore |
| `/napoli luoghi` · `/napoli mappa` | Apre l'atlante |
| `/napoli meta ID` · `/napoli annulla` | Imposta o interrompe una destinazione a piedi |
| `/napoli sotterranea` | Attiva o disattiva le indicazioni per il percorso sotterraneo |
| `/citta` · `/portafoglio` | Mostra lo stato della città o il denaro disponibile |
| `/sussurro NOME MESSAGGIO` | Messaggio privato a un giocatore entro 5 blocchi |
| `/bisbiglio NOME MESSAGGIO` | Messaggio privato all'orecchio a un giocatore entro 2 blocchi |
| `/urlo MESSAGGIO` | Messaggio a tutti i giocatori entro 70 blocchi nella stessa dimensione |
| `/lavoro` · `/lavoro segui` | Consulta l'impiego e segue le indicazioni per il collocamento |
| `/casa` | Elenca immobili, identificativi e coordinate |
| `/casa compra ID` · `/casa affitta ID` · `/casa mutuo ID` | Avvia un contratto presso il cartello dell'immobile |
| `/casa paga ID` · `/casa lascia ID` · `/casa vendi ID` | Gestisce pagamenti, affitto e rivendita |
| `/casa vai ID` | Raggiunge l'ingresso della propria casa |
| `/casa ospiti ID` | Gestisce ospiti e inviti |
| `/casa invita ID NOME` · `/casa revoca ID NOME` · `/casa fineospiti ID` | Invita un giocatore, revoca un invito o conclude le ospitalità |
| `/casa suona ID` · `/casa chiave ID` | Suona il campanello vicino all'ingresso o ritira una chiave autorizzata |
| `/cena organizza ID MINUTI` · `/cena invita ID NOME_O_UUID` | Programma una cena e invita partecipanti |
| `/cena si ID` · `/cena no ID` | Risponde all'invito |
| `/cena cibo ID QUANTITÀ` · `/cena mangia ID` | Aggiunge pane alle porzioni o consuma il proprio pasto |
| `/cena annulla ID` · `/cena avanzi ID` | Annulla la cena o recupera gli avanzi |
| `/negozio` · `/negozio apri QUARTIERE` | Apre la bottega più vicina o quella scelta |
| `/negozio compra QUARTIERE ARTICOLO` | Acquista un articolo disponibile |
| `/quartiere incarico forno` · `/quartiere incarico mercato` | Accetta una consegna disponibile |
| `/quartiere consegna forno` · `/quartiere consegna mercato` | Consegna il grano alla bottega |
| `/quartiere voci` | Consulta le notizie raccontate al giocatore |
| `/parla UUID stai` · `/parla UUID piani` · `/parla UUID chiuso` | Chiede stato, programmi o motivo della chiusura |
| `/parla UUID visto ALTRO_UUID` | Chiede un avvistamento effettivo |
| `/abitanti` | Mostra gli obiettivi personali che stai aiutando a completare |
| `/abitanti accetta UUID` · `/abitanti completa UUID` · `/abitanti contribuisci UUID` | Accetta un aiuto, lo completa o versa 5 € al risparmio familiare |
| `/servizi` · `/servizi trasporti` | Consulta servizi pubblici e informazioni sul servizio locale |
| `/trasporti` · `/trasporti linea ID` · `/trasporti fermata ID` | Mostra rete, linea o fermata |
| `/trasporti cerca ID` · `/trasporti ascensore ID` | Segue una fermata o usa l'ascensore della stazione vicina |
| `/trasporti viaggia DESTINAZIONE` · `/trasporti corsa LINEA DESTINAZIONE` | Prenota un viaggio, anche con una linea specifica |
| `/trasporti annulla` | Interrompe una prenotazione o un viaggio |
| `/calcio` · `/calcio gioca` · `/calcio guarda` | Apre il profilo sportivo, partecipa o assiste |
| `/calcio campionato` · `/calcio quartiere NOME` | Consulta il torneo e sceglie la squadra |
| `/calcio partita ID` · `/calcio premi` | Entra in una partita disponibile o ritira premi pendenti |
| `/calcio nuova_stagione` | Apre la stagione successiva quando il campionato è concluso |
| `/colpo` | Avvia un tentativo presso un bersaglio previsto |

I comandi **`/napuli ...`** sono riservati agli operatori e servono a richiamare contenuti o verificare il gioco. Fra questi: `/napuli motorino`, `/napuli munaciello`, `/napuli gigante`, `/napuli peppe`, `/napuli meloni` e `/napuli libera`.

### Tasti predefiniti

I tasti aggiuntivi sono modificabili nelle impostazioni dei comandi di Minecraft.

| Tasto o azione | Funzione |
| --- | --- |
| Tasto destro su NPC, cartello o postazione | Interazione e menu disponibili |
| Shift + tasto destro su NPC o giocatori | Apre l'inventario per rubare |
| J | Gestione delle canzoni |
| O | Menu cittadino, ricerca, preferiti e impostazioni HUD |
| P o tasto destro con un telefono | Telefono: mappe, chiamate, contatti, messaggi, foto e impostazioni |
| R sul motorino | Tocco: stazione successiva; pressione prolungata: ruota della radio, per il conducente |
| H | Mostra o nasconde i pannelli della città e della cucina |
| W / S e mouse sul motorino | Avanzamento, retromarcia e direzione |
| Shift | Scende dal mezzo |
| Shift + tasto destro sul motorino vuoto | Raccoglie il mezzo |
| Tasto destro / Shift + tasto destro sulla TV | Accende o spegne / cambia canale |
| G / V durante il calcio | Passaggio / tiro |
| K / M durante il calcio | Tiro a effetto / pallonetto |
| B / N / U durante il calcio | Richiesta di palla / intercetto / selettore tiri e mosse |

## Configurazione del server

La mappa inclusa offre la serata alla Galleria Umberto I e i banchi tematici dei quartieri. Per collegare attività a un salvataggio importato, consulta la configurazione di `preserveExistingMap`, la registrazione degli ingressi, la riserva dei residenti e i comandi amministrativi. [Attività negli edifici esistenti](docs/MAPPA_NAPOLI.md#attività-negli-edifici-esistenti)

Su un server dedicato nuovo, con il nome predefinito `world`, Napulicraft apre il salvataggio nella cartella `napoli`. Napoli è il mondo principale e l'Overworld, il Nether e l'End di Minecraft non vengono generati. Un nome personalizzato in `level-name` viene usato come nome della cartella. I server con un salvataggio preesistente continuano a usare quel salvataggio.

Al primo avvio viene creato `config/napulicraft-city.json`. Modifica il file a server spento e riavvia per applicare le impostazioni. Il preset di popolazione e le relative verifiche sono documentati nei file del progetto. [Configurazione di esempio](docs/napulicraft-city.example.json) · [Popolazione e prestazioni](docs/PRESTAZIONI_POPOLAZIONE.md)

| Campo | Significato |
| --- | --- |
| `population` | Popolazione iniziale del nucleo cittadino |
| `startingCash` | Saldo dei nuovi portafogli: 16 € per impostazione predefinita, regolabile fra 8 e 1000; i saldi già salvati sono conservati |
| `populationVersion` | Versione della migrazione della popolazione, gestita dalla mod |
| `maximumPopulation` | Tetto complessivo dei cittadini, regolabile fino a 2048 |
| `districtPopulation` | Limite delle aggiunte dei quartieri, da 0 a 570. Il preset usa sei famiglie di cinque persone per quartiere |
| `virtualPopulation` | 250.000 identità di riserva generate su richiesta. Il valore 0 disattiva gli arrivi virtuali |
| `simulatedPopulation` | Obiettivo iniziale di 50.000 residenti tra censimento familiare e simulazione dei quartieri |
| `virtualResidentsMaximum` / `virtualResidentsPerChunk` | Limiti dei passanti virtuali. Il preset usa 96 in totale e 8 per chunk |
| `visibleResidentsPerPlayer` | Limite per nuovi arrivi fisici vicino a un giocatore. 112 predefiniti, regolabile da 16 a 160 |
| `visibleResidentsMaximum` | Limite complessivo per nuovi arrivi fisici. 288 predefiniti, regolabile fino a 512 |
| `policePatrolLimit` | Agenti aggiuntivi di pattuglia attivi nelle aree caricate: 32 predefiniti, regolabili da 0 a 64; i carabinieri preesistenti e del censimento sono separati |
| `nightVersion` | Versione della migrazione delle opzioni notturne, gestita dalla mod |
| `nightActivityPercent` | Percentuale di adulti candidati alle uscite serali: 40 predefinita, regolabile da 0 a 80; salute e bisogni decidono l'uscita effettiva |
| `nightThieves` | Borseggiatori del censimento: 8 predefiniti, regolabili da 0 a 24; 0 disattiva nuovi tentativi senza cancellare le restituzioni pendenti |
| `mobilityVersion` | Versione delle opzioni di mobilità degli NPC, gestita dalla mod |
| `citizenVehicleLimit` | Auto e motorini privati degli NPC presenti fisicamente: 24 predefiniti, da 0 a 64; 0 lascia attivi gli spostamenti a piedi e con la rete pubblica |
| `policeVehicleLimit` | Mezzi di polizia durante gli inseguimenti: 12 predefiniti, da 0 a 32; 0 mantiene gli inseguimenti a piedi |
| `needsIntervalTicks` | Intervallo di aggiornamento dei bisogni, normalmente 600 tick |
| `daysPerYear` | Giorni Minecraft per un anno di età |
| `retirementAge` / `maximumAge` | Soglie per pensionamento e fine del ciclo di vita |
| `fixtures` | Calendario delle partite televisive simulate |

Nel calendario, `napoliGoals` e `opponentGoals` a `-1` lasciano scegliere il risultato alla simulazione. Gli orari sono unità del giorno Minecraft. A 20 tick al secondo, 600 tick corrispondono a 30 secondi; su un server rallentato i tempi reali aumentano.

La migrazione precedente aggiorna una sola volta il preset esatto `120 / 76 / 384` a `120 / 456 / 1024`. Per adottare il nuovo preset in un'installazione esistente, applica al tuo file i valori di popolazione dell'esempio. Con 120 cittadini esistenti e un tetto di 160, la città ha spazio per altre 40 persone. L'espansione rispetta decessi, separazioni, indirizzi, proprietari e saldi già registrati.

## Multiplayer e salvataggi

Il **server è responsabile della simulazione**: identità, inventari, portafogli, negozi, permessi, case, biglietti, sanzioni e risultati sportivi vengono validati e salvati sul server. I client gestiscono visualizzazione, interfacce, nuvolette e audio locale. Installa la stessa versione della mod e Fabric API su tutti i partecipanti.

La simulazione usa distanze diverse per contenere il lavoro di navigazione. Gli abitanti lontani continuano attraverso i dati senza caricare i loro quartieri; le corse senza passeggeri possono essere virtuali. Durante un viaggio con passeggeri, il mezzo diventa un'entità e mantiene caricati i settori necessari.

Gli aggiornamenti dei salvataggi vengono applicati per revisione. Il nucleo precedente mantiene le coordinate; i nuovi quartieri si completano durante l'esplorazione. Le migrazioni previste correggono vecchi vani porta e dislivelli delle strade quando i settori vengono ricaricati, senza ricostruire ogni volta la zona. Le riparazioni riconoscono le strutture generate e saltano le personalizzazioni incompatibili; i blocchi tracciati come piazzati dai giocatori sono protetti.

Proprietà, inviti, progressi familiari, lavoro e molti stati intermedi delle attività persistono dopo il riavvio. I biglietti conservano il pagamento del viaggio e i premi riscossi vengono registrati per impedirne la duplicazione.

## Compilazione e verifiche

Il repository include il Gradle Wrapper. Per compilare occorre un **JDK 25 o successivo**; versione base e dipendenze sono in [gradle.properties](gradle.properties).

Su Windows, da PowerShell:

```powershell
.\gradlew.bat --no-daemon build
.\gradlew.bat runClient
```

Su Linux e macOS:

```sh
bash ./gradlew --no-daemon build
bash ./gradlew runClient
```

Il JAR installabile viene generato in `build/libs/napulicraft-<versione>.jar`. Il parametro `-Pversion=...` imposta una versione di compilazione.

### Test automatici e client

`./gradlew runQolTest` esegue una prova grafica in un mondo usa e getta: menu cittadino, ricerca, preferiti, navigazione, ricettario, partenze, carriera, diario, acquisto di una casa tramite preventivo, protezione dal doppio pagamento, cronologia, economia, bacheche cooperative e scambi, ultimo motorino, preferenze degli effetti, ripristino della telecamera e cambio fra tre lingue. Le schermate sono in `.gradle/qol-client/screenshots/`; il risultato richiesto è `[QOLTEST] ALL PASSED`. La prova verifica anche quattro dimensioni dell’interfaccia (da 320 × 240 a 960 × 540), assenza di sovrapposizioni fra i controlli, ricerca senza accenti, recupero dai risultati vuoti, rotella, tastiera, conservazione del link e ritorno dalla schermata di importazione musicale. `build` include anche GameTest per percorsi attorno a muri e dislivelli, preservazione dei chunk lontani, migrazione delle mete, persistenza dei gruppi, uscita e successione del capogruppo, scadenza dei preventivi, turni conclusi e importi della cronologia.

`build` include i **GameTest del server**. La suite comprende **327 test**, con ingressi, strade, capienza, ospiti, carriere, scorte, alberi rinnovabili, guasti, pontile, accessi costieri alla metro e le protezioni per scambi, contributi cooperativi, permessi e motorini. I test di regressione verificano anche eredità con decessi simultanei, preventivi e saldi dei mutui arretrati, trasformazioni con inventario pieno e nomi duplicati dei download musicali con estensioni maiuscole. Le nuove prove controllano la chiusura dei contenitori dopo una revoca, vendite e stipendi al limite del portafoglio, successione del capogruppo senza appropriazione di premi o rimborsi e paginazione di oltre 1.300 incarichi cooperativi con decodifica dei pacchetti e riscossione dei compensi. Le prove includono anche letti distinti, viaggi iniziali, porte e risorse condivise, attraversamenti, materiali validi, tappeti, balconi e conservazione delle modifiche alle case. Le prove grafiche e prolungate si avviano separatamente.

Il [rapporto dell'ecosistema cittadino](docs/VERIFICA_ECOSISTEMA_2026-11-24.md) riporta gli esiti effettivi, le misure, i problemi trovati e i limiti delle prove.

| Task Gradle | Ambito |
| --- | --- |
| `runGameTest` | Suite automatica del server |
| `runHomeFurnitureTest` | Client grafico: camera al piano superiore, bagno, studio e due residenti su sedute diverse |
| `runNpcLifeTest` | Client grafico: censimento ampliato, arrivi limitati, movimento autonomo, domande scritte e continuazione del dialogo |
| `runNightlifeTest` | Client grafico: passanti dopo mezzanotte, avvicinamento e fuga dei ladri, arresto reale e restituzione del denaro a NPC e giocatore |
| `runMobilityTest` | Client grafico: tragitti di lavoro in motorino e auto, guida e parcheggio, salita e discesa da bus, tram e metro, movimento e pagamento singolo |
| `runVehicleInteriorTest` | Client grafico: quattro abitacoli, visuale in prima persona, sedili, comandi reali Spazio e W, corridoi e uscite sicure |
| `runVehicleDrivingTest` | Client grafico: motori udibili, C e X reali, illuminazione notturna, incidenti con W, guasti, riparazioni e danni conservati nel garage |
| `runCityExpansionTest` | Client grafico: passaggio con W, reazioni del passeggero, discesa sicura, posto di blocco, menu O, arredi spostati e usati dagli ospiti, favori e incarichi finanziati |
| `runCityExpansionReloadTest` | Esegue prima la prova precedente, poi riapre il suo salvataggio al giorno 120 in un secondo processo Minecraft e verifica memoria, fiducia, scadenze, arredi, abilità e oggetti riconoscibili |
| `runResidentSafetyTest` | Client grafico: danni reali, chiamata della vittima, inseguimento, borseggio alle spalle, rifiuto dopo una rotazione e ritorno dello stesso NPC nel giorno successivo |
| `runPoliceVehicleTest` | Client grafico: inseguimenti reali in moto e auto, discesa e arresto, fuga allo scoperto impedita, riparo fisico, ricerca senza tracciamento nascosto e ripresa della pattuglia |
| `runVehicleTheftTest` | Client grafico: furto tramite tasto destro, guida effettiva con W di auto e motorino, furto non visto, discesa del proprietario, denuncia al 112 e inseguimento |
| `runCityQualityTest` | Client grafico: facciate, maioliche, arredi, accessi e stanze dei palazzi rialzati; cinque schermate in `.gradle/city-quality-client/screenshots` |
| `runPickpocketTest` | Inventario di NPC e giocatori, furto di cinque unità, limite giornaliero, dialoghi e quattro dimensioni della GUI |
| `runPhoneTest` | Cinque telefoni, hardware, chat privata, chiamate in entrata e uscita, voce, GPS, ricarica, foto e quattro dimensioni della GUI |
| `runWorkCareerTest` | Client grafico: raccolta nativa, preparazione, paga a tempo, otto banchi, promozione, potenziamento e ricrescita |
| `runCityAudit` | Controllo fisico di tutti gli accessi censiti, con rapporto CSV |
| `runRealMultiplayerServer` | Server isolato per due client grafici, acquisti simultanei, ospiti, metro e riconnessione |
| `runRealMultiplayerA` / `runRealMultiplayerB` | Due processi grafici distinti, sincronizzazione degli NPC e registrazione FPS |
| `runLivingCityTest` | Case, pasti, gesti, inviti, chiavi, campanelli, servizi, TV e interazioni sul client |
| `runAtlasTest` | Destinazioni dell'espansione, atlante e ricaricamento dei chunk |
| `runDistrictTest` | Botteghe, menu dei trasporti e viaggio in metro |
| `runSpeechTest` | Nuvolette, parlante, movimento, pagine, distanza e scadenza |
| `runEntranceTest` | Porte, muri, migrazione degli ingressi e conservazione delle modifiche |
| `runStreetTest` | Attraversamento senza salti, fondazioni e riparazione dopo un vero ricaricamento dei chunk |
| `runPoliceaitest` | Navigazione degli agenti, vandalismo, barricata, multa e inseguimento sul tetto |
| `runMotorinotest` | Tre passeggeri, sincronizzazione, radio e cambio di conducente |
| `runKitchentest` | Interfacce di cucina, effetti, enigma e addomesticamento |
| `runFootballTest` | Menu e interazioni calcistiche, corsa, rapina a tempo, incasso unico e blocco dei tentativi ripetuti |
| `runPeppetest` / `runTaxtest` | Commerciante, consumabili e visita fiscale |

I task client creano mondi temporanei e salvano schermate in `run-autotest/screenshots`. Su Windows usa, per esempio, `.\gradlew.bat runStreetTest`. I task di verifica con un marcatore finale controllano che il log ne confermi il completamento.

### Prove multiplayer prolungate

Sono disponibili anche prove con **due client grafici indipendenti** dietro un proxy locale con latenza e jitter, oltre alle quattro connessioni simulate descritte sotto. Le istruzioni, i rapporti e le condizioni di misura sono in [Verifiche della città](docs/VERIFICHE_CITTA.md). Le misure di server, memoria e FPS sono facoltative e si attivano con `-Dnapuli.performance=true`; le esecuzioni di verifica le abilitano automaticamente.

Sono disponibili prove con **server dedicato e quattro connessioni locali simulate**, protocollo e salvataggi reali. Per ciascuna coppia di esecuzioni usa lo stesso identificativo; per ripetere da zero scegline uno nuovo.

```sh
# Simulazione cittadina, poi verifica dopo il riavvio
bash ./gradlew runCitySoak -PsoakRun=citta-1 -PsoakPhase=write
bash ./gradlew runCitySoak -PsoakRun=citta-1 -PsoakPhase=read

# Quartieri, botteghe e trasporto pubblico, poi riavvio
bash ./gradlew runDistrictSoak -PsoakRun=quartieri-1 -PsoakPhase=write
bash ./gradlew runDistrictSoak -PsoakRun=quartieri-1 -PsoakPhase=read
```

Su Windows sostituisci `bash ./gradlew` con `.\gradlew.bat`. I mondi di prova rimangono in `.gradle/soak/<identificativo>`.

Le verifiche documentate comprendono **168.000 tick** di simulazione cittadina e **10.500 tick** dopo il riavvio, oltre a una prova dei quartieri di **24.837 tick** seguita da altri **1.000 tick**. Sono stati controllati ospiti oltre la capienza, pasti e avanzi, UUID, inventari, scuola e cure, mestieri, partite, premi, viaggi su M6/B5/T1 e ripresa senza un secondo addebito. Si tratta di automazione con quattro profili connessi; non equivale a una sessione manuale di quattro persone su Internet.

### Build e pubblicazione delle beta

Il workflow [Build and publish beta](.github/workflows/beta-release.yml) compila con Java 25 a ogni push ed è avviabile manualmente da GitHub Actions. Dopo una build riuscita pubblica il JAR in una pre-release.

La versione include numero di esecuzione e tentativo, per esempio `1.1.0-beta.42.1`. Una build fallita non pubblica una nuova release. Prove client e prove multiplayer prolungate rimangono task separati dalla build ordinaria.

## Documentazione e licenza

| Guida | Contenuti |
| --- | --- |
| [Napoli viva](docs/NAPOLI_VIVA.md) | Simulazione, famiglie, case, memoria, attività e verifiche approfondite |
| [Mappa di Napoli](docs/MAPPA_NAPOLI.md) | Atlante, dimensioni, luoghi, generazione e fonti geografiche |
| [Quartieri e trasporti](docs/QUARTIERI_E_TRASPORTI.md) | Nuovi residenti, botteghe, linee, biglietti e prove multiplayer |
| [Cucina](docs/CUCINA.md) | Postazioni, alimenti, effetti, progressione e Munaciello |
| [Ricettario completo](docs/CUCINA_RICETTE.md) | Le 82 ricette con ingredienti e quantità |
| [NPC e polizia](docs/IA_POLIZIA.md) | Navigazione, inseguimenti, barricata e vandalismo |

Codice e texture del progetto sono distribuiti con [licenza MIT](LICENSE). Il JAR include **JLayer 1.0.1**, distribuito con licenza **LGPL-2.1**, per decodificare i file MP3.

Napulicraft è un progetto indipendente a carattere parodistico. Luoghi reali, istituzioni e personaggi pubblici sono rappresentati in un contesto di finzione; calendario sportivo, attività, economia e trasporti seguono le regole della mod.

La [guida alla gestione della città](docs/GESTIONE_CITTA.md) descrive il censimento virtuale, i locali, le attività private, il mercato e i permessi amministrativi.
