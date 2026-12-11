# Napulicraft 1.2.0

## Case e generazione di Napoli

- I palazzi dell’Atlante hanno corridoi e porte interne, bagno raggiungibile, zona giorno con divano orientato verso la TV e postazioni per studiare ai piani superiori. Il piano terra delle case compatte usa gli arredi funzionali per cucina, bagno e lavanderia.
- I residenti scelgono un altro lato quando un mobile ha l’accesso occupato. Possono raggiungere il bagno, lavarsi, usare un letto completo, sedersi alla scrivania e scegliere due sedute distinte in salotto. Sostituire il mobile su cui è seduto qualcuno libera la seduta.
- Nove materiali originali aggiornano i modelli di arredi ed elettrodomestici. Sono inclusi noce, rovere, lino, tessuto petrolio, acciaio, ceramica, vetro fumé, travertino e smalto. La rotazione del mobile orienta sia il modello sia la collisione. [Atlante e procedura di importazione](../tools/furniture-art.md)
- Le ristrutturazioni dei salvataggi esistenti avanzano per chunk. I controlli preservano i blocchi dei giocatori e i contenuti dei frigoriferi. Il registro del presepe resta nella sezione dei blocchi, mentre la costruzione della Certosa sta nella sezione del mondo.
- Le coperture sopra le porte dei palazzi lasciano spazio per scendere dalle rampe. La cornice decorativa rispetta questo spazio anche a Nisida. I salvataggi esistenti ricevono la correzione al caricamento del chunk. Il punto d’arrivo di Marechiaro è sulla passeggiata e la verifica dei percorsi costieri usa le quote delle scale e dei passaggi rialzati di Bagnoli.
- Gli indici spaziali conservano le distanze e le precedenze della mappa. La generazione scrive direttamente pareti, solai e coperture e dà priorità ai chunk caricati vicini al giocatore.

## Trasporti, servizi e IA

- I bus che viaggiano in senso opposto hanno spazio per incrociarsi. I mezzi di linea rimasti vuoti e bloccati per diversi secondi possono riprendere la corsa quando trovano spazio, così il traffico dietro può ripartire.
- I veicoli considerano lo spazio spazzato durante una curva e chiedono ai pedoni davanti agli angoli di spostarsi verso un’area raggiungibile. Le stime della linea Partenope usano la velocità effettiva del bus e i mezzi di quella linea.
- I residenti della M6 scendono alla fermata prevista, raggiungono la scala dal fondo della stazione e la percorrono fino alla strada.
- Per il taxi il punto d’incontro segue gli spostamenti della prenotazione. Se scendi dopo il pagamento, il mezzo aspetta fino a 90 secondi a 20 TPS e puoi risalire con la stessa tariffa già saldata.
- Il 112 cerca un punto di arrivo raggiungibile con una singola ricerca limitata. Le pattuglie tengono conto della visibilità dei sospetti e scelgono un lato libero per scendere anche su una strada in pendenza.
- I residenti riusano un percorso pedonale finché progrediscono. Le botteghe riusano gli indici di merci, personale e quartieri. Il profilo di arrivo dei passanti viene mantenuto in memoria per la durata della loro presenza fisica.

## Telefono e client

- La Home ha un accesso diretto a **Servizi**. **In corso** mostra le richieste, l’eventuale tariffa e il punto di incontro. Il GPS si aggiorna se cambia il luogo di ritrovo. Ogni richiesta espone le azioni disponibili. [Guida del telefono](TELEFONI.md)
- Cambiare app conserva le bozze. Le conferme del server svuotano la bozza inviata, anche se nel frattempo è stata aperta un’altra conversazione. Le ricevute di lettura ripetute e gli aggiornamenti identici evitano scritture e invii ridondanti.
- Il menu della pizza mostra la tariffa effettiva. I messaggi di stato lunghi hanno più righe e il client limita l’audio del microfono in coda se il ciclo di rendering rallenta.
- Mappa del telefono, radar e cronologia dei messaggi riusano i dati e i layout già calcolati. Nel renderer dei veicoli si riusano riferimenti alle texture e parti animate già risolte. Ogni modello aggiorna soltanto le parti mobili della variante visualizzata.
- La libreria musicale indicizza i file locali, chiude i flussi in caso di errore e salva la configurazione in modo atomico. Il calcio invia gli aggiornamenti della partita quando cambia lo stato, con un sincronismo periodico.

## Prestazioni e compatibilità

- Il server usa indici delle entità caricate per le operazioni su residenti, pattuglie, fari e veicoli. La simulazione mantiene l’obiettivo iniziale di **50.000 residenti** con limiti distinti per gli NPC presenti fisicamente. [Configurazione di esempio](napulicraft-city.example.json)
- Nel collaudo di prima generazione, il contatore di scritture della città passa da **8.401.579** a **7.036.204**, circa **16,3% in meno**. Il dato misura le scritture conteggiate dalla mod durante la generazione.
- Compatibilità verificata con Minecraft **26.4**, Fabric Loader **0.20.1**, Iris **1.12.3**, Sodium **0.9.4**, Sodium Extra **0.9.9** e Lithium **0.27.0**. Il profilo Vulkan usa Bloop **1.7.0** con `CLOUD_QUALITY=3`. [Opzioni di Bloop](../tools/shaders/Bloop-1.7.0.zip.txt)

## Verifiche

- Passati **400 GameTest** su Minecraft 26.4, inclusi la migrazione degli ingressi, l’uso degli arredi, l’interazione con i servizi e il passaggio dei pedoni fuori dallo spazio della curva del tram.
- I test server del carroattrezzi verificano il trasporto in officina di automobile e motorino, la riparazione sul posto quando la rampa non può raggiungere il veicolo e un solo addebito a lavoro finito.
- A Municipio la prima prova grafica si è conclusa con la riparazione sul posto. Alla seconda, con Bloop su Vulkan, sono passati il caricamento sulla rampa, il trasporto e lo scarico dell’auto originale in officina, con un solo addebito.
- Sullo stesso mondo di prova, l’audit ha ripetuto i **4.401 controlli** e ha trovato **0 accessi bloccati**, partendo da 24. Gli indirizzi di case e botteghe restano gli stessi. I quattro controlli costieri usano la passeggiata di Marechiaro, la Calata e i passaggi del complesso di Bagnoli.
- In gioco con Bloop su Vulkan, i residenti hanno completato i tragitti in auto, in motorino e sulle linee B5, T1 e M6. Sono stati verificati il parcheggio, lo sbarco e la risalita in strada dalla M6. Il taxi ha permesso di scendere e risalire con un solo addebito.
- Il collaudo grafico degli interni ha verificato il sonno al piano superiore, la sequenza di uso del bagno, l’accesso alla sedia della scrivania e l’uso di due sedute distinte in salotto.
- Il collaudo grafico del telefono ha verificato cinque modelli, messaggi, chiamate, fotocamera e GPS. Nei servizi ha verificato il riquadro **In corso**, la consegna e il pagamento della pizza dal fattorino in motorino, la richiesta al 112 e la prenotazione del taxi con navigazione al punto d’incontro.
- Il primo accesso su server dedicato assegna una casa e colloca il giocatore all’indirizzo previsto. La riconnessione ripristina la posizione precedentemente salvata.
- Il controllo automatico ha analizzato tutti i **461 sorgenti Java**. La revisione manuale ha approfondito i percorsi modificati e i problemi riprodotti. Verificati 979 JSON, quattro file di metadati, 3.705 PNG e 1.063 riferimenti locali delle risorse. L’importatore riproduce byte per byte i nove materiali inclusi nel JAR.
