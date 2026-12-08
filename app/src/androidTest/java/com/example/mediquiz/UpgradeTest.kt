package com.example.mediquiz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.mediquiz.data.local.AppDatabase
import com.example.mediquiz.data.local.MIGRATION_7_8
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class UpgradeTest {
    @Test fun populatedV7RetainsAttemptsAcrossCorrectionAndWithdrawal() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "upgrade-${UUID.randomUUID()}"
        ctx.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("""CREATE TABLE questions(id INTEGER NOT NULL PRIMARY KEY,questionText TEXT NOT NULL,
                examId TEXT NOT NULL,listOfAnswers TEXT NOT NULL,correctAnswer TEXT NOT NULL,subject TEXT NOT NULL)""")
            db.execSQL("""CREATE TABLE incorrect_answer_log(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                questionId INTEGER NOT NULL,userAnswer TEXT NOT NULL,timestamp INTEGER NOT NULL,
                FOREIGN KEY(questionId) REFERENCES questions(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            db.execSQL("CREATE INDEX index_incorrect_answer_log_questionId ON incorrect_answer_log(questionId)")
            db.execSQL("CREATE TABLE quiz_statistics(examId TEXT NOT NULL PRIMARY KEY,totalQuizzesCompleted INTEGER NOT NULL,subjectStats TEXT NOT NULL)")
            db.execSQL("""INSERT INTO questions VALUES(1,'Fixture domanda','au2','A","B','A','SNC')""")
            db.execSQL("INSERT INTO quiz_statistics VALUES('au2',3,'{}')")
            db.execSQL("INSERT INTO incorrect_answer_log VALUES(1,1,'B',1)")
            db.execSQL("""INSERT INTO quiz_statistics VALUES('mi1',1,'{"MICROBIOLOGY":{"totalQuestionsAnswered":3,"totalCorrectAnswers":2}}')""")
            db.execSQL("""INSERT INTO quiz_statistics VALUES('mei',2,'{"MICROBIOLOGY":{"totalQuestionsAnswered":4,"totalCorrectAnswers":3}}')""")
            db.version = 7
        }
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_7_8).build()
        try {
            val dao = room.questionDao()
            val old = dao.storedVersions().single()
            val new = old.copy(correctAnswer = "B")
            dao.publish(listOf(new))
            dao.publish(listOf(new))
            val current = dao.getRandomQuestionsForExam("au2",10).single()
            assertNotEquals(old.id,current.id)
            assertEquals("B", current.correctAnswer)
            dao.publish(listOf(new.copy(id = 2, sourceId = 2)))
            assertEquals(2, dao.getRandomQuestionsForExam("au2",10).single().id)
            val db = room.openHelper.readableDatabase
            db.query("SELECT correctAnswer FROM questions JOIN incorrect_answer_log ON questions.id=questionId").use {
                assertTrue(it.moveToFirst()); assertEquals("A",it.getString(0))
            }
            db.query("SELECT totalQuizzesCompleted FROM quiz_statistics WHERE examId='au2'").use {
                assertTrue(it.moveToFirst()); assertEquals(3,it.getInt(0))
            }
            db.query("SELECT totalQuizzesCompleted,subjectStats FROM quiz_statistics WHERE examId='mei'").use {
                assertTrue(it.moveToFirst())
                assertEquals(3,it.getInt(0))
                val sum = org.json.JSONObject(it.getString(1)).getJSONObject("MICROBIOLOGY")
                assertEquals(7,sum.getInt("totalQuestionsAnswered"))
                assertEquals(5,sum.getInt("totalCorrectAnswers"))
            }
        } finally { room.close(); ctx.deleteDatabase(name) }
    }
}
