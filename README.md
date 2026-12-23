# Napulicraft

**Napulicraft porta Napoli in Minecraft.** Gioca con Fabric in solitaria, in LAN o su un server dedicato.

Parti da Mergellina, prendi la metro per Piazza Municipio o fai il primo turno al forno. I vicini ricordano i favori, le botteghe consumano le scorte e le famiglie continuano la loro giornata anche quando sei lontano. Di notte, occhio al Munaciello.

[**Scarica la beta**](https://github.com/Souhail-dev-cpu/napulicraft/releases) · [Novità della 1.2.0](docs/CHANGELOG-1.2.0.md) · [Segnala un problema](https://github.com/Souhail-dev-cpu/napulicraft/issues)

[Installazione](#installazione) · [Primi passi](#primi-passi) · [Guide](#vita-in-città) · [Comandi](#comandi-e-controlli) · [Server](#server-e-salvataggi) · [Sviluppo](#compilazione-e-verifiche)

## Installazione

| Minecraft | Java | Fabric Loader | Fabric API per Minecraft 26.4 |
| --- | --- | --- | --- |
| **26.4** | 25 o superiore | 0.20.1 o superiore | 0.169.3+26.4 o superiore |

1. Installa [Fabric Loader](https://fabricmc.net/use/installer/) per Minecraft 26.4.
2. Scarica il JAR di [Napulicraft](https://github.com/Souhail-dev-cpu/napulicraft/releases) e quello di [Fabric API](https://modrinth.com/mod/fabric-api). Copiali nella cartella `mods/` dell’istanza.
3. Avvia il profilo Fabric. In multiplayer installa **gli stessi due JAR** sul server e su ogni client. Anche il numero della beta deve coincidere.

**Se aggiorni un mondo**, chiudi il gioco o ferma il server, salva una copia del mondo e di `config/`, poi sostituisci i vecchi JAR. Mantieni una sola copia di ciascuna mod.

<details>
<summary>Shader Bloop 1.7.0 con Iris e Vulkan</summary>

Metti [Bloop-1.7.0.zip.txt](tools/shaders/Bloop-1.7.0.zip.txt) in `shaderpacks/` accanto a `Bloop-1.7.0.zip`. Se hai già un file di opzioni, modifica solo `CLOUD_QUALITY=3` e ricarica lo shader. Ricontrolla il valore dopo un cambio di profilo.

</details>

## Primi passi

1. **Trova casa.** Al primo ingresso puoi alloggiare a Mergellina con Mammà e Papà. Finché vivi con loro puoi usare i contenitori di entrambi i piani. La scala per le camere è in fondo alla cucina. `/casa famiglia` mostra la strada o riprova l’assegnazione se tutte le case erano occupate.
2. **Apri il menu** con <kbd>O</kbd>, `/compagno` o `/citta menu`. Con <kbd>Ctrl</kbd> + <kbd>F</kbd> cerca un luogo o un servizio. `/napoli luoghi` apre direttamente l’atlante.
3. **Segui la guida** con `/inizio`. Fai clic destro su un vicino per parlargli, scegli un lavoro, prendi un mezzo e compra il pranzo. Usa `/inizio pausa` per sospendere la guida senza perdere i progressi.
4. **Raggiungi il collocamento** con `/lavoro segui`. Al primo turno ricevi l’attrezzo del mestiere. Controlla il saldo con `/portafoglio` e le spese con `/compagno spese`.

Se ti trovi in un’altra dimensione, usa `/napoli` per entrare in città. `/napoli esci` ti riporta al mondo di provenienza quando Napoli è una dimensione secondaria.

## Vita in città

| Cosa vuoi fare? | Da dove cominciare |
| --- | --- |
| [Esplorare Napoli](docs/MAPPA_NAPOLI.md) | Scegli fra 50 mete, da Piazza del Plebiscito al Vesuvio. L’atlante copre 4.096 × 1.360 blocchi. |
| [Napoli in scala reale](docs/MAPPA_REALE.md) | `/napoli reale` apre tutta la città in scala 1:1, un blocco per metro, con i negozi veri e gli interni arredati. Dati © OpenStreetMap contributors (ODbL). È in costruzione: case, lavori e trasporti sono disponibili sulla mappa reale. |
| [Muoversi fra i quartieri](docs/QUARTIERI_E_TRASPORTI.md) | `/trasporti` mostra 10 linee di bus, tram e metro. Il biglietto da **2 €** si paga alla salita e include i cambi per 6.000 tick. |
| [Conoscere i vicini](docs/NPC_E_CONVERSAZIONI.md) | Scrivi una domanda nel dialogo o scegli **Raccontami di più**. Con `/incarichi` trovi richieste di aiuto, consegne e oggetti smarriti. |
| [Trovare e arredare casa](docs/NAPOLI_VIVA.md#case-e-arredi) | `/casa` elenca 35 immobili. Dal cartello puoi comprare, affittare o chiedere un mutuo. Usa `/arreda` per spostare mobili e cambiare piastrelle. |
| [Fare carriera](docs/LAVORI_E_CARRIERE.md) | Scegli fra 8 contratti a ore, impara al banco con `/apprendistato` o esplora i 1.000 mestieri con `/mestieri`. |
| [Cucinare](docs/CUCINA.md) | `/compagno ricette` confronta l’inventario con gli ingredienti delle [82 ricette](docs/CUCINA_RICETTE.md). Per le scorte cerca una bottega con `/negozio`. |
| [Usare il telefono](docs/TELEFONI.md) | Porta un telefono con te e premi <kbd>P</kbd>. Da **Chiamate → Servizi cittadini** puoi ordinare una pizza, chiamare un taxi o chiedere soccorso. |
| [Vivere la città tutto l’anno](docs/CHANGELOG-1.2.0.md#feste-mare-amore-e-tutto-il-resto) | `/feste`, `/mare`, `/animali`, `/patente`, `/amore`, `/salute`, `/bici`, `/rifiuti` e `/bradisismo` aprono le pagine di Natale e Capodanno, spiagge, randagi, scuola guida, matrimonio, malanni, noleggio, differenziata e scosse. |
| [Giocare a calcio](docs/NAPOLI_VIVA.md#torneo-dei-quartieri) | `/calcio` permette di giocare o assistere alle partite. Scegli una squadra per il torneo o segui gli eventi in TV. |

Con `/quartiere` trovi mercati e feste locali. Le [routine domestiche](docs/ROUTINE_DOMESTICHE.md), i ricordi e i legami familiari danno continuità alla [vita dei cittadini](docs/NAPOLI_VIVA.md). Le tue scelte influenzano la reputazione e possono comportare [sanzioni in gioco](docs/IA_POLIZIA.md).

Durante un inseguimento a piedi i Carabinieri tengono il tuo passo di corsa. Se ti arrestano con tre cuori o meno, [chiamano il 118](docs/IA_POLIZIA.md#soccorso-durante-larresto). I paramedici ti accompagnano in ospedale e una pattuglia viene a prenderti dopo le cure.

La portineria di [Poggioreale](docs/IA_POLIZIA.md#percorsi-e-trasferimenti-a-poggioreale) collega Napoli al carcere. Durante l’ora d’aria puoi frequentare la biblioteca, allenarti o guadagnare qualcosa lavorando in cucina, in lavanderia e in falegnameria. A fine pena un agente apre la cella e ti accompagna a piedi fino all’uscita.

Da civile, usa `/napoli prigione` per vedere il carcere dalla galleria panoramica. Con `/napoli prigione visite` puoi scegliere un detenuto NPC o chiedere un colloquio a un amico online. Usa `/napoli prigione esci` per tornare in città.

## Comandi e controlli

| Tasto predefinito | Azione |
| --- | --- |
| **O** · **H** | Apri il menu cittadino · Mostra o nascondi i pannelli di città e cucina |
| **Tasto destro** | Parla con un residente, leggi un cartello o usa una postazione |
| **P** · **J** | Apri il telefono · Gestisci la musica |
| **W / S** e **mouse** · **Shift** | Guida il motorino e scegli la direzione · Scendi dal mezzo |
| **C** · **X** · **R** | Usa il clacson · Accendi i fari · Cambia stazione sul motorino |
| **Spazio** sui mezzi pubblici | Passa dal sedile al corridoio e usa **W / S** per muoverti a bordo |

Riassegna i tasti in **Opzioni → Comandi**. Nel menu cittadino trovi preferiti, diario, opzioni di accessibilità e un profilo leggero per ridurre gli effetti. Il menu è disponibile in italiano, inglese e napoletano.

### Chat di prossimità

Nella stessa dimensione la chat normale raggiunge chi si trova entro **15 blocchi**, inclusi i dislivelli. Per farti sentire fino a **70 blocchi** usa `/urlo MESSAGGIO`.

Per parlare in privato usa `/sussurro NOME MESSAGGIO` entro **5 blocchi** o `/bisbiglio NOME MESSAGGIO` entro **2 blocchi**. Per contattare chi è lontano, usa il telefono.

<details>
<summary><strong>Comandi per esplorare, lavorare e giocare insieme</strong></summary>

Sostituisci le parole in maiuscolo con i valori suggeriti in gioco. `UUID` identifica un cittadino.

| Attività | Comandi |
| --- | --- |
| Atlante e percorsi | `/napoli mappa` · `/napoli meta ID` · `/napoli annulla` · `/napoli sotterranea` |
| Mezzi, benzina e multe | <kbd>K</kbd> telecomando · `/mezzi` · `/vicino benzinaio` · `/multe` |
| Lotto e pesca | `/lotto` · `/pesca` |
| Servizi e guasti | `/citta` · `/servizi` · `/servizi trasporti` · `/problemi` |
| Linee e fermate | `/trasporti linea ID` · `/trasporti fermata ID` · `/trasporti cerca ID` · `/trasporti ascensore ID` |
| Prenotazioni | `/trasporti viaggia DESTINAZIONE` · `/trasporti corsa LINEA DESTINAZIONE` · `/trasporti annulla` |
| Dialoghi e amicizie | `/parla` · `/parla "Nome Cognome" Come stai?` · `/amicizia UUID` · `/quartiere voci` |
| Aiuto ai residenti | `/abitanti` · `/abitanti accetta UUID` · `/abitanti completa UUID` · `/abitanti contribuisci UUID` |
| Botteghe e consegne | `/negozio apri QUARTIERE` · `/negozio compra QUARTIERE ARTICOLO` · `/quartiere incarico forno` · `/quartiere consegna forno` |
| Lavoro e denaro | `/lavoro` · `/lavoro carriera` · `/compagno economia` · `/compagno cooperative` · `/compagno scambi` |
| Casa e contratti | `/casa compra ID` · `/casa affitta ID` · `/casa mutuo ID` · `/casa paga ID` · `/casa lascia ID` · `/casa vendi ID` |
| Ospiti e chiavi | `/casa vai ID` · `/casa ospiti ID` · `/casa invita ID NOME` · `/casa revoca ID NOME` · `/casa suona ID` · `/casa chiave ID` |
| [Cene a casa](docs/NAPOLI_VIVA.md#cene-organizzate-e-reputazione-del-quartiere) | `/cena organizza ID MINUTI` · `/cena invita ID NOME_O_UUID` · `/cena si ID` · `/cena no ID` |
| Contatti | `/telefono` · `/telefono mio` · `/telefono scambia NOME` · `/telefono accetta NOME` |
| Altri sport | `/basket` · `/pallavolo` · `/tennis` · `/boxe` · `/kickboxing` · `/judo` · `/karate` · `/kata` (ognuno con `esci`) |
| Squadre di basket, pallavolo e calcio | `/squadra` · `/squadra provino` · `/squadra allenamento` · `/squadra partita` · `/squadra calendario` · `/squadra classifica` · `/squadra vai` |
| Peso, muscoli e fisico | `/corpo` · `/corpo scegli` · `/squadra rosa` |
| Ultimate Team | `/ultimateteam` · `/ultimateteam stagioni` · `/ultimateteam obiettivi` · `/ultimateteam doppioni` |
| Navi, traghetti e aerei | `/viaggi` (orari e punti da cui guardarli) |
| Calcio | `/calcio gioca` · `/calcio guarda` · `/calcio campionato` · `/calcio quartiere NOME` · `/calcio premi` |

Una casa ha **5 posti ordinari** per giocatori e NPC, bambini inclusi. In **Casa → Ospiti** puoi autorizzare altri ingressi e gestire separatamente porte, elettrodomestici e contenitori.

</details>

<details>
<summary><strong>Motorino, radio, TV e calcio</strong></summary>

- **Motorino.** Puoi portare due passeggeri. Con **Shift + tasto destro** raccogli il mezzo vuoto. `/compagno motorini` mostra posizione, stato e opzioni di recupero.
- **Musica.** La mod non include canzoni. Usa **J → Apri cartella** e copia i tuoi file MP3, OGG o WAV in `napulicraft/canzoni/`. Ogni sottocartella diventa una stazione. L’importazione da URL accetta link diretti ai file audio.
- **Radio.** Tieni premuto **R** per scegliere una stazione o toccalo per passare alla successiva. In multiplayer si sincronizza la stazione, mentre i file restano locali. Le preferenze sono in `config/napulicraft-canzoni.json`.
- **TV.** Il tasto destro accende o spegne il televisore. **Shift + tasto destro** cambia canale.
- **Calcio.** **G** passa, **V** tira, **K** dà effetto e **M** esegue un pallonetto. Con **B** chiedi palla, con **N** intercetti e con **U** scegli la mossa.

</details>

## Server e salvataggi

- **Nuovo server dedicato.** Napoli è il mondo principale. Il server non genera Overworld, Nether ed End. Con `level-name=world` e una cartella vuota o assente, il salvataggio va in `napoli/`. Se imposti un altro nome, il server lo mantiene. Il primo avvio richiede più tempo per costruire la città.
- **Mondo esistente.** Il server riapre il salvataggio e ripristina la posizione dei giocatori. I nuovi quartieri si completano durante l’esplorazione. Per una mappa importata, consulta [Attività negli edifici esistenti](docs/MAPPA_NAPOLI.md#attività-negli-edifici-esistenti).
- **Configurazione.** Al primo avvio la mod crea `config/napulicraft-city.json`. Parti dal file generato per la tua versione e consulta l’[esempio](docs/napulicraft-city.example.json) per personalizzarlo. Dopo le modifiche usa `/napuli reload` come operatore o riavvia il server. Se il file è illeggibile, restano attive le impostazioni precedenti.

<details>
<summary><strong>Popolazione, valori predefiniti e comandi di amministrazione</strong></summary>

Con le impostazioni predefinite, la città simula **50.000 residenti**. Il censimento familiare iniziale ne comprende fino a **690**, di cui 120 nel nucleo e 570 nei 19 quartieri aggiuntivi. Gli altri sono simulati in gruppi. Solo una parte degli abitanti compare vicino ai giocatori.

| Impostazione | Valore iniziale | Effetto |
| --- | --- | --- |
| `startingCash` | 16 | Euro assegnati ai nuovi portafogli |
| `maximumPopulation` | 1.280 | Limite del censimento familiare |
| `visibleResidentsPerPlayer` | 112 | Soglia per nuovi arrivi entro 96 blocchi da ciascun giocatore |
| `visibleResidentsMaximum` | 288 | Soglia complessiva per gli arrivi, passanti inclusi |
| `virtualResidentsMaximum` | 96 | Passanti contemporanei, fino a 8 per chunk |
| `nightThieves` | 12 | Numero massimo di borseggiatori notturni |
| `daysPerYear` | 7 | Giorni di gioco per anno di età. I figli nati in città impiegano il doppio fino ai 18 anni |

Il server conserva famiglie, saldi, proprietà, inviti e viaggi già pagati anche dopo un riavvio.

Gli operatori possono controllare il carico con `/napuli debug performance` e l’hardware con `/napolihardware`. `/citta verifica` controlla gli accessi nei chunk caricati e scrive `napulicraft/reports/accessibilita.csv`.

</details>

[Gestione e backup](docs/GESTIONE_CITTA.md) · [Popolazione e prestazioni](docs/PRESTAZIONI_POPOLAZIONE.md) · [Servizi e viabilità](docs/GESTIONE_CITTA.md#servizi-e-viabilità)

## Compilazione e verifiche

Dalla radice del [repository](https://github.com/Souhail-dev-cpu/napulicraft) usa il Gradle Wrapper incluso e un **JDK 25 o superiore**. Le versioni sono in [gradle.properties](gradle.properties).

| Operazione | Windows PowerShell | Linux e macOS |
| --- | --- | --- |
| Compila ed esegui i GameTest del server | `.\gradlew.bat build` | `bash ./gradlew build` |
| Avvia il client di sviluppo | `.\gradlew.bat runClient` | `bash ./gradlew runClient` |
| Elenca i task disponibili | `.\gradlew.bat tasks --all` | `bash ./gradlew tasks --all` |

Il JAR installabile si trova in `build/libs/napulicraft-<versione>.jar`. Il [workflow delle beta](.github/workflows/beta-release.yml) pubblica una pre-release su GitHub dopo ogni push con build riuscita.

Se la tua versione include il task `serverModsZip`, trovi anche `build/distributions/napulicraft-<versione>-server-mods.zip`. Copia i due JAR contenuti nello ZIP in `mods/` sul server Fabric (`/data/mods/` nei container itzg con volume predefinito).

<details>
<summary><strong>Test automatici e client</strong></summary>

Esegui i test aggiuntivi con lo stesso wrapper, ad esempio `.\gradlew.bat runNpcLifeTest` o `bash ./gradlew runNpcLifeTest`. Le prove grafiche aprono Minecraft in mondi di test. Trovi l’elenco completo dei task in [build.gradle](build.gradle).

| Ambito | Task Gradle |
| --- | --- |
| Server e primo accesso | `runGameTest` · `runFirstLogin` |
| NPC, dialoghi e vita quotidiana | `runNpcLifeTest` · `runLivingCityTest` · `runSpeechTest` · `runNightlifeTest` |
| Menu, telefoni e lavoro | `runQolTest` · `runPhoneTest` · `runWorkCareerTest` |
| Città, case e persistenza | `runHomeFurnitureTest` · `runCityExpansionTest` · `runCityExpansionReloadTest` |
| Accessi e trasporti | `runCityAudit` · `runRealNaplesTest` · `runDistrictTest` · `runMobilityTest` · `runVehicleDrivingTest` |

I [test con due client grafici](docs/VERIFICHE_CITTA.md#due-client-grafici-con-latenza-e-riconnessione) usano il proxy locale e i task `runRealMultiplayerServer`, `runRealMultiplayerA` e `runRealMultiplayerB`.

</details>

### Prove multiplayer prolungate

Per verificare la persistenza con quattro connessioni simulate, esegui le due fasi in ordine con lo stesso identificativo. Scegline uno nuovo per ogni mondo di prova in `.gradle/soak/`.

```sh
bash ./gradlew runCitySoak -PsoakRun=citta-1 -PsoakPhase=write
bash ./gradlew runCitySoak -PsoakRun=citta-1 -PsoakPhase=read
```

Per botteghe e trasporti usa `runDistrictSoak` in entrambe le righe con un altro identificativo. Su Windows sostituisci `bash ./gradlew` con `.\gradlew.bat`.

[Struttura del progetto](docs/GESTIONE_CITTA.md#struttura-del-progetto) · [Verifiche della città](docs/VERIFICHE_CITTA.md) · [Rapporto di collaudo](docs/VERIFICA_ECOSISTEMA_2026-11-24.md)

## Licenza

Codice e texture di Napulicraft sono distribuiti con [licenza MIT](LICENSE). Il JAR include JLayer 1.0.1 (LGPL-2.1) per la riproduzione degli MP3.

Napulicraft è un progetto indipendente e parodistico. Luoghi, persone e istituzioni sono adattati al gioco.
