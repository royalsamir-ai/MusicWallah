package com.musicwallah.core.extractor

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.musicwallah.core.common.MainDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

data class PoTokenBundle(
    val poToken: String,
    val visitorData: String?,
    val harvestedAtMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - harvestedAtMs) > TTL_MS

    companion object {
        private const val TTL_MS = 2 * 60 * 60 * 1000L // 2 hours
    }
}

/**
 * On-device Chromium WebView PoToken harvester (zero external server).
 * Loads music.youtube.com/watch?v=... off-screen with images blocked and hooks
 * fetch/XHR to capture the BotGuard-signed poToken + visitorData generated natively
 * by YouTube's own player script, then destroys the WebView immediately.
 */
@Singleton
class WebViewPoTokenHarvester @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val mutex = Mutex()

    @Volatile
    private var cachedBundle: PoTokenBundle? = null

    fun currentCached(): PoTokenBundle? =
        cachedBundle?.takeIf { !it.isExpired() }

    fun invalidate() {
        cachedBundle = null
    }

    suspend fun getOrHarvestToken(videoId: String, forceRefresh: Boolean = false): PoTokenBundle? {
        if (!forceRefresh) {
            currentCached()?.let { return it }
        }
        return mutex.withLock {
            if (!forceRefresh) {
                currentCached()?.let { return@withLock it }
            }
            val harvested = harvestViaHiddenWebView(videoId)
            if (harvested != null) {
                cachedBundle = harvested
            }
            harvested
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun harvestViaHiddenWebView(videoId: String): PoTokenBundle? {
        val resultDeferred = CompletableDeferred<PoTokenBundle?>()
        var webView: WebView? = null

        val hookJs = """
            (function() {
                if (window.__mwPoHooked) return;
                window.__mwPoHooked = true;
                function inspectPayload(url, body) {
                    try {
                        if (!url || String(url).indexOf('/youtubei/v1/player') === -1) return;
                        if (typeof body === 'string' && body.indexOf('poToken') !== -1) {
                            MwPoBridge.onPlayerRequest(body);
                        }
                    } catch (e) {}
                }
                var origFetch = window.fetch;
                if (origFetch) {
                    window.fetch = function(input, init) {
                        try {
                            var url = (typeof input === 'string') ? input : (input && input.url);
                            var body = init && init.body;
                            inspectPayload(url, body);
                        } catch (e) {}
                        return origFetch.apply(this, arguments);
                    };
                }
                var origOpen = XMLHttpRequest.prototype.open;
                var origSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__mwUrl = url;
                    return origOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function(body) {
                    inspectPayload(this.__mwUrl, body);
                    return origSend.apply(this, arguments);
                };
            })();
        """.trimIndent()

        val bridge = object {
            @JavascriptInterface
            fun onPlayerRequest(bodyJson: String) {
                if (resultDeferred.isCompleted) return
                runCatching {
                    val root = json.parseToJsonElement(bodyJson).jsonObject
                    val pot = root["serviceIntegrityDimensions"]
                        ?.jsonObject?.get("poToken")
                        ?.jsonPrimitive?.content
                        ?.takeIf { it.isNotBlank() }
                        ?: return
                    val vd = root["context"]
                        ?.jsonObject?.get("client")
                        ?.jsonObject?.get("visitorData")
                        ?.jsonPrimitive?.content
                        ?.takeIf { it.isNotBlank() }
                    resultDeferred.complete(PoTokenBundle(poToken = pot, visitorData = vd))
                }
            }
        }

        return try {
            withContext(mainDispatcher) {
                runCatching {
                    CookieManager.getInstance().setAcceptCookie(true)
                    val wv = WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadsImagesAutomatically = false
                        settings.blockNetworkImage = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        addJavascriptInterface(bridge, "MwPoBridge")
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                view?.evaluateJavascript(hookJs, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                view?.evaluateJavascript(hookJs, null)
                            }
                        }
                    }
                    webView = wv
                    wv.loadUrl("https://music.youtube.com/watch?v=$videoId")
                }.onFailure {
                    resultDeferred.complete(null)
                }
            }
            withTimeoutOrNull(9_000L) {
                resultDeferred.await()
            }
        } finally {
            withContext(mainDispatcher) {
                runCatching {
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.removeJavascriptInterface("MwPoBridge")
                    webView?.destroy()
                }
            }
        }
    }
}
