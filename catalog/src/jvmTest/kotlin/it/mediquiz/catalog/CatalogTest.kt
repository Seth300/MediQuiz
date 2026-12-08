package it.mediquiz.catalog

import java.io.File
import kotlin.test.*

class CatalogTest {
    private val seed = File("bundle/catalog-v1.sqlite").absolutePath
    private val catalog = Catalog(seed)

    @Test fun censusMatchesSixYearsOfEachPlan() {
        val expected = mapOf("2019" to listOf(7,7,7,8,7,5), "2024" to listOf(7,3,6,8,6,4),
            "2025" to listOf(6,4,6,8,6,4))
        assertEquals(expected.keys, catalog.plans.map { it.id }.toSet())
        for ((plan, counts) in expected) {
            assertEquals(counts, (1..6).map { catalog.search(plan, it, "").size })
        }
    }

    @Test fun groupedCatalogKeepsEveryExamAndItsTerms() {
        for (plan in catalog.plans) {
            val groups = catalog.sections(plan.id, 0, "")
            val ids = groups.flatMap { it.courses }.map { it.id }
            assertEquals(catalog.search(plan.id, 0, "").size, ids.size)
            assertEquals(ids.size, ids.distinct().size)
            assertEquals(groups.map { it.year }.sorted(), groups.map { it.year })
        }
        val historical = catalog.sections("2019", 0, "")
        assertEquals(12, historical.size)
        assertEquals(41, historical.sumOf { it.courses.size })
        assertEquals("Anno 2 · Semestre 2", catalog.sections("2019", 2, "mi1").single().title)
        assertEquals("Semestri 1 e 2", catalog.sections("2025", 2, "Anatomia umana 2").single().semesters)
    }

    @Test fun quizAreasUseTheSelectedBankAndPreserveExistingHistoryPaths() {
        val exams = catalog.search("2019", 0, "")
        assertEquals(41, exams.map { it.historyFile("2019", false) }.distinct().size)
        val anatomy = exams.single { it.fixtureCount > 0 }
        assertEquals(254, anatomy.fixtureCount)
        assertEquals("pilot-history.sqlite", anatomy.historyFile("2019", true))
        assertEquals("history-2019-au2.sqlite", anatomy.historyFile("2019", false))
        val history = File.createTempFile("practice", ".sqlite")
        try {
            assertTrue(Practice(seed, history.path, "mei").draw("").isEmpty())
            assertTrue(Practice(seed, history.path, null).draw("").isEmpty())
        } finally { history.delete() }
    }

    @Test fun annualCoursesAndAliases() {
        assertEquals(listOf("1","2"), catalog.search("2025", 2, "Anatomia umana 2").single().terms.map { it.module })
        assertEquals("au2", catalog.search("2019", 2, "anatomia umana 2").single().id)
        assertEquals("mei", catalog.search("2024", 2, "mi1").single().id)
        assertTrue(catalog.search("2019", 1, "anatomia").isEmpty())
    }

    @Test fun programIsOfflineAndBoundToItsPlan() {
        val term = catalog.search("2025",1,"istologia").single().terms.single()
        assertTrue(term.program!!.contains("10) Gastrulazione"))
        assertTrue(term.sheet!!.contains("Scheda"))
        assertNull(catalog.search("2019",2,"istologia").single().terms.single().program)
    }

    @Test fun pairedTestsRetainSessionAndOfflineDates() {
        val dates = catalog.examDates("2025", "istologia")
        assertEquals(18, dates.size)
        assertEquals(listOf("scritto", "orale"), dates.take(2).map { it.kind })
        assertEquals(listOf("2027-01-18", "2027-01-19"), dates.take(2).map { it.date })
        assertTrue(catalog.examDates("2019", "istologia").isEmpty())
    }

    @Test fun calendarCoversReviewedCyclesWithoutMergingAnnualModules() {
        val all = catalog.plans.flatMap { p -> catalog.search(p.id,0,"").flatMap { catalog.examDates(p.id,it.id) } }
        assertEquals(413, all.size)
        assertEquals(413, all.distinctBy { it.proof }.size)
        val anatomy = catalog.examDates("2025","anatomia")
        assertTrue(anatomy.any { "/III/" in it.proof && it.kind == "non specificato" })
        assertTrue(anatomy.any { "/IV/" in it.proof && it.kind == "scritto" })
    }

    @Test fun otherActivitiesStayDistinctFromCourses() {
        assertEquals(listOf(3, 9), catalog.otherActivities("2025", 6, "tesi").map { it.cfu })
        assertEquals("", catalog.otherActivities("2025", 4, "scelta").single().semester)
    }

    @Test fun distinctTextOptionIdsRemainDistinctAfterReopening() {
        val history = File.createTempFile("practice", ".sqlite")
        try {
            val quiz = PracticeItem("fixture", 1, "", "Fixture", "01", listOf(AnswerOption("01","A"),AnswerOption("1","B")))
            assertFalse(Practice(seed,history.path,null).answer(quiz,"1"))
            assertEquals("Risposte corrette: 0 su 1",Practice(seed,history.path,null).summary())
        } finally { history.delete() }
    }

    @Test fun historicPracticePersistsItsOwnAnswerSnapshot() {
        val history = File.createTempFile("practice", ".sqlite")
        try {
            val practice = Practice(seed, history.path, "au2")
            val set = practice.draw("SNC")
            assertTrue(set.isNotEmpty())
            assertTrue(set.all { it.subject == "SNC" })
            assertEquals(set.size, set.distinctBy { it.id }.size)
            val q = set.first()
            assertFalse(practice.answer(q, q.options.first { it.id != q.correct }.id))
            val reopened = Practice(seed, history.path, "au2")
            assertEquals("Risposte corrette: 0 su 1", reopened.summary())
            assertTrue(reopened.mistakes().single().contains(q.prompt))
        } finally { history.delete() }
    }
}
