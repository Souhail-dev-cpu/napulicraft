# Popolazione e prestazioni su Minecraft 26.4

## Nuovo preset

| Impostazione | Prima | Adesso |
| --- | ---: | ---: |
| Identità di riserva generate su richiesta | 5.000.000 | 250.000 |
| Residenti iniziali nel nucleo | 120 | 120 |
| Residenti iniziali nei quartieri | 456 | 570 |
| Residenti iniziali nel censimento familiare | 576 | 690 |
| Residenti iniziali nelle coorti virtuali | 0 | 49.310 |
| Popolazione iniziale simulata | 576 | 50.000 |
| Tetto del censimento | 1.024 | 1.280 |
| Passanti virtuali contemporanei | 72 | 96 |
| Passanti virtuali per chunk | 6 | 8 |
| Limite di arrivo fisico vicino a un giocatore | 96 | 112 |
| Limite di arrivo fisico complessivo | 256 | 288 |

La riserva virtuale comprende le coorti residenti e le altre identità generate su richiesta. Il censimento familiare conserva identità, casa e routine dettagliate. Le coorti seguono gli orari dei quartieri e calcolano i saldi a partire dal calendario, senza caricare chunk. I limiti di arrivo governano quanti NPC possono entrare nelle aree caricate. I quartieri possono accogliere 114 residenti in più nel censimento familiare, uno per famiglia, quando la casa ha un posto libero e i due genitori vivono ancora lì.

Le nuove installazioni ricevono il preset al primo avvio. Per usarlo su un server esistente, applica i campi della tabella al tuo `config/napulicraft-city.json` usando i nomi del file di esempio. UUID, indirizzi, dati delle famiglie e formato dei salvataggi restano compatibili. [Configurazione di esempio](napulicraft-city.example.json)

## Caricamento e simulazione

- La scelta dei lotti valuta la griglia una volta sola e conserva soltanto le posizioni migliori per ogni destinazione, mantenendo l'ordine dei lotti esistenti a parità di distanza.
- Le quote del terreno usano una cache limitata per thread. Coordinate, ingombri delle strade e quote della costa vengono riutilizzati nei calcoli della mappa. Il generatore evita chiamate di scrittura quando il blocco ha già lo stato richiesto.
- Il server raggruppa i salvataggi di bisogni e tragitti per le nuove famiglie. Durante la simulazione copia le mappe dei bisogni e il censimento soltanto quando ci sono aggiornamenti da applicare.
- Gli indici delle abitazioni e delle costruzioni dei giocatori vengono aggiornati quando cambiano i rispettivi dati. Prima di generare un passante il server verifica i limiti e la piazzola, così prepara il profilo completo solo per un possibile arrivo.

## Arrivi, case e cambio di giornata

Il limite locale conta gli abitanti e i passanti entro 96 blocchi da ciascun giocatore vivo che non sia spettatore. Se due giocatori si avvicinano, un nuovo arrivo deve rispettare entrambi i limiti. Lo stesso controllo vale per gli NPC che tornano visibili a bordo di un mezzo. Quando un giocatore si sposta verso una folla già esistente, il server sospende i nuovi arrivi nella zona e lascia al loro posto gli abitanti presenti.

Per verificare la capienza di una casa, il server consulta i residenti caricati e i giocatori del livello. Controlla la posizione corrente anche subito dopo un teletrasporto. Un ospite autorizzato mantiene il suo posto extra e un familiare presente fisicamente conta una sola volta.

Al cambio di giornata, il server raggruppa i cittadini per abitazione e lavoro. Due persone che vivono e lavorano insieme aggiornano il proprio rapporto una sola volta al giorno. Durante un salto di calendario, ogni giornata vede subito le variazioni di salute, scorte e relazioni di quella precedente. Il server salva la nuova mappa dei profili al termine del gruppo di giornate.

Il GameTest `dailyContactsMatchHouseholdsAndJobsAcrossTheWholeCensus` confronta il risultato di due giornate con un controllo esaustivo su 690 profili sintetici. Per quella distribuzione di case e professioni, il ciclo sulle relazioni esamina **8.230 candidati al giorno** contro i **476.100** del confronto fra tutte le coppie. Il conteggio comprende i candidati scartati ed è specifico del test. I tempi per tick dipendono anche da navigazione, generazione dei quartieri e giocatori connessi.

## Client

- Il renderer dei residenti riusa gli identificatori di skin per ruolo e variante. Le tabelle di ruoli, professioni, attività e gesti evitano copie degli enum durante rendering e simulazione.
- I pannelli opachi del menu raggruppano le righe adiacenti con la stessa larghezza e riducono le primitive grafiche sovrapposte. Le trasparenze conservano la composizione precedente.

## Misure del preset precedente alle coorti virtuali

| Prova locale su una città nuova | Prima | Adesso |
| --- | ---: | ---: |
| Avvio del server dedicato fino a `Done` | 98,4 s | 39,9 s |
| Costruzione della città nel profilo integrato client | circa 41 s | circa 35 s |
| Chiamate di piazzamento durante la costruzione | 8.627.520 | 8.603.002 |
| Mediana dei tempi per tick al campione 600 | 4,00 ms | 3,01 ms |
| 95° percentile dei tempi per tick al campione 600 | 27,17 ms | 20,30 ms |
| 99° percentile dei tempi per tick al campione 600 | 63,72 ms | 58,29 ms |
| Passanti virtuali attivi al campione 600 | 15 | 27 |
| Rettangoli inviati per un pannello opaco con bordo | 22 | 12 |

Il primo accesso è stato provato su Java 26 con server dedicato, seed 62026, distanza visiva 6 e distanza di simulazione 4. La prova integrata ha usato Minecraft 26.4 su Vulkan, con Iris, Bloop 1.7.0, Sodium, Sodium Extra e Lithium. La costruzione integrata è misurata dal primo messaggio di costruzione della mappa. Il tempo del server dedicato è quello riportato da Minecraft alla fine dell'avvio.

I tempi dei tick provengono dal server integrato con un solo giocatore, 576 residenti prima e 690 dopo. Sono misure di singole esecuzioni locali. Il 99° percentile rimane sopra il budget di 50 ms a tick in questo scenario. Le letture FPS del client risentono del limite del profilo e della riduzione per inattività.

## Verifiche delle misure

Sono passati tutti i 384 GameTest, il primo accesso con riconnessione su server dedicato e lo scenario grafico `runQolTest`. I test della riserva usano il limite configurato. La prova della prigione isola il combattimento dell'End durante la verifica dei portoni e degli accompagnamenti.
