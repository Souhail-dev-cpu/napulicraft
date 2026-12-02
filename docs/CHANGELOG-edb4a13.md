# Napulicraft · aggiornamento città del 2 dicembre 2026

Questo changelog copre le 72 modifiche a file pubblicate nel [commit edb4a13](https://github.com/Souhail-dev-cpu/napulicraft/commit/edb4a13e7439ad6df7077bda19ff7a812966f0d3), rispetto a `5fcb73e`. La versione del JAR è 1.1.0 per Minecraft 26.3 e Fabric.

## Inizio partita, famiglia e HUD

- Il primo ingresso porta il giocatore a Napoli nella casa di famiglia a Mergellina. Se possiede già una casa compatibile, il sistema cerca quella. Per lo spawn controlla pavimento, spazio per testa e piedi e assenza di liquidi. Se occorre usa l’accesso esterno.
- Finché il giocatore vive con la famiglia, la mamma lo chiama alle 13 e alle 20. Tornando a casa in tempo riceve una pizza e avanza nell’introduzione. Se perde il pasto scatta la scena della ciabatta. La chiamata viene sospesa in carcere.
- Il gioco salva l’ultimo pasto e l’acquisto della prima casa. Riconosce anche le proprietà nei vecchi salvataggi. Comprare la prima casa conclude le chiamate familiari programmate.
- L’HUD e il telefono mostrano il giorno insieme all’orario. Il server invia il giorno nel pacchetto aggiornato dell’HUD. Aggiornati i testi in italiano, napoletano e inglese.

## Popolazione, aspetto e routine

- Il censimento usa il seme del mondo per ricavare fino a 5 milioni di identità virtuali con profilo e routine. Gli incontri cambiano per luogo e giorno. La simulazione a distanza permette di materializzare le persone quando un giocatore si avvicina.
- Il preset consente fino a 48 passanti virtuali contemporanei, 4 per chunk, entro 64 blocchi e fino a 2 nuove presenze al secondo. Il budget tiene conto anche dei residenti già visibili. Due giocatori vicini condividono la stessa persona.
- Si può salutare un passante. Con Maiusc e interazione, se il censimento familiare ha posto, l’identità diventa un residente persistente con relazioni e possibilità di contratto. Le comparse virtuali vengono rimosse e ricreate senza duplicare le entità nel salvataggio.
- Sei nuove skin portano a 24 le varianti dei passanti. Sono cambiati anche i dettagli del modello, tra cui riga laterale, ricci, orecchini, chignon, gonna, berretto e fascia. Lo spawn dà precedenza alle varianti assenti nel raggio di 40 blocchi. Aggiunti otto punti di passaggio lungo gli assi pedonali.
- Le routine possono usare i luoghi registrati. I dipendenti di una bottega privata raggiungono il posto di lavoro e, una volta arrivati, impugnano l’attrezzo della professione ed eseguono il gesto di lavoro.

## Lavori, contratti e botteghe private

- Gli 85 mestieri del censimento comprendono 1.020 specializzazioni, 12 per mestiere. Il dialogo dell’NPC mostra la mansione specifica. Orari, strumenti, idoneità e attività derivano dalla professione di base. Gli otto percorsi del centro per l’impiego hanno paghe distinte.
- Si possono cercare mansioni, consultarne i dettagli, trovare candidati e assumere un adulto idoneo entro otto blocchi. Il datore anticipa da uno a sette turni, consulta gli incarichi e può chiuderli. La paga del dipendente matura per il turno lavorato. Il sistema tiene conto di prestazione, assenze, fine contratto e rimborso dell’anticipo inutilizzato.
- Una proprietà acquistata può ospitare una bottega privata con dipendenti, produzione, scorte, acquisti e ritiro degli incassi. Le operazioni di banco verificano la posizione del giocatore.

| Contratto al centro per l’impiego | Paga base per ora di gioco |
|---|---:|
| Addetto alle pulizie | €8 |
| Facchino, commerciante, giardiniere | €9 |
| Fornaio, corriere | €10 |
| Pescatore | €11 |
| Falegname | €12 |

Ogni rango aggiunge €2 alla paga oraria. Le offerte mostrano la tariffa del singolo mestiere. [Mansioni, contratti e comandi di carriera](LAVORI_E_CARRIERE.md)

## Negozi, prezzi e altre entrate

- Le botteghe di 19 quartieri offrono un catalogo di 1.537 merci vanilla in nove reparti. Si può cercare la bottega, aprire il banco vicino, comprare, rivendere, ordinare e ritirare dal giorno successivo. Disponibilità, lotti, cassa del venditore e scarsità incidono sul commercio. Il catalogo esclude gli oggetti tecnici e amministrativi e le uova generatrici.
- La consegna verifica lo spazio in inventario prima dell’addebito, anche in creativa. La gestione lato server evita che due clienti comprino entrambi l’ultimo pezzo.
- Prezzi base al banco: pizza €6, pane €2 al pezzo e caffè €2. La pizza ordinata per telefono costa €10. Casco e motorino costano rispettivamente €18 e €140. La memoria del commerciante incide sul prezzo mostrato e su quello pagato.
- Rivisti compensi e costi delle commissioni locali di pizza, bucato, turismo, pesca e sotterranei, le offerte di pane e legna e il bottino di banche, bar, pizzeria e mercato.
- Nel calcio le paghe di base dei contratti sono €18 in Serie D, €26 in C, €38 in B e €54 in A. Il premio partita aggiunge €8 per la vittoria, €4 per il pareggio e €2 per la sconfitta.
- Aggiornati prezzi immobiliari, gestione dell’acquisto e guida economica. Il telefono calcola il budget iniziale dai prezzi dei pasti e confronta le cinque case acquistabili più economiche usando la paga del mestiere, le ore necessarie, l’anticipo e la rata.

## Strade, edifici e trasporti

- Il generatore può completare tre lotti vuoti accanto a muri esistenti con una bottega dotata di telaio, una con tavolo da cartografia e una con tagliapietre. Hanno porta, vetrina, banco, deposito, luce e copertura. Il posizionamento controlla spazio libero e terreno.
- Aggiunti portici davanti agli edifici residenziali compatibili dell’Atlante. Pilastri e cornici lasciano libero il portone centrale. L’intervento viene registrato per chunk e salta i chunk riconosciuti come modificati dai giocatori.
- La migrazione degli interni arriva alla revisione 73. Può aggiornare i cartelli originali con i nuovi prezzi e completare i tre fronti stradali. Nei mondi già costruiti le ricostruzioni storiche centrali richiedono l’opzione esplicita `allowLegacyLandmarkRebuilds`. Generazione di nuovi chunk e manutenzioni locali seguono cicli separati.
- A Sannazaro la manutenzione libera lo spazio necessario alla coda del convoglio M6 durante il cambio di binario, preservando binari, ascensore e blocchi personalizzati riconosciuti. Lo sbarco simultaneo a Municipio resta da verificare.
- La verifica ordinaria `/citta verifica` esamina i chunk caricati e segnala le altre aree come `NON_CARICATO`. La preparazione fisica dei chunk per l’audit completo avviene nel mondo dedicato al collaudo.

## Locali notturni e audio

- Di notte i locali compatibili e le discoteche registrate possono ospitare DJ, musica, effetti visivi e gesti degli NPC. Il giocatore può ballare o comprare una bibita da €2 se ci sono scorte. Il ballo è temporizzato e controlla che il giocatore sia ancora in pista. Gli effetti rispettano le impostazioni del giocatore.
- Il DJ temporaneo viene escluso dal salvataggio delle entità. La musica tiene traccia delle situazioni per singolo giocatore e ripulisce lo stato audio alla disconnessione e allo spegnimento del server.

## Comandi, configurazione e strumenti per server

| Funzione | Comandi sotto `/napuli` |
|---|---|
| Città e residenti | `city stats`, `npc info`, `map analyze` |
| Associazioni agli edifici | `map register <tipo>`, `map unregister` |
| Comparse amministrative | `npc spawn <tipo> <quantità>`, `npc remove <raggio>` |
| Lavoro | `job list`, `job info`, `job nearby`, `job hire`, `job fire`, `job contracts`, `job assign` |
| Negozi e attività private | `shop directory`, `shop open`, `business open`, `business stock`, `business buy`, `business collect` |
| Proprietà, denaro e serate | `property buy`, `economy balance`, `locale balla`, `locale bibita` |
| Amministrazione | `config`, `reload`, `debug performance`, `catalogo` |

- I marker persistenti associano un ingresso a casa, negozio, ufficio, scuola, ospedale, stazione, fabbrica, discoteca, mercato o ristorante. Gli operatori possono aggiungere fino a 16 comparse per comando. La rimozione è limitata alle comparse amministrative.
- Il file di configurazione controlla popolazione, limiti di presenza, prezzi di mercato, locali e migrazioni. I prezzi del mercato possono variare dal 50% al 200%. Un errore nel JSON viene segnalato e mantiene attiva la configurazione precedente.
- I report delle prestazioni comprendono percentili dei tick, heap, FPS dei client, tempi di avvio, quota CPU e passanti virtuali attivi. Aggiunto uno script di backup per mondi a server spento con controllo del blocco del mondo e verifica CRC dello ZIP.
- Aggiornati README, guida di installazione, documentazione dei lavori e configurazione di esempio. Il catalogo esportabile elenca 61 blocchi della mod, 218 oggetti della mod, 57 ruoli NPC, 1.020 specializzazioni, 1.537 merci, 19 botteghe e 53 luoghi. Questi sono totali di catalogo, comprensivi dei contenuti preesistenti. [Guida e permessi](GESTIONE_CITTA.md) · [Configurazione](napulicraft-city.example.json) · [Catalogo integrale](CATALOGO_CITTA.tsv)

## Verifiche e problemi aperti

- Build Fabric completata con **319 GameTest su 319 superati**. Le prove aggiunte o aggiornate coprono popolazione e limiti di presenza, carriere e contratti, mercato, attività private, locali, primo ingresso, pasti familiari, permessi, migrazioni e banchina ferroviaria.
- Con due client grafici sul server dedicato sono stati verificati lo stesso commerciante visibile a entrambi, la vendita concorrente dell’ultima mela con un solo addebito e l’invito del sesto occupante in casa. Entrambi sono saliti sulla M6 e un client si è riconnesso durante il viaggio. Il test è scaduto prima di confermare l’arrivo di entrambi a Municipio.
- Nel mondo di prova **4.377 accessi e incroci su 4.401** sono risultati percorribili. I 24 casi aperti sono elencati con coordinate nel rapporto. Il salvataggio personale è rimasto separato dal collaudo.
- Verificati 587 JSON delle risorse, 642 PNG, i riferimenti locali alle texture dei modelli, gli asset di 120 eventi audio e la copertura italiana delle chiavi inglesi. Nel campione multiplayer al tick 5.800 i tempi server erano 1,867 ms al p50, 33,482 ms al p95 e 75,246 ms al p99. La misura riguarda due client e il percorso provato. [Rapporto completo e coordinate](COLLAUDO_CITTA.md)
