package it.mediquiz.catalog

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY

data class Material(val id: String, val title: String, val version: String, val url: String, val sha256: String, val size: Int) {
    val downloadable: Boolean get() = sha256.isNotEmpty()
    val filename: String get() = "$id-$sha256.pdf"
}

data class ExamDate(val proof: String, val restriction: String, val session: String, val number: Int, val kind: String, val date: String, val source: String) {
    val sittingID: String get() = proof.substringBeforeLast('/')
    val displayText: String get() = listOf("$session · $number° appello · $kind · $date", restriction).filter { it.isNotBlank() }.joinToString("\n")
}

data class PlanActivity(val year: Int, val semester: String, val title: String, val cfu: Int) {
    val displayText: String get() = listOfNotNull("Anno $year", semester.takeIf { it.isNotEmpty() }?.let { "semestre $it" }, "$title ($cfu CFU)").joinToString(" · ")
}

data class StudyPlan(val id: String, val title: String, val source: String)
data class Term(val semester: Int, val module: String, val sheet: String?, val program: String?)
data class Course(val id: String, val title: String, val year: Int, val terms: List<Term>, val fixtureCount: Int) {
    fun historyFile(plan: String, fixture: Boolean): String = when {
        !fixture -> "history-$plan-$id.sqlite"
        plan == "2019" && id == "au2" -> "pilot-history.sqlite"
        else -> "fixture-$plan-$id.sqlite"
    }

    val schedule: String get() = terms.joinToString(" · ") {
        if (it.module.isEmpty()) "Semestre ${it.semester}" else "Modulo ${it.module}, semestre ${it.semester}"
    }
}

data class CourseSection(val year: Int, val semesters: String, val courses: List<Course>) {
    val title: String get() = "Anno $year · $semesters"
}

internal fun <T> SQLiteConnection.rows(sql: String, read: (SQLiteStatement) -> T): List<T> {
    val statement = prepare(sql)
    try {
        return buildList { while (statement.step()) add(read(statement)) }
    } finally { statement.close() }
}

class Catalog(path: String) {
    val plans: List<StudyPlan>
    private val materials: Map<Pair<String,String>,List<Material>>
    private val dates: Map<Pair<String,String>, List<ExamDate>>
    private val activities: Map<String, List<PlanActivity>>
    private val byPlan: Map<String, List<Course>>
    private val aliases: Map<String, String>

    init {
        val db = BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY)
        try {
            plans = db.rows("SELECT id,title,source FROM plans ORDER BY id DESC") {
                StudyPlan(it.getText(0), it.getText(1), it.getText(2))
            }
            materials = db.rows("SELECT plan,course,id,title,version,url,sha256,size FROM materials ORDER BY title") {
                (it.getText(0) to it.getText(1)) to Material(it.getText(2),it.getText(3),it.getText(4),it.getText(5),it.getText(6),it.getInt(7))
            }.groupBy({ it.first }, { it.second })
            dates = db.rows("SELECT plan,course,session,number,kind,date,source,sitting FROM dates ORDER BY date") {
                (it.getText(0) to it.getText(1)) to ExamDate(it.getText(7) + "/" + it.getText(4), "", it.getText(2), it.getInt(3), it.getText(4), it.getText(5), it.getText(6))
            }.groupBy({ it.first }, { it.second })
            activities = db.rows("SELECT plan,year,semester,title,cfu FROM activities ORDER BY year,semester,title") {
                it.getText(0) to PlanActivity(it.getInt(1), it.getText(2), it.getText(3), it.getInt(4))
            }.groupBy({ it.first }, { it.second })
            aliases = db.rows("SELECT alias,course FROM aliases") { it.getText(0) to it.getText(1) }.toMap()
            val parts = db.rows("""
                SELECT p.plan,c.id,c.title,p.year,p.semester,p.module,s.source,g.academic_year,g.acquired,g.body,
                    CASE WHEN p.plan='2019' THEN (SELECT COUNT(*) FROM quiz q WHERE q.course=c.id) ELSE 0 END
                FROM placements p JOIN courses c ON c.id=p.course
                LEFT JOIN sheets s USING(plan,course,module)
                LEFT JOIN programs g USING(plan,course,module)
                ORDER BY p.year,c.title,p.semester
            """.trimIndent()) {
                val program = if (it.isNull(9)) null else "${it.getText(7)} · UniNA · ${it.getText(8)}\n\n${it.getText(9)}"
                val term = Term(it.getInt(4), it.getText(5), if (it.isNull(6)) null else it.getText(6), program)
                it.getText(0) to Course(it.getText(1), it.getText(2), it.getInt(3), listOf(term), it.getInt(10))
            }
            byPlan = parts.groupBy({ it.first }, { it.second }).mapValues { (_, rows) ->
                rows.groupBy { it.id }.values.map { group ->
                    group.first().copy(terms = group.flatMap { it.terms })
                }
            }
        } finally { db.close() }
    }

    fun materials(plan: String, course: String): List<Material> = materials[plan to course].orEmpty()

    fun examDates(plan: String, course: String): List<ExamDate> = dates[plan to course].orEmpty()

    fun otherActivities(plan: String, year: Int, query: String): List<PlanActivity> =
        activities[plan].orEmpty().filter {
            (year == 0 || it.year == year) && it.title.contains(query.trim(), ignoreCase = true)
        }

    fun sections(plan: String, year: Int, query: String): List<CourseSection> =
        search(plan, year, query).groupBy { course ->
            course.year to course.terms.map { it.semester }.distinct().sorted()
        }.entries.sortedWith(compareBy({ it.key.first }, { it.key.second.first() }, { it.key.second.size }))
            .map { (key, courses) ->
                val semesters = key.second
                val label = if (semesters.size == 1) "Semestre ${semesters.single()}"
                    else "Semestri ${semesters.joinToString(" e ")}"
                CourseSection(key.first, label, courses)
            }

    fun search(plan: String, year: Int, query: String): List<Course> {
        val text = query.trim().lowercase()
        val words = text.replace(Regex("\\b2\\b"), "ii").replace(Regex("\\b1\\b"), "i")
        return byPlan[plan].orEmpty().filter {
            (year == 0 || it.year == year) &&
                (it.title.lowercase().contains(words) || aliases[text] == it.id ||
                    it.terms.any { term -> term.module.isNotEmpty() &&
                        ("${it.title} ${term.module}".lowercase().contains(text) ||
                         "${it.title} modulo ${term.module}".lowercase().contains(text)) })
        }
    }
}
