package com.example.mediquiz

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class CatalogJourneyTest {
    @get:Rule val app = createAndroidComposeRule<CatalogActivity>()

    @Test fun offlineCatalogProgramAndPilot() {
        app.onNodeWithText("Immatricolati dal 2025/26").performClick()
        app.onNode(hasSetTextAction()).performTextInput("Istologia")
        app.onNodeWithText("Istologia ed embriologia umana").performClick()
        app.onNodeWithText("10) Gastrulazione", substring = true).assertExists()
        app.onNodeWithText("Quiz dell’esame").performClick()
        app.onNodeWithText("Nessun quesito pubblicato per questo esame.").assertExists()
        app.onNodeWithText("Quiz offline · banca di test").assertDoesNotExist()
        app.onNodeWithText("Torna alla scheda").performClick()
        app.onNodeWithText("Torna al catalogo").performClick()
        app.onNodeWithText("Cambia piano", substring = true).performClick()
        app.onNodeWithText("Immatricolati dal 2019/20 al 2023/24").performClick()
        app.onNode(hasSetTextAction()).performTextInput("mi1")
        app.onNodeWithText("Microbiologia ed immunologia").performClick()
        app.onNodeWithText("Quiz dell’esame").performClick()
        val tools = app.onNode(hasScrollAction())
        tools.performScrollToNode(hasText("Statistiche dell’esame"))
        app.onNodeWithText("Statistiche dell’esame").performClick()
        val back = "Torna ai quiz · Microbiologia e Immunologia"
        app.waitUntil(10000) { app.onAllNodesWithText(back).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Statistiche").assertExists()
        app.onNodeWithText(back).performClick()
        tools.performScrollToNode(hasText("Quiz su tutti gli argomenti"))
        app.onNodeWithText("Quiz su tutti gli argomenti").performClick()
        app.waitUntil(10000) { app.onAllNodesWithText(back).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(back).performClick()
        tools.performScrollToNode(hasText("Torna alla scheda"))
        app.onNodeWithText("Torna alla scheda").performClick()
        app.onNodeWithText("Torna al catalogo").performClick()
        app.onNode(hasSetTextAction()).performTextClearance()
        app.onNode(hasSetTextAction()).performTextInput("Anatomia umana 2")
        app.onNodeWithText("Anno 2 · Semestre 2").assertExists()
        app.onNodeWithText("Anatomia umana II").performClick()
        app.onNodeWithText("Quiz dell’esame").performClick()
        app.onNodeWithText("Quiz offline · banca di test").performClick()
        app.onNodeWithText("Avvia quiz").performClick()
        val list = app.onNode(hasScrollAction())
        repeat(5) {
            list.performScrollToNode(hasTestTag("answer-0"))
            app.onNodeWithTag("answer-0").performClick()
            list.performScrollToNode(hasText("Continua"))
            app.onNodeWithText("Continua").performClick()
        }
        list.performScrollToNode(hasText("Punteggio:", substring = true))
        app.onNodeWithText("Punteggio:", substring = true).assertExists()
    }
}
