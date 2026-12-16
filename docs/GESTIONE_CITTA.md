# Gestire Napoli su un server Fabric

## Installazione

Il progetto usa Java 25, Minecraft 26.4, Fabric Loader dalla 0.20.1 e Fabric API dalla 0.169.3+26.4. Dalla radice del progetto eseguire `gradlew.bat build` su Windows oppure `./gradlew build` su Linux. Fabric Loom produce il JAR in `build/libs`. Installare il JAR e la versione di Fabric API compatibile nella cartella `mods` del server e dei client. Avviare il server dal suo launcher Fabric. Le versioni sono configurate in `gradle.properties` e Gradle le inserisce in `fabric.mod.json` durante la build.

Prima di aggiornare un mondo di produzione, fermare il server. Dalla radice del progetto eseguire `python tools/backup_world.py percorso/mondo percorso/backup.zip` e copiare separatamente la directory `config`. La cartella di destinazione deve già esistere. Lo script controlla il blocco del mondo e verifica il CRC dello ZIP. Per ripristinare, estrarre in una nuova directory del mondo a server spento. Nei mondi già costruiti la ricostruzione centrale dei monumenti delle vecchie versioni è disabilitata per impostazione iniziale. Dopo il backup, l’operatore può autorizzarla con `allowLegacyLandmarkRebuilds`. La generazione di nuovi chunk e i sistemi storici di manutenzione locale hanno cicli separati. Usare una copia per provare un salvataggio personalizzato. Il comando operatore `/citta verifica` controlla i percorsi nei chunk caricati e indica `NON_CARICATO` per le altre aree. Il task di sviluppo `runCityAudit` prepara invece i chunk del proprio mondo di collaudo. Registrare un ingresso con i comandi di questa versione salva soltanto dati della dimensione.

## Popolazione e carico

Il censimento di fondo ricava un'identità dal seme e dall'indice. Le presenze cambiano per luogo e giorno. Il server materializza fino a quattro nuovi passanti al secondo nei dintorni dei giocatori. Gli utenti che si incontrano condividono la stessa entità. Maiusc e interazione su un passante trasferiscono l'identità nel censimento familiare se esiste un posto disponibile. Da quel momento il cittadino può avere rapporti individuali e un contratto persistente.

Il file `config/napulicraft-city.json` viene creato al primo avvio. Il preset usa 250.000 identità virtuali, fino a 96 passanti contemporanei, 8 per chunk e un raggio di attivazione di 64 blocchi. Gli arrivi di cittadini e passanti condividono un tetto complessivo di 288 e un limite locale di 112. Le entità di missione, i veicoli e gli altri mob hanno cicli propri. Il valore zero di `virtualPopulation` disattiva la popolazione di fondo. `marketPricePercent` regola le quotazioni del mercato delle risorse dal 50% al 200%. `nightclubsEnabled` controlla la pista notturna. Gli operatori possono rileggere il file con `/napuli reload`. Un JSON illeggibile viene segnalato e mantiene in memoria le impostazioni correnti.

[Esempio di configurazione](napulicraft-city.example.json)

`simulatedPopulation` imposta l'obiettivo iniziale a 50.000. Con il preset completo, 690 residenti hanno il ciclo di vita familiare dettagliato e 49.310 formano le coorti dei quartieri nel registro virtuale. L'indice conserva l'identità tra le visite e il calendario determina turni e saldo. Un abitante promosso nel censimento familiare viene contato una sola volta.

## Servizi e viabilità

- Per dare un passaggio a un amico, ferma l’auto o il motorino e invitalo dal menu del vicino. Se deve avvicinarsi alla portiera, aspetta che confermi di essere salito. L’invito scade dopo 120 tick (6 secondi a 20 TPS) o se riparti. Quando scendi, l’amico resta a bordo finché trova spazio per uscire.
- Gli NPC controllano la posizione reale e il movimento del mezzo. Su bus, tram e metro aspettano la fermata della loro linea. Alla discesa cercano un passaggio libero verso la banchina o il marciapiede e lasciano spazio a chi è già sceso. All’arrivo in ospedale il paramedico e il paziente cercano due posti vicini.
- Un residente che trova traffico davanti al proprio parcheggio aspetta fino a 160 tick (8 secondi a 20 TPS) prima di valutare un’alternativa. Il carburante viene addebitato alla salita. Gli autisti aspettano che i passeggeri siano entrati prima di ripartire.
- Per verificare la sincronizzazione, `runMobilityTest` confronta sul client l’ordine dei passeggeri e i posti assegnati dal server durante i viaggi in motorino, auto, bus B5, tram T1 e metro M6.
- Il carroattrezzi preferisce la rampa quando può caricare il mezzo in sicurezza. Se la rampa è impraticabile, cerca un punto di sosta vicino e il meccanico raggiunge il veicolo a piedi. La tariffa resta legata alla riparazione completata.
- Il meccanico valuta le chiamate ogni 10 tick e può interrompere un rientro a vuoto. Le chiamate recenti vengono ordinate per distanza dal mezzo. Dopo 600 tick di attesa (30 secondi a 20 TPS) hanno precedenza in ordine di arrivo. Un punto di sosta inaccessibile viene riprovato dopo 100 tick e nel frattempo si valuta la chiamata successiva.
- Auto, motorini, pattuglie, taxi, ambulanze e carri attrezzi controllano fino a dieci tratti del percorso a ogni tick di guida. Se un ostacolo fisso o un mezzo parcheggiato chiude la strada, ricalcolano subito il tragitto nelle zone caricate. Possono fare retromarcia fino a una svolta utile. Se non trovano un passaggio, riprovano dopo 8–12 tick. Continuano a dare la precedenza ai pedoni e a rispettare gli incroci.
- Gli autobus cercano di rientrare sulla linea entro la fermata successiva e accumulano il ritardo effettivo della deviazione. Tram e metro restano sui binari. A piedi, residenti e scorte verificano i prossimi passi e aggiornano il percorso appena trovano un passaggio chiuso.
- Un taxi o un’ambulanza ordinaria appena liberi possono servire una prenotazione entro 56 blocchi se esiste un percorso stradale fino al punto di incontro. Scorte, soccorsi in custodia e corse già pagate restano riservati. Se serve un nuovo mezzo, il tempo di preparazione a 20 TPS è di 5 secondi per il taxi, 7 per l’ambulanza ordinaria e 2 per il soccorso a un ferito grave.
- Il 118 invia un autista e un paramedico. Un equipaggio libero dà la precedenza ai pazienti con 3 cuori o meno. Prima di scendere, il paramedico cerca uno spazio libero collegato al paziente da un percorso pedonale. Anche le pattuglie possono cambiare fermata se l’uscita è bloccata. Se la rampa dell’ospedale è impraticabile, l’ambulanza cerca un’altra sosta collegata all’ingresso a piedi. Nei vicoli con i muri ai due lati si scende dal portellone posteriore.
- Le ambulanze e le pattuglie dei Carabinieri in servizio urgente attivano una sirena bitonale. Auto, taxi, motorini, autobus e carri attrezzi guidati dagli NPC controllano la corsia fino a 26 blocchi di distanza. Cercano spazio a destra, oppure sull’altro lato se è libero e raggiungibile. Se manca lo spazio per accostare, continuano fino a un punto utile. I pedoni cercano un posto sicuro fuori dalla corsia e dallo spazio di svolta.
- In coda, le due file si allargano verso i rispettivi bordi della strada e il mezzo di soccorso si allinea al centro del varco. Se c’è una sola fila centrale, i conducenti alternano destra e sinistra. Nelle code strette usano manovre brevi e aspettano che il mezzo davanti liberi spazio. Se un ostacolo chiude il corridoio, il navigatore riprende la ricerca di un percorso libero.
- Prima di rientrare, chi ha accostato aspetta il passaggio dell’ultimo mezzo di soccorso e controlla il traffico alle spalle. Il viaggio riprende con la stessa destinazione e gli stessi passeggeri. Le sirene si spengono quando l’equipaggio termina la guida. Le preferenze audio del giocatore non modificano le precedenze degli NPC.
- Se la scorta resta bloccata a più di 32 blocchi dalla portineria, l’agente accompagna il fermato a piedi per un breve tratto e chiama un’altra pattuglia. Il cambio di mezzo conserva la cella assegnata e la durata della pena.
- I veicoli dei residenti entrano in strada solo con spazio di manovra e fino a quattro mezzi nelle immediate vicinanze. Se cambia la destinazione durante la guida, il residente cerca un percorso dalla posizione attuale senza pagare di nuovo il carburante. Al termine del tragitto il parcheggio viene registrato e la carreggiata si libera. In un ingorgo persistente il residente scende quando trova un punto sicuro e prosegue a piedi.
- I veicoli proteggono la propria hitbox dagli attacchi e dai proiettili. Conservano le interazioni per salire, riparare e caricare e possono subire danni da collisione.
- L'ordine della pizza conserva il punto di partenza. La mappa inclusa usa Carmela, Totonno, Megaride e i forni di quartiere. La pizzeria del Rione Partenope serve la rete stradale occidentale e viene costruita se il lotto è libero. Gli operatori possono aggiungere una pizzeria con `/napuli map register pizzeria` presso un ingresso raggiungibile.
- Alcuni civili adulti reagiscono alle aggressioni, estraggono un coltello e possono inseguire chi li ha colpiti. Una pattuglia può intervenire se lo vede o riceve una segnalazione al 112. Per i sospetti arrestati, la vettura di custodia effettua il prelievo e il trasporto.

Numeri dei servizi nel telefono di gioco. Pizzeria `081 555 0101`, taxi `081 555 0202`, meccanico `081 555 0303`, carabinieri `112` e ambulanza `118`.

## Comandi

| Accesso | Comando | Azione |
|---|---|---|
| Tutti | `/napuli city stats`, `/napuli npc info` | Consulta i censimenti o identifica il residente più vicino. |
| Tutti | `/napuli map analyze` | Mostra il luogo più vicino nell’Atlante e conta gli ingressi registrati. |
| Operatori | `/napuli map register <tipo>`, `/napuli map unregister` | Registra o rimuove l'ingresso sotto i piedi. Tra i tipi ci sono case, negozi, ospedali, stazioni, ristoranti e pizzerie. |
| Operatori | `/napuli npc spawn <tipo> <quantità>`, `/napuli npc remove <raggio>` | Aggiunge fino a 16 comparse su posizioni libere. La rimozione interessa soltanto le comparse amministrative. Il completamento del comando elenca i ruoli disponibili. |
| Tutti | `/napuli job list`, `/napuli job info <mansione>`, `/napuli job nearby` | Cerca una specializzazione, consulta i dettagli e individua i residenti. |
| Tutti | `/napuli job hire <uuid> <mansione> <turni>`, `/napuli job fire <uuid>`, `/napuli job contracts` | Anticipa da uno a sette turni, chiude o consulta il contratto. |
| Operatori | `/napuli job assign <uuid> <mansione>` | Assegna una specializzazione anagrafica. |
| Tutti | `/napuli shop directory`, `/napuli shop open` | Trova le botteghe oppure apre il catalogo del banco vicino. Acquisto, rivendita, ordine e ritiro passano dal venditore. |
| Tutti | `/napuli business open`, `stock`, `buy <articolo>`, `collect` | Gestisce una bottega privata in una proprietà acquistata. Gli ultimi tre sottocomandi seguono `/napuli business`. |
| Tutti | `/napuli property buy`, `/napuli economy balance` | Compra una casa in vendita al suo ingresso o controlla il portafoglio. |
| Tutti | `/napuli locale balla`, `/napuli locale bibita` | Partecipa alla serata o acquista una bevanda al locale aperto. |
| Operatori | `/napuli config`, `/napuli reload`, `/napuli debug performance`, `/napuli catalogo` | Consulta e rilegge le impostazioni, verifica l'heap oppure esporta il catalogo del runtime. |

## Dati e integrazione

Il catalogo esportato in `napulicraft/reports/catalogo.tsv` usa una riga per voce e tabulazioni fra i campi. Include i blocchi e gli oggetti registrati dalla mod, i ruoli, le specializzazioni, le merci, le botteghe distrettuali e i luoghi censiti dall’Atlante. Le risorse tecniche e amministrative sono escluse dal commercio ordinario. La struttura di ogni costruzione del mondo rimane nel salvataggio.

I moduli del telefono possono consultare sul server `CityVenues.nearest`, `CityJobCatalogue`, `CityResourceMarket.catalog` e i registri anagrafici esistenti. Le mutazioni economiche devono sempre passare dalle operazioni server che controllano stock, posizione, autorizzazioni e disponibilità. Il file `data/napuli/city/jobs.txt` associa le specializzazioni alle professioni di base, dalle quali ereditano orari, strumenti e attività. Una nuova routine richiede logica nella professione di base.

## Struttura del progetto

Ogni funzionalità ha una cartella in [`src/features`](../src/features). All'interno di una sezione, `main` contiene il codice comune, `client` le interfacce e il rendering, `gametest` le prove del server. I file Java sono nelle rispettive sottocartelle `java`, con il percorso del package, e le risorse sono in `resources`, con il percorso che avranno nel JAR. Gradle riunisce le sezioni nello stesso mod Fabric. Gli ID di blocchi, oggetti ed entità e i percorsi di texture, modelli e ricette mantengono il proprio valore nei salvataggi.

| Sezione | Contenuto |
| --- | --- |
| `blocks` | Materiali architettonici, blocchi comuni e relativi modelli |
| `weapons` | Oggetti da combattimento, modelli e texture |
| `food` | Ingredienti, bevande, ricette, stazioni e schermate di cucina |
| `homes` | Abitazioni, arredamento, proprietà, ospiti e accessi |
| `world` | Mappa, strutture, monumenti e generazione dei quartieri |
| `residents` | NPC, famiglie, dialoghi, routine e skin |
| `mobility` | Veicoli, traffico, trasporti pubblici e rimorchio |
| `public-order` | Polizia, furti, inseguimenti e carcere |
| `economy` | Mestieri, commerci, negozi, contratti e paghe |
| `phone` | Telefoni, servizi, fotocamera, interfacce e asset dei dispositivi |
| `football` | Calcio, campionati, carte, divise e strutture sportive |
| `media` | Radio, musica, televisione e chat di prossimità |
| `interface` | Menu del compagno, pannelli, HUD e presentazione |
| `street-life` | Movida, farmacia, eventi di strada e inventario dei vicoli |
| `performance` | Misure, caricamento della città, popolazione virtuale e radar |
| `core` | Entrypoint Fabric, configurazione, localizzazioni e risorse condivise |
| `testing` | Scenari di integrazione che attraversano più sezioni |

Gli script che rigenerano gli asset risiedono in [`tools`](../tools) e scrivono nelle risorse della sezione corrispondente. Mantieni i riferimenti tra modelli, texture e dati nella forma `napuli:percorso`.

Con `-Dnapuli.performance=true` il server campiona i tempi dei tick e l'heap in `napulicraft/reports/server-performance.csv`. Il file `server-host.csv` aggiunge tempo di avvio in millisecondi, quota CPU del processo da 0 a 1 (valore negativo se indisponibile), CPU logiche e presenze virtuali. Il client registra i propri FPS con lo stesso flag.

[Catalogo esportato](CATALOGO_CITTA.tsv) · [Lavori e attività private](LAVORI_E_CARRIERE.md) · [Verifiche multiplayer e prestazioni](VERIFICHE_CITTA.md)

[Esito del collaudo del 2 dicembre](COLLAUDO_CITTA.md)

## Estensioni possibili

Per aggiungere una specializzazione con la stessa routine si può estendere il catalogo dei lavori. Per introdurre una nuova attività fisica serve anche una routine server con strumenti, orario e condizioni di pagamento. Gli amministratori possono associare nuovi luoghi agli edifici esistenti tramite i marker. Una futura prova di carico può variare il numero di client e i limiti di presenza usando gli stessi CSV per confrontare tick, heap e FPS.

## Primo ingresso e server con 2–4 GB di RAM

Al primo avvio viene preparato il nucleo di Napoli prima dell’ingresso dei giocatori. La connessione di un nuovo profilo prepara direttamente i chunk della casa di famiglia a Mergellina. I profili esistenti riprendono dalla posizione salvata. Gli edifici del nucleo già costruito vengono riutilizzati alla riapertura. I quartieri estesi continuano a essere rifiniti progressivamente nei chunk caricati.

Per un server piccolo, un punto di partenza è `view-distance=6` e `simulation-distance=4` in `server.properties`. In un ambiente limitato a 2 GB complessivi, un heap da 1536 MiB lascia circa 512 MiB per JVM nativa e altri consumi del processo. Il margine reale dipende da sistema operativo, hosting e altre mod. Evitare di assegnare alla JVM tutta la RAM disponibile. Il primo avvio richiede più tempo delle riaperture perché scrive la città sul disco.

Il task `gradlew.bat runFirstLogin` avvia un server locale isolato con `-Xms512m -Xmx1536m` e verifica la dimensione e le coordinate scelte dalla procedura di connessione vanilla. Ripetendo il task si prova lo stesso mondo già salvato.

Nel collaudo dedicato del 2 dicembre 2026 il server ha dichiarato di essere pronto dopo 89,906 secondi sul mondo nuovo e 1,382 secondi riaprendo lo stesso salvataggio. I tempi escludono l’avvio della JVM. In entrambi i casi un nuovo profilo è entrato a Mergellina a (-168,5; 64; 19,5). Lo stesso profilo, trasferito e salvato nell’Overworld per la prova, vi è rientrato alle sue coordinate dopo la disconnessione. Sono prove di ingresso con connessione in memoria, non un benchmark con più client grafici.


### Caricamento adattivo e casa di famiglia

Il server campiona ogni mezzo secondo la CPU complessiva della macchina (in locale, quella del PC che ospita la partita). Dall’80% riduce il lavoro; torna al ritmo normale sotto il 75%. Durante la prima costruzione alterna scritture e brevi pause. A partita avviata riduce il lavoro sui quartieri da un massimo di quattro chunk a tick a uno ogni tre tick e le nuove presenze virtuali da quattro a una al secondo. Gli operatori possono vedere la misura con `/napuli debug performance`. Se la JVM non espone il carico della macchina, viene usato il carico del processo se disponibile. Le soglie regolano il lavoro della mod, non costituiscono un limite alla CPU totale.

Ogni nuovo profilo pesca fra le abitazioni libere di Mergellina. L’assegnazione viene salvata separatamente dalla proprietà. La casa di famiglia si può usare fino all’acquisto della prima abitazione; le chiamate ai pasti e il percorso di `/casa famiglia` usano il suo indirizzo. Se le case sono esaurite si arriva all’esterno, da dove si può riprovare con lo stesso comando. I vecchi profili senza assegnazione mantengono il riferimento storico alla Casa del Sole.
