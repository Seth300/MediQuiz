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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import it.mediquiz.catalog.Updates
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import it.mediquiz.catalog.Practice
import it.mediquiz.catalog.Catalog
import java.io.File

@dagger.hilt.android.AndroidEntryPoint
class CatalogActivity : ComponentActivity() {
    @javax.inject.Inject lateinit var room: com.example.mediquiz.data.local.AppDatabase
    @javax.inject.Inject lateinit var questionRepository: com.example.mediquiz.data.repository.QuestionRepository
    @javax.inject.Inject lateinit var quizPreferences: com.example.mediquiz.data.repository.UserPreferencesRepository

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
            MaterialTheme(colorScheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFA0DBC2)) else lightColorScheme(primary = Color(0xFF005949), surface = Color(0xFFFBFCF8), primaryContainer = Color(0xFFDFF1E8))) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    var revision by remember { mutableLongStateOf(updates.revision()) }
                    var busy by remember { mutableStateOf(false) }
                    var syncMessage by remember { mutableStateOf("") }
                    val sync = {
                        if (!busy && BuildConfig.CATALOG_API.isNotBlank()) {
                            busy = true
                            scope.launch {
                                try { revision = syncPrograms(updates); preferences.edit().putLong("syncTime", System.currentTimeMillis()).apply(); syncMessage = "Copia aggiornata · revisione $revision" }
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
                    var section by rememberSaveable(courseId) { mutableStateOf("") }
                    if (formKind.isNotEmpty() && plan != null && course != null) {
                        BackHandler { formKind = "" }
                        ContributionForm(plan.id, course, formKind, formProof, updates.openWindow(formProof)) { formKind = "" }
                        return@Surface
                    }
                    if (practicing.isNotEmpty() && course != null && plan != null) {
                        val training = remember(plan.id, course.id) {
                            it.mediquiz.catalog.ExamTraining(file.path, filesDir.path, plan.id, course)
                        }
                        val published = remember(plan.id, course.id, revision) { updates.quizBank(plan.id, course.id) }
                        CourseQuizArea(plan, course, training, published, room, quizPreferences,
                            refresh = questionRepository::refreshQuestionsFromRemoteSource,
                            onBack = { practicing = "" })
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
                                TextButton(enabled = !busy, onClick = { sync() }) { Text(if (busy) "Aggiornamento in corso…" else "Aggiorna programmi e appelli") }
                                if (syncMessage.isNotEmpty()) Text(syncMessage)
                                val last = preferences.getLong("syncTime", 0)
                                if (last > 0) Text("Ultimo aggiornamento · " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last)), style = MaterialTheme.typography.bodySmall)
                            }
                            if (sections.isEmpty() && catalog.otherActivities(plan.id, year, query).isEmpty()) item {
                                Text("Nessun esame corrisponde alla ricerca.")
                                TextButton(onClick = { query = ""; year = 0 }) { Text("Azzera filtri") }
                            }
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
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Anno ${course.year} · ${course.schedule}")
                                        Text(course.title, style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif)
                                        Text(plan.title, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            val dates = updates.examDates(plan.id, course.id)
                            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).apply {
                                timeZone = java.util.TimeZone.getTimeZone("Europe/Rome")
                            }.format(java.util.Date())
                            val upcoming = dates.filter { it.date >= today }
                            val next = upcoming.firstOrNull()
                            item {
                                Text("Prossimo appello", style = MaterialTheme.typography.titleLarge)
                                if (next == null) Text("Nessuna data futura pubblicata.")
                                else {
                                    upcoming.filter { it.sittingID == next.sittingID }.forEach { Text(it.displayText) }
                                    SourceButton("Fonte del prossimo appello (online)", next.source)
                                }
                            }
                            item {
                                Button(onClick = { practicing = "area" }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Quiz dell’esame")
                                }
                            }
                            item { SourceButton("Piano ufficiale UniNA (online)", plan.source) }
                            item { SectionButton("Programma", section == "Programma") { section = if (section == "Programma") "" else "Programma" } }
                            if (section == "Programma") {
                                items(course.terms) { term ->
                                    val published = remember(course.id, plan.id, term, revision) { updates.program(plan.id, course.id, term) }
                                    Text(published.text ?: "Programma offline non disponibile")
                                    published.source?.let { SourceButton("Fonte del programma ${if (term.module.isEmpty()) "" else "· modulo ${term.module}"} (online)", it) }
                                }
                            }
                            item { SectionButton("Tutti gli appelli", section == "Tutti gli appelli") { section = if (section == "Tutti gli appelli") "" else "Tutti gli appelli" } }
                            if (section == "Tutti gli appelli") {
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
                            }
                            item { SectionButton("Materiali", section == "Materiali") { section = if (section == "Materiali") "" else "Materiali" } }
                            if (section == "Materiali") {
                                val materials = updates.materials(plan.id, course.id)
                                if (materials.isEmpty()) item { Text("Materiali · Nessun contenuto pubblicato") }
                                items(materials, key = { it.id }) { MaterialCard(it, ::openSource) }
                            }
                            item { SectionButton("Esperienze", section == "Esperienze") { section = if (section == "Esperienze") "" else "Esperienze" } }
                            if (section == "Esperienze") {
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
    }

    @Composable
    private fun SectionButton(title: String, expanded: Boolean, toggle: () -> Unit) {
        OutlinedButton(onClick = toggle, modifier = Modifier.fillMaxWidth()) {
            Text(title, modifier = Modifier.weight(1f))
            Text(if (expanded) "Chiudi" else "Apri")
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
