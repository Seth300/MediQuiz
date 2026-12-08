package com.example.mediquiz

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.rememberNavController
import com.example.mediquiz.data.model.Exam
import com.example.mediquiz.navigation.MediQuizNavHost
import com.example.mediquiz.ui.theme.MediQuizTheme
import dagger.hilt.android.AndroidEntryPoint

object Routes {
    const val AllSubjects = "quiz_all_subjects"
    const val QuizScreenRoute = "quiz_screen"
    const val SubjectFilterScreenRoute = "subject_filter_screen"
    const val StatisticsScreenRoute = "statistics_screen"

    // Routes for Review Feature
    const val ReviewListScreenRoute = "review_list_screen"
    const val ReviewDetailScreenRoute = "review_detail_screen"
    const val ReviewDetailScreenArg = "questionId"

    const val QuizScreenQuestionIdsArg = "questionIds" // TODO:Spostare
    fun reviewDetailNavigationRoute(questionId: Int) = "$ReviewDetailScreenRoute/$questionId"
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        fun forExam(context: Context, examId: String, destination: String) =
            Intent(context, MainActivity::class.java).putExtra("exam", examId).putExtra("screen", destination)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val exam = Exam.fromId(intent.getStringExtra("exam"))
        val destination = intent.getStringExtra("screen")
        if (exam == null || destination == null) { finish(); return }
        setContent {
            MediQuizTheme {
                Surface(Modifier.fillMaxSize()) {
                    val nav = rememberNavController()
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        TextButton(onClick = { finish() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text("Torna ai quiz · " + getString(exam.displayNameResId))
                        }
                        MediQuizNavHost(nav, hiltViewModel(), hiltViewModel(), destination, ::finish)
                    }
                }
            }
        }
    }
}
