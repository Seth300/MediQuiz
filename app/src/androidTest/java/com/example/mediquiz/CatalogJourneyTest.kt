package com.example.mediquiz

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class CatalogJourneyTest {
    @get:Rule val app = createAndroidComposeRule<CatalogActivity>()

    private fun searchAndOpen(query: String, title: String, section: String) {
        val list = app.onNode(hasScrollAction() and !hasSetTextAction())
        list.performScrollToIndex(0)
        val search = app.onNode(hasSetTextAction())
        search.performClick()
        search.performTextReplacement(query)
        search.performImeAction()
        list.performScrollToNode(hasText(section))
        list.performScrollToNode(hasText(title))
        app.onNodeWithText(title).performClick()
    }

    @Test fun offlineCatalogProgramAndPilot() {
        app.onNodeWithText("Immatricolati dal 2025/26").performClick()
        searchAndOpen("Istologia", "Istologia ed embriologia umana", "Anno 1 · Semestre 2")
        app.onNodeWithText("10) Gastrulazione", substring = true).assertExists()
        app.onNodeWithText("Quiz dell’esame").performClick()
        app.onNodeWithText("Nessun quesito pubblicato per questo esame.").assertExists()
        app.onNodeWithText("Quiz offline · banca di test").assertDoesNotExist()
        app.onNodeWithText("Torna alla scheda").performClick()
        app.onNodeWithText("Torna al catalogo").performClick()
        app.onNodeWithText("Cambia piano", substring = true).performClick()
        app.onNodeWithText("Immatricolati dal 2019/20 al 2023/24").performClick()
        searchAndOpen("mi1", "Microbiologia ed immunologia", "Anno 2 · Semestre 2")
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
        searchAndOpen("Anatomia umana 2", "Anatomia umana II", "Anno 2 · Semestre 2")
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
