# Napoli in scala reale (1:1)

`/napoli reale` porta al Plebiscito nella stessa Napoli di gioco: **un blocco è un metro**.
Strade, piazze, costa e piante degli edifici vengono da OpenStreetMap, le altezze da un rilievo laser (LiDAR), i colori delle facciate da fotografie.
Le case, i lavori e i trasporti usano questa mappa. I comandi `/napoli esci` e `/napoli reale esci` condividono il punto di ritorno quando Napoli è una dimensione visitabile. Se Napoli è il mondo principale, non è prevista un’uscita.

## Cosa c'è

- **15,4 × 13,3 chilometri**: da Nisida a Pietrarsa e da Scampia a Posillipo, con porto, Vomero, Camaldoli (457 m), Capodichino, Fuorigrotta e Ponticelli.
- **67.358 edifici** sulla loro pianta reale. L'altezza viene dal laser dove il rilievo copre, altrimenti da OpenStreetMap o da una stima. Chiese, forti e grandi complessi seguono il tetto misurato metro per metro.
- **5.196 negozi veri** con il loro nome sull'insegna, nel punto della facciata più vicino a quello segnato in OpenStreetMap: vetrina, porta, bancone e merce cambiano secondo il mestiere (pizzeria, bar, farmacia, alimentari, barbiere, officina e altri). Circa 300 non trovano posto su una facciata e mancano. Le altre botteghe hanno la serranda abbassata.
- **Interni**: ogni palazzo ha portone, androne, scala e stanze arredate secondo l'uso: case, uffici, aule, corsie, camere d'albergo, depositi, musei. Le chiese hanno banchi e altare.
- **Monumenti costruiti a mano**: San Francesco di Paola con il colonnato, Palazzo Reale, San Carlo, Galleria Umberto I, Maschio Angioino, Castel dell'Ovo, Castel Sant'Elmo, Stadio Maradona.
- **Verde**: circa 300.000 alberi, dove il laser ha visto una chioma e con la sua altezza. La specie è scelta dal gioco.
- **Salite e discese**: strade, piazze, marciapiedi e prati sono una superficie continua. Persone, motorini, auto e bus ci camminano sopra senza gradini; ruote, piedi e ombre seguono la pendenza. Restano a gradini le scalinate vere, i campi sportivi e le spiagge.
- **Vita**: abitanti, case, lavori, negozi che vendono, trasporti, carcere, ospedale e calcio della vecchia mappa stanno ora qui. Aprendo un vecchio salvataggio si spostano persone, case assegnate, soldi e carriera; i blocchi e le casse messi sulla vecchia mappa no.
- **Arredo urbano**: segnali, semafori, fermate con il loro nome, insegne della metro, lampioni, panchine, cassonetti, cabine, fontanelle e targhe con i nomi veri delle vie.

| Monumento | Misura usata |
| --- | --- |
| San Francesco di Paola | cupola alta 53 m, diametro 34 m |
| Galleria Umberto I | cupola alta circa 57 m |
| Maschio Angioino e Castel dell’Ovo | tetti, cortile e torri dal laser, un punto per metro |
| Emiciclo del Plebiscito | raggio 66,9 m, ricavato dalla pianta (scarto massimo 1,6 m) |

## Comandi

`/napoli reale` arriva al Plebiscito, `/napoli reale esci` riporta al punto di partenza. Le tappe sono 34, per esempio `toledo`, `duomo`, `garibaldi`,
`centro_direzionale`, `vomero`, `sant_elmo`, `maradona`, `posillipo`, `nisida`, `camaldoli`, `scampia`, `ponticelli`: il gioco le suggerisce mentre scrivi.

## Botteghe e serrande

Quando il negozio apre, fai clic destro sull'insegna oppure sul cassonetto della serranda per entrare nella sala da 13 per 13 blocchi. La sala viene costruita alla prima visita nella dimensione condivisa `napuli:negozi`. Il banco riporta alla bottega, la porta illuminata riporta in strada anche a locale chiuso. I servizi commerciali restano quelli del negozio in città.

Gli orari seguono l'orologio della partita. I bar aprono dalle 7 alle 23, ristoranti, friggitorie e pizzerie dalle 11 a mezzanotte, gli uffici dalle 8 alle 18 e i restanti negozi dalle 8 alle 20. La disponibilità dei singoli addetti dipende anche dai loro turni. Le botteghe di quartiere con un venditore notturno in servizio restano aperte anche oltre questi orari.

Le serrande si aggiornano vicino ai giocatori. Gli addetti delle vetrine secondarie vengono simulati nei dintorni e mantengono lo stesso indirizzo fra le visite. Per la prova serale al Bar Seccia usare `gradlew runRealNaplesTest -Pview=serrande`.

## Limiti attuali

- Nei quartieri già visitati con una versione precedente il prato resta a scaloni e qualche portone resta murato: i pezzi nuovi si vedono solo nelle zone mai generate. Le strade lisce valgono ovunque.
- Le prove grafiche facoltative `CityTest`, `LivingCityTest`, `PoliceAITest`, `PoliceTest`, `MobilityClientTest`, `MotionPreview` e `PhoneClientFixture` usano ancora le coordinate della vecchia mappa e non sono state adattate.
- Nei Quartieri Spagnoli la prova di camminata da via Toledo raggiunge 44 negozi su 44, entra in 207 palazzi su 207 e arriva all'ultimo piano in tutti e 207. Il test esplora anche le deviazioni fino a 60 blocchi fuori dal rettangolo di rilevamento.
- Per ripetere la verifica su una mappa nuova usare `gradlew runRealNaplesTest -Pview=toledo` e cercare `[REALTEST] WALK` nel log. Con `-Pview=controllo` si verificano separatamente i luoghi registrati, gli arredi, le fermate e le destinazioni di viaggio. I cambiamenti ai blocchi del generatore richiedono chunk nuovi.
- Viadotti, ponti e gallerie non ci sono: la Tangenziale corre a terra.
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

I modelli di segnaletica, arredo e armi si modificano da Blockbench: i sorgenti sono in `tools/blockbench` (`street.js`, `weapons.js`, `models/*.bbmodel`).
Dopo un'esportazione dell'arredo urbano esegui `node tools/real-map/street_assets.mjs`.
Le foto di controllo si rifanno con `./gradlew runRealNaplesTest` (`-Pview=plebiscito,armi` per sceglierne alcune; con `toledo` parte anche la prova di camminata, con `vita` si controllano cinque piazze abitate, con `controllo` tutti i luoghi del gioco).

## Attribuzioni

- Mappa: © OpenStreetMap contributors, dati distribuiti con licenza [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/). Anche `city.gz` e i tasselli `t_*.gz` sono un database derivato con la stessa licenza.
- Altezze: rilievo LiDAR DSM/DTM a 1 m, [Città Metropolitana di Napoli](https://geodati.gov.it/resource/id/cmna:CECOSCA_2007_DSM_LIDAR_quadro_unione), licenza [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Prima di pubblicare una release va verificato come distribuirlo insieme ai dati ODbL: le due licenze chiedono entrambe la condivisione allo stesso modo.
- Colori: letti a occhio da foto di Wikimedia Commons. Titolo, autore e licenza di ogni foto sono in `tools/real-map/facade_colours.json`; nessuna foto è inclusa nella mod.
