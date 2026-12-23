# NPC, inseguimenti e vandalismo

I residenti di Napulicraft pianificano anche percorsi verticali sulle **scale a pioli e sui rampicanti**.
Aprono le porte di legno lungo il percorso, superano gradini alti un blocco e possono aprire una botola di legno
all'uscita della scala. Il movimento sulla scala e il passaggio al pianerottolo avvengono fisicamente, senza teletrasporto.
Questa navigazione è disponibile anche ai residenti che seguono un giocatore, come gli aiutanti delle quest.

## Carabinieri più reattivi

I Carabinieri si parlano con fumetti sopra i personaggi. Durante un inseguimento cambiano battuta quando il giocatore corre, sale su un veicolo o si accovaccia. Nelle pattuglie di quartiere un agente porta scudo e manganello. I ruoli della squadra si aggiornano durante l’intervento.

Quando il gioco registra un colpo a un agente, la scena può includere una risposta con effetti sonori e perdita di salute. Gli oggetti speciali degli NPC sono modelli di scena. Un unico evento gestisce il danno dell’intera squadra, con una soglia di tre cuori. La segnalazione di uno sparo senza un agente colpito non attiva questa risposta.

Su strada piana i Carabinieri inseguono il giocatore al suo passo di corsa. Se cambia la velocità di scatto del giocatore, cambia anche quella degli agenti a piedi. Curve, ostacoli e deviazioni possono ancora far variare la distanza. Quando il giocatore si ferma, gli agenti continuano a correre per raggiungerlo.

### Soccorso durante l’arresto

Se hai **tre cuori o meno** durante un inseguimento per un reato da almeno due stelle, i Carabinieri chiamano il 118. Quando ti raggiungono, l’ambulanza ha la precedenza sulla pattuglia. Le infrazioni minori mantengono le normali regole per le multe.

L’autista resta al volante. Un paramedico scende, ti raggiunge e ti presta i primi soccorsi. Ti accompagna al mezzo e sale con te nel vano posteriore. In ospedale proseguite a piedi fino al reparto, dove recuperi la salute. Se l’ospedale è lontano vedi la partenza e l’arrivo: il traffico in mezzo viene saltato. Alla dimissione una pattuglia ti viene a prendere e ti porta a Poggioreale. **La pena parte soltanto in cella.**

Il servizio è gratuito e automatico. Puoi usarlo anche senza telefono. Se un percorso è impraticabile, la centrale manda un mezzo sostitutivo. Se anche il secondo tentativo fallisce, le cure si concludono sul posto e la custodia prosegue.

Terminato un inseguimento, gli agenti riprendono subito a pattugliare dalla posizione raggiunta: la vecchia area di appartenenza non li blocca più lontano dalla caserma. Le pattuglie sono richiamabili anche dal telefono tramite **112**.

I cittadini camminano più velocemente, anche nei salvataggi esistenti. La navigazione conserva i percorsi parziali utili verso destinazioni lontane e prova deviazioni laterali quando il tragitto diretto è bloccato, evitando ricalcoli continui dello stesso cammino.

Le nuove pattuglie lavorano **in coppia** presso piazze, fermate, monumenti e botteghe dei quartieri, oltre alla caserma e al centro. Percorrono punti successivi della propria zona e vi rientrano dopo un inseguimento. Si attivano nelle aree già caricate vicino ai giocatori, fino a **32 agenti aggiuntivi attivi**: il limite è configurabile con `policePatrolLimit` fra 0 e 64 in `config/napulicraft-city.json`. Gli agenti del censimento e le presenze preesistenti rimangono distinti. Le pattuglie temporanee vengono ricreate per posto e numero, senza duplicazioni nei salvataggi e senza caricare quartieri lontani.

La centrale distribuisce gli agenti disponibili fra i ricercati entro **80 blocchi dall'ultima segnalazione**. Una squadra comprende fino a tre agenti per un reato lieve o cinque per i più gravi. Con più sospetti, la distribuzione assegna prima un agente a ciascuno; quelli in eccesso continuano a pattugliare. I rinforzi tengono conto degli agenti già vicini.

Gli avvistamenti entro **64 blocchi** sono condivisi via radio. Il caposquadra si avvicina al sospetto e i colleghi cercano posizioni sui due lati, anticipandone brevemente la corsa quando il terreno è percorribile. Dopo la perdita del contatto visivo raggiungono l'ultima posizione osservata e cercano nelle vicinanze. Il percorso viene rivalutato ogni 6 tick, circa 0,3 secondi, così può cambiare strada se il giocatore si sposta o piazza un ostacolo.
Prima prova un percorso praticabile, usando passaggi, porte e scale. Per arrestare qualcuno deve avvicinarsi,
vederlo e avere libero anche lo spazio fra i due corpi: un muro, anche basso, impedisce la cattura attraverso i blocchi.

Se resta bloccato da una **barricata piazzata da un giocatore**, può estrarre un **piccone di ferro** e aprire un varco:

- Di norma inizia a valutare lo scavo dopo circa un secondo senza avanzare; riconosce anche un'uscita barricata sopra una scala.
- Scava solo ostacoli vicini, entro tre blocchi, necessari per proseguire l'inseguimento.
- Mostra l'animazione del piccone e le crepe sul blocco; la velocità di scavo e i drop corrispondono al piccone di ferro.
- Rimane aggrappato alla scala mentre scava un'uscita bloccata.
- Finito lo scavo, perso il sospetto o terminato l'inseguimento, riprende l'equipaggiamento normale.

Le strutture originali della città non vengono perforate: lo scavo riguarda i nuovi blocchi piazzati dai giocatori,
la cui provenienza viene salvata nel mondo. Il piccone non rimuove contenitori con inventario, scale a pioli,
blocchi indistruttibili o blocchi che richiedono un attrezzo superiore al ferro. Le porte di legno vengono aperte.
Lo scavo rispetta la regola del server che consente o impedisce ai mob di danneggiare i blocchi.

Durante l'apertura di una barricata rimangono valide le regole di fuga: occorrono **20 secondi consecutivi nascosti**, con la visuale interrotta e un riparo fisico vicino oppure un interno. La sola distanza su una strada aperta non fa avanzare il conto alla rovescia. Tornare allo scoperto o essere riavvistati azzera il tempo accumulato. Gli agenti abbandonano uno scavo legato a una segnalazione ormai vecchia e proseguono la ricerca della zona.

## Moto e auto di pattuglia

Per un sospetto distante almeno 24 blocchi, i primi due agenti assegnati possono usare rispettivamente una **moto** e un’**auto** sulle strade adatte. Gli altri colleghi mantengono la copertura a piedi. I conducenti partecipano alla stessa centrale radio, con avvistamenti fino a 96 blocchi; quando perdono la visuale raggiungono soltanto l’ultima posizione comunicata. Non ricevono le nuove coordinate del giocatore nascosto.

Le pattuglie si fermano davanti a persone e ostacoli. Per raggiungere un sospetto in un edificio o oltre un tratto bloccato, gli agenti scendono e proseguono a piedi. In caso di arresto con trasferimento, l’auto più vicina può restare sul posto per il prelievo. Le altre pattuglie tornano in servizio.

Il parametro `policeVehicleLimit` controlla il numero dei mezzi d’inseguimento. Il valore predefinito è 12 e puoi scegliere da 0 a 32. Con 0 gli agenti inseguono i sospetti a piedi. I trasferimenti in carcere usano un servizio dedicato.

La simulazione non carica strade remote per inseguire il giocatore. Le auto e le moto della polizia non entrano nel garage personale né rilasciano ricevute di proprietà.

Anche gli inseguimenti degli NPC restano attivi fra una decisione e l'altra: l'agente privilegia il sospetto visibile più vicino, si avvicina per arrestarlo e riprende la propria attività quando il caso termina. Le pattuglie chiamate con il 112 possono intervenire anche su questi incidenti.

## Vandalismo

Distruggere un blocco originale di una **casa della città**, inclusi arredi, muri e piani interni, è il nuovo
reato di **Vandalismo**. Sono riconosciute anche le case dei quartieri e di Municipio già presenti nei salvataggi.

Il reato usa le stesse regole del furto: intervengono i carabinieri che possono vedere il giocatore entro 32 blocchi;
in assenza di testimoni diretti può arrivare la normale segnalazione dei residenti. Il nome del reato viene mostrato
nell'avviso e al momento della sanzione.

Per una violazione lieve, se hai almeno 42 €, ricevi una multa di **42 €**; altrimenti si applica la detenzione
standard di **90 secondi**. Reati più gravi già commessi continuano a prevalere.

Rimuovere blocchi piazzati dai giocatori non conta come vandalismo degli arredi originali. Il tracciamento dei
posizionamenti parte da questa versione e persiste nei salvataggi. La miniera delle quest resta utilizzabile legalmente.
Come il sistema di polizia esistente, la legge opera nella dimensione di Napoli.

## Percorsi e trasferimenti a Poggioreale

I residenti usano la stessa mappa stradale per raggiungere le mete a piedi e in auto. Le pattuglie seguono l’ultima posizione nota del ricercato. Se un passaggio è ostruito, i conducenti provano ad aggirarlo, cercano un’altra strada agli incroci e riprendono il percorso verso la destinazione.

Quando scatta la custodia, puoi restare dove sei. L’auto disponibile più vicina viene a prenderti. Se le pattuglie della zona sono occupate, la centrale ne invia un’altra. Dove l’auto non può arrivare, l’agente scende e ti accompagna a piedi fino alla portiera. Sali automaticamente come passeggero e il trasferimento è gratuito.

In città trovi l’ingresso del vero carcere di Poggioreale, sulla sua strada. Nei trasferimenti lunghi vedi la partenza e l’arrivo. Quando attraversi la soglia passi nella dimensione `napuli:poggioreale`. Da visitatore puoi entrare in accettazione e tornare in strada ripassando dal portone. In custodia l’agente comunica il numero della cella e ti accompagna a piedi attraverso il doppio cancello. Il reparto A è al piano terra. Due scale a gradini portano al reparto B. Puoi guardarti attorno durante il tragitto. La pena comincia all’arrivo in cella.

Per le pene di almeno un minuto è prevista l’ora d’aria. La scorta ti accompagna nel cortile centrale. Dal campo piccolo puoi raggiungere le due gallerie coperte, l’infermeria e i viali verso i campi sportivi e gli orti. Avvicinati alle porte o usa il tasto destro. Le stanze del personale hanno accesso riservato.

| Zona | Cosa puoi fare |
| --- | --- |
| Ala ovest | Mangiare in refettorio, suonare, visitare l’atelier e svolgere turni di lavoro |
| Ala est | Leggere estratti in biblioteca, allenarti, visitare la sala giochi, l’aula corsi, i colloqui e la cappella |
| Servizi centrali | Chiedere una medicazione o un pasto |
| Personale | Gli agenti si alternano in galleria e passano per alloggi, uffici, mensa e sala di riposo |

I detenuti NPC frequentano i laboratori e le aule, si ritrovano in refettorio per i pasti e di notte rientrano nelle celle assegnate. Gli agenti delle due ali si danno il cambio. Per chiedere indicazioni sul reparto puoi parlare con chi ci lavora.

Dal cortile, procedendo dal centro verso le estremità delle gallerie, trovi questi locali.

| Galleria | Prima coppia | Seconda coppia | Terza coppia | Personale |
| --- | --- | --- | --- | --- |
| Ovest, lato nord | Cucina | Lavanderia | Atelier | Alloggi |
| Ovest, lato sud | Refettorio | Falegnameria | Musica | Mensa agenti |
| Est, lato nord | Sala giochi | Aula corsi | Colloqui | Comando |
| Est, lato sud | Biblioteca | Palestra | Cappella | Sala agenti |

Per lavorare, usa con il tasto destro le tre postazioni nell’ordine indicato. Attendi un secondo e mezzo fra un’operazione e l’altra. Ogni turno completato vale **5 €**, una volta per mestiere durante la stessa pena.

| Turno | Prima operazione | Seconda | Consegna |
| --- | --- | --- | --- |
| Cucina | Calderone | Affumicatore | Barile |
| Lavanderia | Calderone | Telaio | Barile |
| Falegnameria | Barile | Banco da lavoro | Compostiera |

All’appello rientri a piedi in cella. A fine pena l’agente raggiunge la porta, apre e ti accompagna fino all’accettazione. Solo dopo aver attraversato l’uscita torni nella mappa di Napoli e recuperi la modalità di gioco precedente. Il tragitto può proseguire dopo lo zero sul conto alla rovescia.

Restano disponibili il rilascio amministrativo immediato e il recupero in caso di evasione. Sui salvataggi aggiornati la vecchia cella mantiene il suo numero nella nuova struttura. La modalità `preserveExistingMap` conserva la mappa esistente. Se il mondo è privo della dimensione separata resta in uso il carcere locale.

### Entrare da civile e visitare un detenuto

Usa `/napoli prigione` per raggiungere la galleria vetrata sopra il cortile. Puoi camminare lungo entrambe le ali e vedere le stanze dall’alto. Per entrare a piedi da Napoli, attraversa il portone e usa il cartello dei visitatori in accettazione. La galleria e i colloqui sono accessibili senza permessi da amministratore. Devi essere libero, a piedi e senza segnalazioni.

| Comando | Uso |
| --- | --- |
| `/napoli prigione portineria` | Raggiungi l’accettazione |
| `/napoli prigione visite` | Apri il registro dei giocatori disponibili e dei sei detenuti NPC |
| `/napoli prigione visita NomeGiocatore` | Chiedi di incontrare un familiare o un amico online |
| `/napoli prigione accetta` o `rifiuta` | Rispondi alla richiesta ricevuta in cella o durante l’ora d’aria |
| `/napoli prigione visita NPC_Gino` | Incontra Gino anche in partita singola |
| `/napoli prigione fine` | Annulla la richiesta o termina il colloquio |
| `/napoli prigione esci` | Torna davanti al portone in città |

Il giocatore detenuto ha 30 secondi per decidere. Quando accetta, il visitatore raggiunge una delle tre postazioni numerate e l’agente accompagna il detenuto a piedi dall’altro lato del vetro. Avvicinatevi al divisorio per usare la chat di prossimità. Anche chi è ai posti vicini può leggerla. Per parlare solo con l’altra persona usa `/sussurro NomeGiocatore messaggio` entro cinque blocchi. Con un NPC, fai clic destro sul vetro o usa `/napoli prigione parla`.

Il minuto di colloquio decorre dall’arrivo del detenuto. La pena continua a scorrere e ha la precedenza. Negli ultimi 24 secondi non si accettano nuove richieste. Se un partecipante esce o si disconnette, il posto viene liberato.

## Multiplayer e verifica

### Letti privati

Tentare di dormire nel letto di una casa privata senza permesso è **violazione di domicilio**. Il riposo viene impedito e si applicano le normali regole dei testimoni e delle segnalazioni: una violazione lieve può comportare una multa di 15 € o la detenzione se non puoi pagarla. Sono comprese le case originali e quelle dei quartieri. Proprietari, inquilini e ospiti autorizzati all'uso degli arredi possono dormire; il solo permesso di aprire le porte non basta. I letti fuori dalle case private restano utilizzabili, così come l'alloggio dei lavoratori per chi ha un contratto.

Percorsi, scavo, posizionamenti e sanzioni vengono gestiti dal server. Tutti i client vedono gli stessi movimenti,
l'attrezzo impugnato e la distruzione dei blocchi; installa la stessa versione della mod sul server e sui client.

`./gradlew build` controlla percorsi alternativi, porte, salita e discesa delle scale, barricata con drop corretti,
uscite delle scale bloccate, limiti del ferro, regole di scavo e classificazione del vandalismo.
`./gradlew runPoliceaitest` prova dal client vero i posizionamenti e le rotture, il reato, lo scavo, la multa e
l'inseguimento sul tetto. Le immagini vengono salvate in `run-autotest/screenshots`.

`./gradlew runPrisonWalkTest` verifica sul client di gioco il prelievo, il viaggio in pattuglia, i cambi di mappa, il percorso al piano superiore, i collegamenti con le 16 sale, un turno di cucina, l’appello e l’uscita sotto scorta. `./gradlew runPoliceVehicleTest` verifica l’inseguimento con auto e moto.

`./gradlew runPrisonWalkTest -PprisonVisits` prova l’ingresso civile, il colloquio con un NPC e l’incontro tra due giocatori, inclusi rifiuto, accettazione e scarcerazione.

`./gradlew runPrisonWalkTest -PpoliceResponse` simula gli eventi di gioco di un’aggressione e verifica il cambio di ruolo, lo stordimento, il ripristino del movimento, il trasporto e l’arrivo in cella.
