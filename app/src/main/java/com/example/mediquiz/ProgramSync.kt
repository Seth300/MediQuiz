package com.example.mediquiz

import it.mediquiz.catalog.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

suspend fun syncPrograms(updates: Updates): Long = withContext(Dispatchers.IO) {
    val endpoint = URL(BuildConfig.CATALOG_API.trimEnd('/') + "/rest/v1/rpc/catalog_changes")
    require(endpoint.protocol == "https")
    val connection = endpoint.openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 10000
        connection.readTimeout = 20000
        connection.instanceFollowRedirects = false
        connection.doOutput = true
        connection.setRequestProperty("Content-Type","application/json")
        connection.setRequestProperty("apikey",BuildConfig.CATALOG_KEY)
        connection.outputStream.bufferedWriter().use { it.write("""{"since_revision":${updates.revision()}}""") }
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        val payload = connection.inputStream.bufferedReader().use { it.readText() }
        updates.apply(payload)
        updates.revision()
    } finally { connection.disconnect() }
}
