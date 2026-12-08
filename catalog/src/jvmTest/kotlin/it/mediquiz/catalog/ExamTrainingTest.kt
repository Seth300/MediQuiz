package it.mediquiz.catalog

import java.io.File
import java.nio.file.Files
import kotlin.test.*

class ExamTrainingTest {
    @Test fun combinesExistingHistoryAndKeepsRetiredErrorsReviewable() {
        val dir = Files.createTempDirectory("exam-training").toFile()
        try {
            val seed = File("bundle/catalog-v1.sqlite").absolutePath
            val course = Catalog(seed).search("2019", 2, "au2").single()
            fun open() = ExamTraining(seed, dir.path, "2019", course)
            val item = PracticeItem("12", 1, "SNC", "Fixture nuova", "01", listOf(AnswerOption("01","A"), AnswerOption("1","B")))
            for (fixture in listOf(false, true)) {
                val old = Practice(seed, File(dir, course.historyFile("2019", fixture)).path, null)
                old.answer(item, "1")
            }
            val installed = InstalledQuiz(listOf(item), listOf("12", "13"), listOf(TopicTotal("SNC", 10, 7)),
                4, listOf(StudyError("Fixture ritirata","X","Y","installed/13")))
            val training = open()
            val bank = training.bank(listOf(item), installed)
            assertFalse(bank.any { it.id in setOf("fixture/12", "fixture/13") })
            assertTrue(bank.any { it.id == "published/12" })
            assertTrue(bank.any { it.id == "installed/12" })
            assertEquals(3, training.draw(bank, listOf("SNC"), 3).count { it.subject == "SNC" })
            val entry = bank.first { it.id == "installed/12" }
            assertTrue(training.answer(entry, "01", true))
            repeat(2) {
                val reopened = open()
                val stats = reopened.stats(installed)
                assertEquals(13, stats.answered)
                assertEquals(8, stats.correct)
                assertEquals(5, stats.completed)
                assertEquals(3, reopened.errors(installed).size)
                assertTrue(reopened.reviewBank(bank, reopened.errors(installed)).any { it.id == entry.id })
                assertTrue(reopened.reviewBank(emptyList(), reopened.errors(installed)).isEmpty())
            }
            val other = Catalog(seed).search("2019",2,"mei").single()
            assertEquals(0, ExamTraining(seed,dir.path,"2019",other).stats(null).answered)
        } finally { dir.deleteRecursively() }
    }
}
