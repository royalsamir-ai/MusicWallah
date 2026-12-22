package com.musicwallah.core.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.MainDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class IFramePlayerState(
    val videoId: String? = null,
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackRate: Float = 1.0f,
    val errorCode: Int? = null,
)

/**
 * Primary Instant-Play Engine powered by the official YouTube IFrame Player API
 * inside a hardware-accelerated, background-resilient WebView.
 *
 * Overrides onWindowVisibilityChanged(View.VISIBLE) so audio playback continues
 * smoothly when the screen locks or the user switches apps.
 */
@Singleton
class YouTubeIFrameEngine @Inject constructor(
    @ApplicationContext private val appContext: Context,
    @ApplicationScope private val appScope: CoroutineScope,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow(IFramePlayerState())
    val state: StateFlow<IFramePlayerState> = _state.asStateFlow()

    private var webView: WebView? = null
    private var pendingVideoId: String? = null
    private var pageLoaded = false

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainWebView(): WebView {
        webView?.let { return it }

        val created = object : WebView(appContext) {
            override fun onWindowVisibilityChanged(visibility: Int) {
                super.onWindowVisibilityChanged(View.VISIBLE)
            }
        }.apply {
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                }
            }
            addJavascriptInterface(JsBridge(), "MwIFrameBridge")
        }
        webView = created
        return created
    }

    fun attachTo(container: FrameLayout) {
        appScope.launch(mainDispatcher) {
            val wv = obtainWebView()
            val parent = wv.parent as? ViewGroup
            if (parent !== container) {
                parent?.removeView(wv)
                container.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        }
    }

    fun loadVideo(videoId: String) {
        appScope.launch(mainDispatcher) {
            pendingVideoId = videoId
            _state.update {
                it.copy(
                    videoId = videoId,
                    isPlaying = false,
                    isBuffering = true,
                    isEnded = false,
                    positionMs = 0L,
                    errorCode = null,
                )
            }
            val wv = obtainWebView()
            if (!pageLoaded || !_state.value.isReady) {
                pageLoaded = false
                wv.loadDataWithBaseURL(
                    ORIGIN_URL,
                    buildPlayerHtml(videoId),
                    "text/html",
                    "utf-8",
                    null,
                )
            } else {
                wv.evaluateJavascript("window.mwLoadVideo && window.mwLoadVideo('$videoId');", null)
            }
        }
    }

    fun play() {
        appScope.launch(mainDispatcher) {
            webView?.evaluateJavascript("window.mwPlay && window.mwPlay();", null)
        }
    }

    fun pause() {
        appScope.launch(mainDispatcher) {
            webView?.evaluateJavascript("window.mwPause && window.mwPause();", null)
        }
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000.0)
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        appScope.launch(mainDispatcher) {
            webView?.evaluateJavascript("window.mwSeekTo && window.mwSeekTo($sec);", null)
        }
    }

    fun setPlaybackRate(rate: Float) {
        _state.update { it.copy(playbackRate = rate) }
        appScope.launch(mainDispatcher) {
            webView?.evaluateJavascript("window.mwSetRate && window.mwSetRate($rate);", null)
        }
    }

    private inner class JsBridge {
        @JavascriptInterface
        fun onReady() {
            appScope.launch(mainDispatcher) {
                _state.update { it.copy(isReady = true) }
                val vid = pendingVideoId
                if (!vid.isNullOrBlank()) {
                    webView?.evaluateJavascript("window.mwPlay && window.mwPlay();", null)
                }
            }
        }

        @JavascriptInterface
        fun onStateChange(ytState: Int, durationSec: Double, currentSec: Double) {
            val durMs = if (durationSec > 0.0) (durationSec * 1000.0).toLong() else 0L
            val posMs = if (currentSec >= 0.0) (currentSec * 1000.0).toLong() else 0L
            _state.update { cur ->
                cur.copy(
                    isPlaying = ytState == 1,
                    isBuffering = ytState == 3,
                    isEnded = ytState == 0,
                    durationMs = if (durMs > 0L) durMs else cur.durationMs,
                    positionMs = if (posMs > 0L || ytState == 0) posMs else cur.positionMs,
                    errorCode = if (ytState == 1) null else cur.errorCode,
                )
            }
        }

        @JavascriptInterface
        fun onProgress(currentSec: Double, durationSec: Double) {
            val posMs = (currentSec.coerceAtLeast(0.0) * 1000.0).toLong()
            val durMs = (durationSec.coerceAtLeast(0.0) * 1000.0).toLong()
            _state.update { cur ->
                cur.copy(
                    positionMs = posMs,
                    durationMs = if (durMs > 0L) durMs else cur.durationMs,
                )
            }
        }

        @JavascriptInterface
        fun onError(code: Int) {
            _state.update { cur ->
                cur.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorCode = code,
                )
            }
        }
    }

    private fun buildPlayerHtml(initialVideoId: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
                #player { position: fixed; top: 0; left: 0; width: 100%; height: 100%; }
            </style>
        </head>
        <body>
            <div id="player"></div>
            <script src="https://www.youtube.com/iframe_api"></script>
            <script>
                var player = null;
                var pollTimer = null;
                var pendingRate = 1.0;

                function startPolling() {
                    if (pollTimer) clearInterval(pollTimer);
                    pollTimer = setInterval(function() {
                        if (player && typeof player.getCurrentTime === 'function') {
                            try {
                                var st = player.getPlayerState();
                                if (st === 1) {
                                    MwIFrameBridge.onProgress(player.getCurrentTime() || 0, player.getDuration() || 0);
                                }
                            } catch (e) {}
                        }
                    }, 500);
                }

                function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                        width: '100%',
                        height: '100%',
                        host: '$ORIGIN_URL',
                        videoId: '$initialVideoId',
                        playerVars: {
                            autoplay: 1,
                            controls: 0,
                            playsinline: 1,
                            rel: 0,
                            enablejsapi: 1,
                            modestbranding: 1,
                            fs: 0,
                            iv_load_policy: 3,
                            origin: '$ORIGIN_URL'
                        },
                        events: {
                            onReady: function(e) {
                                try { e.target.setPlaybackRate(pendingRate); } catch (err) {}
                                try { e.target.playVideo(); } catch (err) {}
                                startPolling();
                                MwIFrameBridge.onReady();
                            },
                            onStateChange: function(e) {
                                var dur = 0;
                                var cur = 0;
                                try { dur = player.getDuration() || 0; } catch (err) {}
                                try { cur = player.getCurrentTime() || 0; } catch (err) {}
                                MwIFrameBridge.onStateChange(e.data, dur, cur);
                            },
                            onError: function(e) {
                                MwIFrameBridge.onError(e.data);
                            }
                        }
                    });
                }

                window.mwLoadVideo = function(vid) {
                    if (player && typeof player.loadVideoById === 'function') {
                        player.loadVideoById(vid);
                    }
                };
                window.mwPlay = function() {
                    if (player && typeof player.playVideo === 'function') player.playVideo();
                };
                window.mwPause = function() {
                    if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
                };
                window.mwSeekTo = function(sec) {
                    if (player && typeof player.seekTo === 'function') player.seekTo(sec, true);
                };
                window.mwSetRate = function(rate) {
                    pendingRate = rate;
                    if (player && typeof player.setPlaybackRate === 'function') player.setPlaybackRate(rate);
                };
            </script>
        </body>
        </html>
    """.trimIndent()

    companion object {
        private const val ORIGIN_URL = "https://www.youtube-nocookie.com"
    }
}
