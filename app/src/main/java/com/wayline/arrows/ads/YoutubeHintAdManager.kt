package com.wayline.arrows.ads

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil
import kotlin.random.Random

object MarqqoVideoConfig {
    const val CHANNEL_ID = "UCCkFttWAgRHHY9k0N6XB9JQ"
    const val UPLOADS_PLAYLIST_ID = "UUCkFttWAgRHHY9k0N6XB9JQ"
    const val CHANNEL_URL = "https://youtube.com/@marqqo1?si=zzPKLzpoacyLGF83"

    private const val UPLOADS_PLAYLIST_URL =
        "https://www.youtube.com/playlist?list=$UPLOADS_PLAYLIST_ID"
    private const val SHORTS_TAB_URL = "https://www.youtube.com/@marqqo1/shorts"
    private const val VIDEOS_TAB_URL = "https://www.youtube.com/@marqqo1/videos"
    private const val RSS_URL =
        "https://www.youtube.com/feeds/videos.xml?channel_id=$CHANNEL_ID"

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    // Verified live @marqqo1 video IDs (Dec 2026) used as fallback if playlist scrape is blocked
    private val FALLBACK_VIDEOS = listOf(
        "qRZSZse-zzo",
        "LDQOxQJu8io",
        "UrzLLLBG5oQ",
        "XIBV7th4KbI",
        "hnASxPbaoVQ",
        "5-ZXZkAFljA"
    )

    private var cachedVideos: List<String> = emptyList()
    private var lastFetchTimeMs: Long = 0L
    private var lastPlayedVideoId: String? = null
    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    fun isInternetAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun pickWeightedRandomVideoId(excludeIds: Set<String> = emptySet()): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedVideos.size < 10 || (now - lastFetchTimeMs) > CACHE_TTL_MS) {
            val fetched = fetchAllChannelVideos()
            if (fetched.isNotEmpty()) {
                cachedVideos = fetched
                lastFetchTimeMs = now
            }
        }
        val pool = cachedVideos.ifEmpty { FALLBACK_VIDEOS }
        val filtered = pool.filterNot { it in excludeIds }.ifEmpty { pool }
        val chosen = pickWithLatestBias(filtered)
        lastPlayedVideoId = chosen
        chosen
    }

    private fun fetchAllChannelVideos(): List<String> {
        // 1. Primary: All-uploads playlist (returns 77+ videos newest-first)
        val fromPlaylist = fetchUrlText(UPLOADS_PLAYLIST_URL)?.let { html ->
            Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
                .findAll(html)
                .map { it.groupValues[1] }
                .distinct()
                .toList()
        }.orEmpty()
        if (fromPlaylist.size >= 10) return fromPlaylist

        // 2. Secondary: Combine /shorts + /videos channel tabs
        val combined = LinkedHashSet<String>()
        listOf(SHORTS_TAB_URL, VIDEOS_TAB_URL).forEach { tabUrl ->
            fetchUrlText(tabUrl)?.let { html ->
                Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
                    .findAll(html)
                    .forEach { combined.add(it.groupValues[1]) }
            }
        }
        if (combined.isNotEmpty()) return combined.toList()

        // 3. Tertiary: Official Atom RSS feed (latest 15 videos)
        val fromRss = fetchUrlText(RSS_URL)?.let { xml ->
            Regex("<yt:videoId>([^<]+)</yt:videoId>")
                .findAll(xml)
                .map { it.groupValues[1].trim() }
                .distinct()
                .toList()
        }.orEmpty()
        return fromRss
    }

    private fun fetchUrlText(urlStr: String): String? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
            conn.disconnect()
            body
        } catch (_: Exception) {
            null
        }
    }

    private fun pickWithLatestBias(videos: List<String>): String {
        if (videos.size == 1) return videos[0]
        val candidates = videos.filter { it != lastPlayedVideoId }.ifEmpty { videos }
        val latestId = videos.first()
        val weights = candidates.map { id -> if (id == latestId) 1.5 else 1.0 }
        val total = weights.sum()
        var roll = Random.nextDouble(0.0, total)
        for (i in candidates.indices) {
            roll -= weights[i]
            if (roll <= 0.0) return candidates[i]
        }
        return candidates.first()
    }
}

@Composable
fun NoInternetHintDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Internet Required") },
        text = { Text("Please turn on your internet connection to watch a short video and unlock a Hint.") },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubeRewardAdDialog(
    initialVideoId: String,
    onHintUnlocked: () -> Unit,
    onDismissWithoutReward: () -> Unit
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var currentVideoId by remember(initialVideoId) { mutableStateOf(initialVideoId) }
    var triedIds by remember(initialVideoId) { mutableStateOf(setOf(initialVideoId)) }
    var retryCount by remember(initialVideoId) { mutableIntStateOf(0) }

    var isLoading by remember(currentVideoId) { mutableStateOf(true) }
    var remainingSeconds by remember(currentVideoId) { mutableIntStateOf(-1) }
    var showEarlyExitWarning by remember { mutableStateOf(false) }
    var rewardGranted by remember { mutableStateOf(false) }
    var errorMessage by remember(currentVideoId) { mutableStateOf<String?>(null) }

    suspend fun tryNextVideo(reason: String) {
        if (retryCount < 3) {
            retryCount += 1
            val nextId = MarqqoVideoConfig.pickWeightedRandomVideoId(excludeIds = triedIds)
            triedIds = triedIds + nextId
            currentVideoId = nextId
        } else {
            isLoading = false
            errorMessage = reason
        }
    }

    // Watchdog timeout: if a video never reaches ready/playing within 12s, auto-switch video
    LaunchedEffect(currentVideoId, isLoading, errorMessage) {
        if (isLoading && errorMessage == null) {
            delay(12_000L)
            if (isLoading && errorMessage == null && !rewardGranted) {
                tryNextVideo("Video took too long to load")
            }
        }
    }

    val webView = remember(currentVideoId) {
        WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.setSupportMultipleWindows(false)
            // Use clean mobile Chrome UA so YouTube serves a compatible HTML5 player
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): android.graphics.Bitmap {
                    return android.graphics.Bitmap.createBitmap(
                        1, 1, android.graphics.Bitmap.Config.ARGB_8888
                    )
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        mainHandler.post {
                            isLoading = false
                            errorMessage = "Network error (${error?.errorCode ?: -1})"
                        }
                    }
                }
            }
            setBackgroundColor(android.graphics.Color.BLACK)

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onPlayerReady() {
                    mainHandler.post { isLoading = false }
                }

                @JavascriptInterface
                fun onProgress(remainingSec: Double) {
                    mainHandler.post {
                        isLoading = false
                        remainingSeconds = ceil(remainingSec).toInt().coerceAtLeast(0)
                    }
                }

                @JavascriptInterface
                fun onVideoCompleted() {
                    mainHandler.post {
                        if (!rewardGranted) {
                            rewardGranted = true
                            onHintUnlocked()
                        }
                    }
                }

                @JavascriptInterface
                fun onVideoError(code: Int) {
                    mainHandler.post {
                        if (!rewardGranted) {
                            val nextRetry = retryCount < 3
                            if (nextRetry) {
                                retryCount += 1
                                isLoading = true
                                errorMessage = null
                                val fallbackList = listOf("LDQOxQJu8io", "UrzLLLBG5oQ", "XIBV7th4KbI", "hnASxPbaoVQ", "5-ZXZkAFljA", "qRZSZse-zzo")
                                val nextId = fallbackList.firstOrNull { it !in triedIds } ?: fallbackList.random()
                                triedIds = triedIds + nextId
                                currentVideoId = nextId
                            } else {
                                isLoading = false
                                errorMessage = "YouTube player error $code"
                            }
                        }
                    }
                }
            }, "AndroidBridge")
        }
    }

    DisposableEffect(webView, currentVideoId) {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
              <meta name="referrer" content="strict-origin-when-cross-origin">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                #player, iframe { position:fixed; inset:0; width:100%; height:100%; border:0; background:#000; }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api"></script>
              <script>
                var player, timer;
                function onYouTubeIframeAPIReady() {
                  player = new YT.Player('player', {
                    host: 'https://www.youtube.com',
                    width: '100%',
                    height: '100%',
                    videoId: '$currentVideoId',
                    playerVars: {
                      autoplay: 1,
                      controls: 0,
                      disablekb: 1,
                      fs: 0,
                      modestbranding: 1,
                      playsinline: 1,
                      rel: 0,
                      iv_load_policy: 3,
                      origin: 'https://marqqo.github.io',
                      widget_referrer: 'https://marqqo.github.io/Wayline/'
                    },
                    events: {
                      onReady: function(e) {
                        AndroidBridge.onPlayerReady();
                        try { e.target.playVideo(); } catch (err) {}
                        timer = setInterval(function() {
                          try {
                            if (player && player.getDuration) {
                              var d = player.getDuration();
                              var c = player.getCurrentTime();
                              if (d > 0) AndroidBridge.onProgress(Math.max(0, d - c));
                            }
                          } catch (err) {}
                        }, 400);
                      },
                      onStateChange: function(e) {
                        if (e.data === YT.PlayerState.PLAYING) {
                          AndroidBridge.onPlayerReady();
                        }
                        if (e.data === YT.PlayerState.ENDED) {
                          clearInterval(timer);
                          AndroidBridge.onVideoCompleted();
                        }
                      },
                      onError: function(e) {
                        clearInterval(timer);
                        AndroidBridge.onVideoError(e && typeof e.data === 'number' ? e.data : -1);
                      }
                    }
                  });
                }
              </script>
            </body>
            </html>
        """.trimIndent()

        webView.onResume()
        webView.resumeTimers()
        // Using our real verified origin fixes YouTube Error 153 inside Android WebView!
        webView.loadDataWithBaseURL(
            "https://marqqo.github.io/Wayline/",
            html,
            "text/html",
            "UTF-8",
            null
        )

        onDispose {
            webView.onPause()
            webView.stopLoading()
            webView.destroy()
        }
    }

    // Intercept back press while video overlay is visible
    androidx.activity.compose.BackHandler(enabled = true) {
        showEarlyExitWarning = true
    }

    // Render directly in the main Activity Window (NOT a separate Compose Dialog Window),
    // which fixes black-screen HTML5 video with audio playing on ColorOS/MIUI/Samsung devices.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { webView },
            update = { view ->
                view.onResume()
                view.resumeTimers()
            },
            modifier = Modifier.fillMaxSize()
        )

        // Non-skippable touch shield while playing
        if (errorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            )
        }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = when {
                            errorMessage != null -> "Video unavailable"
                            remainingSeconds > 0 -> "Hint unlocks in ${remainingSeconds}s"
                            isLoading -> "Loading video..."
                            else -> "Watch full video to unlock Hint"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    onClick = { showEarlyExitWarning = true },
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = CircleShape,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("✕", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isLoading && errorMessage == null) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (errorMessage != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Could not load video", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(errorMessage ?: "", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = {
                            retryCount = 0
                            errorMessage = null
                            isLoading = true
                            val nextFallback = "qRZSZse-zzo"
                            currentVideoId = if (currentVideoId == nextFallback) "LDQOxQJu8io" else nextFallback
                        }) {
                            Text("Retry")
                        }
                        OutlinedButton(onClick = onDismissWithoutReward) {
                            Text("Close", color = Color.White)
                        }
                    }
            }
        }
    }

    if (showEarlyExitWarning) {
        AlertDialog(
            onDismissRequest = { showEarlyExitWarning = false },
            title = { Text("Close video?") },
            text = { Text("You need to watch the full video to unlock the Hint. Exit without reward?") },
            confirmButton = {
                TextButton(onClick = {
                    showEarlyExitWarning = false
                    onDismissWithoutReward()
                }) {
                    Text("Exit", color = Color(0xFFD32F2F))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEarlyExitWarning = false }) {
                    Text("Keep Watching")
                }
            }
        )
    }
}
