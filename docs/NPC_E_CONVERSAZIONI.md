# Residenti e conversazioni

La popolazione predefinita comprende fino a 690 cittadini, con 120 nel nucleo e 570 nei 19 quartieri aggiuntivi. Ogni quartiere ha sei famiglie di cinque persone, con abitazioni registrate e legami familiari. Le famiglie esistenti conservano indirizzo e identità.

Il vecchio preset completo `120 / 76 / 384` viene aggiornato una sola volta. Le configurazioni personalizzate restano valide. La crescita del censimento non azzera saldi, separazioni, indirizzi modificati o decessi. Le case già assegnate a un altro proprietario e le costruzioni registrate dei giocatori vengono rispettate. I nuovi alloggi possono essere arredati anche nei chunk visitati in precedenza, senza rifare l'arredamento delle vecchie abitazioni.

La simulazione distingue il censimento dagli NPC fisicamente presenti. Il server ammette fino a otto arrivi dal censimento al secondo, con un tetto predefinito di 112 NPC vicini a un giocatore e 288 complessivi, passanti inclusi. I cittadini lontani continuano i propri viaggi virtuali. Le code di arrivo e gli osservatori ruotano. Gli indici delle famiglie e degli indirizzi vengono rinnovati quando cambia il censimento.

## Le voci del quartiere

Per strada incontri bambini e bambine, adolescenti, adulti e anziani con nomi, stature, carnagioni e acconciature diverse. Le nuove famiglie del nucleo cittadino includono figli di età differenti. I passanti in età scolastica hanno una routine da studenti e non vengono assegnati ai turni di lavoro.

Avvicinati a un gruppo e guarda le **nuvolette sopra chi parla**. Puoi seguire lo scambio senza aprire menu. Un passante può raggiungere il gruppo a piedi e intervenire nella discussione. Se la strada è bloccata, la coppia continua da sola.

Le 55 conversazioni cambiano in base all’età, all’ora e alla pioggia. Si parla di compiti, pallone, ricette di famiglia, musica e foto scattate sul lungomare. Quando due amiche confrontano i loro iPhone, potresti sentire anche un parere di passaggio.

Gli incontri rispettano scuola, lavoro, riposo e bisogni urgenti. Le chiacchierate completate migliorano socialità e divertimento dei residenti. Se ti rivolgi a un interlocutore, la conversazione di gruppo gli lascia la parola.

## Conoscere un vicino

Per presentarti a un passante, accovacciati e fai clic destro. Se c’è un alloggio libero e il censimento ha spazio, il passante diventa un residente. Conserva nome, età e risparmi. Puoi chiedergli come sta per sentirgli raccontare del trasloco.

Ogni giorno il centro e ciascun quartiere possono organizzare un incontro tra due amici o familiari. Chiedi «Che programmi hai?» per sapere chi stanno andando a trovare. Se entrambi raggiungono il punto di ritrovo in tempo, il ricordo compare nelle risposte a «Come stai?». Una visita medica o un bisogno urgente possono cambiare il programma.

Nei giorni di scuola un adulto può accompagnare un bambino dai 3 agli 11 anni e riprendere la giornata all’arrivo. Chi ha bisogno di cure va in ambulatorio. Le lezioni richiedono un docente presente e le visite consumano una medicina. Il server verifica le presenze anche quando nessun giocatore vede la scena.

## Parlare con un residente

Il clic destro apre un dialogo con campo di testo e argomenti suggeriti. Le domande vengono interpretate localmente in italiano, con risposte basate sulla simulazione: salute, programmi, lavoro, famiglia, preferenze, aiuto, quartiere e indicazioni. «Perché?» e «Raccontami di più» mantengono l'argomento precedente. La memoria persistente è distinta per cittadino e giocatore. I mestieri conservano la traduzione del client nelle nuvolette e nel dialogo.

Le risposte dirette sostituiscono immediatamente le vecchie nuvolette dello stesso interlocutore. Le battute ambientali continuano a scorrere in ordine; una risposta richiesta dal giocatore non deve attendere che finiscano quelle precedenti.

Esempi: `/parla`, `/parla "Nome Cognome" Come stai?`, oppure scrivere «Hai visto Ciro Romano?» nel dialogo. Gli avvistamenti sono personali, datati e limitati: il cittadino non conosce la posizione attuale di chi non ha incontrato. **Servizi e favori** riapre negozi e incarichi. Le conversazioni richiedono sei blocchi di distanza, visibilità e un interlocutore vivo; chi dorme rimanda al mattino.

## Verifiche

`gradlew build` esegue le regressioni server, incluse migrazione dei vecchi mondi, famiglie distinte, memoria privata, argomenti italiani, serializzazione del campo di testo e rotazione degli osservatori.

`gradlew runNpcLifeTest` crea un mondo temporaneo, controlla il censimento ampliato, prepara una strada con 24 residenti entro un limite di 24, osserva movimenti autonomi dopo le chiacchiere iniziali e invia una domanda premendo il pulsante del dialogo nativo. Verifica anche la continuazione dell'argomento e il rifiuto di comandi a distanza. Immagini e log si trovano in `.gradle/npc-life-client`.

Le texture dei telefoni non sono coinvolte in queste modifiche.

Verifica del 27 novembre 2026: **245 GameTest server superati**, `build runNpcLifeTest` completato con successo. La prova grafica ha verificato anche che la risposta più recente sostituisca immediatamente le vecchie nuvolette. Le **57 texture dei telefoni** sono identiche agli originali sia nei sorgenti sia nel JAR, confrontate con SHA-256. Log completo: `verifica-npc-priorita.log`.
