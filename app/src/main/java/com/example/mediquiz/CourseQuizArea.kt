package com.example.mediquiz

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mediquiz.data.model.Exam
import it.mediquiz.catalog.Course
import it.mediquiz.catalog.StudyPlan

@Composable
internal fun CourseQuizArea(
    plan: StudyPlan, course: Course, publishedCount: Int,
    onBack: () -> Unit, onBank: (String) -> Unit, onInstalled: (String) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("Torna alla scheda") } }
        item {
            Text("Quiz dell’esame", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(course.title, style = MaterialTheme.typography.headlineMedium)
            Text("Anno ${course.year} · ${course.schedule}", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Banca pubblicata", style = MaterialTheme.typography.titleMedium)
                    Text(if (publishedCount == 0) "Nessun quesito pubblicato per questo esame." else "Quesiti disponibili: $publishedCount")
                    TextButton(onClick = { onBank("published") }) {
                        Text(if (publishedCount == 0) "Consulta lo storico" else "Esercitati")
                    }
                }
            }
        }
        if (plan.id == "2019" && course.id == "au2") item {
            OutlinedButton(onClick = { onBank("fixture") }) { Text("Quiz offline · banca di test") }
        }
        if (plan.id == "2019" && Exam.fromId(course.id) != null) {
            item { Text("Banca sul dispositivo", style = MaterialTheme.typography.titleMedium) }
            item { Button(onClick = { onInstalled(Routes.QuizScreenRoute) }) { Text("Quiz con i miei filtri") } }
            item { OutlinedButton(onClick = { onInstalled(Routes.AllSubjects) }) { Text("Quiz su tutti gli argomenti") } }
            item { TextButton(onClick = { onInstalled(Routes.SubjectFilterScreenRoute) }) { Text("Argomenti, numero di domande e aggiornamenti") } }
            item { TextButton(onClick = { onInstalled(Routes.StatisticsScreenRoute) }) { Text("Statistiche dell’esame") } }
            item { TextButton(onClick = { onInstalled(Routes.ReviewListScreenRoute) }) { Text("Ripassa gli errori salvati") } }
        }
    }
}
