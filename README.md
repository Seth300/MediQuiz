# MediQuiz
App Android sviluppata per semplificare la preparazione per gli esami di Medicina dell'Università Federico II di Napoli. Permette di svolgere vari test personalizzati sulle materie dei corsi. Non associata o sviluppata dall'Università.

## Catalogo mobile offline

Il modulo Kotlin Multiplatform `catalog` legge il pacchetto SQLite distribuito con entrambe le app. Il catalogo copre i tre piani della pagina Curriculum di Medicina e Chirurgia. La scelta del piano viene conservata sul dispositivo. I documenti originali si aprono nel browser. Il programma acquisito, gli appelli inclusi e il quiz pilota si leggono senza connessione.

| Immatricolazione | I | II | III | IV | V | VI |
|---|---:|---:|---:|---:|---:|---:|
| Dal 2019/20 al 2023/24 | 7 | 7 | 7 | 8 | 7 | 5 |
| Nel 2024/25 | 7 | 3 | 6 | 8 | 6 | 4 |
| Dal 2025/26 | 6 | 4 | 6 | 8 | 6 | 4 |

La tabella conta le schede di insegnamento. Nel piano storico comprende le prove in itinere con denominazione propria. Nei due nuovi piani un corso integrato annuale ha una sola scheda con entrambi i moduli. ADE, tirocinio e tesi sono consultabili tra le altre attività. I piani e le collocazioni per semestre sono in `catalog/data/`. [Curriculum UniNA](https://m39.corsidistudio.unina.it/?page_id=44) · [Regolamenti UniNA](https://m39.corsidistudio.unina.it/?page_id=25)

### Prova su Android e iOS

1. **Android.** Con JDK 17 e Android SDK 36, eseguire `bash gradlew :app:installDebug` su un dispositivo collegato. L’ID di installazione è `com.example.mediquiz`. Per l’aggiornamento in sede occorre la stessa firma della versione precedente. Gli strumenti dei quiz Android installati si aprono dalla scheda del rispettivo esame.
2. **iOS.** Su macOS con Xcode, JDK 17 e XcodeGen, entrare in `ios`, eseguire `xcodegen generate`, aprire `MediQuiz.xcodeproj` e avviare lo scheme MediQuiz su iOS 16 o successivo. Per un iPhone fisico selezionare il team di firma. La build Xcode compila anche il framework Kotlin. Per una prova da installazione pulita completare prima la build, poi installare l’app e attivare la modalità aereo prima della prima apertura.
3. **Istologia.** Scegliere «Immatricolati dal 2025/26», filtrare il primo anno e cercare «Istologia». Aprire la scheda e leggere i dieci punti del programma. Per il primo appello invernale il pacchetto riporta scritto il 18 e orale il 19 gennaio 2027. Per Biochimica umana e biologia molecolare le prime due date sono l’11 e il 12 gennaio.
4. **Anatomia.** Cambiare piano scegliendo «dal 2019/20 al 2023/24». Cercare «Anatomia umana 2», aprire «Quiz dell’esame», scegliere gli argomenti e il numero di domande e toccare «Avvia quiz». Riaprire l’app per consultare le risposte corrette e gli errori. Lo storico salva revisione, opzione scelta e soluzione mostrata.
5. **Sezione vuota.** Nel piano 2025/26 cercare «Fisica». La scheda è consultabile anche senza programma, appelli o quiz pubblicati.

### Elenco esami e area quiz

Per il piano dal 2019/20 al 2023/24 l’elenco presenta 41 insegnamenti in dodici sezioni, una per anno e semestre. La ricerca per nome o alias («mi1» per Microbiologia) e il filtro per anno mantengono le intestazioni. Nei piani successivi gli insegnamenti annuali compaiono una volta con entrambi i semestri.

Da ogni scheda aprire **Quiz dell’esame**. Scegliere uno o più argomenti e il numero di domande, quindi toccare **Avvia quiz**. Il quiz estrae fino al numero richiesto tra le domande disponibili. Ogni domanda mostra la provenienza. Per ritentare le domande ancora disponibili attivare «Solo domande sbagliate» prima di avviare.

**Statistiche** mostra risposte corrette e totali per argomento. Il conteggio dei quiz completati comprende quelli registrati da Room e quelli conclusi nella nuova schermata. Le precedenti esercitazioni del catalogo salvavano le singole risposte, che concorrono ai totali. **Ripassa gli errori** permette di rivedere risposta data e soluzione originale anche dopo un ritiro. Su Android lo storico preesistente viene letto dal database installato per lo stesso esame. Per conservarlo, aggiornare in sede con la stessa firma.

### Provenienza e riscontri aperti

- Le schede e i documenti del pacchetto sono stati censiti l’8 dicembre 2026. Per il 2024/25 è stata usata la versione del piano identificata nella pagina Regolamenti. La pagina Schede rimanda anche a un regolamento previgente. Gli iscritti prima del 2019/20 richiedono un censimento distinto. [Schede UniNA](https://m39.corsidistudio.unina.it/?page_id=48)
- Per «Anatomia patologica sistematica» la colonna della scheda rimanda a un file denominato Reumatologia. L’associazione richiede verifica. Per «Malattie oncologiche ed ematologiche» la riga consultata presenta il calendario e manca il collegamento alla scheda. Chimica, Fisica e Biologia del primo semestre hanno lo stesso limite. Le associazioni effettivamente pubblicate sono in `sheets.tsv`; il testo offline acquisito è in `programs.tsv`.
- La scheda di Istologia contiene il testo italiano della sezione «PROGRAMMA LEZIONI». Il pacchetto contiene 413 prove datate su 11 cicli. Istologia e Biochimica umana e biologia molecolare hanno nove appelli e diciotto prove ciascuno. La denominazione «Basi della medicina ed etica medica» richiede riscontro con «etica clinica». [Scheda di Istologia](https://m39.corsidistudio.unina.it/wp-content/uploads/sites/7/2026/09/IEU-Istologia_Scheda-corso-integrato-2026_2027.pdf) · [Appelli del secondo ciclo](https://m39.corsidistudio.unina.it/?p=6271)
- La banca storica è una **fixture di test**, etichettata in entrambe le app. Su 255 ID distinti di Anatomia II, 254 superano i controlli su esame, argomento, opzioni e soluzione univoca. Il quesito 131 contiene due opzioni con lo stesso testo. Restano aperte revisione scientifica delle soluzioni e associazione ai moduli annuali dei piani più recenti. Gli alias storici sono in `aliases.tsv`.
- Il database Room installato passa dalla versione 7 alla 8. Il refresh convalida i dati prima della transazione e conserva le righe storiche usate dagli errori. Per un quesito corretto crea una nuova versione locale. Un ritiro lo esclude dalla selezione di nuovi quiz. La schermata Statistiche riunisce i conteggi della vecchia app e delle esercitazioni del catalogo.

### Riprodurre le verifiche

Dalla radice, `python3 catalog/build_seed.py` ricostruisce il database dai dati versionati. `python3 catalog/importers/cycle.py` stampa un’anteprima TSV del secondo ciclo. Conservare l’ultima versione verificata se l’estrazione fallisce. Confrontare le nuove righe prima di modificare il pacchetto.

```sh
bash gradlew :catalog:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
adb shell cmd connectivity airplane-mode enable
bash gradlew :app:connectedDebugAndroidTest
```

Per iOS, eseguire Product → Test nello scheme MediQuiz su simulatore. Il workflow Mobile esegue build, test e caricamento degli artefatti. La build iOS per simulatore si installa con `xcrun simctl install booted MediQuiz.app`.

### Pubblicazione pilota dei programmi

Applicare nell’ordine `backend/schema.sql`, `backend/targets.sql`, `backend/calendar.sql`, `backend/program_import.sql`, `backend/contributions.sql` e `backend/materials.sql` a un nuovo progetto di test Supabase. Creare un utente Auth per l’editore e inserire il relativo UUID in `public.catalog_admins` dalla console del proprietario. Servire `backend/admin` con `python3 -m http.server 3000 --directory backend/admin`, aprire il pannello e accedere con URL progetto, chiave pubblicabile, email e password. Il server controlla il ruolo a ogni pubblicazione.

Per Android impostare `CATALOG_API` e `CATALOG_KEY` nelle proprietà Gradle locali. Per iOS usare gli omonimi build settings del target o passarli a xcodebuild. Entrambi i client accettano l’URL HTTPS del progetto e la chiave pubblicabile. La prima build funziona anche senza configurazione del servizio.

Nel pannello scegliere piano, insegnamento e modulo, inserire programma, fonte HTTPS e anno, quindi pubblicare. Sul telefono toccare «Aggiorna programmi» o riportare l’app in primo piano. Aprire la scheda, disconnettere il telefono e riaprirla. Ripetere dopo «Ritira». La revisione e le modifiche locali sono salvate nella stessa transazione. Lo storico server conserva autore e data. Lo stesso cursore distribuisce le correzioni e i ritiri delle prove. Nell’area Appelli si possono impostare indice, validità e frequenza, richiedere un’acquisizione e correggere una prova. Il processo server si avvia con `python3 backend/fetch_calendar.py` e richiede `SUPABASE_URL` e `SUPABASE_SERVICE_ROLE_KEY`. Un timer del gestore del servizio può invocarlo ogni cinque minuti. L’intervallo iniziale tra acquisizioni è 24 ore. `--preview` consulta le fonti pubbliche anche senza credenziali.

L’importatore visita i dodici cicli e pubblica le prove con intestazione, sessione e identità riconciliate. Le corrispondenze in `calendar-mapping.tsv` sono specifiche per anno e ciclo. Il primo ciclo contiene una restrizione di immatricolazione e un elenco di date senza numerazione: resta in revisione. Anche denominazioni ambigue, date mancanti e note senza data rimangono in revisione. Una fonte vuota o non leggibile conserva la pubblicazione precedente. Gli spostamenti aggiornano la stessa prova. Le sparizioni e le modifiche a una prova corretta manualmente entrano in revisione. Per produrre un’anteprima del programma da una scheda verificata eseguire `python3 catalog/importers/program.py URL --year 2026/27` (richiede pdftotext). Il pannello permette di modificare il testo prima di pubblicarlo.

### Materiali pilota

Nel piano dal 2025/26 aprire Istologia, scegliere «Scarica PDF» sulla scheda ufficiale, attivare la modalità aereo e scegliere «Apri PDF offline». «Rimuovi» libera la copia dal dispositivo. Prima di pubblicare una copia scaricata il client controlla dimensione e SHA-256. Per il piano storico le cartelle degli studenti di Istologia e Anatomia II e la guida di Istologia sono collegamenti solo online. I riferimenti sono in `catalog/data/materials.tsv`. Usi e permessi di redistribuzione dei singoli file Drive restano da accertare. [Drive degli studenti](https://drive.google.com/drive/folders/1DAVrx6wgDvciNngkp7g-b7ZqjiqDL9SI)

Per ripetere le verifiche di pubblicazione, entrare in `backend/test` ed eseguire `npm ci && node publication.mjs`. Il test usa PostgreSQL tramite PGlite e simula l’identità Supabase Auth. Verifica lettura anonima, ruoli, concorrenza sulla revisione, replay, ritiro, recupero, conflitto manuale e storico.


### Esperienze e revisione

Dal fondo della scheda si può scrivere una bozza orale. La compilazione funziona anche senza rete e una chiusura del modulo conserva il testo. Per inviare serve un account Supabase Auth del progetto configurato. La password resta in memoria durante l’invio. Il pannello permette al moderatore di correggere, approvare, rifiutare e ritirare. Le esperienze approvate si leggono offline dopo la sincronizzazione.

Per uno scritto, importare prima la prova nel pannello, selezionarla, scegliere la scadenza e aprire la raccolta. Dopo la sincronizzazione compare «Invia un ricordo dello scritto» accanto alla prova. Ogni bozza ha un UUID. Se la risposta si perde, il server restituisce la ricevuta al nuovo tentativo. La chiusura viene controllata sul server. L’amministratore seleziona i frammenti approvati, pubblica la ricostruzione e può contrassegnarla incompleta. Nella sezione Quesito sceglie la fonte, assegna ID alle opzioni, indica la soluzione e conferma la verifica. Il quesito entra nelle esercitazioni dell’insegnamento dopo l’aggiornamento. Il numero del quesito permette aggiornamenti e ritiri senza duplicati.

Per acquisire i PDF da configurazione editoriale, impostare fonte, anno e frequenza nel pannello, quindi eseguire periodicamente `python3 backend/fetch_programs.py` con le stesse variabili del processo appelli. «Usa anteprima acquisita» riporta il testo nell’editor. Le segnalazioni e il valore importato rimangono separati dalla pubblicazione manuale.
