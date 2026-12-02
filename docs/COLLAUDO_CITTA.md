# Collaudo della città su Fabric 26.3

Build locale del 2 dicembre 2026 con Gradle offline. Tutti i 319 GameTest obbligatori sono passati. Le prove coprono identità virtuali riproducibili, limiti di presenza e riattivazione, specializzazioni professionali, attività private, inventario pieno, merce prenotata, autorizzazioni e spazio di manovra del convoglio in una stazione già generata.

## Due client grafici e server dedicato

Due client hanno osservato lo stesso commerciante e richiesto contemporaneamente l'ultima mela. È stato consegnato un solo oggetto e il solo acquirente ha pagato. L'invito ha permesso al sesto occupante di entrare in casa. Entrambi i giocatori sono saliti sulla M6 e un client si è disconnesso e riconnesso durante il viaggio. Il test è scaduto dopo 4.500 tick di attesa senza confermare lo sbarco di entrambi a Municipio. La successiva esplorazione prolungata prevista dal test resta da verificare.

Al tick 5.800 la finestra mobile del server con 2 giocatori e 576 residenti registrava p50 1,867 ms, p95 33,482 ms e p99 75,246 ms. Heap utilizzato 362 MiB su 3.072, quota CPU del processo 0,0338 su 12 CPU logiche. Gli ultimi tre campioni di ciascun client erano a 30 FPS. Il p99 supera il budget di 50 ms a tick. Queste misure riguardano il percorso provato e due giocatori.

## Correzioni e controlli

- Il commercio controlla la capienza prima di addebitare la merce, anche con inventario pieno.
- La manutenzione della banchina di Sannazaro libera lo spazio necessario alla coda del convoglio. Il relativo GameTest verifica anche la conservazione dei blocchi personalizzati.
- La verifica ordinaria dell'accessibilità legge i chunk già caricati. Le ricostruzioni storiche dei monumenti richiedono l'attivazione esplicita nella configurazione.
- Controllati 587 JSON delle risorse, 642 PNG, i riferimenti locali alle texture dei modelli, gli asset dei 120 eventi audio e la copertura italiana delle chiavi inglesi.
- Verificati blocco del mondo e integrità CRC su una cartella di prova del programma di backup. Il collaudo usa mondi separati dal salvataggio personale.

## Accessibilità del mondo di prova

Percorsi controllati: 4401. Percorsi segnati come bloccati: 24. Un blocco indica che il controllo non ha trovato un percorso fra i due estremi registrati. Per esempio, all’incrocio `incrocio_-1958_42` i blocchi di pietra occupano lo spazio dei piedi e della testa. A `atlas_home_nisida_1` i due estremi hanno spazio libero, ma la ricerca non è riuscita a collegarli. Nessuna correzione distruttiva è stata applicata al mondo personale.

| Accesso segnalato | X | Y | Z | Nodi esplorati |
|---|---:|---:|---:|---:|
| atlas_home_nisida_1 | -1666 | 73 | 337 | 481 |
| atlas_home_mostra_4 | -1426 | 74 | 57 | 488 |
| atlas_shop_san_gennaro_2 | -106 | 77 | -463 | 392 |
| palazzo_-42_8 | -1660 | 73 | 350 | 267 |
| palazzo_-40_-19 | -1580 | 64 | -730 | 331 |
| palazzo_-38_3 | -1500 | 78 | 150 | 331 |
| palazzo_-36_-17 | -1420 | 66 | -650 | 331 |
| palazzo_-36_1 | -1420 | 74 | 70 | 326 |
| palazzo_-36_2 | -1420 | 76 | 110 | 326 |
| palazzo_-36_3 | -1420 | 78 | 150 | 326 |
| palazzo_-32_3 | -1260 | 74 | 150 | 330 |
| palazzo_-26_-14 | -1020 | 88 | -530 | 329 |
| palazzo_-24_-13 | -940 | 95 | -490 | 329 |
| palazzo_-21_-16 | -820 | 89 | -610 | 394 |
| palazzo_-20_-16 | -780 | 89 | -610 | 394 |
| palazzo_-17_-13 | -660 | 95 | -490 | 394 |
| palazzo_-14_-17 | -540 | 79 | -650 | 330 |
| palazzo_-3_-12 | -100 | 77 | -450 | 369 |
| palazzo_-1_-20 | -20 | 84 | -770 | 331 |
| palazzo_6_-19 | 260 | 68 | -730 | 325 |
| incrocio_-1958_42 | -1956 | 64 | 42 | 0 |
| incrocio_-1878_42 | -1876 | 65 | 42 | 0 |
| incrocio_-1398_442 | -1396 | 77 | 442 | 0 |
| luogo_marechiaro | -1400 | 78 | 419 | 0 |
