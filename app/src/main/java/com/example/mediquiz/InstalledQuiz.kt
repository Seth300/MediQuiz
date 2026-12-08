package com.example.mediquiz

import androidx.room.withTransaction
import com.example.mediquiz.data.local.AppDatabase
import it.mediquiz.catalog.*

internal suspend fun AppDatabase.installedQuiz(examId: String): InstalledQuiz = withTransaction {
    val versions = questionDao().versionsForExam(examId)
    val bank = versions.filter { it.active }.mapNotNull { q ->
        val answers = q.listOfAnswers
        val correct = answers.indexOf(q.correctAnswer)
        if (correct < 0 || answers.distinct().size != answers.size || answers.size < 2) return@mapNotNull null
        PracticeItem(q.sourceId.toString(), q.id.toLong(), q.subject.name, q.questionText, correct.toString(),
            answers.mapIndexed { i, label -> AnswerOption(i.toString(), label) })
    }
    val stats = statisticsDao().getStatisticsSnapshotForExam(examId)
    val totals = stats?.subjectStats.orEmpty().map { (topic, row) ->
        TopicTotal(topic, row.totalQuestionsAnswered, row.totalCorrectAnswers)
    }
    val errors = incorrectAnswerLogDao().errorsForExam(examId).map { StudyError(it.prompt, it.given, it.solution, "installed/${it.sourceId}") }
    InstalledQuiz(bank, versions.map { it.sourceId.toString() }, totals, stats?.totalQuizzesCompleted ?: 0, errors)
}
