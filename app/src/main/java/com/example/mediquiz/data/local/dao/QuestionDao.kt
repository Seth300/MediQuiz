package com.example.mediquiz.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Transaction
import androidx.room.Query
import com.example.mediquiz.data.model.Question
import com.example.mediquiz.data.model.QuestionSubject // Assuming QuestionSubject is still relevant
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {

    @Insert
    suspend fun insertAll(questions: List<Question>)

    @Query("SELECT * FROM questions WHERE active=1")
    fun getAllQuestions(): Flow<List<Question>>

    // Preleva una quantità specifica di domande casuali senza applicare filtri
    @Query("SELECT * FROM questions WHERE active=1 ORDER BY RANDOM() LIMIT :count")
    suspend fun getRandomQuestions(count: Int): List<Question>

    // Preleva una quantità specifica di domande casuali, applicando i filtri
    @Query("SELECT * FROM questions WHERE active=1 AND subject IN (:subjects) ORDER BY RANDOM() LIMIT :count")
    suspend fun getRandomQuestionsFilteredBySubject(count: Int, subjects: Set<String>): List<Question>

    @Query("SELECT * FROM questions WHERE examId=:examId ORDER BY id")
    suspend fun versionsForExam(examId: String): List<Question>

    @Query("SELECT * FROM questions ORDER BY id")
    suspend fun storedVersions(): List<Question>

    @Query("UPDATE questions SET active=0 WHERE active=1")
    suspend fun retirePublished()

    @Query("UPDATE questions SET active=1 WHERE id IN (:ids)")
    suspend fun reactivate(ids: List<Int>)

    @Transaction
    suspend fun publish(incoming: List<Question>) {
        require(incoming.isNotEmpty() && incoming.all { it.id > 0 })
        require(incoming.distinctBy { it.id }.size == incoming.size)
        val stored = storedVersions()
        val bySource = stored.groupBy { it.sourceId }
        val used = stored.mapTo(mutableSetOf()) { it.id }
        var next = minOf(0, stored.minOfOrNull { it.id } ?: 0)
        val existing = mutableListOf<Int>()
        val additions = mutableListOf<Question>()
        for (row in incoming) {
            val same = bySource[row.sourceId]?.find { it.copy(id = row.id, active = true) == row }
            if (same != null) existing.add(same.id)
            else {
                val localId = if (row.id in used) --next else row.id
                additions.add(row.copy(id = localId))
            }
        }
        retirePublished()
        existing.chunked(500).forEach { reactivate(it) }
        insertAll(additions)
    }

    // Seleziona una domanda tramite l'ID
    @Query("SELECT * FROM questions WHERE id = :id")
    fun getQuestionById(id: Int): Flow<Question?>

    // Selezione multipla tramite id
    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    fun getQuestionsByIds(ids: List<Int>): Flow<List<Question>>

    @Query("SELECT COUNT(*) FROM questions WHERE active=1")
    suspend fun count(): Int
    //I metodi successivi ripetono i precedenti filtrando in base all'esame
    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId")
    fun getQuestionsForExam(examId: String): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId AND subject = :subject")
    fun getQuestionsForExamAndSubject(examId: String, subject: QuestionSubject): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE examId = :examId AND id IN (:ids)")
    fun getQuestionsByIdsAndExam(examId: String, ids: List<Int>): Flow<List<Question>>
    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId AND id IN (:ids) LIMIT :count")
    fun getQuestionsByIdsAndExamAndCount(examId: String, ids: List<Int>,count: Int): Flow<List<Question>>

    @Query("SELECT DISTINCT subject FROM questions WHERE active=1 AND examId = :examId")
    fun getSubjectsForExam(examId: String): Flow<List<QuestionSubject>>

    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId AND subject IN (:selectedSubjects)")
    fun getQuestionsForExamWithSelectedSubjects(examId: String, selectedSubjects: List<QuestionSubject>): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId ORDER BY RANDOM() LIMIT :count")
    suspend fun getRandomQuestionsForExam(examId: String, count: Int): List<Question>

    @Query("SELECT * FROM questions WHERE active=1 AND examId = :examId AND subject IN (:subjects) ORDER BY RANDOM() LIMIT :count")
    suspend fun getRandomQuestionsForExamFilteredBySubject(examId: String, count: Int, subjects: Set<String>): List<Question>

    @Query("DELETE FROM questions WHERE active=1 AND examId = :examId")
    suspend fun deleteQuestionsForExam(examId: String)
}
