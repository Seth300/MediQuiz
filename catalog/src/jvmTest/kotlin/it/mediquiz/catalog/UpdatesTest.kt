package it.mediquiz.catalog

import java.io.File
import kotlin.test.*

class UpdatesTest {
    @Test fun publicationRollbackWithdrawalAndRestart() {
        val catalog = Catalog(File("bundle/catalog-v1.sqlite").absolutePath)
        val file = File.createTempFile("updates", ".sqlite")
        try {
            val store = Updates(file.path, catalog)
            val term = catalog.search("2025", 1, "istologia").single().terms.single()
            val first = javaClass.getResource("/published-fixture.json")!!.readText()
            store.apply(first)
            assertTrue(store.program("2025","istologia",term).text!!.contains("Fixture di test"))
            val entry = """{"plan":"2025","course":"istologia","module":"","body":"","source":"","year":"","published":"","retired":true}"""
            val withdrawn = """{"revision":2,"base":1,"full":false,"changes":[$entry]}"""
            val invalid = withdrawn.replace("[$entry]", "[$entry,{}]")
            assertFails { store.apply(invalid) }
            assertEquals(1L,store.revision())
            assertNotNull(store.program("2025","istologia",term).text)
            store.apply(withdrawn)
            val offline = Updates(file.path,catalog)
            assertNull(offline.program("2025","istologia",term).text)
            assertEquals(2L,offline.revision())
            assertFails { offline.apply(first) }
        } finally { file.delete() }
    }
}
