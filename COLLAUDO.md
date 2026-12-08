# Collaudo MediQuiz

Il ramo di partenza `main` coincideva con il riferimento `bc4546aa4d4c2b1c6f241226e1dc113637b88a47`. La build e i test Android disponibili su quel commit sono passati. Il ramo di lavoro è `catalogo-offline`. Il progetto Android esistente rimane in `app/`, il modulo condiviso è in `catalog/`, il client SwiftUI in `ios/` e i servizi editoriali in `backend/`.

## Quiz dell’esame · commit ae1238e

Il percorso è scheda esame → Quiz dell’esame → Argomenti → Avvia quiz. Dalla stessa schermata si aprono Statistiche e Ripassa gli errori. «Solo domande sbagliate» restringe l’estrazione agli errori ancora esercitabili.

- Superati 13 test JVM. Il test sugli storici combina tentativi del catalogo, conteggi installati e risposte nuove, riapre due volte la stessa area e controlla che i conteggi restino invariati.
- Android 15 in modalità aereo. Dopo l’aggiornamento dell’APK di riferimento, l’interfaccia ha mostrato sette quiz completati, la risposta errata e la soluzione originali. Dal filtro degli errori è stato avviato il quiz sul quesito recuperato. In un secondo percorso sono passati la scelta dell’argomento FEGATO, cinque risposte e la lettura delle statistiche.
- Sul simulatore iPhone sono passati la scelta degli argomenti, il quiz di cinque domande, il punteggio e la lettura del conteggio dei quiz completati. Restano da verificare i dispositivi fisici. Per aggiornare in sede su Android serve la firma della versione installata.

[Esito dei test](https://github.com/Seth300/MediQuiz/actions/runs/48068051121) · [APK Android](https://github.com/Seth300/MediQuiz/actions/runs/48068051121/artifacts/16169124593) · [Build iOS per simulatore](https://github.com/Seth300/MediQuiz/actions/runs/48068051121/artifacts/16171992414)

## Percorsi per fase

| Fase | Come provarla dall’app | Riscontri e limiti |
|---|---|---|
| 1 · Catalogo | Installare, disattivare la rete e aprire l’app. Selezionare un piano, un anno e cercare un esame. Nel piano dal 2025/26 cercare Istologia e leggere fino al punto 10. Cercare Fisica per provare una scheda con contenuti mancanti. | Conteggi controllati per ciascuno dei sei anni in tutti e tre i piani. Le 109 schede piano–insegnamento corrispondono a 53 insegnamenti distinti. Attività come ADE e tesi sono consultabili a parte. Restano da censire le coorti antecedenti al 2019/20. |
| 2 · Esercitazioni | Piano 2019/20–2023/24 → Anatomia umana II → Quiz dell’esame. Selezionare gli argomenti, toccare «Avvia quiz», rispondere fino al punteggio e aprire «Statistiche» o «Ripassa gli errori». Su Android la stessa scheda dà accesso alla banca già installata e alle statistiche dell’esame. | 254 quesiti storici etichettati come fixture. Un quesito escluso per opzioni duplicate. I test coprono persistenza, opzioni con ID testuali e conservazione dei tentativi dopo correzioni e ritiri. La revisione scientifica delle risposte resta aperta. |
| 3 · Programmi e appelli | In Istologia leggere il programma e lo scritto del 18 e l’orale del 19 gennaio 2027. Con un backend configurato, pubblicare o ritirare dal pannello, aggiornare dal telefono e riaprire la scheda offline. | 35 collegamenti a schede, un programma integrale precaricato, 413 prove datate su 11 cicli. Nove segnalazioni da verificare. Test SQL e del client su replay, rollback, recupero, ritiro e conflitti editoriali superati. Resta la prova contro un progetto Supabase ospitato. |
| 4 · Materiali | In Istologia scaricare il PDF ufficiale prima di disconnettersi. Usare «Apri PDF offline», poi «Rimuovi». Le cartelle Drive nel piano storico richiedono rete. | Il file ufficiale è stato acquisito e verificato. Il test Android usa un PDF generato per il collaudo, interrompe una sostituzione e apre la copia conservata. Restano la verifica di Quick Look su iPhone, la prova con link Drive revocato e i permessi di distribuzione dei singoli file degli studenti. |
| 5 · Esperienze | In fondo alla scheda aprire «Scrivi un’esperienza orale», salvare e riaprire la bozza. Con un backend configurato aprire la raccolta per uno scritto, inviare da un account studente e moderare nel pannello. Sincronizzare per leggere il contenuto approvato ed esercitarsi sui quesiti verificati. | Chromium ha attraversato bozza, riapertura, invio autenticato simulato, moderazione e lettura pubblica. Il test PostgreSQL/PGlite verifica ruoli, idempotenza, contributi duplicati, chiusura della finestra e pubblicazione. Restano gli account reali e la prova integrata su telefono. |
| 6 · Beta | Usare l’APK debug e la build iOS per simulatore del workflow Mobile. Per installazione da sorgente, configurazione del pannello e importatori seguire il README. | Per TestFlight e il canale di test Play servono firma e accesso agli account di distribuzione. Restano la prova sui dispositivi fisici e il ciclo di pubblicazione e ritiro su un ambiente condiviso. |

La prova iOS da simulatore usa il catalogo incorporato e una build senza endpoint configurato. La prova in modalità aereo su iPhone fisico è ancora aperta. L’aggiornamento in sede di un APK distribuito richiede la stessa firma della versione già installata.

## Comandi di verifica

Con JDK 17 e Android SDK 36, dalla radice della repository:

```sh
bash gradlew :catalog:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
adb shell cmd connectivity airplane-mode enable
bash gradlew :app:connectedDebugAndroidTest
```

Per ripetere la prova di aggiornamento installare un emulatore di test pulito e, dopo la compilazione degli APK, eseguire `bash scripts/test-install-upgrade.sh`. Lo script installa l’APK di riferimento, prepara sette quiz svolti e un errore riconoscibile e aggiorna in sede con `adb install -r`.

Per il pannello e le regole del database eseguire `npm ci && node publication.mjs` da `backend/test`. Per confrontare l’importazione degli appelli con le pagine UniNA eseguire `python3 backend/fetch_calendar.py --preview` dalla radice.

Per iOS generare il progetto con `cd ios && xcodegen generate`, quindi eseguire Product → Test nello scheme MediQuiz. Il workflow Mobile esegue lo stesso percorso con Xcode su macOS. Per installare gli artefatti scaricati estrarre l’APK o l’app per simulatore, quindi usare `adb install -r app-debug.apk` oppure `xcrun simctl install booted MediQuiz.app` e `xcrun simctl launch booted it.mediquiz.catalog`.

Il bundle Android di release è stato compilato con `bash gradlew :app:bundleRelease`. Il file generato in `app/build/outputs/bundle/release/app-release.aab` contiene lo stesso catalogo SQLite dell’APK debug. Per caricarlo in un canale Play occorrono la configurazione della firma e l’account del progetto.

## Esito sul commit di codice b17251f

- I dieci test JVM sono passati. Il database SQLite ha superato i controlli di integrità e di chiavi esterne. L’APK include lo stesso file verificato dai test.
- Android 15, emulatore in modalità aereo. Sono passati il percorso fino al punteggio di Anatomia II, la lettura del programma di Istologia, il lettore PDF dopo un download interrotto e la migrazione della precedente installazione.
- Simulatore iPhone. XCTest ha aperto il catalogo incorporato, cercato Istologia e letto il programma, cambiato piano e completato cinque risposte di Anatomia II fino al punteggio. Una prova UI eseguita, zero errori.
- Entrambe le build e i test sono disponibili nel [workflow Mobile](https://github.com/Seth300/MediQuiz/actions/runs/48017637940). Scaricare [APK Android debug](https://github.com/Seth300/MediQuiz/actions/runs/48017637940/artifacts/16148234412) oppure [app per simulatore iOS](https://github.com/Seth300/MediQuiz/actions/runs/48017637940/artifacts/16147754562).
