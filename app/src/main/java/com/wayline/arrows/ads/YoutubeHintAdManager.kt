package com.wayline.arrows.ads

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil
import kotlin.random.Random

object MarqqoVideoConfig {
    const val CHANNEL_ID = "UCCkFttWAgRHHY9k0N6XB9JQ"
    const val UPLOADS_PLAYLIST_ID = "UUCkFttWAgRHHY9k0N6XB9JQ"
    const val CHANNEL_URL = "https://youtube.com/@marqqo1?si=zzPKLzpoacyLGF83"
    const val CHANNEL_FALLBACK_URL = "https://www.youtube.com/@marqqo1"

    private const val UPLOADS_PLAYLIST_URL =
        "https://www.youtube.com/playlist?list=$UPLOADS_PLAYLIST_ID"
    private const val SHORTS_TAB_URL = "https://www.youtube.com/@marqqo1/shorts"
    private const val VIDEOS_TAB_URL = "https://www.youtube.com/@marqqo1/videos"
    private const val RSS_URL =
        "https://www.youtube.com/feeds/videos.xml?channel_id=$CHANNEL_ID"

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    // Verified live @marqqo1 video IDs used only if all network scrapes are blocked
    private val FALLBACK_VIDEOS = listOf(
        "qRZSZse-zzo",
        "LDQOxQJu8io",
        "UrzLLLBG5oQ",
        "XIBV7th4KbI",
        "hnASxPbaoVQ",
        "5-ZXZkAFljA"
    )

    private val cachedVideos = CopyOnWriteArrayList<String>()
    private val recentPlayedIds = ArrayDeque<String>()
    private const val MAX_RECENT_HISTORY = 12
    @Volatile private var lastFetchTimeMs: Long = 0L
    @Volatile private var isFetching: Boolean = false
    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    /** Live count of scraped @marqqo1 videos (0 until cache is warmed up). */
    val cachedVideoCount: Int
        get() = cachedVideos.size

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

    /** Silently pre-fetches the @marqqo1 catalog in the background so Hint opens instantly. */
    suspend fun warmUpCache() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (isFetching) return@withContext
        if (cachedVideos.size >= 10 && (now - lastFetchTimeMs) <= CACHE_TTL_MS) return@withContext
        isFetching = true
        try {
            val fetched = fetchAllChannelVideos()
            if (fetched.isNotEmpty()) {
                cachedVideos.clear()
                cachedVideos.addAll(fetched)
                lastFetchTimeMs = now
            }
        } finally {
            isFetching = false
        }
    }

    /** Picks a fresh weighted video from the live @marqqo1 pool, avoiding recently played IDs. */
    suspend fun pickWeightedRandomVideoId(excludeIds: Set<String> = emptySet()): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedVideos.size < 10 || (now - lastFetchTimeMs) > CACHE_TTL_MS) {
            val fetched = fetchAllChannelVideos()
            if (fetched.isNotEmpty()) {
                cachedVideos.clear()
                cachedVideos.addAll(fetched)
                lastFetchTimeMs = now
            }
        }
        val pool = if (cachedVideos.isNotEmpty()) cachedVideos.toList() else FALLBACK_VIDEOS
        val history = synchronized(recentPlayedIds) { recentPlayedIds.toSet() }
        val fresh = pool.filterNot { it in excludeIds || it in history }
        val fallbackPool = when {
            fresh.isNotEmpty() -> fresh
            pool.any { it !in excludeIds } -> pool.filterNot { it in excludeIds }
            else -> pool
        }
        val chosen = pickWithLatestBias(fallbackPool, latestId = pool.first())
        synchronized(recentPlayedIds) {
            recentPlayedIds.remove(chosen)
            recentPlayedIds.addLast(chosen)
            while (recentPlayedIds.size > MAX_RECENT_HISTORY) {
                recentPlayedIds.removeFirst()
            }
        }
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
        return fetchUrlText(RSS_URL)?.let { xml ->
            Regex("<yt:videoId>([^<]+)</yt:videoId>")
                .findAll(xml)
                .map { it.groupValues[1].trim() }
                .distinct()
                .toList()
        }.orEmpty()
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

    private fun pickWithLatestBias(candidates: List<String>, latestId: String): String {
        if (candidates.size == 1) return candidates[0]
        val weights = candidates.map { id -> if (id == latestId) 1.8 else 1.0 }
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
        text = { Text("Please turn on your internet connection to watch a short MARQQO video and unlock a Hint.") },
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var currentVideoId by remember(initialVideoId) { mutableStateOf(initialVideoId) }
    var triedIds by remember(initialVideoId) { mutableStateOf(setOf(initialVideoId)) }
    var retryCount by remember(initialVideoId) { mutableIntStateOf(0) }

    var isLoading by remember(currentVideoId) { mutableStateOf(true) }
    var isBuffering by remember(currentVideoId) { mutableStateOf(false) }
    var needsTapToPlay by remember(currentVideoId) { mutableStateOf(false) }
    var remainingSeconds by remember(currentVideoId) { mutableIntStateOf(-1) }
    var progressFrac by remember(currentVideoId) { mutableFloatStateOf(0f) }
    var lastProgressAtMs by remember(currentVideoId) { mutableLongStateOf(System.currentTimeMillis()) }
    var showEarlyExitWarning by remember { mutableStateOf(false) }
    var rewardGranted by remember { mutableStateOf(false) }
    var errorMessage by remember(currentVideoId) { mutableStateOf<String?>(null) }

    suspend fun switchToNextLiveVideo(reason: String) {
        if (rewardGranted) return
        if (retryCount < 4) {
            retryCount += 1
            val nextId = MarqqoVideoConfig.pickWeightedRandomVideoId(excludeIds = triedIds)
            triedIds = triedIds + nextId
            isLoading = true
            isBuffering = false
            needsTapToPlay = false
            errorMessage = null
            currentVideoId = nextId
        } else {
            isLoading = false
            isBuffering = false
            errorMessage = reason
        }
    }

    // Watchdog: switch videos if initial load stalls > 11s OR playback stalls without progress > 12s
    LaunchedEffect(currentVideoId) {
        val startedAt = System.currentTimeMillis()
        while (!rewardGranted && errorMessage == null) {
            delay(1500L)
            val now = System.currentTimeMillis()
            if (isLoading && (now - startedAt) > 11_000L) {
                switchToNextLiveVideo("Video took too long to load")
                break
            }
            if (!isLoading && !needsTapToPlay && (now - lastProgressAtMs) > 12_000L) {
                switchToNextLiveVideo("Playback stalled — please retry")
                break
            }
        }
    }

    // Track disposed flag per WebView so stale JS callbacks from previous videos are ignored
    val disposedRef = remember(currentVideoId) { booleanArrayOf(false) }

    val webView = remember(currentVideoId) {
        WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true

            // Third-party cookies help YouTube HTML5 embedded player pass session checks cleanly
            try {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(this, true)
            } catch (_: Exception) {}

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.setSupportMultipleWindows(false)
            // Use clean mobile Chrome UA so YouTube serves a compatible HTML5 player
            settings.userAgentString = settings.userAgentString.replace("; wv", "")

            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap {
                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true && !disposedRef[0]) {
                        mainHandler.post {
                            if (disposedRef[0]) return@post
                            isLoading = false
                            errorMessage = "Network error (${error?.errorCode ?: -1})"
                        }
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    if (!disposedRef[0]) {
                        mainHandler.post {
                            if (!disposedRef[0]) {
                                scope.launch { switchToNextLiveVideo("Video renderer restarted") }
                            }
                        }
                    }
                    return true
                }
            }
            setBackgroundColor(android.graphics.Color.BLACK)

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onPlayerReady() {
                    mainHandler.post {
                        if (disposedRef[0]) return@post
                        isLoading = false
                        lastProgressAtMs = System.currentTimeMillis()
                    }
                }

                @JavascriptInterface
                fun onBuffering(active: Boolean) {
                    mainHandler.post {
                        if (disposedRef[0]) return@post
                        isBuffering = active
                    }
                }

                @JavascriptInterface
                fun onNeedsTapToPlay() {
                    mainHandler.post {
                        if (disposedRef[0]) return@post
                        isLoading = false
                        needsTapToPlay = true
                    }
                }

                @JavascriptInterface
                fun onProgress(currentSec: Double, durationSec: Double) {
                    mainHandler.post {
                        if (disposedRef[0]) return@post
                        isLoading = false
                        isBuffering = false
                        needsTapToPlay = false
                        lastProgressAtMs = System.currentTimeMillis()
                        if (durationSec > 0.0) {
                            remainingSeconds = ceil((durationSec - currentSec).coerceAtLeast(0.0)).toInt()
                            progressFrac = (currentSec / durationSec).toFloat().coerceIn(0f, 1f)
                        }
                    }
                }

                @JavascriptInterface
                fun onVideoCompleted() {
                    mainHandler.post {
                        if (disposedRef[0] || rewardGranted) return@post
                        rewardGranted = true
                        onHintUnlocked()
                    }
                }

                @JavascriptInterface
                fun onVideoError(code: Int) {
                    mainHandler.post {
                        if (disposedRef[0] || rewardGranted) return@post
                        scope.launch { switchToNextLiveVideo("YouTube player error $code") }
                    }
                }
            }, "AndroidBridge")
        }
    }

    // Pause/resume WebView cleanly when user leaves/returns to the app
    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                Lifecycle.Event.ON_RESUME -> {
                    webView.onResume()
                    webView.resumeTimers()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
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
              <script src="https://www.youtube.com/iframe_api" onerror="AndroidBridge.onVideoError(999)"></script>
              <script>
                var player, timer, playGuard;
                function startSafePlayback() {
                  if (!player) return;
                  try { player.playVideo(); } catch (err) {}
                  clearTimeout(playGuard);
                  playGuard = setTimeout(function() {
                    try {
                      if (player && player.getPlayerState && player.getPlayerState() !== 1 && player.getPlayerState() !== 3) {
                        player.mute();
                        player.playVideo();
                        setTimeout(function() {
                          try {
                            if (player && player.getPlayerState && player.getPlayerState() !== 1 && player.getPlayerState() !== 3) {
                              AndroidBridge.onNeedsTapToPlay();
                            }
                          } catch (e) {}
                        }, 1400);
                      }
                    } catch (e) {}
                  }, 1800);
                }
                function manualPlay() {
                  if (!player) return;
                  try { player.unMute(); player.playVideo(); } catch (e) {}
                }
                function cleanupPlayer() {
                  clearInterval(timer);
                  clearTimeout(playGuard);
                  try { if (player && player.stopVideo) player.stopVideo(); } catch (e) {}
                }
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
                        startSafePlayback();
                        clearInterval(timer);
                        timer = setInterval(function() {
                          try {
                            if (player && player.getDuration) {
                              var d = player.getDuration();
                              var c = player.getCurrentTime();
                              if (d > 0) AndroidBridge.onProgress(c, d);
                            }
                          } catch (err) {}
                        }, 350);
                      },
                      onStateChange: function(e) {
                        if (e.data === YT.PlayerState.PLAYING) {
                          clearTimeout(playGuard);
                          AndroidBridge.onPlayerReady();
                          AndroidBridge.onBuffering(false);
                        } else if (e.data === YT.PlayerState.BUFFERING) {
                          AndroidBridge.onBuffering(true);
                        } else if (e.data === YT.PlayerState.ENDED) {
                          clearInterval(timer);
                          clearTimeout(playGuard);
                          AndroidBridge.onVideoCompleted();
                        }
                      },
                      onError: function(e) {
                        clearInterval(timer);
                        clearTimeout(playGuard);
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
        webView.loadDataWithBaseURL(
            "https://marqqo.github.io/Wayline/",
            html,
            "text/html",
            "UTF-8",
            null
        )

        onDispose {
            disposedRef[0] = true
            mainHandler.removeCallbacksAndMessages(null)
            try {
                webView.evaluateJavascript("cleanupPlayer();", null)
                webView.removeJavascriptInterface("AndroidBridge")
            } catch (_: Exception) {}
            webView.onPause()
            webView.stopLoading()
            webView.destroy()
        }
    }

    BackHandler(enabled = true) {
        showEarlyExitWarning = true
    }

    // Rendered directly inside the main Activity Window (fixes ColorOS/MIUI black-screen video bug)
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

        // Non-skippable touch shield while playing (or tap-to-play if browser autoplay held it)
        if (errorMessage == null && !needsTapToPlay) {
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

        // Top HUD bar: MARQQO badge + countdown + close button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFFFF0000).copy(alpha = 0.88f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "MARQQO",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = when {
                            errorMessage != null -> "Video unavailable"
                            remainingSeconds > 0 -> "Hint unlocks in ${remainingSeconds}s"
                            needsTapToPlay -> "Tap Play to start"
                            isBuffering -> "Buffering..."
                            isLoading -> "Loading video..."
                            else -> "Watch full video to unlock Hint"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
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

        // Smooth bottom progress bar
        if (errorMessage == null && progressFrac > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFrac)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFFFF3B30))
                )
            }
        }

        if ((isLoading || isBuffering) && errorMessage == null && !needsTapToPlay) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (needsTapToPlay && errorMessage == null) {
            Button(
                onClick = {
                    needsTapToPlay = false
                    lastProgressAtMs = System.currentTimeMillis()
                    webView.evaluateJavascript("manualPlay();", null)
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text("▶  Play Video for Hint", color = Color.White, fontWeight = FontWeight.Bold)
            }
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
                        scope.launch {
                            val freshId = MarqqoVideoConfig.pickWeightedRandomVideoId(excludeIds = triedIds)
                            triedIds = triedIds + freshId
                            currentVideoId = freshId
                        }
                    }) {
                        Text("Try Another Video")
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
