# Napoli in scala reale (1:1)

`/napoli reale` porta a Piazza del Plebiscito nella stessa città dell’atlante. **Un blocco è un metro**.
Strade, piazze, costa e piante degli edifici vengono da OpenStreetMap, le altezze da un rilievo laser (LiDAR), i colori delle facciate da fotografie.
Le [famiglie](NAPOLI_VIVA.md) abitano negli appartamenti della mappa e usano le strade e i mezzi della città per andare al lavoro.

I comandi `/napoli esci` e `/napoli reale esci` condividono il punto di ritorno quando Napoli è una dimensione visitabile. Se Napoli è il mondo principale, non è prevista un’uscita.

## Napoli a blocchi

La città usa di default i cubi e le lastre di Minecraft. Le finestre sono blocchi di vetro e i varchi dei portoni restano percorribili. Sulle salite le lastre conservano il materiale della pavimentazione, comprese le strisce bianche. Dove il rilievo creava salti sulla carreggiata, il generatore raccorda le quote di strade e marciapiedi lasciando fermi gli accessi segnati sulla mappa.

Le correzioni a terreno, vetrine e vegetazione si vedono nei **chunk nuovi**. Aprire un salvataggio esistente conserva i blocchi già generati. Per verificare tutta la città aggiornata, crea un mondo di prova.

In modalità Creativa, apri l’inventario e cerca la scheda **Napulicraft · Blocchi** con l’icona della maiolica napoletana. Se necessario, cambia pagina con le frecce. Trovi solo blocchi della mod, dai materiali edili alle insegne e agli arredi. **Facciata** e **Finestra della facciata** si possono prendere separatamente. Per montare una doccia, posa la colonna sopra il piatto doccia.

Per tornare alle facciate oblique e alle strade lisce, aggiungi `-Dnapuli.smoothCity=true` agli argomenti JVM prima di avviare il gioco. In multiplayer usa la stessa impostazione sul server e su tutti i client per far coincidere le superfici visibili e le collisioni. Rimuovi l’argomento e riavvia per tornare ai blocchi.

## Passaggio da un vecchio mondo

Fai una copia del salvataggio prima di aprirlo. Il server importa l’anagrafe da `napuli:napoli` a `napuli:napoli_reale` una sola volta, anche se hai già visitato la mappa in anteprima. Se la nuova città ha già un’anagrafe o proprietà assegnate, il server le conserva e salta l’importazione.

I cittadini trasferiti mantengono identità, età, relazioni, proprietà e denaro. Anche chi era visibile al momento del salvataggio può ricomparire nel nuovo quartiere. Le posizioni degli edifici e i tragitti cambiano, quindi i viaggi in corso devono ripartire. Le stanze già generate mantengono i mobili che avevano.

## Cosa c'è

- **15,4 × 13,3 chilometri**: da Nisida a Pietrarsa e da Scampia a Posillipo, con porto, Vomero, Camaldoli (457 m), Capodichino, Fuorigrotta e Ponticelli.
- **67.358 edifici** sulla loro pianta reale. L'altezza viene dal laser dove il rilievo copre, altrimenti da OpenStreetMap o da una stima. Chiese, forti e grandi complessi seguono il tetto misurato metro per metro.
- **5.196 negozi veri** con il loro nome sull'insegna, nel punto della facciata più vicino a quello segnato in OpenStreetMap: vetrina, porta, bancone e merce cambiano secondo il mestiere (pizzeria, bar, farmacia, alimentari, barbiere, officina e altri). Circa 300 non trovano posto su una facciata e mancano. Le altre botteghe hanno la serranda abbassata.
- **Interni**: ogni palazzo ha portone, androne, scala e stanze arredate secondo l'uso: case, uffici, aule, corsie, camere d'albergo, depositi, musei. Le chiese hanno banchi e altare.
- **Monumenti costruiti a mano**: San Francesco di Paola con il colonnato, Palazzo Reale, San Carlo, Galleria Umberto I, Maschio Angioino, Castel dell'Ovo, Castel Sant'Elmo, Stadio Maradona.
- **Verde**: circa 300.000 alberi, dove il laser ha visto una chioma e con la sua altezza. La specie è scelta dal gioco.
- **Salite e discese**. Lungo le strade in salita puoi camminare sulle lastre alte mezzo blocco. Sui prati i dislivelli seguono i blocchi interi.
- **In auto**. Puoi posare l’auto anche su una strada inclinata se c’è spazio sopra le quattro ruote. L’auto segue le lastre sulle rampe e nei tornanti. Il navigatore tiene conto delle strade di servizio aperte al traffico, degli svincoli e della quota dei passaggi sopraelevati o in galleria. Sulle Rampe di Sant’Antonio a Posillipo, segui la curva fino in fondo per passare dal basolato all’asfalto.
- **Ponti, viadotti e gallerie**. Il Ponte Maddalena Cerasuolo alla Sanità ha carreggiata e marciapiedi sopra il quartiere. Sulla Tangenziale ci sono viadotti su piloni e tratti in galleria. Sono percorribili anche le canne della Vittoria, la Laziale e la Quattro Giornate. I tracciati vengono da OpenStreetMap. Le quote degli impalcati e dei tunnel sono stimate a partire dal terreno agli imbocchi.
- **Vita**: abitanti, case, lavori, negozi che vendono, trasporti, carcere, ospedale e calcio della vecchia mappa stanno ora qui. Aprendo un vecchio salvataggio si spostano persone, case assegnate, soldi e carriera; i blocchi e le casse messi sulla vecchia mappa no.
- **Arredo urbano**: segnali, semafori, fermate con il loro nome, insegne della metro, lampioni, panchine, cassonetti, cabine, fontanelle e targhe con i nomi veri delle vie.

| Monumento | Misura usata |
| --- | --- |
| San Francesco di Paola | cupola alta 53 m, diametro 34 m |
| Galleria Umberto I | cupola alta circa 57 m |
| Maschio Angioino e Castel dell’Ovo | tetti, cortile e torri dal laser, un punto per metro |
| Emiciclo del Plebiscito | raggio 66,9 m, ricavato dalla pianta (scarto massimo 1,6 m) |

## Comandi

`/napoli reale` arriva al Plebiscito, `/napoli reale esci` riporta al punto di partenza. Le tappe sono 43, per esempio `toledo`, `duomo`, `garibaldi`,
`centro_direzionale`, `vomero`, `sant_elmo`, `maradona`, `posillipo`, `nisida`, `camaldoli`, `scampia`, `ponticelli`: il gioco le suggerisce mentre scrivi.

## Botteghe e serrande

Nei negozi bassi bastano due blocchi liberi fra pavimento e soffitto. Nei locali in salita la soglia e la serranda possono trovarsi un blocco più in basso del marciapiede.

Quando il negozio apre, fai clic destro sull'insegna oppure sul cassonetto della serranda per entrare nella sala da 13 per 13 blocchi. La sala viene costruita alla prima visita nella dimensione condivisa `napuli:negozi`. Il banco riporta alla bottega, la porta illuminata riporta in strada anche a locale chiuso. I servizi commerciali restano quelli del negozio in città.

Gli orari seguono l'orologio della partita. I bar aprono dalle 7 alle 23, ristoranti, friggitorie e pizzerie dalle 11 a mezzanotte, gli uffici dalle 8 alle 18 e i restanti negozi dalle 8 alle 20. La disponibilità dei singoli addetti dipende anche dai loro turni. Le botteghe di quartiere con un venditore notturno in servizio restano aperte anche oltre questi orari.

Le serrande si aggiornano vicino ai giocatori. Gli addetti delle vetrine secondarie vengono simulati nei dintorni e mantengono lo stesso indirizzo fra le visite. Per la prova serale al Bar Seccia usare `gradlew runRealNaplesTest -Pview=serrande`.

## Controllare la mappa

Esegui `node tools/real-map/audit.mjs` dalla radice del progetto. Legge tutti i 162 tasselli, controlla edifici, vetrine, arredi, chiome e facciate, poi verifica che `pendenze.gz`, `corsie.gz` e `accessi.json` siano aggiornati. Con `--details` elenca anche le scale servite dai nuovi passaggi e i punti di contenimento ai bordi delle strade.

Nei dati di partenza 188 edifici con scala sono privi di portone. Escludendo le scale fuori mappa e i palazzi con androni, botteghe o ingressi aggiunti dal generatore, restavano 118 casi. Ora **118 passaggi** collegano l'esterno alla base della scala interna o a pioli. Per ripetere la prova sui blocchi generati usa `gradlew runRealNaplesTest -Pview=accessi`. Il controllo verifica la raggiungibilità della scala dal lato esterno in un mondo nuovo.

Il controllo comprende asfalto, segnaletica, corsie in basolato e tratti condivisi con il tram. Le coppie di celle adiacenti con più di un blocco di dislivello passano da 11.022 a **zero**, inclusi i 24 salti fra tasselli. Il massimo scende da 8 a 1 blocco. Il conteggio misura la quota del fondo stradale prima di lastre, arredi e opere a più livelli.

Il controllo geometrico fa scorrere una sagoma larga 2,15 blocchi lungo ogni segmento di superficie. Correggendo le traiettorie, i segmenti che intersecano un ostacolo scendono da 4.970 a 917. Il generatore completa 19.163 celle di carreggiata, sposta 1.175 arredi e alberi e omette 111 lampioni e due chiome senza spazio ai lati. Per vedere l’auto nella curva di Chiaia esegui `gradlew runRealNaplesTest "-Pview=rampe_chiaia,salita_basoli"`.

Sui pendii il generatore distribuisce i dislivelli fra le celle di terreno modificabili. Dove la distanza fra due quote fisse è insufficiente per una salita regolare, il versante conserva terrazzamenti e muri di contenimento. Rocce, costa, edifici e punti di arrivo hanno vincoli separati. Alle porte X 365, Z −2854 e X 362, Z −2863 due scale interne di cinque gradini raccordano il marciapiede al pavimento.

Per vedere le opere usa `gradlew runRealNaplesTest "-Pview=ponte_sanita,sopra_sanita,viadotto,vittoria,imbocco_est,curva_collina"`. Il generatore dei dati campiona il tracciato ogni mezzo metro su sei tratti di riferimento. Le prove `RealSlopeGameTest` verificano anche le quote, lo spazio libero e la copertura su cinque sezioni costruite nel gioco.

Il generatore ha elaborato 450 tratti di ponte o passerella, 212 tratti di viadotto e 251 tratti di galleria stradale. I conteggi seguono le linee di OpenStreetMap. Un'opera può avere più linee per le diverse carreggiate, i marciapiedi o gli svincoli. Nei conteggi dei viadotti rientrano anche i ponti autostradali e delle grandi arterie oltre 80 m. Per mantenere accessibile l'ascensore di Colli Aminei è stata esclusa una galleria di servizio che intersecava la stazione.

Per verificare le destinazioni in gioco, fotografare le salite e ripetere la camminata da via Toledo, esegui `gradlew runRealNaplesTest "-Pview=controllo,curva_collina,strisce_salita,salita_centro,toledo"`. Per vedere i negozi bassi e controllare i cinque gradini fra il sagrato e la navata del Duomo, usa `gradlew runRealNaplesTest "-Pview=n_flor,n_mattozzi,duomo,duomo_portale,duomo_scala"`.

## Limiti attuali

- Nei quartieri generati con versioni precedenti qualche portone può rimanere murato. Cambiare lo stile della città conserva i blocchi già presenti.
- Le prove grafiche facoltative `CityTest`, `LivingCityTest`, `PoliceAITest`, `PoliceTest`, `MobilityClientTest`, `MotionPreview` e `PhoneClientFixture` usano ancora le coordinate della vecchia mappa e non sono state adattate.
- Nei Quartieri Spagnoli la prova di camminata da via Toledo raggiunge 44 negozi su 44, entra in 207 palazzi su 207 e arriva all'ultimo piano in tutti e 207. Il test esplora anche le deviazioni fino a 60 blocchi fuori dal rettangolo di rilevamento.
- Per ripetere la verifica su una mappa nuova usare `gradlew runRealNaplesTest -Pview=toledo` e cercare `[REALTEST] WALK` nel log. Con `-Pview=controllo` si verificano separatamente i luoghi registrati, gli arredi, le fermate e le destinazioni di viaggio. I cambiamenti ai blocchi del generatore richiedono chunk nuovi.
- Il navigatore esclude 917 segmenti dove il controllo geometrico non ha trovato un passaggio per l’auto entro cinque metri dal tracciato. Il conteggio riguarda segmenti, anche di pochi metri. Le strade senza collegamento alla rete principale restano fuori dai percorsi automatici. La verifica geometrica precede gli arredi, le opere e le modifiche apportate nel mondo.
- Le opere coprono strade e passerelle. Ferrovie, metropolitana, passaggi negli edifici e cunicoli pedonali sotterranei restano separati. Pile, archi, luci e imbocchi sono ricostruzioni a blocchi. In corrispondenza di edifici o accessi protetti il generatore può interrompere un tratto secondario.
- Un blocco è un metro: cornici, statue e decori più piccoli sono semplificati. Le facciate dei palazzi comuni e tutti gli interni sono verosimili, non copiati dal vero.
- Il rilievo laser è del 2009–2012: ciò che è cambiato dopo non si vede.
- Il colore di un palazzo senza foto propria è quello tipico della sua zona. Fuori dal centro è un misto, non una misura.
- La mappa usa un tipo di dimensione più alto del normale (640 blocchi). Un mondo che ha già visitato la versione piccola va aperto in copia: i pezzi già generati restano come prima.

## Rigenerare i dati

Serve l'estratto della Campania in formato PBF, per esempio da [download.openstreetmap.fr](https://download.openstreetmap.fr/extracts/europe/italy/).

```text
node --max-old-space-size=6000 tools/real-map/fetch_osm.mjs campania.osm.pbf lavoro/osm
node tools/real-map/fetch_lidar.mjs lavoro/lidar
node --max-old-space-size=4000 tools/real-map/build_city.mjs lavoro lavoro/out
```

Poi copia `lavoro/out/*.gz` in `src/features/world/main/resources/data/napuli/real_map`. Un solo tassello di 1.024 m, con anteprima:
`node tools/real-map/build_tile.mjs lavoro 0 -1 anteprima.png`. L'area si cambia in `area.mjs`, usi e categorie dei negozi in `uses.mjs`.
`city.gz` contiene la tabella degli edifici, `t_<x>_<z>.gz` terreno, piante, negozi, arredo e alberi; il gioco carica solo i tasselli vicini.

Dopo aver aggiornato tasselli, fermate e altezze note, esegui nell'ordine

```text
node tools/real-map/roads.mjs lavoro src/features/world/main/resources/data/napuli/real_map
node --max-old-space-size=4800 tools/real-map/audit.mjs --write
node --max-old-space-size=5500 tools/real-map/structures.mjs lavoro/osm
node tools/citta/sagoma.mjs
node tools/real-map/quote.mjs src/features/world/main/resources/data/napuli/real_map
```

`roads.mjs` prepara i percorsi in `strade.gz`. Il controllo della mappa salva le quote corrette in `pendenze.gz`, le corsie e gli spostamenti di arredi in `corsie.gz` e i percorsi interni in `accessi.json`. Dopo la generazione di `opere.gz`, aggiorna sia il profilo visibile da lontano sia le altezze e lo spazio libero del navigatore in `quote.gz`. I tasselli di origine restano invariati.

I modelli di segnaletica, arredo e armi si modificano da Blockbench: i sorgenti sono in `tools/blockbench` (`street.js`, `weapons.js`, `models/*.bbmodel`).
Dopo un'esportazione dell'arredo urbano esegui `node tools/real-map/street_assets.mjs`.
Le foto di controllo si rifanno con `./gradlew runRealNaplesTest` (`-Pview=plebiscito,armi` per sceglierne alcune; con `toledo` parte anche la prova di camminata, con `vita` si controllano cinque piazze abitate, con `controllo` tutti i luoghi del gioco).

## Attribuzioni

- Mappa: © OpenStreetMap contributors, dati distribuiti con licenza [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/). I dati derivati comprendono `city.gz`, i tasselli `t_*.gz`, i tracciati di `opere.gz` e le piante usate per `accessi.json`.
- Altezze: rilievo LiDAR DSM/DTM a 1 m, [Città Metropolitana di Napoli](https://geodati.gov.it/resource/id/cmna:CECOSCA_2007_DSM_LIDAR_quadro_unione), licenza [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Prima di pubblicare una release va verificato come distribuirlo insieme ai dati ODbL: le due licenze chiedono entrambe la condivisione allo stesso modo.
- Colori: letti a occhio da foto di Wikimedia Commons. Titolo, autore e licenza di ogni foto sono in `tools/real-map/facade_colours.json`; nessuna foto è inclusa nella mod.
