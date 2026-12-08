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
        app.onNodeWithText("Anno 1 · Istologia ed embriologia umana").performClick()
        app.onNodeWithText("10) Gastrulazione", substring = true).assertExists()
        app.onNodeWithText("Torna al catalogo").performClick()
        app.onNodeWithText("Cambia piano", substring = true).performClick()
        app.onNodeWithText("Immatricolati dal 2019/20 al 2023/24").performClick()
        app.onNode(hasSetTextAction()).performTextInput("Anatomia umana 2")
        app.onNodeWithText("Anno 2 · Anatomia umana II").performClick()
        app.onNodeWithText("Quiz offline · banca di test").performClick()
        app.onNodeWithText("Avvia quiz").performClick()
        app.onNodeWithText("Domanda 1 di", substring = true).assertExists()
    }
}
