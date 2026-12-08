package it.mediquiz.catalog

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.*

data class Experience(val id: String, val kind: String, val body: String, val partial: Boolean)

data class PublishedProgram(val text: String?, val source: String?)

/** The published overlay and its cursor share a transaction; the bundled seed remains read-only. */
class Updates(private val path: String, private val catalog: Catalog) {
    private fun <T> open(block: (SQLiteConnection) -> T): T {
        val db = BundledSQLiteDriver().open(path)
        try { return block(db) } finally { db.close() }
    }

    init {
        open { db ->
            db.prepare("CREATE TABLE IF NOT EXISTS cursor(id INTEGER PRIMARY KEY CHECK(id=1), revision INTEGER NOT NULL)").use { it.step() }
            db.prepare("INSERT OR IGNORE INTO cursor VALUES(1,-1)").use { it.step() }
            db.prepare("CREATE TABLE IF NOT EXISTS materials(id TEXT PRIMARY KEY,plan TEXT,course TEXT,payload TEXT)").use { it.step() }
            db.prepare("CREATE TABLE IF NOT EXISTS windows(proof TEXT PRIMARY KEY, expires TEXT)").use { it.step() }
            db.prepare("CREATE TABLE IF NOT EXISTS records(id TEXT PRIMARY KEY,plan TEXT,course TEXT,kind TEXT,payload TEXT)").use { it.step() }
            db.prepare("""CREATE TABLE IF NOT EXISTS dates(proof TEXT PRIMARY KEY,plan TEXT,course TEXT,
                session TEXT,number INTEGER,kind TEXT,date TEXT,source TEXT,restriction TEXT,retired INTEGER)""").use { it.step() }
            db.prepare("""CREATE TABLE IF NOT EXISTS programs(plan TEXT,course TEXT,module TEXT,
                body TEXT, source TEXT, retired INTEGER, PRIMARY KEY(plan,course,module))""").use { it.step() }
        }
    }

    fun revision(): Long = open { it.rows("SELECT revision FROM cursor") { row -> row.getLong(0) }.single() }

    @Throws(Exception::class)
    fun apply(response: String) {
        val packet = Json.parseToJsonElement(response).jsonObject
        val next = packet.getValue("revision").jsonPrimitive.long
        val base = packet.getValue("base").jsonPrimitive.long
        val full = packet.getValue("full").jsonPrimitive.boolean
        require(next >= 0)
        open { db ->
            db.prepare("BEGIN IMMEDIATE").use { it.step() }
            try {
                val current = db.rows("SELECT revision FROM cursor") { it.getLong(0) }.single()
                require(current == base && (full || next >= current)) { "Aggiornamento superato" }
                if (full) db.prepare("DELETE FROM programs").use { it.step() }
                if (full) db.prepare("DELETE FROM dates").use { it.step() }
                if (full) db.prepare("DELETE FROM materials").use { it.step() }
                for (value in packet["materials"]?.jsonArray.orEmpty()) {
                    val m = value.jsonObject
                    val id = m.getValue("id").jsonPrimitive.content
                    val sha = m.getValue("sha256").jsonPrimitive.content
                    require(id.matches(Regex("[a-z0-9][a-z0-9_-]{0,80}")))
                    require(m.getValue("url").jsonPrimitive.content.startsWith("https://"))
                    require(sha.isEmpty() || (sha.matches(Regex("[0-9a-f]{64}")) && m.getValue("size").jsonPrimitive.int in 1..67108864))
                    db.prepare("INSERT OR REPLACE INTO materials VALUES(?,?,?,?)").use {
                        it.bindText(1,id); it.bindText(2,m.getValue("plan").jsonPrimitive.content)
                        it.bindText(3,m.getValue("course").jsonPrimitive.content); it.bindText(4,m.toString()); it.step()
                    }
                }
                if (full) db.prepare("DELETE FROM records").use { it.step() }
                for (value in packet["records"]?.jsonArray.orEmpty()) {
                    val record = value.jsonObject
                    val id = record.getValue("id").jsonPrimitive.content
                    if (record.getValue("retired").jsonPrimitive.boolean) {
                        db.prepare("DELETE FROM records WHERE id=?").use { it.bindText(1,id); it.step() }
                    } else {
                        db.prepare("INSERT OR REPLACE INTO records VALUES(?,?,?,?,?)").use {
                            it.bindText(1,id); it.bindText(2,record.getValue("plan").jsonPrimitive.content)
                            it.bindText(3,record.getValue("course").jsonPrimitive.content)
                            it.bindText(4,record.getValue("kind").jsonPrimitive.content)
                            it.bindText(5,record.toString()); it.step()
                        }
                    }
                }
                db.prepare("DELETE FROM windows").use { it.step() }
                for (value in packet["windows"]?.jsonArray.orEmpty()) {
                    val window = value.jsonObject
                    db.prepare("INSERT INTO windows VALUES(?,?)").use {
                        it.bindText(1,window.getValue("proof").jsonPrimitive.content)
                        it.bindText(2,window.getValue("until").jsonPrimitive.content); it.step()
                    }
                }
                for (value in packet["dates"]?.jsonArray.orEmpty()) {
                    val entry = value.jsonObject
                    fun field(key: String) = entry.getValue(key).jsonPrimitive.content
                    val plan = field("plan")
                    val course = field("course")
                    require(catalog.search(plan, 0, "").any { it.id == course })
                    require(field("date").matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && field("source").startsWith("https://"))
                    db.prepare("INSERT OR REPLACE INTO dates VALUES(?,?,?,?,?,?,?,?,?,?)").use {
                        it.bindText(1,field("proof")); it.bindText(2,plan); it.bindText(3,course)
                        it.bindText(4,field("session")); it.bindInt(5,entry.getValue("number").jsonPrimitive.int)
                        it.bindText(6,field("kind")); it.bindText(7,field("date")); it.bindText(8,field("source"))
                        it.bindText(9,field("restriction")); it.bindInt(10,if (entry.getValue("retired").jsonPrimitive.boolean) 1 else 0)
                        it.step()
                    }
                }
                for (value in packet.getValue("changes").jsonArray) {
                    val entry = value.jsonObject
                    fun field(key: String) = entry.getValue(key).jsonPrimitive.content
                    val plan = field("plan")
                    val course = field("course")
                    val module = field("module")
                    val target = catalog.search(plan, 0, "").find { it.id == course }
                    require(target?.terms?.any { it.module == module } == true)
                    val retired = entry.getValue("retired").jsonPrimitive.boolean
                    val source = field("source")
                    val body = field("body")
                    require(retired || (source.startsWith("https://") && body.isNotBlank()))
                    db.prepare("INSERT OR REPLACE INTO programs VALUES(?,?,?,?,?,?)").use {
                        it.bindText(1,plan); it.bindText(2,course); it.bindText(3,module)
                        it.bindText(4,"${field("year")} · ${field("published").take(10)}\n\n$body")
                        it.bindText(5,source); it.bindInt(6, if (retired) 1 else 0)
                        it.step()
                    }
                }
                db.prepare("UPDATE cursor SET revision=? WHERE id=1").use { it.bindLong(1,next); it.step() }
                db.prepare("COMMIT").use { it.step() }
            } catch (failure: Throwable) {
                db.prepare("ROLLBACK").use { it.step() }
                throw failure
            }
        }
    }

    fun materials(plan: String,course: String): List<Material> = open { db ->
        val result = catalog.materials(plan,course).associateBy { it.id }.toMutableMap()
        db.prepare("SELECT id,payload FROM materials WHERE plan=? AND course=?").use {
            it.bindText(1,plan); it.bindText(2,course)
            while (it.step()) {
                val id = it.getText(0)
                val data = Json.parseToJsonElement(it.getText(1)).jsonObject
                fun field(key: String) = data.getValue(key).jsonPrimitive.content
                if (data.getValue("retired").jsonPrimitive.boolean) result.remove(id)
                else result[id] = Material(id,field("title"),field("version"),field("url"),field("sha256"),data.getValue("size").jsonPrimitive.int)
            }
        }
        result.values.sortedBy { it.title }
    }

    fun openWindow(proof: String): String? = open { db ->
        db.prepare("SELECT expires FROM windows WHERE proof=?").use {
            it.bindText(1,proof)
            if (it.step()) it.getText(0) else null
        }
    }

    private fun records(plan: String,course: String): List<JsonObject> = open { db ->
        db.prepare("SELECT payload FROM records WHERE plan=? AND course=? ORDER BY id").use {
            it.bindText(1,plan); it.bindText(2,course)
            buildList { while (it.step()) add(Json.parseToJsonElement(it.getText(0)).jsonObject) }
        }
    }

    fun experiences(plan: String,course: String): List<Experience> = records(plan,course)
        .filter { it.getValue("kind").jsonPrimitive.content != "quiz" }.map {
            Experience(it.getValue("id").jsonPrimitive.content,it.getValue("kind").jsonPrimitive.content,
                it.getValue("body").jsonPrimitive.content,it.getValue("partial").jsonPrimitive.boolean)
        }

    fun quizBank(plan: String,course: String): List<PracticeItem> = records(plan,course)
        .filter { it.getValue("kind").jsonPrimitive.content == "quiz" }.map {
            PracticeItem(it.getValue("id").jsonPrimitive.content,it.getValue("revision").jsonPrimitive.long,
                "",it.getValue("body").jsonPrimitive.content,it.getValue("solution").jsonPrimitive.content,
                it.getValue("options").jsonArray.map { value ->
                    val option = value.jsonObject
                    AnswerOption(option.getValue("id").jsonPrimitive.content,option.getValue("label").jsonPrimitive.content)
                })
        }

    fun examDates(plan: String, course: String): List<ExamDate> = open { db ->
        val dates = catalog.examDates(plan,course).associateBy { it.proof }.toMutableMap()
        db.prepare("SELECT proof,restriction,session,number,kind,date,source,retired FROM dates WHERE plan=? AND course=?").use {
            it.bindText(1,plan); it.bindText(2,course)
            while (it.step()) {
                val key = it.getText(0)
                if (it.getInt(7) == 1) dates.remove(key)
                else dates[key] = ExamDate(key,it.getText(1),it.getText(2),it.getInt(3),it.getText(4),it.getText(5),it.getText(6))
            }
        }
        dates.values.sortedWith(compareBy({ it.date }, { if (it.kind == "scritto") 0 else 1 }))
    }

    fun program(plan: String, course: String, term: Term): PublishedProgram = open { db ->
        db.prepare("SELECT body,source,retired FROM programs WHERE plan=? AND course=? AND module=?").use {
            it.bindText(1,plan); it.bindText(2,course); it.bindText(3,term.module)
            when {
                !it.step() -> PublishedProgram(term.program,term.sheet)
                it.getInt(2) == 1 -> PublishedProgram(null,null)
                else -> PublishedProgram(it.getText(0),it.getText(1))
            }
        }
    }
}
