package com.music.bitchord.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.Http
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class UpdateFileProvider : FileProvider()

data class ReleaseUpdate(
    val tagName: String,
    val title: String,
    val notes: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val sizeBytes: Long,
)

/**
 * Silently checks GitHub Releases (`Swayam-source/Zen`) in the background on every app launch.
 * Matches the installed APK's SHA-256 against GitHub's release asset `digest` so sideloaded
 * builds from GitHub Actions that are later uploaded to Releases never trigger a false update.
 */
object AppUpdater {
    private const val PREFS = "zen_in_app_updater"
    private const val GITHUB_REPO = "Swayam-source/Zen"

    private fun pkgUpdateTime(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    /**
     * Normalizes version/tag strings like "V1.5", "v1.5.0", "1.5-beta1" to canonical
     * numeric form ("1.5") so case, leading v/V, and trailing ".0" never cause false mismatches.
     */
    private fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").trim()
        if (trimmed.isEmpty()) return ""
        val parts = trimmed.split(".")
        if (parts.all { it.toIntOrNull() != null }) {
            val nums = parts.map { it.toInt() }.toMutableList()
            while (nums.size > 1 && nums.last() == 0) nums.removeAt(nums.lastIndex)
            return nums.joinToString(".")
        }
        return trimmed.lowercase()
    }

    /**
     * Computes (and caches per installed APK file) the SHA-256 hex digest of the currently
     * running APK from `applicationInfo.sourceDir`. Requires zero special permissions.
     */
    private fun installedApkInfo(
        context: Context,
        prefs: SharedPreferences,
    ): Pair<String?, Long> = runCatching {
        val apkFile = File(context.applicationInfo.sourceDir)
        if (!apkFile.exists() || !apkFile.canRead()) return@runCatching null to 0L
        val size = apkFile.length()
        val fpKey = "${apkFile.absolutePath}:$size:${apkFile.lastModified()}"
        val cachedKey = prefs.getString("apk_fp_key", null)
        val cachedHash = prefs.getString("apk_fp_sha256", null)
        if (cachedKey == fpKey && !cachedHash.isNullOrBlank()) {
            return@runCatching cachedHash to size
        }

        val digest = MessageDigest.getInstance("SHA-256")
        apkFile.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        prefs.edit()
            .putString("apk_fp_key", fpKey)
            .putString("apk_fp_sha256", hex)
            .apply()
        hex to size
    }.getOrDefault(null to 0L)

    suspend fun checkLatest(context: Context): ReleaseUpdate? = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val curTime = pkgUpdateTime(context)
            val pendingTime = prefs.getLong("pending_base_time", 0L)
            if (pendingTime in 1 until curTime) {
                prefs.edit()
                    .putString("installed_tag", prefs.getString("pending_tag", ""))
                    .putLong("installed_tag_time", curTime)
                    .remove("pending_base_time")
                    .apply()
            }
            if (prefs.contains("dismissed_tag")) {
                prefs.edit().remove("dismissed_tag").apply()
            }

            val req = Request.Builder()
                .url("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .build()
            val body = Http.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()
            } ?: return@withContext null

            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) return@withContext null

            val installedTagTime = prefs.getLong("installed_tag_time", 0L)
            val installedTag = if (curTime > 0L && installedTagTime == curTime) {
                prefs.getString("installed_tag", "").orEmpty()
            } else {
                ""
            }
            val normTag = normalizeVersion(tag)
            val normInstalledTag = normalizeVersion(installedTag)
            val normCur = normalizeVersion(BuildConfig.VERSION_NAME)

            if (
                tag.equals(installedTag, ignoreCase = true) ||
                (normTag.isNotEmpty() && normTag == normInstalledTag) ||
                (normTag.isNotEmpty() && normTag == normCur)
            ) {
                return@withContext null
            }

            val (installedSha256, installedSize) = installedApkInfo(context, prefs)
            val releaseUrl = json.optString("html_url")
                .ifBlank { "https://github.com/$GITHUB_REPO/releases/latest" }

            var chosenUrl: String? = null
            var chosenSize = 0L
            var chosenPriority = -1
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().lowercase()
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val state = if (a.isNull("state")) "uploaded" else a.optString("state", "uploaded")
                    if (state.equals("starter", ignoreCase = true)) continue
                    val name = a.optString("name").lowercase()
                    val url = a.optString("browser_download_url")
                    val assetSize = a.optLong("size", 0L)
                    if (!name.endsWith(".apk") || url.isEmpty()) continue

                    // Guard against JSONObject.optString returning literal "null" for JSON null
                    val rawDigest = if (a.isNull("digest")) "" else a.optString("digest", "").trim()
                    val assetSha256 = rawDigest
                        .removePrefix("sha256:")
                        .removePrefix("SHA256:")
                        .trim()

                    val matchesInstalledApk = when {
                        assetSha256.length == 64 && !installedSha256.isNullOrBlank() ->
                            assetSha256.equals(installedSha256, ignoreCase = true)
                        assetSha256.isEmpty() && assetSize > 1_000_000L && installedSize == assetSize ->
                            true
                        else -> false
                    }

                    if (matchesInstalledApk) {
                        prefs.edit()
                            .putString("installed_tag", tag)
                            .putLong("installed_tag_time", curTime)
                            .apply()
                        return@withContext null
                    }

                    val priority = when {
                        name.contains("universal") -> 3
                        abi.isNotEmpty() && name.contains(abi) -> 2
                        else -> 1
                    }
                    if (priority > chosenPriority) {
                        chosenPriority = priority
                        chosenUrl = url
                        chosenSize = assetSize
                    }
                }
            }

            ReleaseUpdate(
                tagName = tag,
                title = json.optString("name").ifBlank { "Zen $tag" },
                notes = json.optString("body").trim(),
                releaseUrl = releaseUrl,
                apkUrl = chosenUrl,
                sizeBytes = chosenSize,
            )
        }.getOrNull()
    }

    /** Kept for binary/source compatibility; reminders stay active across launches. */
    fun dismiss(context: Context, tag: String) {
        // Intentionally does not persist dismissal so the user is reminded on every launch.
    }

    suspend fun downloadApk(
        context: Context,
        update: ReleaseUpdate,
        onProgress: (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        val url = update.apkUrl ?: return@withContext null
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "zen-update.apk")
            if (outFile.exists()) outFile.delete()

            val req = Request.Builder().url(url).build()
            Http.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val body = res.body ?: return@withContext null
                val total = body.contentLength().takeIf { it > 0L } ?: update.sizeBytes
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(32_768)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                        }
                        output.flush()
                    }
                }
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("pending_tag", update.tagName)
                .putLong("pending_base_time", pkgUpdateTime(context))
                .apply()
            outFile
        }.getOrNull()
    }

    fun openReleasePage(context: Context, url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updateprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}

@Composable
fun AppUpdaterHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Silent background check on every cold app launch
    LaunchedEffect(Unit) {
        update = AppUpdater.checkLatest(context)
    }

    val current = update ?: return

    Dialog(
        onDismissRequest = { if (!downloading) update = null },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp)),
            color = Color(0xFF14141A),
            tonalElevation = 8.dp,
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Update Available",
                        fontFamily = SFProDisplay,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.W800,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = current.tagName,
                            fontFamily = SFProDisplay,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.W700,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${current.title} is ready to install.",
                    fontFamily = SFProDisplay,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.5.sp,
                )

                if (current.notes.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = current.notes,
                            fontFamily = SFProDisplay,
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }

                if (downloading) {
                    Spacer(Modifier.height(18.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.18f),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Downloading update… ${(progress * 100).toInt()}%",
                        fontFamily = SFProDisplay,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.5.sp,
                    )
                }

                errorText?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = it,
                        fontFamily = SFProDisplay,
                        color = Color(0xFFFF6B63),
                        fontSize = 12.5.sp,
                    )
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!downloading) {
                        Text(
                            text = "Later",
                            fontFamily = SFProDisplay,
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W600,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { update = null }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        val readyFile = downloadedFile
                        val hasApk = !current.apkUrl.isNullOrBlank()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .clickable {
                                    errorText = null
                                    if (!hasApk) {
                                        AppUpdater.openReleasePage(context, current.releaseUrl)
                                        update = null
                                    } else if (readyFile != null && readyFile.exists()) {
                                        if (AppUpdater.installApk(context, readyFile)) update = null
                                        else errorText = "Allow 'Install unknown apps' for Zen, then tap Install again."
                                    } else {
                                        downloading = true
                                        progress = 0f
                                        scope.launch {
                                            val file = AppUpdater.downloadApk(context, current) { progress = it }
                                            downloading = false
                                            if (file != null) {
                                                downloadedFile = file
                                                if (AppUpdater.installApk(context, file)) update = null
                                                else errorText = "Allow 'Install unknown apps' for Zen, then tap Install."
                                            } else {
                                                errorText = "Download failed. Please try again."
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = when {
                                    !hasApk -> "View Release"
                                    readyFile != null -> "Install"
                                    else -> "Update Now"
                                },
                                fontFamily = SFProDisplay,
                                color = Color(0xFF09090C),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.W700,
                            )
                        }
                    }
                }
            }
        }
    }
}
