package com.example.mediquiz.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mediquiz.data.model.SubjectStatDetail
import com.example.mediquiz.data.repository.StatisticsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject


@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val statisticsRepository: StatisticsRepository,
    state: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val examId = com.example.mediquiz.data.model.Exam.fromScreen(state).id
    val statistics = statisticsRepository.getStatistics(examId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    fun getTotalQuizzesCompleted(): Int {
        return statistics.value?.totalQuizzesCompleted ?: 0
    }

    fun getSubjectStatsMap(): Map<String, SubjectStatDetail> {
        return statistics.value?.subjectStats ?: emptyMap()
    }

    fun getOverallCorrectAnswers(): Int {
        return statistics.value?.subjectStats?.values?.sumOf { it.totalCorrectAnswers } ?: 0
    }

    fun getOverallQuestionsAnswered(): Int {
        return statistics.value?.subjectStats?.values?.sumOf { it.totalQuestionsAnswered } ?: 0
    }
}
