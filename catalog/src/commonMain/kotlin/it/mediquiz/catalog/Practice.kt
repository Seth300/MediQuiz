package it.mediquiz.catalog

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY

data class AnswerOption(val id: String, val label: String)
data class PracticeItem(val id: String, val revision: Long, val subject: String, val prompt: String,
                        val correct: String, val options: List<AnswerOption>)

class Practice(seed: String, private val history: String) {
    private val items: List<PracticeItem>
    val subjects: List<String> get() = items.map { it.subject }.distinct().sorted()

    init {
        val db = BundledSQLiteDriver().open(seed, SQLITE_OPEN_READONLY)
        try {
            val options = db.rows("SELECT question,id,label FROM options ORDER BY question,id") {
                it.getInt(0) to AnswerOption(it.getInt(1).toString(), it.getText(2))
            }.groupBy({ it.first }, { it.second })
            items = db.rows("SELECT id,revision,subject,prompt,correct FROM quiz WHERE course='au2'") {
                PracticeItem(it.getInt(0).toString(), it.getLong(1), it.getText(2), it.getText(3),
                    it.getInt(4).toString(), options.getValue(it.getInt(0)))
            }
        } finally { db.close() }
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
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                db.execSQL("ROLLBACK")
                throw failure
            }
        }
    }

    private fun <T> personal(block: (SQLiteConnection) -> T): T {
        val connection = BundledSQLiteDriver().open(history)
        try { return block(connection) } finally { connection.close() }
    }

    fun draw(subject: String): List<PracticeItem> =
        items.filter { subject.isEmpty() || it.subject == subject }.shuffled().take(5)

    fun drawPublished(bank: List<PracticeItem>): List<PracticeItem> = bank.shuffled().take(5)

    fun answer(item: PracticeItem, selected: String): Boolean {
        val label = item.options.first { it.id == selected }.label
        personal { db ->
            db.prepare("INSERT INTO attempts(question,revision,subject,prompt,selected,selected_label,correct,correct_label) VALUES(?,?,?,?,?,?,?,?)").use {
                it.bindText(1, item.id)
                it.bindLong(2, item.revision)
                it.bindText(3, item.subject)
                it.bindText(4, item.prompt)
                it.bindText(5, selected)
                it.bindText(6, label)
                it.bindText(7, item.correct)
                it.bindText(8, item.options.first { option -> option.id == item.correct }.label)
                it.step()
            }
        }
        return selected == item.correct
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
