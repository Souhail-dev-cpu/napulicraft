# Lavori, carriere e risorse della città

## Catalogo di mille mestieri

`/mestieri` apre le 85 professioni dell'anagrafe e 915 specializzazioni aggiuntive. Con `/mestieri cerca falegname` trovi le schede corrispondenti. Ogni specializzazione indica attrezzatura, quantità, materiali, prodotto, luogo di lavoro e paga.

1. Apri una scheda con `/mestieri info <id>` e firma con `/mestieri assumi <id>`.
2. Usa `/mestieri vai` e porta l'attrezzatura e i materiali indicati. Un serramentista, per esempio, consegna tre porte realizzate con sei assi del legno scelto. Un grossista ittico conferisce quattro pesci della specie indicata.
3. Esegui `/mestieri lavora` sul posto durante il turno. Il fondo comunale paga un lotto al giorno per giocatore. La lavorazione deposita i prodotti nel magazzino e restituisce eventuali contenitori vuoti.
4. Consulta le scorte con `/mestieri magazzino`. Usa `/mestieri vai_magazzino` e ritira gli articoli disponibili con `/mestieri ritira <oggetto> <quantità>` a 6 € l'uno.

Napoli assegna automaticamente una specializzazione disponibile ai residenti censiti in età lavorativa che soddisfano i requisiti del loro mestiere. La scelta dipende dalla professione già registrata e si applica anche ai residenti dei salvataggi esistenti. Si può consultare con `/napuli npc info`. L'operatore può scegliere una specializzazione precisa con `/napuli job assign <UUID> <id>`. Una scelta manuale conserva la priorità finché il residente mantiene la professione associata.

Il residente svolge la specializzazione dopo una presenza registrata durante il turno. Usa le scorte del magazzino e, se necessario, compra i materiali mancanti dai banchi aperti con il fondo comunale. Il magazzino, i contratti e le assegnazioni vengono salvati.

Gli otto contratti a ore seguono il percorso qui sotto.

## Mestieri dei residenti e attività private

Per assumere un residente in un'attività privata puoi scegliere fra 1.020 mansioni legate agli 85 mestieri di base. Il file `src/features/economy/main/resources/data/napuli/city/jobs.txt` elenca gli identificativi, come `baker.pane_cafone`. Durante il contratto privato la specializzazione del magazzino resta sospesa e riprende quando il contratto termina, se il residente torna alla professione associata.

| Comando | Uso |
| --- | --- |
| `/napuli job list` | Sfoglia il catalogo di mille mestieri. Per cercare nelle mansioni dei contratti privati puoi usare un filtro, ad esempio `/napuli job list baker 2`. |
| `/napuli job info baker.pane_cafone` | Mostra reparto, orario, strumento e stipendio base del mestiere. |
| `/napuli job nearby` | Mostra nome e UUID dei residenti vicini. |
| `/napuli job hire <uuid> <mansione> <turni>` | Assume un adulto idoneo entro otto blocchi e anticipa da uno a sette turni. |
| `/napuli job contracts` | Elenca gli incarichi finanziati dal giocatore, i turni completati e il saldo in turni. |
| `/napuli job fire <uuid>` | Chiude il contratto, restituisce gli anticipi inutilizzati e consegna eventuale produzione ancora da ritirare. |
| `/napuli job assign <uuid> <mansione>` | Permette a un operatore di assegnare una specializzazione al censimento. Un contratto privato attivo deve prima essere chiuso dal titolare. |
| `/napuli business open` | Apre una bottega davanti a una casa acquistata dal giocatore. Ripetuto a un'altra proprietà trasferisce sede, scorte e cassa. |
| `/napuli business stock` | Mostra merci, disponibilità e prezzi presso il banco più vicino. |
| `/napuli business buy <articolo>` | Acquista un'unità dal banco, se disponibile. |
| `/napuli business collect` | Versa l'incasso della propria attività nel portafoglio. |

Un datore di lavoro può restare offline durante il contratto. Lo stipendio concordato viene trasferito per un turno frequentato dal residente e contabilizzato alla successiva elaborazione giornaliera. Una firma successiva all'inizio del turno vale dal giorno seguente. Quando l'ultimo turno è stato retribuito, il residente può riprendere la professione precedente. La chiusura del contratto rimane a disposizione del titolare per il ritiro finale.

I dipendenti addetti a pane, pizza, caffè, pesca, legname, fiori, ortaggi e sartoria riforniscono le botteghe private in lotti. I clienti possono acquistare il lotto un pezzo per volta. Il limite è di 512 pezzi per articolo. I lotti che non entrano nel banco sono ritirabili alla chiusura del contratto. La vendita della casa disattiva il banco al vecchio indirizzo e il proprietario dell'attività può trasferirlo in un altro immobile.

## Iniziare un mestiere

1. Apri `/lavoro`, attiva `/lavoro segui` e raggiungi il collocamento durante l'orario di apertura.
2. Scegli un contratto e raggiungi il responsabile della timbratura.
3. All'inizio del primo turno ricevi l'attrezzo assegnato. Lascia libero uno slot nell'inventario.
4. Segui la freccia: passa dalla materia prima alla preparazione e infine alla mansione quando cambia il contenuto dell'inventario.
5. Completa la mansione, accumula le ore lavorate e torna al responsabile per riscuotere stipendio ed esperienza.

Il turno ordinario va dalle 08:30 alle 16:30. Un'ora di lavoro equivale a 1.000 tick, circa 50 secondi a 20 TPS. Il tempo viene conteggiato nelle condizioni previste dal contratto e vicino ai luoghi dell'attività; stare lontano dal lavoro non produce ore. La prima riscossione durante il turno richiede almeno un'ora e la mansione completa. Dopo la prima ora sono retribuiti anche i minuti aggiuntivi: a 10 €/ora, 90 minuti valgono 15 € e tre ore valgono 30 €. A chiusura vengono pagate anche frazioni inferiori all'ora.

Puoi continuare consegne, preparazioni e pulizia dopo la prima mansione per prolungare il turno, fino a otto ore. Dopo due ore senza attività riconosciuta il conteggio si ferma finché non riprendi il lavoro. Una paga già riscossa non può essere riscossa nuovamente nello stesso giorno.

## Gli otto contratti

| Mestiere | Attrezzatura iniziale | Percorso della mansione |
| --- | --- | --- |
| Falegname | Ascia di ferro | Abbatti e raccogli 4 tronchi di quercia, trasformali al banco e consegna 16 assi |
| Fornaio | Zappa di ferro | Raccogli 12 unità di grano, prepara 4 pani al banco e consegnali |
| Mercante | Zappa di ferro | Raccogli 12 unità di grano e portale al destinatario |
| Netturbino | Pennello | Pulisci 8 aree, con 5 passate per area; gli attrezzi potenziati accelerano la pulizia |
| Giardiniere | Pala di ferro | Ritira 4 alberelli presso il vivaio al banco e consegnali al responsabile |
| Pescatore | Canna da pesca | Raggiungi il pontile, pesca 3 merluzzi e consegnali |
| Facchino | Stivali di ferro | Completa 3 viaggi fra deposito e destinatario, ritirando un carico alla volta |
| Corriere | Stivali di ferro | Completa 3 consegne nominative, tornando al deposito fra un pacco e l'altro |

Il falegname deve **rompere e raccogliere realmente il legno**: il puntatore non assegna tronchi a distanza. Al banco, un tronco diventa quattro assi; tre unità di grano diventano un pane. Puoi usare il tasto destro oppure `/lavoro risorse` restando vicino alla postazione. Il vivaio usa una scorta condivisa di alberelli.

Il pacco è un oggetto nominativo associato a giocatore, contratto, giornata e numero della consegna. Un altro giocatore non può consegnarlo per te. Se lo perdi, il deposito ne offre una sostituzione a 3 €; una consegna consuma il pacco. La consegna successiva riceve un nuovo pacco gratuito; le copie dei pacchi precedenti non sono valide.

## Alberi e coltivazioni rinnovabili

L'area delle risorse si trova a ovest del quartiere artigiano, intorno a x = −565 e z = 15–55. Comprende **sei querce gestite**, un campo di grano e il banco di preparazione. La freccia del contratto indica la risorsa pertinente: non occorre ricordare le coordinate.

Le querce tagliate ricrescono dalla notte successiva utile, a partire dalle 19:00 del giorno Minecraft. Un taglio notturno viene recuperato la notte seguente. Il rinnovo riguarda solo queste sei querce; non modifica tutti gli alberi vanilla. Le colture raccolte possono essere ripristinate durante la notte consumando semi del magazzino.

La ricrescita attende se un giocatore occupa il tronco o se costruzioni e contenitori interferiscono con l'albero. Non cancella blocchi registrati come piazzati dai giocatori. Le scadenze sono salvate: se l'area resta scarica, il rinnovo viene valutato quando torna disponibile.

## Banco carriera presso il lavoro

Ogni contratto ha un **banco da forgiatura con cartello CARRIERA** vicino al proprio responsabile. Le postazioni vengono collocate quando il luogo viene caricato e visitato; rispettano strutture e blocchi dei giocatori.

Il tasto destro apre il riepilogo di rango, XP, turni completati, guadagni e livello dell'attrezzo. Puoi usare anche `/lavoro carriera`. Promozioni, riparazioni e potenziamenti richiedono di raggiungere fisicamente il banco del mestiere selezionato.

| Promozione | XP complessivi | Turni pagati | Costo |
| --- | ---: | ---: | ---: |
| Apprendista → Qualificato | 60 | 2 | 60 € |
| Qualificato → Specialista | 180 | 4 | 120 € |
| Specialista → Maestro | 400 | 6 | 180 € |

Ogni turno pagato assegna 20 XP più 5 XP per ora lavorata. Ogni rango aggiunge 3 € alla paga oraria di base, che va da 9 a 14 € secondo il mestiere. Esperienza e attrezzatura sono separate per mestiere e persistono dopo riavvio e morte del personaggio.

| Potenziamento | Rango richiesto | Materiale | Costo |
| --- | --- | --- | ---: |
| Livello 1 → 2 | Qualificato | 1 diamante | 80 € |
| Livello 2 → 3 | Specialista | 1 lingotto di netherite | 250 € |

Asce, zappe, pale e stivali passano da ferro a diamante e netherite. Canna e pennello mantengono il proprio tipo e ricevono maggiore durata; il pennello potenziato accelera la pulizia. Un aggiornamento sostituisce l'attrezzo assegnato, conserva gli incantesimi e mantiene proporzionalmente l'usura.

Riparare costa 5, 13 o 21 € secondo il livello. Sostituire un attrezzo perso costa 15, 40 o 65 €: la vecchia assegnazione perde validità per i potenziamenti. Il kit iniziale viene consegnato una sola volta per mestiere.

## Filiera economica e mestieri NPC

Le consegne entrano nelle scorte pertinenti: assi per gli artigiani e le riparazioni, pane e grano per l'alimentazione, alberelli per il verde e pesce per le vendite. Il falegname può rifornire ulteriormente il magazzino con `/lavoro rifornisci`: un tronco reale vale 2 €, finché ci sono capienza e fondi.

Gli NPC svolgono azioni materiali: il falegname consuma legname per produrre assi; il cameriere prenota pane disponibile e raggiunge il cliente; il giardiniere consuma semi e pianta nelle aiuole; il manutentore usa ricambi e assi. Le lavorazioni dipendono da presenza, orario, materiali e destinatari validi.

Il fondo lavori parte da 50.000 € e finanzia stipendi e riparazioni pubbliche. Tariffe delle postazioni, una quota delle vendite, trasporti e tasse lo alimentano. Una bottega ripartisce il pagamento fra la propria cassa e il fondo; non accredita due volte il denaro. Se il fondo non basta, il compenso resta da riscuotere.

Questi flussi collegano le attività del giocatore alle scorte e ai servizi. La simulazione conserva anche i sistemi preesistenti di retribuzione e rifornimento degli NPC: non rappresenta un mercato economico senza fonti esterne di moneta o materiali.

## Guasti e introduzione giocabile

`/problemi` elenca gli interventi cittadini disponibili. Un mezzo guasto ferma realmente la propria linea; ripararlo vicino al punto indicato richiede due lingotti di ferro e paga 45 € dal fondo. La riparazione riattiva il servizio e può essere completata una sola volta. Anche i manutentori NPC possono intervenire usando ricambi.

`/inizio` propone quattro normali attività: parlare con un vicino, trovare lavoro, salire su un mezzo pubblico e comprare il pranzo. `/inizio segui` attiva la guida; `/inizio pausa` la sospende. I progressi vengono salvati anche se compi queste azioni prima di attivare la guida.

## Comandi di riferimento

| Comando | Funzione |
| --- | --- |
| `/lavoro` · `/lavoro segui` | Stato del contratto e indicazione del collocamento |
| `/lavoro risorse` | Preparazione o ritiro presso banco e deposito |
| `/lavoro carriera` | Menu del banco carriera |
| `/lavoro rango` | Richiede la promozione disponibile |
| `/lavoro potenzia` | Potenzia l'attrezzo assegnato |
| `/lavoro ripara` | Ripara l'attrezzo assegnato |
| `/lavoro attrezzi` | Sostituisce l'attrezzo perso |
| `/lavoro rifornisci` | Vende un tronco al magazzino degli artigiani |
| `/problemi` | Mostra gli interventi pubblici |
| `/inizio` | Apre l'introduzione giocabile |

Per i controlli tecnici, le prove multiplayer e i rapporti sulle prestazioni consulta [VERIFICHE_CITTA.md](VERIFICHE_CITTA.md).
