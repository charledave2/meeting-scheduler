package com.example.meetingscheduler

import android.graphics.Color
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun ScheduleReader(html: String, onDismiss: () -> Unit) {
    var reader by remember { mutableStateOf<WebView?>(null) }
    var loadFailed by remember(html) { mutableStateOf(false) }
    val readableHtml = remember(html) {
        html.replace("maximum-scale=1,user-scalable=no", "maximum-scale=5,user-scalable=yes")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDismiss) { Text("Close reader") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { reader?.zoomOut() }, enabled = reader != null) { Text("Zoom out") }
                    TextButton(onClick = { reader?.zoomIn() }, enabled = reader != null) { Text("Zoom in") }
                }
                if (loadFailed) {
                    Text("Could not load the reading view.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    TextButton(onClick = { loadFailed = false; reader?.reload() }) { Text("Retry") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            setBackgroundColor(Color.WHITE)
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.blockNetworkLoads = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                    if (request.isForMainFrame) loadFailed = true
                                }
                            }
                            loadDataWithBaseURL("https://localhost/", readableHtml, "text/html", "UTF-8", null)
                            reader = this
                        }
                    },
                    onRelease = { view -> reader = null; view.stopLoading(); view.destroy() }
                )
            }
        }
    }
}
