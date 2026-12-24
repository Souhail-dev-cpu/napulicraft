# Mobili e stanze usati dai residenti

Gli appartamenti della mappa 1:1 hanno le stanze sullo stesso piano. I residenti rientrano prima di scegliere un letto, una sedia o il bagno. La scelta tiene conto della distanza, dei mobili effettivamente presenti e degli ostacoli.

### Pianta degli appartamenti

L'ingresso si apre sul soggiorno, collegato alla cucina da un passaggio largo tre blocchi.
Un corridoio centrale largo tre blocchi dà accesso allo studio, al bagno e alle due camere.
Le tre porte interne garantiscono privacy nelle camere e in bagno. La posizione del soggiorno e il verso
dei mobili seguono quello dell'ingresso. Il piano di lavoro, il frigorifero, i forni e il lavello sono
in fila contro la parete. I piatti si lavano in cucina. La lavatrice e l'asciugatrice affiancano il lavabo
del bagno. Le stanze più piccole delle altre ali usano una pianta compatta quando c'è abbastanza spazio.

**Salvataggi esistenti** — La nuova pianta viene costruita alla generazione. I quartieri già esplorati
mantengono i blocchi e gli arredi salvati, che possono avere postazioni in posizioni diverse.
Per vedere tutti gli appartamenti aggiornati usa un nuovo mondo.

### Uso delle stanze

- **Bagno:** un residente alla volta, con attesa nel soggiorno. La prenotazione inizia quando il residente è vicino al bagno sul piano corretto. Chi ha bisogno del WC si siede, poi raggiunge il lavabo per lavarsi le mani; la doccia soddisfa l'igiene, senza sostituire l'uso del WC. Il recupero richiede tempo presso il mobile. Le porte esistenti del bagno vengono chiuse durante l'uso.
- **Camere** — I nuovi appartamenti hanno due letti nella camera degli adulti e tre nella camera dei figli. Ciascuno cerca prima un posto nella propria stanza e scarta i letti occupati o incompleti. Le case già generate conservano i loro mobili.
- **Studio** — Il residente usa una scrivania libera, si siede quando trova una sedia, tiene un libro e scrive.
- **Soggiorno:** chi trova il divano occupato può usare un'altra poltrona o seduta effettiva della casa. Le prenotazioni contano anche prima che l'animazione del passeggero raggiunga la sedia. TV e riposo richiedono una seduta, invece di recuperare i bisogni mentre si è ancora in cammino.
- **Spostamenti** — Per andare dalla strada all’appartamento i residenti seguono il percorso del palazzo fino al pianerottolo.

Le sessioni e le prenotazioni sono temporanee: un cambio di attività, un mobile rimosso, l'uscita dalla simulazione fisica o la scadenza della prenotazione libera le risorse. La simulazione dei cittadini lontani continua senza caricare quartieri aggiuntivi.

## Verifiche ripetibili

`gradlew build` controlla le postazioni domestiche, i letti e gli ingressi. `gradlew runFirstLogin` verifica la presenza dei genitori, gli accessi alle stanze dell’appartamento iniziale e la riconnessione al server.

## Verifiche storiche sulla mappa precedente

Verifica del 27 novembre 2026: **234 GameTest server superati**, build senza daemon riuscita, prova `runHomeFurnitureTest` completata con gli NPC fisici e prova `runLivingCityTest` completata. La prova domestica osserva realmente salita, discesa, uso del bagno, studio seduto e due sedute occupate separatamente; sposta soltanto la telecamera del giocatore. Le brevi pause degli attori servono a fotografare le azioni già verificate.

Log locali: `verifica-routine-sedute.log` per build e routine fisiche; `verifica-routine-finale.log` per le interazioni esistenti. Le **57 texture dei telefoni** sono state confrontate con SHA-256 nei sorgenti e nel JAR: tutte identiche.

## Errore della build di release sugli ingressi

Il log della beta 44.1 mostrava tre test con aspettative precedenti alla rifinitura dei palazzi. I nuovi basamenti e portali possono avere materiali diversi. Le prove ora verificano la chiusura fisica del telaio; la fixture del vecchio ingresso ricrea esplicitamente la muratura originale. La riparazione riconosce anche il portale con zoccolo in andesite e telaio in ardesia, conservando le personalizzazioni registrate e lo stato della porta. La riparazione delle facciate ripristina il materiale del portale anziché copiare quello del basamento adiacente.
