package it.mediquiz.catalog

data class TopicTotal(val topic: String, val answered: Int, val correct: Int)
data class StudyError(val prompt: String, val given: String, val solution: String, val questionId: String)
data class ExamStats(val topics: List<TopicTotal>, val completed: Int) {
    val answered: Int get() = topics.sumOf { it.answered }
    val correct: Int get() = topics.sumOf { it.correct }
}

/** Room contributes its original totals and answer snapshots without copying them into personal history. */
data class InstalledQuiz(val bank: List<PracticeItem>, val sourceIds: List<String>,
    val totals: List<TopicTotal>, val completed: Int, val errors: List<StudyError>)

class ExamTraining(seed: String, folder: String, plan: String, course: Course) {
    private val current = Practice(seed, "$folder/${course.historyFile(plan, false)}", null)
    private val pilot = Practice(seed, "$folder/${course.historyFile(plan, true)}", course.id.takeIf { course.fixtureCount > 0 })

    fun bank(published: List<PracticeItem>, installed: InstalledQuiz?): List<PracticeItem> {
        val known = installed?.sourceIds.orEmpty().toSet()
        return buildList {
            addAll(published.map { it.copy(id = "published/${it.id}") })
            addAll(installed?.bank.orEmpty().map { it.copy(id = "installed/${it.id}") })
            addAll(pilot.items.filter { it.id !in known }.map { it.copy(id = "fixture/${it.id}") })
        }
    }

    fun source(item: PracticeItem): String = when (item.id.substringBefore('/')) {
        "fixture" -> "Fixture di test · soluzione senza revisione scientifica"
        "installed" -> "Banca storica Android · soluzione registrata"
        else -> "Quesito pubblicato"
    }

    fun topic(item: PracticeItem): String = item.subject.ifBlank { "Senza argomento" }

    fun reviewBank(bank: List<PracticeItem>, errors: List<StudyError>): List<PracticeItem> {
        fun origin(id: String) = if (id.startsWith("installed/")) "fixture/" + id.substringAfter('/') else id
        val known = errors.map { Triple(origin(it.questionId), it.prompt, it.solution) }.toSet()
        return bank.filter { item ->
            val solution = item.options.first { it.id == item.correct }.label
            Triple(origin(item.id), item.prompt, solution) in known
        }
    }

    fun draw(bank: List<PracticeItem>, selected: List<String>, count: Int): List<PracticeItem> =
        bank.filter { selected.isEmpty() || topic(it) in selected }.shuffled().take(count.coerceAtLeast(0))

    fun answer(item: PracticeItem, selected: String, last: Boolean): Boolean = current.record(item, selected, last)

    fun stats(installed: InstalledQuiz?): ExamStats {
        val rows = current.topicTotals() + pilot.topicTotals() + installed?.totals.orEmpty()
        val totals = rows.groupBy { it.topic.ifBlank { "Senza argomento" } }
            .entries.sortedBy { it.key }.map { (topic, values) ->
                TopicTotal(topic, values.sumOf { it.answered }, values.sumOf { it.correct })
            }
        return ExamStats(totals, current.completed() + (installed?.completed ?: 0))
    }

    fun errors(installed: InstalledQuiz?): List<StudyError> =
        current.errors("published") + pilot.errors("fixture") + installed?.errors.orEmpty()
}
