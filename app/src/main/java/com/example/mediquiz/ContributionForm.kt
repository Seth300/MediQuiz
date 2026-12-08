package com.example.mediquiz

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import it.mediquiz.catalog.Course

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ContributionForm(plan: String, course: Course, kind: String, proof: String, deadline: String?, back: () -> Unit) {
    val params = Uri.Builder().apply {
        appendQueryParameter("plan",plan)
        appendQueryParameter("course",course.id)
        appendQueryParameter("title",course.title)
        appendQueryParameter("kind",kind)
        appendQueryParameter("proof",proof)
        if (deadline != null) appendQueryParameter("deadline", deadline)
        appendQueryParameter("api",BuildConfig.CATALOG_API)
        appendQueryParameter("key",BuildConfig.CATALOG_KEY)
    }.build().encodedQuery
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TextButton(onClick = back) { Text("Torna alla scheda") }
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        if (request.url.host != "appassets.androidplatform.net") return null
                        return if (request.url.path == "/contribute.html")
                            WebResourceResponse("text/html","UTF-8",context.assets.open("contribute.html"))
                        else WebResourceResponse("text/plain","UTF-8",null)
                    }
                }
                loadUrl("https://appassets.androidplatform.net/contribute.html#$params")
            }
        }, onRelease = { it.destroy() })
    }
}
