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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        val practice by lazy { Practice(file.path, File(filesDir, "pilot-history.sqlite").path) }
        val preferences = getSharedPreferences("catalog", MODE_PRIVATE)
        setContent {
            MaterialTheme {
                var planId by rememberSaveable { mutableStateOf(preferences.getString("plan", null)) }
                var year by rememberSaveable(planId) { mutableIntStateOf(0) }
                var query by rememberSaveable(planId) { mutableStateOf("") }
                var courseId by rememberSaveable(planId) { mutableStateOf<String?>(null) }
                var practicing by rememberSaveable { mutableStateOf(false) }
                val plan = catalog.plans.find { it.id == planId }
                val matches = catalog.search(planId.orEmpty(), year, query)
                val course = matches.find { it.id == courseId }
                if (practicing) {
                    BackHandler { practicing = false }
                    PracticeScreen(practice) { practicing = false }
                    return@MaterialTheme
                }
                BackHandler(course != null) { courseId = null }
                LazyColumn(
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
                        item { OutlinedTextField(query, { query = it }, label = { Text("Cerca un esame") }, singleLine = true) }
                        item { var expanded by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { expanded = true }) { Text(if (year == 0) "Tutti gli anni" else "Anno $year") }
                                DropdownMenu(expanded, { expanded = false }) {
                                    for (i in 0..6) DropdownMenuItem(text = { Text(if (i == 0) "Tutti gli anni" else "Anno $i") },
                                        onClick = { year = i; expanded = false })
                                }
                            }
                        }
                        if (matches.isEmpty()) item { Text("Nessun esame corrisponde alla ricerca.") }
                        items(matches, key = { it.id }) { row ->
                            OutlinedButton(onClick = { courseId = row.id }, modifier = Modifier.fillMaxWidth()) {
                                Text("Anno ${row.year} · ${row.title}")
                            }
                        }
                        val activities = catalog.otherActivities(plan.id, year, query)
                        if (activities.isNotEmpty()) item { Text("Altre attività del piano", style = MaterialTheme.typography.titleMedium) }
                        items(activities) { Text(it.displayText) }
                        item { TextButton(onClick = { startActivity(Intent(this@CatalogActivity, MainActivity::class.java)) }) {
                            Text("Apri l’area quiz e statistiche Android")
                        } }
                    } else {
                        item { TextButton(onClick = { courseId = null }) { Text("Torna al catalogo") } }
                        item { Text(course.title, style = MaterialTheme.typography.headlineMedium) }
                        item { Text("${plan.title}\nAnno ${course.year} · ${course.schedule}") }
                        item { SourceButton("Piano ufficiale UniNA (online)", plan.source) }
                        items(course.terms) { term ->
                            Text(term.program ?: "Programma offline non disponibile")
                            term.sheet?.let { SourceButton("Scheda UniNA 2026/27 ${if (term.module.isEmpty()) "" else "· modulo ${term.module}"} (online)", it) }
                        }
                        if (course.id == "au2") item { Button(onClick = { practicing = true }) { Text("Quiz offline · banca di test") } }
                        else item { Text("Quiz · Nessun quesito pubblicato") }
                        items(listOf("Appelli", "Materiali", "Esperienze approvate")) { Text("$it · Nessun contenuto pubblicato") }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceButton(label: String, url: String) {
        TextButton(onClick = {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            try { startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(this, "Browser non disponibile", android.widget.Toast.LENGTH_SHORT).show()
            }
        }) { Text(label) }
    }
}

@Composable
private fun PracticeScreen(practice: Practice, back: () -> Unit) {
    var subject by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf(emptyList<it.mediquiz.catalog.PracticeItem>()) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var review by remember { mutableStateOf(false) }
    val question = questions.getOrNull(index)
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = back) { Text("Torna alla scheda") } }
        item { Text("Anatomia umana II · Banca di test", style = MaterialTheme.typography.headlineSmall) }
        item { Text("Quesiti storici della repository. Soluzioni prive di revisione scientifica.") }
        if (question != null) {
            item { Text("Domanda ${index + 1} di ${questions.size}\n${question.prompt}") }
            items(question.options) { option ->
                OutlinedButton(enabled = selected == null, onClick = {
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
            item {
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
            item { Button(onClick = { questions = practice.draw(subject); index = 0; score = 0; selected = null }) { Text("Avvia quiz") } }
            item { TextButton(onClick = { review = !review }) { Text("Ripassa gli errori") } }
            if (review) {
                val errors = practice.mistakes()
                if (errors.isEmpty()) item { Text("Nessun errore registrato") }
                items(errors) { Text(it) }
            }
        }
    }
}
