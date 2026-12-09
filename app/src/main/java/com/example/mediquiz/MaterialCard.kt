package com.example.mediquiz

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import it.mediquiz.catalog.Material
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.security.MessageDigest

@Composable
fun MaterialCard(item: Material, openLink: (String) -> Unit) {
    val folder = File(LocalContext.current.filesDir, "materials")
    val file = File(folder, item.filename)
    val scope = rememberCoroutineScope()
    val versions = LocalContext.current.getSharedPreferences("material-versions", android.content.Context.MODE_PRIVATE)
    fun cached(): File? = if (file.exists()) file else folder.listFiles()?.firstOrNull {
        it.name.substringBeforeLast('-') == item.id && it.extension == "pdf"
    }
    var local by remember(file) { mutableStateOf(cached()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf(false) }
    Text("${item.title} · ${item.version}")
    if (!item.downloadable) Text("Solo online")
    else if (local == null) Text("Scaricabile")
    val available = local
    if (available != null && item.downloadable) {
        Text("Sul dispositivo · " + (versions.getString(available.name, null) ?: available.name.takeLast(16)))
        Row {
            TextButton(onClick = { viewing = true }) { Text("Apri PDF offline") }
            TextButton(onClick = { if (available.delete()) local = cached() }) { Text("Rimuovi") }
        }
    }
    when {
        !item.downloadable -> TextButton(onClick = { openLink(item.url) }) { Text("Apri online") }
        available == file -> Unit
        else -> TextButton(enabled = !busy, onClick = {
            busy = true
            message = ""
            scope.launch {
                try { withContext(Dispatchers.IO) { downloadMaterial(item,folder,file) }
                    versions.edit().putString(file.name,item.version).apply()
                    if (available != file) available?.delete()
                    local = file }
                catch (e: Exception) { message = "Download non completato. Riprova." }
                finally { busy = false }
            }
        }) { Text(if (busy) "Download in corso" else "Scarica PDF") }
    }
    if (message.isNotEmpty()) Text(message)
    if (viewing && available != null) Dialog(onDismissRequest = { viewing = false }) {
        val renderer = remember(available) {
            PdfRenderer(ParcelFileDescriptor.open(available, ParcelFileDescriptor.MODE_READ_ONLY))
        }
        DisposableEffect(renderer) { onDispose { renderer.close() } }
        var page by remember { mutableIntStateOf(0) }
        val bitmap = remember(page) {
            renderer.openPage(page).use { current ->
                Bitmap.createBitmap(1100, 1100 * current.height / current.width, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(android.graphics.Color.WHITE)
                    current.render(it,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
        Surface { Column {
            Image(bitmap.asImageBitmap(), "Pagina ${page+1}", Modifier.fillMaxWidth().weight(1f))
            Text("Pagina ${page+1} di ${renderer.pageCount}")
            Row {
                TextButton(enabled = page > 0, onClick = { page-- }) { Text("Indietro") }
                TextButton(enabled = page+1 < renderer.pageCount, onClick = { page++ }) { Text("Avanti") }
                TextButton(onClick = { viewing = false }) { Text("Chiudi") }
            }
        } }
    }
}

internal fun downloadMaterial(item: Material, folder: File, file: File) {
    folder.mkdirs()
    val temp = File.createTempFile("download", ".part", folder)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = URL(item.url).openConnection().apply { connectTimeout = 10000; readTimeout = 20000 }
        connection.getInputStream().use { input -> temp.outputStream().use { out ->
            val buffer = ByteArray(16384)
            var size = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                size += n
                check(size <= item.size)
                digest.update(buffer,0,n)
                out.write(buffer,0,n)
            }
            check(size == item.size.toLong())
        } }
        check(digest.digest().joinToString("") { "%02x".format(it) } == item.sha256)
        PdfRenderer(ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)).use { check(it.pageCount > 0) }
        check(temp.renameTo(file))
    } finally { temp.delete() }
}
