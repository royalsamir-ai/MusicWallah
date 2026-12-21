package com.musicwallah.feature.settings

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.musicwallah.core.ui.MwColors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional in-app WebView login to capture YouTube Music session cookies securely.
 * Once SAPISID + SID are detected, cookies are extracted, handed to Encrypted DataStore
 * (Android Keystore AES-256-GCM), and cleared from WebView so additional accounts can sign in cleanly.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeAuthWebViewScreen(
    onCookiesCaptured: (cookieHeader: String, sapisid: String, dataSyncId: String?, pageId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var progress by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Sign in to sync YouTube Music (optional)") }
    val captured = remember { AtomicBoolean(false) }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef.value?.destroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MwColors.Obsidian),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MwColors.Surface)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close login", tint = MwColors.TextPrimary)
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Optional YouTube Sync", style = MaterialTheme.typography.titleMedium, color = MwColors.TextPrimary)
                Text(statusText, style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = MwColors.AccentCrimson,
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                // Wipe stale WebView cookies before login so multi-account switching never collides
                cookieManager.removeAllCookies(null)
                cookieManager.flush()

                WebView(context).apply {
                    webViewRef.value = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            if (url != null && url.contains("music.youtube.com")) {
                                statusText = "Reading encrypted session…"
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url == null || captured.get()) return
                            if (!url.contains("music.youtube.com") && !url.contains("www.youtube.com")) return

                            val musicCookies = cookieManager.getCookie("https://music.youtube.com").orEmpty()
                            val ytCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
                            val combined = mergeCookies(musicCookies, ytCookies)
                            val sapisid = extractCookie(combined, "SAPISID")
                                ?: extractCookie(combined, "__Secure-3PAPISID")
                                ?: extractCookie(combined, "__Secure-1PAPISID")
                            val hasSid = extractCookie(combined, "SID") != null ||
                                extractCookie(combined, "__Secure-3PSID") != null

                            if (!sapisid.isNullOrBlank() && hasSid && captured.compareAndSet(false, true)) {
                                cookieManager.flush()
                                view?.evaluateJavascript(
                                    "(function(){try{return JSON.stringify({d:window.ytcfg&&ytcfg.get('DATASYNC_ID'),p:window.ytcfg&&ytcfg.get('PAGE_ID')});}catch(e){return '{}';}})()",
                                ) { raw ->
                                    val cleaned = raw?.trim('"')?.replace("\\\"", "\"")?.replace("\\\\", "\\").orEmpty()
                                    val dataSyncId = Regex("\"d\":\"([^\"]+)\"").find(cleaned)?.groupValues?.getOrNull(1)
                                    val pageId = Regex("\"p\":\"([^\"]+)\"").find(cleaned)?.groupValues?.getOrNull(1)
                                    // Immediately scrub WebView cookies after storing securely
                                    cookieManager.removeAllCookies(null)
                                    cookieManager.flush()
                                    onCookiesCaptured(combined, sapisid, dataSyncId, pageId)
                                }
                            }
                        }
                    }

                    loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                }
            },
        )
    }
}

private fun mergeCookies(primary: String, secondary: String): String {
    val map = LinkedHashMap<String, String>()
    listOf(secondary, primary).forEach { header ->
        header.split(';').forEach { part ->
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                map[trimmed.substring(0, eq).trim()] = trimmed.substring(eq + 1).trim()
            }
        }
    }
    return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

private fun extractCookie(header: String, key: String): String? =
    header.split(';')
        .map { it.trim() }
        .firstOrNull { it.startsWith("$key=") }
        ?.substringAfter('=')
        ?.takeIf { it.isNotBlank() }
