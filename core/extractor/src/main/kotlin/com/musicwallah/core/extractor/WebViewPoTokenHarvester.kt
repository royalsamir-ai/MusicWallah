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
    val clientName: String = "MWEB",
    val clientVersion: String? = null,
    val harvestedAtMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - harvestedAtMs) > TTL_MS

    companion object {
        private const val TTL_MS = 2 * 60 * 60 * 1000L // 2 hours
    }
}

/**
 * On-device Chromium WebView BotGuard PoToken harvester (zero external server).
 * Loads m.youtube.com/watch?v=... in a 1x1 resumed WebView, hooks fetch (both URL+init
 * and Request objects) and XHR, triggers Play if needed, and captures the native
 * BotGuard-signed poToken + visitorData + clientName/Version before destroying the WebView.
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
                function inspectUrlForPot(url) {
                    try {
                        if (!url) return;
                        var s = String(url);
                        if (s.indexOf('googlevideo.com') === -1 || s.indexOf('pot=') === -1) return;
                        var u = new URL(s);
                        var pot = u.searchParams.get('pot');
                        if (!pot) return;
                        var vd = (window.ytcfg && window.ytcfg.get) ? window.ytcfg.get('VISITOR_DATA') : null;
                        var cn = (window.ytcfg && window.ytcfg.get) ? window.ytcfg.get('INNERTUBE_CLIENT_NAME') : 'MWEB';
                        var cv = (window.ytcfg && window.ytcfg.get) ? window.ytcfg.get('INNERTUBE_CLIENT_VERSION') : null;
                        MwPoBridge.onDirectPoToken(pot, vd || '', cn || 'MWEB', cv || '');
                    } catch (e) {}
                }
                function inspectText(url, text) {
                    try {
                        if (!url || String(url).indexOf('/youtubei/v1/player') === -1) return;
                        if (typeof text === 'string' && text.indexOf('poToken') !== -1) {
                            MwPoBridge.onPlayerRequest(text);
                        }
                    } catch (e) {}
                }
                function inspectBody(url, body) {
                    try {
                        if (!url || String(url).indexOf('/youtubei/v1/player') === -1 || !body) return;
                        if (typeof body === 'string') {
                            inspectText(url, body);
                        } else if (body instanceof ArrayBuffer || ArrayBuffer.isView(body)) {
                            inspectText(url, new TextDecoder('utf-8').decode(body));
                        }
                    } catch (e) {}
                }
                var origFetch = window.fetch;
                if (origFetch) {
                    window.fetch = function(input, init) {
                        try {
                            var url = (typeof input === 'string') ? input : (input && input.url);
                            inspectUrlForPot(url);
                            if (url && String(url).indexOf('/youtubei/v1/player') !== -1) {
                                if (init && init.body) {
                                    inspectBody(url, init.body);
                                } else if (typeof Request !== 'undefined' && input instanceof Request) {
                                    input.clone().text().then(function(txt) {
                                        inspectText(url, txt);
                                    }).catch(function() {});
                                }
                            }
                        } catch (e) {}
                        return origFetch.apply(this, arguments);
                    };
                }
                var origOpen = XMLHttpRequest.prototype.open;
                var origSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__mwUrl = url;
                    inspectUrlForPot(url);
                    return origOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function(body) {
                    inspectBody(this.__mwUrl, body);
                    return origSend.apply(this, arguments);
                };
            })();
        """.trimIndent()

        val triggerPlayJs = """
            (function() {
                try {
                    var btn = document.querySelector('.ytp-large-play-button, .ytm-play-button, button[aria-label*="Play"], .player-controls-content button');
                    if (btn) btn.click();
                    var v = document.querySelector('video');
                    if (v) { v.muted = true; v.play().catch(function(){}); }
                } catch (e) {}
            })();
        """.trimIndent()

        val bridge = object {
            @JavascriptInterface
            fun onDirectPoToken(pot: String, vd: String, cName: String, cVer: String) {
                if (resultDeferred.isCompleted || pot.isBlank()) return
                resultDeferred.complete(
                    PoTokenBundle(
                        poToken = pot,
                        visitorData = vd.takeIf { it.isNotBlank() },
                        clientName = cName.takeIf { it.isNotBlank() } ?: "MWEB",
                        clientVersion = cVer.takeIf { it.isNotBlank() },
                    ),
                )
            }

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
                    val client = root["context"]?.jsonObject?.get("client")?.jsonObject
                    val vd = client?.get("visitorData")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    val cName = client?.get("clientName")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "MWEB"
                    val cVer = client?.get("clientVersion")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    resultDeferred.complete(
                        PoTokenBundle(
                            poToken = pot,
                            visitorData = vd,
                            clientName = cName,
                            clientVersion = cVer,
                        ),
                    )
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
                        settings.userAgentString = MWEB_USER_AGENT
                        layout(0, 0, 1, 1)
                        onResume()
                        addJavascriptInterface(bridge, "MwPoBridge")
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                view?.evaluateJavascript(hookJs, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                view?.evaluateJavascript(hookJs, null)
                                view?.postDelayed({ view.evaluateJavascript(triggerPlayJs, null) }, 800L)
                                view?.postDelayed({ view.evaluateJavascript(triggerPlayJs, null) }, 2_200L)
                            }
                        }
                    }
                    webView = wv
                    wv.loadUrl("https://m.youtube.com/watch?v=$videoId")
                }.onFailure {
                    resultDeferred.complete(null)
                }
            }
            withTimeoutOrNull(12_000L) {
                resultDeferred.await()
            }
        } finally {
            withContext(mainDispatcher) {
                runCatching {
                    webView?.onPause()
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.removeJavascriptInterface("MwPoBridge")
                    webView?.destroy()
                }
            }
        }
    }

    companion object {
        const val MWEB_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
