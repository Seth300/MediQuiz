package com.example.mediquiz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mediquiz.data.local.AppDatabase
import com.example.mediquiz.data.local.MIGRATION_7_8
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class InstalledUpgradeTest {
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
    }
}
