package com.wayline.arrows.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val minSupportedVersionCode: Int,
    val apkUrl: String,
    val changelog: String,
    val isFrozen: Boolean
)

/**
 * Automatically relaunches Wayline straight into the newly installed version
 * after an in-app update completes.
 */
class UpdateReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                context.startActivity(launch)
            }
        }
    }
}

object AppUpdateManager {
    private const val VERSION_JSON_URL = "https://marqqo.github.io/Wayline/version.json"

    fun getCurrentVersionCode(context: Context): Int {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (_: Exception) {
            1
        }
    }

    /**
     * Checks https://marqqo.github.io/Wayline/version.json silently.
     * Applies the exact N-2 freeze rule:
     *   Example: latest = 8 -> versions 6, 7, 8 -> version <= 6 is FROZEN (mandatory update, no skip).
     *            latest = 9 -> versions 7, 8, 9 -> version <= 7 is FROZEN.
     */
    suspend fun checkForUpdate(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        return@withContext try {
            val conn = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
            conn.disconnect()
            if (body.isNullOrBlank()) return@withContext null

            val json = JSONObject(body)
            val latestCode = json.optInt("latestVersionCode", 0)
            val latestName = json.optString("latestVersionName", "")
            val minSupported = json.optInt("minSupportedVersionCode", (latestCode - 2).coerceAtLeast(1))
            val apkUrl = json.optString("apkUrl", "")
            val changelog = json.optString("changelog", "Performance improvements and new levels.")
            val currentCode = getCurrentVersionCode(context)

            if (latestCode > currentCode && apkUrl.startsWith("https://")) {
                AppUpdateInfo(
                    latestVersionCode = latestCode,
                    latestVersionName = latestName.ifBlank { "v$latestCode" },
                    minSupportedVersionCode = minSupported,
                    apkUrl = apkUrl,
                    changelog = changelog,
                    isFrozen = currentCode <= minSupported
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Streams the APK directly into app cacheDir/updates/wayline-update.apk
     * with zero external browser redirect.
     */
    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float, Long, Long) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        return@withContext try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "wayline-update.apk")
            if (outFile.exists()) outFile.delete()

            var currentUrl = apkUrl
            var conn: HttpURLConnection? = null
            var redirects = 0
            while (redirects < 6) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
                val rc = c.responseCode
                if (rc in 300..399) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) return@withContext null
                    currentUrl = loc
                    redirects++
                } else if (rc in 200..299) {
                    conn = c
                    break
                } else {
                    c.disconnect()
                    return@withContext null
                }
            }
            val activeConn = conn ?: return@withContext null
            val totalBytes = activeConn.contentLengthLong.coerceAtLeast(-1L)
            var downloaded = 0L

            activeConn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L || (totalBytes > 0 && downloaded >= totalBytes)) {
                            val pct = if (totalBytes > 0) (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                            onProgress(pct, downloaded, totalBytes)
                            lastEmit = now
                        }
                    }
                    output.flush()
                }
            }
            activeConn.disconnect()
            if (outFile.length() > 1_000_000L) outFile else null
        } catch (_: Exception) {
            null
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return false
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
fun AppUpdateOverlay(
    info: AppUpdateInfo,
    context: Context,
    onDismissIfAllowed: () -> Unit
) {
    val colors = LocalWaylineColors.current
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(-1L) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var startDownloadTrigger by remember { mutableIntStateOf(0) }

    // Block back button when this old version is frozen
    androidx.activity.compose.BackHandler(enabled = true) {
        if (!info.isFrozen && !isDownloading) {
            onDismissIfAllowed()
        }
    }

    LaunchedEffect(startDownloadTrigger) {
        if (startDownloadTrigger > 0) {
            isDownloading = true
            statusText = "Downloading update directly..."
            val file = AppUpdateManager.downloadApk(context, info.apkUrl) { pct, dl, total ->
                progress = pct
                downloadedBytes = dl
                totalBytes = total
            }
            isDownloading = false
            if (file != null) {
                downloadedFile = file
                val started = AppUpdateManager.installApk(context, file)
                statusText = if (started) {
                    "Tap Install to finish updating & restart."
                } else {
                    "Allow 'Install unknown apps', then tap Install Now."
                }
            } else {
                statusText = "Download failed. Check internet & tap Retry."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (info.isFrozen) 0.94f else 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = if (info.isFrozen) Color(0xFFD32F2F).copy(alpha = 0.14f) else colors.primaryAction.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (info.isFrozen) "UPDATE REQUIRED" else "NEW UPDATE",
                        color = if (info.isFrozen) Color(0xFFD32F2F) else colors.primaryAction,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "Wayline ${info.latestVersionName}",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (info.isFrozen) {
                        "This old version is frozen. Update directly inside the app to keep playing."
                    } else {
                        info.changelog
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )

                if (isDownloading) {
                    Spacer(Modifier.height(18.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = colors.primaryAction
                    )
                    Spacer(Modifier.height(8.dp))
                    val mbDl = downloadedBytes / (1024f * 1024f)
                    val mbTotal = if (totalBytes > 0) totalBytes / (1024f * 1024f) else -1f
                    Text(
                        text = if (mbTotal > 0f) {
                            "${(progress * 100).toInt()}%  ·  ${"%.1f".format(mbDl)} / ${"%.1f".format(mbTotal)} MB"
                        } else {
                            "${"%.1f".format(mbDl)} MB downloaded"
                        },
                        color = colors.titleAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (statusText != null && !isDownloading) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = statusText ?: "",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = {
                        val readyFile = downloadedFile
                        if (readyFile != null && readyFile.exists()) {
                            val started = AppUpdateManager.installApk(context, readyFile)
                            if (!started) {
                                statusText = "Allow 'Install unknown apps', then tap Install Now."
                            }
                        } else {
                            startDownloadTrigger += 1
                        }
                    },
                    enabled = !isDownloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryAction,
                        contentColor = colors.primaryActionText
                    )
                ) {
                    Text(
                        text = when {
                            isDownloading -> "Updating..."
                            downloadedFile != null -> "Install Now"
                            statusText?.startsWith("Download failed") == true -> "Retry Update"
                            else -> "Update Now"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!info.isFrozen && !isDownloading) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onDismissIfAllowed) {
                        Text("Later", color = colors.textSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
