package com.example.mediquiz

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import com.example.mediquiz.ui.theme.MediQuizTheme
import it.mediquiz.catalog.Updates
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import it.mediquiz.catalog.Practice
import it.mediquiz.catalog.Catalog
import java.io.File

class CatalogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = "catalog-v1.sqlite"
        val file = File(cacheDir, name)
        // Reinstall the packaged revision on launch, including after an app update.
        val temp = File.createTempFile("catalog", ".sqlite", cacheDir)
        try {
            assets.open(name).use { input -> temp.outputStream().use { input.copyTo(it) } }
            check(temp.renameTo(file))
        } finally { temp.delete() }
        val catalog = Catalog(file.path)
        val updates = Updates(File(filesDir, "published-programs.sqlite").path, catalog)
        val preferences = getSharedPreferences("catalog", MODE_PRIVATE)
        setContent {
            MediQuizTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    var revision by remember { mutableLongStateOf(updates.revision()) }
                    var busy by remember { mutableStateOf(false) }
                    var syncMessage by remember { mutableStateOf("") }
                    val sync = {
                        if (!busy && BuildConfig.CATALOG_API.isNotBlank()) {
                            busy = true
                            scope.launch {
                                try { revision = syncPrograms(updates); syncMessage = "Programmi aggiornati · revisione $revision" }
                                catch (e: Exception) { syncMessage = "Aggiornamento non riuscito. Ultima copia disponibile offline." }
                                finally { busy = false }
                            }
                        }
                    }
                    LifecycleResumeEffect(Unit) { sync(); onPauseOrDispose { } }
                    var planId by rememberSaveable { mutableStateOf(preferences.getString("plan", null)) }
                    var year by rememberSaveable(planId) { mutableIntStateOf(0) }
                    var query by rememberSaveable(planId) { mutableStateOf("") }
                    var courseId by rememberSaveable(planId) { mutableStateOf<String?>(null) }
                    var practicing by rememberSaveable { mutableStateOf("") }
                    var formKind by rememberSaveable { mutableStateOf("") }
                    var formProof by rememberSaveable { mutableStateOf("") }
                    val plan = catalog.plans.find { it.id == planId }
                    val sections = remember(planId, year, query) { catalog.sections(planId.orEmpty(), year, query) }
                    val course = remember(planId, courseId) {
                        courseId?.let { id -> catalog.search(planId.orEmpty(), 0, "").find { it.id == id } }
                    }
                    val catalogScroll = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(planId, year, query) { catalogScroll.scrollToItem(0) }
                    if (formKind.isNotEmpty() && plan != null && course != null) {
                        BackHandler { formKind = "" }
                        ContributionForm(plan.id,course,formKind,formProof) { formKind = "" }
                        return@Surface
                    }
                    if (practicing == "area" && course != null && plan != null) {
                        BackHandler { practicing = "" }
                        CourseQuizArea(plan, course, updates.quizBank(plan.id, course.id).size,
                            onBack = { practicing = "" }, onBank = { practicing = it },
                            onInstalled = { route -> startActivity(MainActivity.forExam(this, course.id, route)) })
                        return@Surface
                    }
                    if (practicing.isNotEmpty() && course != null && plan != null) {
                        BackHandler { practicing = "area" }
                        val publicBank = if (practicing == "published") updates.quizBank(plan.id, course.id) else null
                        val store = remember(plan.id, course.id, practicing) {
                            val fixture = publicBank == null
                            Practice(file.path, File(filesDir, course.historyFile(plan.id, fixture)).path,
                                course.id.takeIf { fixture })
                        }
                        PracticeScreen(course.title, store, publicBank) { practicing = "area" }
                        return@Surface
                    }
                    BackHandler(course != null) { courseId = null }
                    LazyColumn(
                        state = if (course == null && plan != null) catalogScroll else androidx.compose.foundation.lazy.rememberLazyListState(),
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (plan == null) {
                            item { Text("Scegli il piano di studi", style = MaterialTheme.typography.headlineMedium) }
                            items(catalog.plans) { choice ->
                                Button(onClick = {
                                    preferences.edit().putString("plan", choice.id).apply()
                                    planId = choice.id
                                }) { Text(choice.title) }
                            }
                        } else if (course == null) {
                            item { Text("Catalogo degli esami", style = MaterialTheme.typography.headlineMedium) }
                            item { TextButton(onClick = { planId = null }) { Text("${plan.title} · Cambia piano") } }
                            item {
                                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                                OutlinedTextField(query, { query = it }, label = { Text("Cerca un esame") },
                                    leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }),
                                    modifier = Modifier.fillMaxWidth())
                            }
                            item { var expanded by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(onClick = { expanded = true }) { Text(if (year == 0) "Tutti gli anni" else "Anno $year") }
                                    DropdownMenu(expanded, { expanded = false }) {
                                        for (i in 0..6) DropdownMenuItem(text = { Text(if (i == 0) "Tutti gli anni" else "Anno $i") },
                                            onClick = { year = i; expanded = false })
                                    }
                                }
                            }
                            if (BuildConfig.CATALOG_API.isNotBlank()) item {
                                TextButton(enabled = !busy, onClick = { sync() }) { Text("Aggiorna programmi e appelli") }
                                if (syncMessage.isNotEmpty()) Text(syncMessage)
                            }
                            if (sections.isEmpty()) item { Text("Nessun esame corrisponde alla ricerca.") }
                            sections.forEach { section ->
                                item(key = section.title) {
                                    Text(section.title, style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                                }
                                items(section.courses, key = { it.id }) { row ->
                                    ElevatedCard(onClick = { courseId = row.id }, modifier = Modifier.fillMaxWidth()) {
                                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(row.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                        }
                                    }
                                }
                            }
                            val activities = catalog.otherActivities(plan.id, year, query)
                            if (activities.isNotEmpty()) item { Text("Altre attività del piano", style = MaterialTheme.typography.titleMedium) }
                            items(activities) { Text(it.displayText) }
                        } else {
                            item { TextButton(onClick = { courseId = null }) { Text("Torna al catalogo") } }
                            item { Text(course.title, style = MaterialTheme.typography.headlineMedium) }
                            item { Text("${plan.title}\nAnno ${course.year} · ${course.schedule}") }
                            item {
                                Button(onClick = { practicing = "area" }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Quiz dell’esame")
                                }
                            }
                            item { SourceButton("Piano ufficiale UniNA (online)", plan.source) }
                            items(course.terms) { term ->
                                val published = remember(course.id, plan.id, term, revision) { updates.program(plan.id, course.id, term) }
                                Text(published.text ?: "Programma offline non disponibile")
                                published.source?.let { SourceButton("Fonte del programma ${if (term.module.isEmpty()) "" else "· modulo ${term.module}"} (online)", it) }
                            }
                            val dates = updates.examDates(plan.id, course.id)
                            if (dates.isEmpty()) item { Text("Appelli · Nessun contenuto pubblicato") }
                            else {
                                item { SourceButton("Appelli · Fonte UniNA (online)", dates.first().source) }
                                items(dates) { date ->
                                    Text(date.displayText)
                                    if (date.kind == "scritto")
                                        TextButton(onClick = { formKind = "scritto"; formProof = date.proof }) { Text(if (updates.openWindow(date.proof) == null) "Bozza dello scritto · raccolta chiusa" else "Invia un ricordo dello scritto") }
                                    if (date.kind == "orale")
                                        TextButton(onClick = { formKind = "orale"; formProof = date.proof }) { Text("Esperienza su questa prova") }
                                }
                            }
                            val materials = updates.materials(plan.id, course.id)
                            if (materials.isEmpty()) item { Text("Materiali · Nessun contenuto pubblicato") }
                            items(materials, key = { it.id }) { MaterialCard(it, ::openSource) }
                            val stories = updates.experiences(plan.id,course.id)
                            if (stories.isEmpty()) item { Text("Esperienze approvate · Nessun contenuto pubblicato") }
                            items(stories) { Text("${it.kind}${if (it.partial) " · incompleta" else ""}\n${it.body}") }
                            item { TextButton(onClick = { formKind = "orale"; formProof = "" }) { Text("Scrivi un’esperienza orale") } }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceButton(label: String, url: String) {
        TextButton(onClick = { openSource(url) }) { Text(label) }
    }

    private fun openSource(url: String) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            try { startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(this, "Browser non disponibile", android.widget.Toast.LENGTH_SHORT).show()
            }
    }
}

@Composable
private fun PracticeScreen(courseTitle: String, practice: Practice, bank: List<it.mediquiz.catalog.PracticeItem>?, back: () -> Unit) {
    var subject by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf(emptyList<it.mediquiz.catalog.PracticeItem>()) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var review by remember { mutableStateOf(false) }
    val question = questions.getOrNull(index)
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = back) { Text("Torna ai quiz") } }
        item { Text(if (bank == null) "$courseTitle · Banca di test" else "$courseTitle · Quiz pubblicati", style = MaterialTheme.typography.headlineSmall) }
        if (bank == null) item { Text("Quesiti storici della repository. Soluzioni prive di revisione scientifica.") }
        if (question != null) {
            item { Text("Domanda ${index + 1} di ${questions.size}\n${question.prompt}") }
            items(question.options) { option ->
                OutlinedButton(modifier = Modifier.testTag("answer-" + option.id), enabled = selected == null, onClick = {
                    if (selected == null) {
                        if (practice.answer(question, option.id)) score++
                        selected = option.id
                    }
                }) { Text(option.label) }
            }
            if (selected != null) item {
                Text("Soluzione registrata: ${question.options.first { it.id == question.correct }.label}")
                Button(onClick = { index++; selected = null }) { Text("Continua") }
            }
        } else {
            if (questions.isNotEmpty()) item { Text("Punteggio: $score su ${questions.size}") }
            item { Text(practice.summary()) }
            if (bank == null) item {
                var open by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { open = true }) { Text(subject.ifEmpty { "Tutti gli argomenti" }) }
                    DropdownMenu(open, { open = false }) {
                        for (topic in listOf("") + practice.subjects) DropdownMenuItem(
                            text = { Text(topic.ifEmpty { "Tutti gli argomenti" }) },
                            onClick = { subject = topic; open = false })
                    }
                }
            }
            if (bank == null || bank.isNotEmpty()) item { Button(onClick = { questions = if (bank == null) practice.draw(subject) else practice.drawPublished(bank); index = 0; score = 0; selected = null }) { Text("Avvia quiz") } }
            item { TextButton(onClick = { review = !review }) { Text("Ripassa gli errori") } }
            if (review) {
                val errors = practice.mistakes()
                if (errors.isEmpty()) item { Text("Nessun errore registrato") }
                items(errors) { Text(it) }
            }
        }
    }
}
