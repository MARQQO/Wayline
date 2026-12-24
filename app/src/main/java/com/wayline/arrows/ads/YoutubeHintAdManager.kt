package com.wayline.arrows.ads

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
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

    // Final safety fallback if network HTML/RSS parsing is blocked
    private val FALLBACK_VIDEOS = listOf(
        "KcYA0842RdE",
        "yCZwbMRQWbk",
        "5cNQlIvauws",
        "g9hPfSASKi0",
        "fLeKeo5b1O8",
        "H-sU4qj_0Js",
        "dH6h_uh-8Es"
    )

    private var cachedVideos: List<String> = emptyList()
    private var lastFetchTimeMs: Long = 0L
    private var lastPlayedVideoId: String? = null
    private const val CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun pickWeightedRandomVideoId(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedVideos.size < 20 || (now - lastFetchTimeMs) > CACHE_TTL_MS) {
            val fetched = fetchAllChannelVideos()
            if (fetched.isNotEmpty()) {
                cachedVideos = fetched
                lastFetchTimeMs = now
            }
        }
        val pool = cachedVideos.ifEmpty { FALLBACK_VIDEOS }
        val chosen = pickWithLatestBias(pool)
        lastPlayedVideoId = chosen
        chosen
    }

    private fun fetchAllChannelVideos(): List<String> {
        // 1. Primary: All-uploads playlist (returns up to 100 videos, covers all 79+ uploads newest-first)
        val fromPlaylist = fetchUrlText(UPLOADS_PLAYLIST_URL)?.let { html ->
            Regex(""""playlistVideoRenderer":\{"videoId":"([a-zA-Z0-9_-]{11})"""")
                .findAll(html)
                .map { it.groupValues[1] }
                .distinct()
                .toList()
        }.orEmpty()
        if (fromPlaylist.size >= 15) return fromPlaylist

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
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
            conn.disconnect()
            body
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Weighted random selection:
     * - Index 0 (latest upload) gets 1.5x weight (very slightly higher chance).
     * - All remaining videos get 1.0x weight.
     * - Avoids repeating the immediately previous video when pool size > 1.
     */
    private fun pickWithLatestBias(videos: List<String>): String {
        if (videos.size == 1) return videos[0]
        val candidates = videos.filterIndexed { _, id -> id != lastPlayedVideoId }
            .ifEmpty { videos }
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
    videoId: String,
    onHintUnlocked: () -> Unit,
    onDismissWithoutReward: () -> Unit
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var isLoading by remember { mutableStateOf(true) }
    var remainingSeconds by remember { mutableIntStateOf(-1) }
    var showEarlyExitWarning by remember { mutableStateOf(false) }
    var rewardGranted by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webChromeClient = WebChromeClient()
            setBackgroundColor(android.graphics.Color.BLACK)

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onPlayerReady() {
                    mainHandler.post { isLoading = false }
                }

                @JavascriptInterface
                fun onProgress(remainingSec: Double) {
                    mainHandler.post {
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
                fun onVideoError() {
                    mainHandler.post {
                        isLoading = false
                        playerError = true
                    }
                }
            }, "AndroidBridge")
        }
    }

    DisposableEffect(videoId) {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                #player { width:100vw; height:100vh; }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api"></script>
              <script>
                var player, timer;
                function onYouTubeIframeAPIReady() {
                  player = new YT.Player('player', {
                    videoId: '$videoId',
                    playerVars: {
                      autoplay: 1,
                      controls: 0,
                      disablekb: 1,
                      fs: 0,
                      modestbranding: 1,
                      playsinline: 1,
                      rel: 0,
                      iv_load_policy: 3
                    },
                    events: {
                      onReady: function(e) {
                        AndroidBridge.onPlayerReady();
                        e.target.playVideo();
                        timer = setInterval(function() {
                          if (player && player.getDuration) {
                            var d = player.getDuration();
                            var c = player.getCurrentTime();
                            if (d > 0) AndroidBridge.onProgress(Math.max(0, d - c));
                          }
                        }, 400);
                      },
                      onStateChange: function(e) {
                        if (e.data === YT.PlayerState.ENDED) {
                          clearInterval(timer);
                          AndroidBridge.onVideoCompleted();
                        }
                      },
                      onError: function() {
                        clearInterval(timer);
                        AndroidBridge.onVideoError();
                      }
                    }
                  });
                }
              </script>
            </body>
            </html>
        """.trimIndent()

        webView.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)

        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Dialog(
        onDismissRequest = { showEarlyExitWarning = true },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize()
            )

            // Non-skippable touch shield over the player
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            )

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
                            playerError -> "Video unavailable"
                            remainingSeconds > 0 -> "Hint unlocks in ${remainingSeconds}s"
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

            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (playerError) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Could not load video", color = Color.White, fontSize = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onDismissWithoutReward) {
                        Text("Close")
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
