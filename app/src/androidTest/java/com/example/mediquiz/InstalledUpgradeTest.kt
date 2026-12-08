package com.example.mediquiz

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import org.junit.Rule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mediquiz.data.local.AppDatabase
import com.example.mediquiz.data.local.MIGRATION_7_8
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class InstalledUpgradeTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test fun previousApkDataSurvivesInstallReplace() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("installedUpgrade") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context,AppDatabase::class.java,"quiz_database").addMigrations(MIGRATION_7_8).build()
        try {
            val db = room.openHelper.readableDatabase
            db.query("SELECT totalQuizzesCompleted FROM quiz_statistics WHERE examId='au2'").use {
                assertTrue(it.moveToFirst()); assertEquals(7,it.getInt(0))
            }
            db.query("SELECT questionText FROM questions JOIN incorrect_answer_log ON questions.id=questionId WHERE userAnswer='fixture B'").use {
                assertTrue(it.moveToFirst()); assertEquals("Fixture aggiornamento",it.getString(0))
            }
            kotlinx.coroutines.runBlocking {
                val snapshot = room.installedQuiz("au2")
                assertEquals(7, snapshot.completed)
                assertTrue(snapshot.errors.any { it.prompt == "Fixture aggiornamento" && it.given == "fixture B" })
                assertTrue(room.installedQuiz("mei").errors.isEmpty())
            }
        } finally { room.close() }

        val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        val oldPlan = prefs.getString("plan", null)
        try {
            ActivityScenario.launch(CatalogActivity::class.java).use {
                app.onNodeWithText("Immatricolati dal 2019/20 al 2023/24").performClick()
                val search = app.onNode(hasSetTextAction())
                search.performClick()
                search.performTextReplacement("au2")
                search.performImeAction()
                val list = app.onNode(hasScrollAction() and !hasSetTextAction())
                fun tap(label: String) {
                    list.performScrollToNode(hasText(label))
                    app.onNodeWithText(label).performClick()
                }
                tap("Anatomia umana II")
                tap("Quiz dell’esame")
                app.waitUntil(10000) { app.onAllNodesWithText("Avvia quiz").fetchSemanticsNodes().isNotEmpty() }
                tap("Statistiche")
                app.onNodeWithText("Quiz completati registrati: 7", substring = true).assertExists()
                tap("Torna ai quiz")
                tap("Ripassa gli errori")
                app.onNodeWithText("Fixture aggiornamento").assertExists()
                tap("Mostra risposta")
                app.onNodeWithText("Risposta data: fixture B", substring = true).assertExists()
                app.onNodeWithText("Soluzione registrata: fixture A", substring = true).assertExists()
                tap("Torna ai quiz")
                tap("Solo domande sbagliate")
                tap("Avvia quiz")
                app.onNodeWithText("Fixture aggiornamento").assertExists()
                app.onNodeWithText("Domanda 1 di 1").assertExists()
            }
        } finally {
            prefs.edit().putString("plan", oldPlan).commit()
        }
    }
}
