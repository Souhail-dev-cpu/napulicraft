# Napoli ampliata · versione 32

L'atlante comprende **50 mete, di cui 45 nuove**, collegate alla città precedente. È una ricostruzione
Minecraft con scala adattata: nomi, quartieri, orientamento e collegamenti sono riferiti a Napoli;
le distanze, gli isolati secondari e i dettagli architettonici sono sintetizzati per il gioco.

## Dimensioni

Il perimetro precedente comprende città, centro sportivo e tutte le pendici del Vesuvio:
`x [-544,480)`, `z [-272,272)`, cioè **1.024 × 544 = 557.056 blocchi quadrati**.
Il nuovo perimetro è `x [-2048,2048)`, `z [-816,544)`:
**4.096 × 1.360 = 5.570.560 blocchi quadrati**, esattamente **10 volte l'area**.
Nord corrisponde a `-Z`, est a `+X`.

Le nuove zone vengono costruite nei chunk esplorati, con un massimo di quattro chunk per tick.
Non vengono precaricati tutti i quartieri all'avvio. Colline, costa, mare, passeggiate, strade,
isolati e giardini occupano l'espansione: l'aumento non consiste nello spostare soltanto il confine.

## Luoghi

| Zona | Aggiunte principali |
| --- | --- |
| Vomero | Piazza Vanvitelli, Castel Sant'Elmo con pianta a stella, Certosa di San Martino con chiostro, Villa Floridiana |
| Arenella | Piazza degli Artisti e Piazza Medaglie d'Oro |
| Chiaia | Piazza Amedeo, Piazza dei Martiri, Piazza Vittoria, Villa Comunale e Piazza Sannazaro |
| Posillipo | Palazzo Donn'Anna, Marechiaro, Parco Virgiliano e teatro archeologico del Pausilypon |
| Fuorigrotta | Stadio Diego Armando Maradona con campo e tribune, Mostra d'Oltremare e Piazzale Tecchio |
| Bagnoli | Pontile nord, Città della Scienza con planetario, panorama di Nisida |
| Soccavo e Pianura | Piazza Giovanni XXIII e Piazza San Giorgio |
| Zona nord | Parco Ciro Esposito e Corso Secondigliano |
| Stella e Sanità | MANN, Piazza Cavour, Basilica di Santa Maria della Sanità e Cimitero delle Fontanelle |
| Capodimonte e Foria | Catacombe di San Gennaro, Museo e Real Bosco di Capodimonte, Orto Botanico, Piazza Carlo III e Real Albergo dei Poveri |
| San Lorenzo e Vicaria | Duomo, Porta Capuana, Piazza Garibaldi con Napoli Centrale e Piazza Nazionale |
| Poggioreale | Centro Direzionale con torri e percorsi pedonali |
| Mercato | Piazza Mercato e Piazza del Carmine con basilica e campanile |
| Napoli est | Piazza Vincenzo Aprea a Ponticelli, Piazza De Franchis a Barra, Piazza Pacichelli a San Giovanni a Teduccio e Museo Ferroviario di Pietrarsa |

Il centro precedente, le proprietà, i posti di lavoro e il campo delle attività sportive rimangono
alle coordinate salvate. Lo Stadio Maradona è una nuova ricostruzione a ovest, a Fuorigrotta;
il campo precedente continua a ospitare le attività e il torneo dei quartieri.

## Come orientarsi

- `/napoli luoghi` oppure `/napoli mappa`: apre l'atlante con pagine di destinazioni.
- Seleziona una meta: compaiono nome, distanza e direzione durante il cammino.
- `/napoli meta maradona`, `/napoli meta capodimonte`, `/napoli meta garibaldi`: sceglie direttamente una destinazione.
- `/napoli annulla`: interrompe le indicazioni.

Le indicazioni sono salvate con il giocatore; consultare una meta non carica quel quartiere e non
teletrasporta il giocatore. I collegamenti principali hanno nomi reali, fra cui Via Foria, Via Posillipo,
Via Coroglio, Corso Garibaldi, Corso Meridionale e Corso San Giovanni a Teduccio.

I nuovi palazzi hanno ingressi, piani, scale a pioli, cucina, letti e arredi e sono accessibili come alloggi
pubblici, con un limite di cinque occupanti ordinari. Compravendita e inviti continuano a usare le proprietà
del catalogo precedente. I controlli sulle case usano un indice per chunk, per evitare di esaminare
tutti i palazzi a ogni ingresso. Vicino alle mete compaiono passanti, turisti o pescatori, con identificativi
persistenti e un numero massimo di due per luogo.

## Salvataggi

Il nucleo precedente è escluso dalle scritture dell'espansione. Ogni chunk costruito riceve una revisione
persistente e non viene ricostruito quando si torna nella zona. I chunk che contengono costruzioni del
giocatore o strutture preesistenti vengono conservati. La costruzione di un settore non scrive nei chunk
vicini: un monumento attraversato da un confine viene completato con le stesse regole su entrambi i lati.

## Fonti dei luoghi

L'espansione ora comprende anche famiglie persistenti, case arredate, botteghe con scorte locali e
collegamenti utilizzabili da NPC e giocatori. Comandi, configurazione e prove sono descritti nella
[guida ai quartieri e ai trasporti](QUARTIERI_E_TRASPORTI.md).

Nomenclatura e collocazione per quartiere consultate il **23 novembre 2026**:

- [Comune di Napoli, municipalità e mappa dei quartieri, deliberazione 2026](https://static-www.comune.napoli.it/wp-content/uploads/2026/01/DELIBERAZIONE-DI-CONSIGLIO-COMUNALE-N.-1-DEL-29-GENNAIO-2026.pdf).
- [Ministero della Cultura, Museo e Real Bosco di Capodimonte](https://cultura.gov.it/ente/museo-e-real-bosco-di-capodimonte).
- [Musei nazionali del Vomero, Castel Sant'Elmo e Certosa di San Martino](https://museinazionalivomero.cultura.gov.it/).
- [Città della Scienza, mappa del complesso](https://static-www.cittadellascienza.it/wp-content/uploads/2025/03/MAPPA_Citta_della_Scienza_2024-2025.pdf).
- [Comune di Napoli, stradario: Piazza De Franchis a Barra](https://www.comune.napoli.it/flex/files/1/6/f/D.919b788d6c7614a0838f/ALL_F.pdf).
- [Comune di Napoli, Piazza Vincenzo Aprea e Corso Ponticelli, novembre 2026](https://static-www.comune.napoli.it/wp-content/uploads/2026/11/allegato1794234889.pdf).
- [Diocesi di Pozzuoli, San Giorgio Martire, Piazza San Giorgio a Pianura](https://chieseitaliane.chiesacattolica.it/chieseitaliane/AccessoEsterno.do?codice=81070&mode=daPortaleOA&tipo=auto).

## Verifiche ripetibili

`./gradlew build` comprende controlli su rapporto delle aree, destinazioni, connessione della rete,
orientamento dei quartieri, colline, costa, generazione dei monumenti, modifiche del giocatore e capienza
delle nuove case. La vecchia mappa è stata sostituita da [quella in scala reale](MAPPA_REALE.md); quanto segue resta come archivio. `./gradlew runAtlasTest` creava un mondo temporaneo, visita otto nuove zone sul client,
salva schermate `atlas-*.png`, apre l'atlante e controlla uno scaricamento e ricaricamento reale dei chunk.
Il task fallisce se non compare il marcatore `[ATLASTEST] ALL PASSED`.

Verifica del **23 novembre 2026**: build riuscita e **76 GameTest superati**, compresi gli arrivi
percorribili delle 45 nuove mete. Il client ha completato il giro di otto zone, aperto l'atlante,
selezionato una destinazione e conservato una modifica del giocatore dopo un vero scaricamento e
ricaricamento del quartiere. I log sono `.gradle/expansion-build.log` e `.gradle/expansion-client.log`.

Quando si modifica la geometria del generatore, usare un mondo GameTest nuovo: i chunk costruiti
nel mondo temporaneo `build/run/gameTest/world` conservano intenzionalmente i propri blocchi fra
esecuzioni. Il vecchio mondo di prova può essere archiviato prima di ripetere il comando.

## Correzione degli ingressi

Gli edifici residenziali e le botteghe hanno un vano porta da un blocco di larghezza e due di altezza,
con muratura completa ai lati e sopra. Anche le case del Rione Partenope hanno il muro sopra la porta.
Nei salvataggi precedenti gli ingressi del vecchio modello vengono riparati automaticamente quando
si ricarica il quartiere. La riparazione conserva lo stato della porta e salta gli ingressi personalizzati;
non ricostruisce gli edifici e viene applicata una sola volta a ogni settore.

Il task ./gradlew runEntranceTest verifica sul client porte aperte e chiuse, un vero scaricamento e
ricaricamento dei chunk, la riparazione del vecchio vano e la conservazione di un blocco del giocatore.
Le schermate entrance-*.png sono nella cartella run-autotest/screenshots.

## Ricostruzione degli edifici dell’Atlante

La mappa mantiene l’ingombro e le coordinate dei luoghi già visitabili. Le fotografie e le
planimetrie guidano le forme e la scelta degli interni, adattati alla scala del gioco.

| Luogo | Ambito del rifacimento |
| --- | --- |
| Palazzo Reale e basilica di San Francesco di Paola | Sala del Trono, cornice della facciata del Palazzo, altare della basilica |
| Teatro San Carlo e Galleria Umberto I | Sala del teatro e percorso della galleria |
| Castel Nuovo, Duomo e Castel dell’Ovo | Ambienti monumentali, sale, ingressi |
| MANN | Percorso nelle sale del museo |
| Certosa di San Martino | Chiostro, giardino, portico e sale presepiali |
| Reggia di Capodimonte | Facciata, sala delle porcellane e tre cortili |
| Santa Maria della Sanità e Porta Capuana | Basilica, campanile e arco |
| Real Albergo dei Poveri | Facciata, scalone e atrio |
| Pietrarsa | Padiglione A e padiglioni B–G, con i rispettivi allestimenti e percorsi tra gli ingressi |
| Castel Sant’Elmo | Rampa di accesso, Piazza d’Armi e galleria del Novecento |
| Villa Floridiana | Villa e sale espositive del Museo Duca di Martina |
| Palazzo Donn’Anna | Accesso dalla strada, loggia in tufo e ambiente ispirato al salone teatrale |
| Mostra d’Oltremare | Portico e sala del Teatro Mediterraneo |
| Napoli Centrale | Pensiline, fronte d’ingresso e atrio a cassettoni |
| Stadio Diego Armando Maradona | Copertura delle tribune, corsie di accesso e pista d’atletica |
| Città della Scienza | Fronte di Corporea, isole espositive e sala del planetario |

Gli edifici e gli ambienti coperti ancora da rivedere comprendono il Centro Direzionale, la basilica del Carmine, le chiese di
Pianura e Ponticelli, Marechiaro, le Catacombe di San Gennaro, il Cimitero delle Fontanelle e le
altre strutture della Mostra d’Oltremare. Piazze, parchi, approdi e rovine richiedono verifiche dei
percorsi e del paesaggio specifiche per luogo.

- [Guida e planimetria di Pietrarsa, Fondazione FS](https://www.fsitaliane.it/content/dam/fsitaliane/Documents/old-media-ed-eventi/comunicati-stampa-e-news/archivio-2/Guida_Museo_Pietrarsa_24mar2017.pdf)
- [Castel Sant’Elmo e Museo Novecento a Napoli, Ministero della Cultura](https://cultura.gov.it/luogo/castel-sant-elmo-e-museo-del-novecento-a-napoli)
- [Villa Floridiana, Musei nazionali del Vomero](https://museinazionalivomero.cultura.gov.it/)
- [Palazzo Donn’Anna, Comune di Napoli](https://napoliforme.comune.napoli.it/pois/-/poi/Palazzo-Donn%E2%80%99Anna)
- [Teatro Mediterraneo, Mostra d’Oltremare](https://mostradoltremare.it/teatro-mediterraneo/)
- [Napoli Centrale, Censimento delle architetture contemporanee](https://censimentoarchitetturecontemporanee.cultura.gov.it/scheda-opera?id=3869)
- [Stadio Maradona, planimetrie del Comune di Napoli](https://static-www.comune.napoli.it/wp-content/uploads/2026/02/Maradona-prog-preliminare-sintesi_compressed-1.pdf)
- [Città della Scienza, mappa del complesso](https://static-www.cittadellascienza.it/wp-content/uploads/2025/03/MAPPA_Citta_della_Scienza_2024-2025.pdf)

## Attività negli edifici esistenti

Il registro della dimensione `napuli:napoli` conserva ID, tipo, ingresso e area. Si possono collegare addetti e proprietà già censite. Registrazione e analisi leggono il terreno nei chunk caricati. Per una mappa importata, abilita `preserveExistingMap` in `config/napulicraft-city.json` prima di avviare il salvataggio. Questa opzione sospende la costruzione iniziale della città, i ritocchi automatici a strade, edifici, arredi e ferrovia. I banchi e la serata alle coordinate predefinite lasciano spazio ai riferimenti registrati per quella mappa.

| Comando | Uso |
|---|---|
| `/luoghi` | Elenco paginato di edifici e banchi, con indicazioni a piedi |
| `/movida` | Orari e ingressi. Nella mappa inclusa la pista notturna è nella Galleria Umberto I a `118, 64, -40` |
| `/movida entra` · `/movida balla serata_umberto` | Apre il locale in cui ti trovi e avvia la danza sulla pista aperta |
| `/attivita apri ID` · `/attivita vendite ID` | Catalogo, prezzi di ritiro e scorte del negozio |
| `/attivita ordina ID minecraft:stone 8` | Riserva 8 pezzi al prezzo corrente, con pagamento al ritiro in giornata |
| `/attivita ritira ID` · `/attivita annulla` | Ritira merce o libera la riserva |
| `/attivita avvia ID` | Prende in gestione un banco commerciale libero |
| `/attivita versa ID 20` · `/attivita incassa ID 10` | Trasferisce euro tra portafoglio e cassa dell'attività |
| `/attivita assumi ID UUID` · `/attivita promuovi ID` · `/attivita licenzia ID` | Gestisce l'addetto. Il residente presente riceve una commissione dai ricavi |

I banchi sono suddivisi per agricoltura, legno, miniera, ferramenta, edilizia, decorazioni, alimentari e pescheria. Nei bar e nei locali si possono ordinare bevande fittizie. Il prezzo di acquisto sale quando la scorta scende e le consegne quotidiane ricostituiscono parte dell'inventario. I DJ riusano il musicista presente oppure il residente indicato dall'operatore. Gli adulti che stanno già socializzando si animano sul posto. L'audio e le particelle si attivano presso il pubblico e rispettano le preferenze personali degli effetti cittadini.

### Operatori

| Comando | Uso |
|---|---|
| `/napuli map register discoteca ID X1 Y1 Z1 X2 Y2 Z2 Nome del locale` | Registra una stanza esistente. La posizione del comando diventa l'ingresso |
| `/napuli map staff ID UUID` · `/napuli map property ID CASA` | Collega personale o un immobile esistente alla regione registrata |
| `/napuli shop sector ID edilizia` · `/napuli shop open ID` | Seleziona un settore ed esamina il banco registrato |
| `/napuli map remove ID` · `/napuli map analyze` | Rimuove il riferimento di un luogo libero da attività in gestione e verifica gli ingressi caricati |
| `/napuli npc info` | Legge ruolo, UUID, casa, mestiere e saldo del residente vicino |
| `/napuli npc spawn musicista 2` · `/napuli npc remove 8` | Aggiunge residenti con ruoli supportati. La rimozione riguarda le sole entità generate con questo comando |
| `/napuli npc profilo 5000000` · `/napuli npc ammetti NUMERO CASA` | Legge un candidato della riserva e lo ammette nel censimento se c'è posto in una casa esistente |
| `/mestieri` · `/napuli job list` | Consulta i 1.000 mestieri, fra professioni originarie e specializzazioni |
| `/napuli job assign UUID fabbrica_oak_door` | Sceglie manualmente una specializzazione al posto della scelta automatica |
| `/napuli property buy CASA` · `/napuli economy balance` | Preventivo di acquisto e portafoglio esistenti |
| `/napuli city stats` · `/napuli debug performance` | Censimento, residenti attivi, luoghi, articoli, tick medi, heap e CPU osservata |
| `/napuli city catalog` | Esporta il TSV in `napulicraft/reports/catalogo-citta.tsv` |
| `/napuli config` · `/napuli reload` | Mostra i limiti e rilegge la configurazione dal disco. La ricarica richiede i permessi di amministratore |

Registra l'ingresso da un blocco percorribile dentro l'area. Il limite per luogo è 128 × 48 × 128 blocchi. I tipi comprendono `casa`, `negozio`, `ufficio`, `scuola`, `ospedale`, `stazione`, `mercato`, `porto`, `chiesa`, `fabbrica`, `ristorante`, `bar`, `discoteca`, `piazza` e `strada`.

La riserva predefinita ha cinque milioni di profili derivati dal seme e accessibili per numero. Le ammissioni vengono salvate, e solo i profili ammessi entrano nella simulazione esistente entro il limite del censimento. Il catalogo elenca i mestieri effettivamente supportati. Le attività usano registri separati dagli NPC, collegando i residenti tramite UUID.

Le impostazioni `maxRegisteredPlaces`, `manualResidentLimit` e `virtualPopulation` controllano i limiti. `nightlifeEnabled`, `nightlifeLights` e `nightlifeVolume` controllano le serate. `marketEnabled`, `marketStock` e `marketPriceOffset` controllano il mercato. Per raccogliere campioni di prestazioni abilita `-Dnapuli.performance=true` e consulta `server-performance.csv` e il rapporto client. I dati dei GameTest e dei server di prova descrivono i rispettivi scenari. Caricamento, FPS e limiti per molti giocatori vanno misurati sul salvataggio e sull'hardware di destinazione.
