package com.example.mediquiz

import android.content.Context
import android.graphics.pdf.PdfDocument
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.mediquiz.catalog.Material
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class OfflinePdfTest {
    @get:Rule val app = createComposeRule()

    @Test fun interruptedReplacementPreservesOfflineReader() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val source = File.createTempFile("fixture", ".pdf", ctx.cacheDir)
        val folder = File(ctx.filesDir,"materials")
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(100, 160, 1).create())
            page.canvas.drawText("Fixture PDF", 5f, 20f, android.graphics.Paint())
            pdf.finishPage(page)
            source.outputStream().use { pdf.writeTo(it) }
        } finally { pdf.close() }
        val original = source.readBytes()
        val sha = MessageDigest.getInstance("SHA-256").digest(original).joinToString("") { "%02x".format(it) }
        val material = Material("fixture-local", "Fixture PDF", "v1", source.toURI().toString(), sha, original.size)
        val copy = File(folder,material.filename)
        try {
            downloadMaterial(material,folder,copy)
            source.writeBytes(original.copyOf(12))
            assertTrue(runCatching { downloadMaterial(material,folder,copy) }.isFailure)
            assertArrayEquals(original,copy.readBytes())
            assertFalse(folder.listFiles().orEmpty().any { it.extension == "part" })
            source.delete()
            app.setContent { MaterialTheme { androidx.compose.foundation.layout.Column { MaterialCard(material) {} } } }
            app.onNodeWithText("Apri PDF offline").performClick()
            app.onNodeWithText("Pagina 1 di 1").assertExists()
            app.onNodeWithText("Chiudi").performClick()
            app.onNodeWithText("Rimuovi").performClick()
            assertFalse(copy.exists())
        } finally {
            source.delete()
            copy.delete()
        }
    }
}
