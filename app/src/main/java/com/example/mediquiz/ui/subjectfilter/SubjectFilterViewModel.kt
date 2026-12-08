package com.example.mediquiz.ui.subjectfilter

import android.util.Log
import androidx.lifecycle.ViewModel
import com.example.mediquiz.data.model.Exam
import com.example.mediquiz.data.model.QuestionSubject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject


data class SubjectFilterUiState(
    val allSubjects: List<QuestionSubject> = emptyList(),
    val selectedSubjects: Set<QuestionSubject> = emptySet(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val currentExam: Exam? = null
)

@HiltViewModel
class SubjectFilterViewModel @Inject constructor(
    state: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val exam = Exam.fromScreen(state)
    private val _uiState = MutableStateFlow(SubjectFilterUiState(currentExam = exam, allSubjects = exam.subjects))
    val uiState: StateFlow<SubjectFilterUiState> = _uiState.asStateFlow()

    private val TAG = "SubjectFilterViewModel"

    fun toggleSubjectSelection(subject: QuestionSubject) {
        _uiState.update { currentState ->
            if (currentState.currentExam?.subjects?.contains(subject) == true) {
                val newSelectedSubjects = currentState.selectedSubjects.toMutableSet()
                if (newSelectedSubjects.contains(subject)) {
                    newSelectedSubjects.remove(subject)
                } else {
                    newSelectedSubjects.add(subject)
                }
                currentState.copy(selectedSubjects = newSelectedSubjects)
            } else {
                Log.w(TAG, "Attempted to toggle subject ($subject) not in current exam (${currentState.currentExam?.id}) subjects.")
                currentState
            }
        }
    }

    fun getSelectedSubjects(): Set<QuestionSubject> {
        return _uiState.value.selectedSubjects
    }

    fun setCurrentFilters(currentFilters: Set<QuestionSubject>) {
        val validFilters = _uiState.value.currentExam?.subjects?.let { validSubjects ->
            currentFilters.filter { validSubjects.contains(it) }.toSet()
        } ?: emptySet()
        Log.d(TAG, "setCurrentFilters - Initial: ${currentFilters.joinToString { it.name }}, Validated against ${uiState.value.currentExam?.id}: ${validFilters.joinToString { it.name }}")
        _uiState.update {
            it.copy(selectedSubjects = validFilters)
        }
    }
}
