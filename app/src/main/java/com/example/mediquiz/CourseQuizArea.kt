package com.example.mediquiz

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.mediquiz.data.local.AppDatabase
import com.example.mediquiz.data.model.Exam
import com.example.mediquiz.data.repository.UserPreferencesRepository
import it.mediquiz.catalog.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val runSaver = listSaver<List<PracticeItem>, Bundle>(
    save = { questions -> questions.map { q -> Bundle().apply {
        putStringArray("fields", arrayOf(q.id, q.subject, q.prompt, q.correct))
        putLong("revision", q.revision)
        putStringArray("ids", q.options.map { it.id }.toTypedArray())
        putStringArray("labels", q.options.map { it.label }.toTypedArray())
    } } },
    restore = { bundles -> bundles.map { b ->
        val fields = b.getStringArray("fields")!!
        val options = b.getStringArray("ids")!!.zip(b.getStringArray("labels")!!).map { AnswerOption(it.first,it.second) }
        PracticeItem(fields[0], b.getLong("revision"), fields[1], fields[2], fields[3], options)
    } }
)

@Composable
internal fun CourseQuizArea(plan: StudyPlan, course: Course, training: ExamTraining, published: List<PracticeItem>,
    room: AppDatabase, preferences: UserPreferencesRepository, refresh: suspend () -> Unit, onBack: () -> Unit) {
    val historical = plan.id == "2019" && Exam.fromId(course.id) != null
    val settings = LocalContext.current.getSharedPreferences("quiz-${plan.id}-${course.id}", 0)
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var count by remember { mutableIntStateOf(5) }
    var installed by remember { mutableStateOf<InstalledQuiz?>(null) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(plan.id, course.id) {
        if (historical) installed = room.installedQuiz(course.id)
        selected = settings.getStringSet("topics", null)?.toSet()
            ?: if (historical) preferences.subjectFilters(course.id).first() else emptySet()
        count = settings.getInt("count", if (historical) preferences.selectedCountFlow.first() ?: 5 else 5).coerceIn(1,100)
        ready = true
    }
    val bank = remember(published, installed) { training.bank(published, installed) }
    var screen by rememberSaveable { mutableStateOf("home") }
    var questions by rememberSaveable(stateSaver = runSaver) { mutableStateOf(emptyList<PracticeItem>()) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    val back = { if (screen == "home") onBack() else screen = "home" }
    BackHandler(onBack = back)
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val stats = remember(screen, installed) { if (screen == "stats") training.stats(installed) else null }
    var onlyErrors by rememberSaveable { mutableStateOf(false) }
    val errors = remember(screen, installed) { training.errors(installed) }
    val available = remember(bank, onlyErrors, errors) { if (onlyErrors) training.reviewBank(bank, errors) else bank }
    val topics = remember(available) { available.map(training::topic).distinct().sorted() }
    val filter = selected.intersect(topics.toSet())
    key(screen, if (screen == "run") index else 0) {
        LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TextButton(onClick = back) { Text(if (screen == "home") "Torna alla scheda" else "Torna ai quiz") } }
            item { Text(course.title, style = MaterialTheme.typography.headlineSmall) }
            when (screen) {
                "home" -> {
                    item { Text("Quiz dell’esame", style = MaterialTheme.typography.titleMedium) }
                    if (!ready) item { CircularProgressIndicator() }
                    else {
                        if (questions.isNotEmpty() && index == questions.size) item { Text("Punteggio: $score su ${questions.size}") }
                        if (bank.isEmpty()) item { Text("Nessun quesito pubblicato per questo esame.") }
                        else {
                            item { FilterChip(onlyErrors, onClick = { onlyErrors = !onlyErrors },
                                label = { Text("Solo domande sbagliate") }) }
                            if (available.isEmpty()) item { Text("Nessuna domanda sbagliata disponibile per il quiz.") }
                            item { TextButton(onClick = { screen = "topics" }) { Text("Argomenti · " + if (filter.isEmpty()) "Tutti" else filter.joinToString()) } }
                            item {
                                var open by remember { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { open = true }) { Text("Domande per quiz · $count") }
                                    DropdownMenu(open, { open = false }) {
                                        (listOf(5,10,15,20,30,count).distinct().sorted()).forEach { n ->
                                            DropdownMenuItem(text = { Text("$n") }, onClick = {
                                                count = n; settings.edit().putInt("count", n).apply(); open = false
                                            })
                                        }
                                    }
                                }
                            }
                        }
                        item { Button(enabled = available.isNotEmpty(), onClick = {
                            questions = training.draw(available, filter.toList(), count)
                            index = 0; score = 0; picked = null; confirmed = false; screen = "run"
                        }, modifier = Modifier.fillMaxWidth()) { Text("Avvia quiz") } }
                        item { OutlinedButton(onClick = { screen = "stats" }) { Text("Statistiche") } }
                        item { OutlinedButton(onClick = { screen = "errors" }) { Text("Ripassa gli errori") } }
                        if (historical) item {
                            TextButton(enabled = !syncing, onClick = {
                                syncing = true
                                scope.launch {
                                    try { refresh(); installed = room.installedQuiz(course.id); message = "Domande aggiornate" }
                                    catch (e: Exception) { message = "Aggiornamento non riuscito. Copia offline disponibile." }
                                    finally { syncing = false }
                                }
                            }) { Text("Aggiorna domande installate") }
                            if (message.isNotEmpty()) Text(message)
                        }
                    }
                }
                "topics" -> {
                    item { Text("Scegli gli argomenti", style = MaterialTheme.typography.titleLarge) }
                    item { FilterChip(filter.isEmpty(), onClick = {
                        selected = emptySet(); settings.edit().putStringSet("topics", selected).apply()
                    }, label = { Text("Tutti gli argomenti") }) }
                    items(topics) { t -> FilterChip(t in filter, onClick = {
                        selected = if (t in filter) filter - t else filter + t
                        settings.edit().putStringSet("topics", selected).apply()
                    }, label = { Text(t) }) }
                }
                "stats" -> if (stats != null) {
                    item { Text("Statistiche", style = MaterialTheme.typography.titleLarge) }
                    item { Text("Quiz completati registrati: ${stats.completed}\nRisposte corrette: ${stats.correct} su ${stats.answered}") }
                    items(stats.topics) { Text("${it.topic} · ${it.correct} su ${it.answered}") }
                }
                "errors" -> {
                    item { Text("Ripassa gli errori", style = MaterialTheme.typography.titleLarge) }
                    if (errors.isEmpty()) item { Text("Nessun errore registrato") }
                    items(errors) { error ->
                        var reveal by remember { mutableStateOf(false) }
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                            Text(error.prompt)
                            TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Nascondi risposta" else "Mostra risposta") }
                            if (reveal) Text("Risposta data: ${error.given}\nSoluzione registrata: ${error.solution}")
                        } }
                    }
                }
                "run" -> questions.getOrNull(index)?.let { q ->
                    item {
                        LinearProgressIndicator(progress = { (index + 1f) / questions.size }, modifier = Modifier.fillMaxWidth())
                        Text("Domanda ${index + 1} di ${questions.size}")
                        Text(training.source(q), style = MaterialTheme.typography.bodySmall)
                        Text(q.prompt, style = MaterialTheme.typography.titleLarge)
                    }
                    items(q.options) { option ->
                        FilterChip(
                            selected = picked == option.id, enabled = !confirmed,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("answer-" + option.id),
                            onClick = { picked = option.id }, label = { Text(option.label) }
                        )
                    }
                    if (!confirmed) item {
                        Button(enabled = picked != null, onClick = {
                            if (!confirmed) picked?.let { answer ->
                                if (training.answer(q, answer, index == questions.lastIndex)) score++
                                confirmed = true
                            }
                        }) { Text("Conferma risposta") }
                    } else item {
                        Text(if (picked == q.correct) "Risposta corretta" else "Risposta errata")
                        Text("Soluzione registrata: " + q.options.first { it.id == q.correct }.label)
                        Button(onClick = { index++; picked = null; confirmed = false; if (index == questions.size) screen = "home" }) { Text("Continua") }
                    }
                }
            }
        }
    }
}
