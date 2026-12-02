# Gestire Napoli su un server Fabric

## Installazione

Il progetto usa Java 25, Minecraft 26.3, Fabric Loader dalla 0.20.1 e Fabric API. Dalla radice del progetto eseguire `gradlew.bat build` su Windows oppure `./gradlew build` su Linux. Fabric Loom produce il JAR in `build/libs`. Installare il JAR e la versione di Fabric API compatibile nella cartella `mods` del server e dei client. Avviare il server dal suo launcher Fabric. Il loader, le versioni e gli entrypoint sono dichiarati in `src/main/resources/fabric.mod.json`.

Prima di aggiornare un mondo di produzione, fermare il server. Dalla radice del progetto eseguire `python tools/backup_world.py percorso/mondo percorso/backup.zip` e copiare separatamente la directory `config`. La cartella di destinazione deve già esistere. Lo script controlla il blocco del mondo e verifica il CRC dello ZIP. Per ripristinare, estrarre in una nuova directory del mondo a server spento. Nei mondi già costruiti la ricostruzione centrale dei monumenti delle vecchie versioni è disabilitata per impostazione iniziale. Dopo il backup, l’operatore può autorizzarla con `allowLegacyLandmarkRebuilds`. La generazione di nuovi chunk e i sistemi storici di manutenzione locale hanno cicli separati. Usare una copia per provare un salvataggio personalizzato. Il comando operatore `/citta verifica` controlla i percorsi nei chunk caricati e indica `NON_CARICATO` per le altre aree. Il task di sviluppo `runCityAudit` prepara invece i chunk del proprio mondo di collaudo. Registrare un ingresso con i comandi di questa versione salva soltanto dati della dimensione.

## Popolazione e carico

Il censimento di fondo ricava un'identità dal seme e dall'indice. Le presenze cambiano per luogo e giorno. Il server materializza fino a quattro nuovi passanti al secondo nei dintorni dei giocatori. Gli utenti che si incontrano condividono la stessa entità. Maiusc e interazione su un passante trasferiscono l'identità nel censimento familiare se esiste un posto disponibile. Da quel momento il cittadino può avere rapporti individuali e un contratto persistente.

Il file `config/napulicraft-city.json` viene creato al primo avvio. Il preset di partenza prevede 5.000.000 identità virtuali, un massimo di 72 passanti virtuali contemporanei, 6 per chunk e un raggio di 64 blocchi. Il limite complessivo dei residenti visibili è configurato separatamente. Questi limiti riguardano il sistema dei cittadini. Le entità di missione, i veicoli e gli altri mob hanno cicli propri. Il valore zero di `virtualPopulation` disattiva la popolazione di fondo. `marketPricePercent` regola le quotazioni del mercato delle risorse dal 50% al 200%. `nightclubsEnabled` controlla la pista notturna. Gli operatori possono rileggere il file con `/napuli reload`. Un JSON illeggibile viene segnalato e mantiene in memoria le impostazioni correnti.

[Esempio di configurazione](napulicraft-city.example.json)

## Comandi

| Accesso | Comando | Azione |
|---|---|---|
| Tutti | `/napuli city stats`, `/napuli npc info` | Consulta i censimenti o identifica il residente più vicino. |
| Tutti | `/napuli map analyze` | Mostra il luogo più vicino nell’Atlante e conta gli ingressi registrati. |
| Operatori | `/napuli map register <tipo>`, `/napuli map unregister` | Registra o rimuove l'ingresso sotto i piedi. Tipi disponibili: casa, negozio, ufficio, scuola, ospedale, stazione, fabbrica, discoteca, mercato e ristorante. |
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

Il codice comune risiede in `src/main/java/dev/napuli`, le interfacce e il rendering in `src/client/java/dev/napuli`, le risorse in `src/main/resources` e i test di integrazione in `src/gametest`. I moduli del telefono possono consultare sul server `CityVenues.nearest`, `CityJobCatalogue`, `CityResourceMarket.catalog` e i registri anagrafici esistenti. Le mutazioni economiche devono sempre passare dalle operazioni server che controllano stock, posizione, autorizzazioni e disponibilità. Il file `data/napuli/city/jobs.txt` associa le specializzazioni alle professioni di base, dalle quali ereditano orari, strumenti e attività. Una nuova routine richiede logica nella professione di base.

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
