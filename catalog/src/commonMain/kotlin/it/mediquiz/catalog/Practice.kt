package it.mediquiz.catalog

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY

data class AnswerOption(val id: String, val label: String)
data class PracticeItem(val id: String, val revision: Long, val subject: String, val prompt: String,
                        val correct: String, val options: List<AnswerOption>)

class Practice(seed: String, private val history: String, fixtureCourse: String?) {
    internal val items: List<PracticeItem>
    val subjects: List<String> get() = items.map { it.subject }.distinct().sorted()

    init {
        items = if (fixtureCourse == null) emptyList() else loadFixture(seed, fixtureCourse)
        personal { db ->
            db.execSQL("BEGIN IMMEDIATE")
            try {
                val legacy = db.rows("PRAGMA table_info(attempts)") { it.getText(1) to it.getText(2) }
                    .any { (name, type) -> name == "selected" && type == "INTEGER" }
                if (legacy) db.execSQL("ALTER TABLE attempts RENAME TO old_attempts")
                db.execSQL("""CREATE TABLE IF NOT EXISTS attempts(
                    attempt INTEGER PRIMARY KEY, question TEXT, revision INTEGER, subject TEXT,
                    prompt TEXT, selected TEXT, selected_label TEXT, correct TEXT, correct_label TEXT)""")
                if (legacy) {
                    db.execSQL("""INSERT INTO attempts SELECT attempt,question,revision,subject,prompt,
                        selected,selected_label,correct,correct_label FROM old_attempts""")
                    db.execSQL("DROP TABLE old_attempts")
                }
                if ("finished" !in db.rows("PRAGMA table_info(attempts)") { it.getText(1) }) {
                    db.execSQL("ALTER TABLE attempts ADD COLUMN finished INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                db.execSQL("ROLLBACK")
                throw failure
            }
        }
    }

    private fun loadFixture(seed: String, course: String): List<PracticeItem> {
        val db = BundledSQLiteDriver().open(seed, SQLITE_OPEN_READONLY)
        try {
            return db.prepare("""SELECT q.id,q.revision,q.subject,q.prompt,q.correct,o.id,o.label
                FROM quiz q JOIN options o ON o.question=q.id WHERE q.course=? ORDER BY q.id,o.id""").use { row ->
                row.bindText(1, course)
                val items = mutableListOf<PracticeItem>()
                var options = mutableListOf<AnswerOption>()
                while (row.step()) {
                    val id = row.getInt(0).toString()
                    if (items.lastOrNull()?.id != id) {
                        options = mutableListOf()
                        items.add(PracticeItem(id, row.getLong(1), row.getText(2), row.getText(3),
                            row.getInt(4).toString(), options))
                    }
                    options.add(AnswerOption(row.getInt(5).toString(), row.getText(6)))
                }
                items
            }
        } finally { db.close() }
    }

    private fun <T> personal(block: (SQLiteConnection) -> T): T {
        val connection = BundledSQLiteDriver().open(history)
        try { return block(connection) } finally { connection.close() }
    }

    fun draw(subject: String): List<PracticeItem> =
        items.filter { subject.isEmpty() || it.subject == subject }.shuffled().take(5)

    fun drawPublished(bank: List<PracticeItem>): List<PracticeItem> = bank.shuffled().take(5)

    fun answer(item: PracticeItem, selected: String): Boolean = record(item, selected, false)

    internal fun record(item: PracticeItem, selected: String, finished: Boolean): Boolean {
        val label = item.options.first { it.id == selected }.label
        personal { db ->
            db.prepare("INSERT INTO attempts(question,revision,subject,prompt,selected,selected_label,correct,correct_label,finished) VALUES(?,?,?,?,?,?,?,?,?)").use {
                it.bindText(1, item.id)
                it.bindLong(2, item.revision)
                it.bindText(3, item.subject)
                it.bindText(4, item.prompt)
                it.bindText(5, selected)
                it.bindText(6, label)
                it.bindText(7, item.correct)
                it.bindText(8, item.options.first { option -> option.id == item.correct }.label)
                it.bindInt(9, if (finished) 1 else 0)
                it.step()
            }
        }
        return selected == item.correct
    }

    internal fun topicTotals(): List<TopicTotal> = personal { db ->
        db.rows("SELECT subject,COUNT(*),SUM(correct=selected) FROM attempts GROUP BY subject") {
            TopicTotal(it.getText(0), it.getInt(1), it.getInt(2))
        }
    }

    internal fun completed(): Int = personal { db ->
        db.rows("SELECT COUNT(*) FROM attempts WHERE finished=1") { it.getInt(0) }.single()
    }

    internal fun errors(originalBank: String): List<StudyError> = personal { db ->
        db.rows("SELECT prompt,selected_label,correct_label,question FROM attempts WHERE selected<>correct ORDER BY attempt DESC") {
            val id = it.getText(3)
            val key = if (id.substringBefore('/') in setOf("fixture","installed","published") && '/' in id) id else "$originalBank/$id"
            StudyError(it.getText(0), it.getText(1), it.getText(2), key)
        }
    }

    fun summary(): String = personal { db ->
        db.rows("SELECT COUNT(*),COALESCE(SUM(correct=selected),0) FROM attempts") {
            "Risposte corrette: ${it.getInt(1)} su ${it.getInt(0)}"
        }.single()
    }

    fun mistakes(): List<String> = personal { db ->
        db.rows("SELECT prompt,selected_label,correct_label FROM attempts WHERE selected<>correct ORDER BY attempt DESC") {
            "${it.getText(0)}\nRisposta data: ${it.getText(1)}\nSoluzione registrata: ${it.getText(2)}"
        }
    }
}
