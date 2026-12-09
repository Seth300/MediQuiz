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

    private fun openQuizArea() {
        val list = app.onNode(hasScrollAction() and !hasSetTextAction())
        list.performScrollToNode(hasText("Quiz dell’esame"))
        app.onNodeWithText("Quiz dell’esame").performClick()
        // The menu is populated after Room and DataStore finish loading.
        app.waitUntil(timeoutMillis = 10_000) {
            app.onAllNodesWithText("Solo domande sbagliate").fetchSemanticsNodes().isNotEmpty() ||
                app.onAllNodesWithText("Nessun quesito pubblicato per questo esame.").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun offlineCatalogProgramAndPilot() {
        app.onNodeWithText("Immatricolati dal 2025/26").performClick()
        searchAndOpen("Istologia", "Istologia ed embriologia umana", "Anno 1 · Semestre 2")
        val detail = app.onNode(hasScrollAction() and !hasSetTextAction())
        detail.performScrollToNode(hasText("Programma"))
        app.onNodeWithText("Programma").performClick()
        detail.performScrollToNode(hasText("10) Gastrulazione", substring = true))
        app.onNodeWithText("10) Gastrulazione", substring = true).assertExists()
        openQuizArea()
        app.onNodeWithText("Nessun quesito pubblicato per questo esame.").assertExists()
        app.onNodeWithText("Quiz offline · banca di test").assertDoesNotExist()
        app.onNodeWithText("Torna alla scheda").performClick()
        app.onNodeWithText("Torna al catalogo").performClick()
        app.onNodeWithText("Cambia piano", substring = true).performClick()
        app.onNodeWithText("Immatricolati dal 2019/20 al 2023/24").performClick()
        searchAndOpen("mi1", "Microbiologia ed immunologia", "Anno 2 · Semestre 2")
        openQuizArea()
        val tools = app.onNode(hasScrollAction())
        tools.performScrollToNode(hasText("Statistiche"))
        app.onNodeWithText("Statistiche").performClick()
        app.onNodeWithText("Risposte corrette:", substring = true).assertExists()
        app.onNodeWithText("Torna ai quiz").performClick()
        tools.performScrollToNode(hasText("Ripassa gli errori"))
        app.onNodeWithText("Ripassa gli errori").performClick()
        app.onNodeWithText("Nessun errore registrato").assertExists()
        app.onNodeWithText("Torna ai quiz").performClick()
        tools.performScrollToNode(hasText("Torna alla scheda"))
        app.onNodeWithText("Torna alla scheda").performClick()
        app.onNodeWithText("Torna al catalogo").performClick()
        searchAndOpen("Anatomia umana 2", "Anatomia umana II", "Anno 2 · Semestre 2")
        openQuizArea()
        tools.performScrollToNode(hasText("Argomenti · Tutti"))
        app.onNodeWithText("Argomenti · Tutti").performClick()
        tools.performScrollToNode(hasText("FEGATO"))
        app.onNodeWithText("FEGATO").performClick()
        tools.performScrollToNode(hasText("Torna ai quiz"))
        app.onNodeWithText("Torna ai quiz").performClick()
        tools.performScrollToNode(hasText("Avvia quiz"))
        app.onNodeWithText("Avvia quiz").performClick()
        val list = app.onNode(hasScrollAction())
        repeat(5) {
            list.performScrollToNode(hasTestTag("answer-0"))
            app.onNodeWithTag("answer-0").performClick()
            list.performScrollToNode(hasText("Conferma risposta"))
            app.onNodeWithText("Conferma risposta").performClick()
            list.performScrollToNode(hasText("Continua"))
            app.onNodeWithText("Continua").performClick()
        }
        list.performScrollToNode(hasText("Punteggio:", substring = true))
        app.onNodeWithText("Punteggio:", substring = true).assertExists()
        list.performScrollToNode(hasText("Statistiche"))
        app.onNodeWithText("Statistiche").performClick()
        app.onNode(hasText("Risposte corrette:", substring = true) and hasText("su 5", substring = true)).assertExists()
    }
}
