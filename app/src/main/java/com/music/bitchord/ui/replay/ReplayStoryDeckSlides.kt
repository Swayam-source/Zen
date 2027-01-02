package com.music.bitchord.ui.replay

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.Http
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningAgeProfile
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.RankedSong
import com.music.bitchord.data.stats.ReplayPeriod
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.data.stats.computeListeningAge
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.replay.year.ReplayYear
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.core.graphics.ColorUtils
import com.music.bitchord.ui.player.rememberArtworkColors
import androidx.compose.ui.draw.clipToBounds

/** Extra-heavy display cut for oversized Replay hero counters & headlines. */
internal val ReplayHeavyFont = FontFamily(
    Font(R.font.sf_pro_display_heavy, FontWeight.W900),
)

internal val POSTER_MESH_PALETTE = MeshPalette(
    listOf(
        Color(0xFFF5B800),
        Color(0xFFC82333),
        Color(0xFFE87A1E),
        Color(0xFF140705),
    ),
)

internal sealed interface DeckSlide {
    data object Welcome : DeckSlide
    data object ListeningTime : DeckSlide
    data object TopArtistsCards : DeckSlide
    data object SongRevealCarousel : DeckSlide
    data object TopSongsList : DeckSlide
    data object AlbumRevealCarousel : DeckSlide
    data object TopAlbumsList : DeckSlide
    data object TopGenres : DeckSlide
    data object ListeningRhythm : DeckSlide
    data object ListeningAge : DeckSlide
    data object SummaryPoster : DeckSlide
}

internal data class ShareSelectionSnapshot(
    val slide: DeckSlide,
    val artistIndex: Int,
    val songIndex: Int,
    val albumIndex: Int,
    val genreIndex: Int,
)

/**
 * Carries the exact slide & carousel rank selected inside [ReplayStories] over to
 * [ReplayShareSheet] without altering external callback signatures.
 */
internal object ReplayShareSelection {
    @Volatile var slide: DeckSlide? = null
    @Volatile var artistIndex: Int = 0
    @Volatile var songIndex: Int = 0
    @Volatile var albumIndex: Int = 0
    @Volatile var genreIndex: Int = 0

    fun capture(
        slide: DeckSlide,
        artistIndex: Int,
        songIndex: Int = 0,
        albumIndex: Int = 0,
        genreIndex: Int = 0,
    ) {
        this.slide = slide
        this.artistIndex = artistIndex
        this.songIndex = songIndex
        this.albumIndex = albumIndex
        this.genreIndex = genreIndex
    }

    @Volatile var pendingStartSlide: DeckSlide? = null

    fun consumePendingStart(): DeckSlide? {
        val next = pendingStartSlide
        pendingStartSlide = null
        return next
    }

    fun clear() {
        slide = null
        artistIndex = 0
        songIndex = 0
        albumIndex = 0
        genreIndex = 0
    }
}

/**
 * Pre-decodes and pre-rounds up to 10 crisp 360x360 hi-res mosaic cover bitmaps ONCE off the
 * main thread so the 4x7 Song Search mosaic stays razor-sharp (even when zoomed to 1.68x)
 * while rendering in a single GPU Canvas at locked 120 FPS.
 */
internal object MosaicTileCache {
    private const val TILE_PX = 360
    private const val TILE_RADIUS_PX = 38f
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    fun get(url: String?): ImageBitmap? = url?.let { cache[it] }

    suspend fun warm(context: Context, summary: ReplaySummary) {
        val urls = summary.songs.take(10).mapNotNull { it.song.thumbnailUrl }.distinct()
        withContext(Dispatchers.IO) {
            urls.forEach { url ->
                if (cache.containsKey(url)) return@forEach
                val bmp = loadHiResTileBitmap(context, url) ?: return@forEach
                val rounded = makeRoundedTile(bmp, TILE_PX, TILE_RADIUS_PX)
                cache[url] = rounded.asImageBitmap()
            }
        }
    }

    private suspend fun loadHiResTileBitmap(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context)
            .data(url.artworkAt(HEADER_ART_PX))
            .allowHardware(false)
            .build()
        (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
    }.getOrNull() ?: loadBitmap(context, url)

    private fun makeRoundedTile(src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(out)
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
        paint.isDither = true
        val dst = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        canvas.drawRoundRect(dst, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val side = minOf(src.width, src.height)
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        val srcRect = Rect(left, top, left + side, top + side)
        canvas.drawBitmap(src, srcRect, dst, paint)
        return out
    }
}

/**
 * Shared in-memory cache + multi-channel parallel prefetcher for Replay Song Reveal lyrics.
 *
 * Races three independent channels simultaneously so lyrics work reliably on any network
 * even when Replay buckets lack track lengths:
 *  1. YouTube Music / SimpMusic / Genius via [LyricsRepository] (zero duration required)
 *  2. LrcLib duration-independent `/api/search`
 *  3. Full [LyricsRepository] backed by real track duration resolved via iTunes Search
 *
 * Also persists the user's tapped quote index per song and exposes [awaitQuotes] so
 * [ReplayShareSheet] always exports the exact lyric quote cleanly.
 */
internal object ReplayLyricsCache {
    private const val USER_AGENT = "BitChord/${BuildConfig.VERSION_NAME} (https://github.com/Swayam-source)"
    private const val RETRY_MISS_MS = 20_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, List<String>>()
    private val selectedStep = ConcurrentHashMap<String, Int>()
    private val lastMissAt = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun linesFor(videoId: String): List<String> = cache[videoId].orEmpty()

    fun selectedIndex(videoId: String): Int = selectedStep[videoId] ?: 0

    fun advance(videoId: String) {
        val size = cache[videoId]?.size ?: return
        if (size <= 1) return
        selectedStep[videoId] = ((selectedStep[videoId] ?: 0) + 1) % size
        _revision.value++
    }

    fun warmSongs(context: Context, songs: List<Song>) {
        val appCtx = context.applicationContext
        songs.distinctBy { it.videoId }.take(5).forEach { song ->
            ensureLoaded(appCtx, song)
        }
    }

    fun ensureLoaded(context: Context, song: Song) {
        val id = song.videoId
        if (id.isBlank()) return
        if (!cache[id].isNullOrEmpty()) return
        val missedAt = lastMissAt[id]
        if (missedAt != null && System.currentTimeMillis() - missedAt < RETRY_MISS_MS) return
        if (!inFlight.add(id)) return

        val appCtx = context.applicationContext
        scope.launch {
            try {
                val lines = fetchBestQuotes(appCtx, song)
                if (lines.isNotEmpty()) {
                    cache[id] = lines
                    lastMissAt.remove(id)
                    _revision.value++
                } else {
                    lastMissAt[id] = System.currentTimeMillis()
                }
            } finally {
                inFlight.remove(id)
            }
        }
    }

    /**
     * Returns cached quotes immediately if present, otherwise fetches (or awaits an in-flight
     * lookup) up to [timeoutMs] so Share exports never capture an empty lyric area.
     */
    suspend fun awaitQuotes(context: Context, song: Song, timeoutMs: Long = 3_200L): List<String> {
        val id = song.videoId
        if (id.isBlank()) return emptyList()
        cache[id]?.takeIf { it.isNotEmpty() }?.let { return it }

        // Force retry if an earlier background call timed out
        lastMissAt.remove(id)
        ensureLoaded(context, song)

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            cache[id]?.takeIf { it.isNotEmpty() }?.let { return it }
            if (id !in inFlight) break
            delay(80L)
        }
        return cache[id].orEmpty()
    }

    private suspend fun fetchBestQuotes(context: Context, song: Song): List<String> = withContext(Dispatchers.IO) {
        // 1. Local embedded lyrics (instant, zero network)
        val embedded = song.localUri?.let { uri ->
            runCatching { EmbeddedLyrics.forUri(context, uri) }.getOrNull()
        }
        if (!embedded.isNullOrEmpty()) {
            val quotes = selectQuotes(embedded.filter { !it.isGap }.map { it.text })
            if (quotes.isNotEmpty()) return@withContext quotes
        }

        // 2. Parallel multi-channel race: YT Music + SimpMusic + Genius | LrcLib search | iTunes duration + LyricsRepository
        withTimeoutOrNull(8_500L) {
            coroutineScope {
                val ytAndDirect = async {
                    runCatching {
                        val directSources = setOf(
                            LyricsSource.YOUTUBE_MUSIC,
                            LyricsSource.SIMP_MUSIC,
                            LyricsSource.GENIUS,
                        )
                        val directOrder = listOf(
                            LyricsSource.YOUTUBE_MUSIC,
                            LyricsSource.SIMP_MUSIC,
                            LyricsSource.GENIUS,
                        )
                        val lines = LyricsRepository.lyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationMs = song.durationText.durationMillis().takeIf { it > 0L } ?: 0L,
                            album = song.albumName,
                            sources = directSources,
                            order = directOrder,
                        )?.lines.orEmpty()
                        selectQuotes(lines.filter { !it.isGap }.map { it.text })
                    }.getOrNull().orEmpty()
                }

                val lrcSearch = async {
                    runCatching { fetchFromLrcLibSearch(song) }.getOrNull().orEmpty()
                }

                val timedRepo = async {
                    runCatching {
                        val knownDur = song.durationText.durationMillis().takeIf { it > 0L }
                            ?: resolveDurationViaItunes(song)
                            ?: 0L
                        if (knownDur <= 0L) return@runCatching emptyList()
                        val sources = AppSettings.lyricsSources.value
                            .ifEmpty { LyricsSource.entries.toSet() }
                        val order = AppSettings.lyricsSourceOrder.value
                            .ifEmpty { LyricsSource.entries }
                        val lines = LyricsRepository.lyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationMs = knownDur,
                            album = song.albumName,
                            sources = sources,
                            order = order,
                        )?.lines.orEmpty()
                        selectQuotes(lines.filter { !it.isGap }.map { it.text })
                    }.getOrNull().orEmpty()
                }

                val fromLrc = lrcSearch.await()
                if (fromLrc.isNotEmpty()) {
                    ytAndDirect.cancel()
                    timedRepo.cancel()
                    return@coroutineScope fromLrc
                }
                val fromYt = ytAndDirect.await()
                if (fromYt.isNotEmpty()) {
                    timedRepo.cancel()
                    return@coroutineScope fromYt
                }
                timedRepo.await()
            }
        }.orEmpty()
    }

    private fun resolveDurationViaItunes(song: Song): Long? {
        val leadArtist = (ListeningStats.primaryArtist(song.artist) ?: song.artist).trim()
        val cleanTitle = cleanTitleForSearch(song.title)
        val term = "$cleanTitle $leadArtist".trim()
        if (term.isBlank()) return null

        val url = "https://itunes.apple.com/search?term=${Uri.encode(term)}&entity=song&limit=5"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val body = runCatching {
            Http.client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.string()
            }
        }.getOrNull() ?: return null

        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return null
        val targetTitle = norm(cleanTitle)
        val targetArtist = norm(leadArtist)
        var fallbackMs: Long? = null
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val ms = obj.optLong("trackTimeMillis", 0L).takeIf { it > 30_000L } ?: continue
            if (fallbackMs == null) fallbackMs = ms
            val cTitle = norm(cleanTitleForSearch(obj.optString("trackName", "")))
            val cArtist = norm(obj.optString("artistName", ""))
            val tOk = targetTitle.isNotEmpty() && (cTitle == targetTitle || cTitle.contains(targetTitle) || targetTitle.contains(cTitle))
            val aOk = targetArtist.isNotEmpty() && (cArtist == targetArtist || cArtist.contains(targetArtist) || targetArtist.contains(cArtist))
            if (tOk && aOk) return ms
        }
        return fallbackMs
    }

    private fun fetchFromLrcLibSearch(song: Song): List<String> {
        val leadArtist = (ListeningStats.primaryArtist(song.artist) ?: song.artist).trim()
        val cleanTitle = cleanTitleForSearch(song.title)
        if (cleanTitle.isBlank()) return emptyList()

        val urls = buildList {
            if (leadArtist.isNotBlank()) {
                add(
                    "https://lrclib.net/api/search?track_name=${Uri.encode(cleanTitle)}" +
                        "&artist_name=${Uri.encode(leadArtist)}",
                )
            }
            add("https://lrclib.net/api/search?q=${Uri.encode("$cleanTitle $leadArtist".trim())}")
        }

        val targetTitle = norm(cleanTitle)
        val targetArtist = norm(leadArtist)

        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            val body = runCatching {
                Http.client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null else res.body?.string()
                }
            }.getOrNull() ?: continue

            val arr = runCatching { JSONArray(body) }.getOrNull() ?: continue
            if (arr.length() == 0) continue

            var bestText: String? = null
            var bestScore = -1
            for (i in 0 until arr.length().coerceAtMost(8)) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("instrumental", false)) continue
                val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                val rawLyrics = synced ?: plain ?: continue

                val candTitle = norm(cleanTitleForSearch(obj.optString("trackName", "")))
                val candArtist = norm(obj.optString("artistName", ""))
                var score = if (synced != null) 2 else 1
                if (targetTitle.isNotEmpty() && (candTitle == targetTitle || candTitle.contains(targetTitle) || targetTitle.contains(candTitle))) {
                    score += 5
                }
                if (targetArtist.isNotEmpty() && (candArtist == targetArtist || candArtist.contains(targetArtist) || targetArtist.contains(candArtist))) {
                    score += 5
                }
                if (score > bestScore) {
                    bestScore = score
                    bestText = rawLyrics
                }
            }

            if (bestText != null) {
                val rawLines = bestText.lineSequence()
                    .map { it.replace(TIMESTAMP_REGEX, "").trim() }
                    .toList()
                val quotes = selectQuotes(rawLines)
                if (quotes.isNotEmpty()) return quotes
            }
        }
        return emptyList()
    }

    /**
     * Picks up to 8 memorable quotable lines, prioritizing repeated chorus lines
     * and mid-track lyrics over intros/ad-libs.
     */
    private fun selectQuotes(rawLines: List<String>): List<String> {
        val cleaned = rawLines
            .map { line ->
                line.replace(TIMESTAMP_REGEX, "")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
            }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("[") &&
                    !line.endsWith("]") &&
                    !META_LINE_REGEX.containsMatchIn(line)
            }

        if (cleaned.isEmpty()) return emptyList()

        val ideal = cleaned.filter { it.length in 16..108 }
        val pool = if (ideal.isNotEmpty()) ideal else cleaned.filter { it.length in 10..124 }
        if (pool.isEmpty()) return emptyList()

        val counts = HashMap<String, Int>()
        pool.forEach { l ->
            val k = l.lowercase(Locale.ROOT)
            counts[k] = (counts[k] ?: 0) + 1
        }

        val midStart = (pool.size * 0.20f).toInt().coerceIn(0, pool.lastIndex)
        val midEnd = (pool.size * 0.82f).toInt().coerceIn(midStart, pool.size)
        val midSlice = pool.subList(midStart, midEnd)

        val ordered = LinkedHashMap<String, String>()
        pool.filter { (counts[it.lowercase(Locale.ROOT)] ?: 0) >= 2 }
            .forEach { ordered.putIfAbsent(it.lowercase(Locale.ROOT), it) }
        midSlice.forEach { ordered.putIfAbsent(it.lowercase(Locale.ROOT), it) }
        pool.forEach { ordered.putIfAbsent(it.lowercase(Locale.ROOT), it) }

        return ordered.values.take(8).map { "“$it”" }
    }

    private fun cleanTitleForSearch(raw: String): String = raw
        .replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
        .replace(Regex("""\s*-\s*(remaster|deluxe|bonus|single|live|acoustic|explicit).*$""", RegexOption.IGNORE_CASE), "")
        .substringBefore(" | ")
        .trim()
        .ifBlank { raw.trim() }

    private fun norm(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private val TIMESTAMP_REGEX = Regex("""^\s*(?:\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]\s*)+""")
    private val META_LINE_REGEX = Regex(
        """^(?:♪|♫|instrumental|intro|outro|chorus|verse|bridge|writer|composer|lyrics by)\b""",
        RegexOption.IGNORE_CASE,
    )
}

internal fun pickDiverseSongs(summary: ReplaySummary, count: Int): List<Song> {
    val allSongs = summary.songs.take(20).map { it.song }
    if (allSongs.isEmpty()) return emptyList()
    val top5 = allSongs.take(5)
    val rest = allSongs.drop(5)

    val picked = ArrayList<Song>(count)
    val usedArt = HashSet<String>()
    val usedArtist = HashSet<String>()

    fun artOf(s: Song): String = s.thumbnailUrl?.trim().orEmpty()
    fun leadOf(s: Song): String =
        (ListeningStats.primaryArtist(s.artist) ?: s.artist).trim().lowercase(Locale.ROOT)

    // Pass 1: distinct artist + distinct artwork within Top 5
    for (s in top5) {
        if (picked.size >= count) break
        val art = artOf(s)
        val lead = leadOf(s)
        if (art.isNotEmpty() && art !in usedArt && lead !in usedArtist) {
            picked += s
            usedArt += art
            usedArtist += lead
        }
    }
    // Pass 2: distinct artwork within Top 5 (covers the case where Top 5 are mostly/all 1 artist)
    for (s in top5) {
        if (picked.size >= count) break
        val art = artOf(s)
        if (s !in picked && art.isNotEmpty() && art !in usedArt) {
            picked += s
            usedArt += art
        }
    }
    // Pass 3: distinct artist + distinct artwork beyond Top 5 if Top 5 had < 3 distinct covers
    for (s in rest) {
        if (picked.size >= count) break
        val art = artOf(s)
        val lead = leadOf(s)
        if (s !in picked && art.isNotEmpty() && art !in usedArt && lead !in usedArtist) {
            picked += s
            usedArt += art
            usedArtist += lead
        }
    }
    // Pass 4: any distinct artwork beyond Top 5
    for (s in rest) {
        if (picked.size >= count) break
        val art = artOf(s)
        if (s !in picked && art.isNotEmpty() && art !in usedArt) {
            picked += s
            usedArt += art
        }
    }
    // Pass 5: final fallback if total unique artworks in history < count
    for (s in allSongs) {
        if (picked.size >= count) break
        if (s !in picked) picked += s
    }
    return picked
}

internal data class PeriodLabels(
    val stripYearTag: String,
    val stripReplayWord: String,
    val stripLabel: String,
    val badgeLabel: String,
    val editionLabel: String,
    val eyebrowLabel: String,
    val posterHeading: String,
    val sheetLabel: String,
    val welcomeTitleTop: String,
    val daysInPeriod: Int,
)

internal fun periodLabelsFor(summary: ReplaySummary, localizedLabel: String): PeriodLabels {
    val today = LocalDate.now()
    val year = summary.year ?: today.year
    val monthName = today.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())

    return when (summary.period) {
        ReplayPeriod.THIS_WEEK -> PeriodLabels(
            stripYearTag = "WEEKLY",
            stripReplayWord = "REPLAY",
            stripLabel = "WEEKLY REPLAY",
            badgeLabel = "This Week",
            editionLabel = "WEEKLY EDITION",
            eyebrowLabel = "THIS WEEK",
            posterHeading = "This Week",
            sheetLabel = "This Week",
            welcomeTitleTop = "Weekly",
            daysInPeriod = 7,
        )
        ReplayPeriod.THIS_MONTH -> {
            val selectedYm = summary.month?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
                ?: YearMonth.from(today)
            val selMonthName = selectedYm.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
            val isCurrentMonth = selectedYm == YearMonth.from(today)
            val days = if (isCurrentMonth) today.dayOfMonth.coerceAtLeast(1) else selectedYm.lengthOfMonth()
            val showYr = selectedYm.year != today.year
            val headingText = if (showYr) "$selMonthName ${selectedYm.year}" else selMonthName
            PeriodLabels(
                stripYearTag = selMonthName.take(3).uppercase(Locale.ROOT),
                stripReplayWord = "REPLAY",
                stripLabel = "MONTHLY REPLAY",
                badgeLabel = localizedLabel,
                editionLabel = "${headingText.uppercase(Locale.ROOT)} EDITION",
                eyebrowLabel = headingText.uppercase(Locale.ROOT),
                posterHeading = headingText,
                sheetLabel = localizedLabel,
                welcomeTitleTop = selMonthName,
                daysInPeriod = days,
            )
        }
        ReplayPeriod.THIS_YEAR -> {
            val days = if (year == today.year) today.dayOfYear.coerceAtLeast(1) else 365
            PeriodLabels(
                stripYearTag = year.toString(),
                stripReplayWord = "REPLAY",
                stripLabel = "$year REPLAY",
                badgeLabel = year.toString(),
                editionLabel = "$year EDITION",
                eyebrowLabel = year.toString(),
                posterHeading = year.toString(),
                sheetLabel = year.toString(),
                welcomeTitleTop = year.toString(),
                daysInPeriod = days,
            )
        }
        ReplayPeriod.ALL_TIME -> {
            val archiveYear = summary.year
            if (archiveYear != null) {
                val days = if (archiveYear == today.year) today.dayOfYear.coerceAtLeast(1) else 365
                PeriodLabels(
                    stripYearTag = archiveYear.toString(),
                    stripReplayWord = "REPLAY",
                    stripLabel = "$archiveYear REPLAY",
                    badgeLabel = archiveYear.toString(),
                    editionLabel = "$archiveYear EDITION",
                    eyebrowLabel = archiveYear.toString(),
                    posterHeading = archiveYear.toString(),
                    sheetLabel = archiveYear.toString(),
                    welcomeTitleTop = archiveYear.toString(),
                    daysInPeriod = days,
                )
            } else {
                PeriodLabels(
                    stripYearTag = today.year.toString(),
                    stripReplayWord = "REPLAY",
                    stripLabel = "ALL-TIME REPLAY",
                    badgeLabel = "All Time",
                    editionLabel = "ALL-TIME EDITION",
                    eyebrowLabel = "ALL TIME",
                    posterHeading = "All Time",
                    sheetLabel = "All Time",
                    welcomeTitleTop = "All-Time",
                    daysInPeriod = 30,
                )
            }
        }
    }
}

internal fun buildDeckSlides(summary: ReplaySummary): List<DeckSlide> = buildList {
    add(DeckSlide.Welcome)
    add(DeckSlide.ListeningTime)
    if (summary.artists.isNotEmpty()) add(DeckSlide.TopArtistsCards)
    if (summary.songs.isNotEmpty()) add(DeckSlide.SongRevealCarousel)
    if (summary.songs.size >= 2) add(DeckSlide.TopSongsList)
    if (summary.albums.isNotEmpty()) add(DeckSlide.AlbumRevealCarousel)
    if (summary.albums.size >= 2) add(DeckSlide.TopAlbumsList)
    if (summary.genres.isNotEmpty() || summary.artists.isNotEmpty()) add(DeckSlide.TopGenres)
    if (summary.hourOfDay.any { it > 0L } || summary.busiestDay != null) add(DeckSlide.ListeningRhythm)
    if (summary.songs.isNotEmpty()) add(DeckSlide.ListeningAge)
    add(DeckSlide.SummaryPoster)
}

internal fun initialSlideIndexFor(slides: List<DeckSlide>, start: ReplayStoryPage): Int {
    ReplayShareSelection.consumePendingStart()?.let { hinted ->
        val idx = slides.indexOf(hinted)
        if (idx >= 0) return idx
    }
    val target = when (start) {
        ReplayStoryPage.INTRO -> slides.indexOfFirst { it is DeckSlide.Welcome }
        ReplayStoryPage.MINUTES -> slides.indexOfFirst { it is DeckSlide.ListeningTime }
        ReplayStoryPage.ARTISTS -> slides.indexOfFirst { it is DeckSlide.TopArtistsCards }
        ReplayStoryPage.SONGS -> slides.indexOfFirst { it is DeckSlide.SongRevealCarousel }
            .takeIf { it >= 0 } ?: slides.indexOfFirst { it is DeckSlide.TopSongsList }
        ReplayStoryPage.ALBUMS -> slides.indexOfFirst { it is DeckSlide.AlbumRevealCarousel }
            .takeIf { it >= 0 } ?: slides.indexOfFirst { it is DeckSlide.TopAlbumsList }
        ReplayStoryPage.GENRES -> slides.indexOfFirst { it is DeckSlide.TopGenres }
        ReplayStoryPage.HABITS -> slides.indexOfFirst { it is DeckSlide.ListeningRhythm }
        ReplayStoryPage.SUMMARY -> slides.indexOfFirst { it is DeckSlide.SummaryPoster }
    }
    return target.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
}

internal fun DeckSlide.toStoryPage(): ReplayStoryPage = when (this) {
    DeckSlide.Welcome -> ReplayStoryPage.INTRO
    DeckSlide.ListeningTime -> ReplayStoryPage.MINUTES
    DeckSlide.TopArtistsCards -> ReplayStoryPage.ARTISTS
    DeckSlide.SongRevealCarousel, DeckSlide.TopSongsList -> ReplayStoryPage.SONGS
    DeckSlide.AlbumRevealCarousel, DeckSlide.TopAlbumsList -> ReplayStoryPage.ALBUMS
    DeckSlide.TopGenres -> ReplayStoryPage.GENRES
    DeckSlide.ListeningRhythm, DeckSlide.ListeningAge -> ReplayStoryPage.HABITS
    DeckSlide.SummaryPoster -> ReplayStoryPage.SUMMARY
}

internal fun resolveShareSlide(summary: ReplaySummary, page: ReplayStoryPage?): ShareSelectionSnapshot {
    if (page == null) return ShareSelectionSnapshot(DeckSlide.SummaryPoster, 0, 0, 0, 0)
    val captured = ReplayShareSelection.slide
    if (captured != null && captured.toStoryPage() == page) {
        return ShareSelectionSnapshot(
            slide = captured,
            artistIndex = ReplayShareSelection.artistIndex,
            songIndex = ReplayShareSelection.songIndex,
            albumIndex = ReplayShareSelection.albumIndex,
            genreIndex = ReplayShareSelection.genreIndex,
        )
    }
    val fallback = when (page) {
        ReplayStoryPage.INTRO -> DeckSlide.SummaryPoster
        ReplayStoryPage.MINUTES -> DeckSlide.ListeningTime
        ReplayStoryPage.ARTISTS -> if (summary.artists.isNotEmpty()) DeckSlide.TopArtistsCards else DeckSlide.SummaryPoster
        ReplayStoryPage.SONGS -> if (summary.songs.isNotEmpty()) DeckSlide.SongRevealCarousel else DeckSlide.SummaryPoster
        ReplayStoryPage.ALBUMS -> if (summary.albums.isNotEmpty()) DeckSlide.AlbumRevealCarousel else DeckSlide.SummaryPoster
        ReplayStoryPage.GENRES -> DeckSlide.TopGenres
        ReplayStoryPage.HABITS -> DeckSlide.ListeningRhythm
        ReplayStoryPage.SUMMARY -> DeckSlide.SummaryPoster
    }
    return ShareSelectionSnapshot(fallback, 0, 0, 0, 0)
}

internal fun formatMinsOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return "${grouped(mins)} mins"
}

internal fun minsNumberOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return grouped(mins)
}

internal fun formatShortDay(context: Context, iso: String): String = runCatching {
    LocalDate.parse(iso).format(
        DateTimeFormatter.ofPattern("d MMM", context.resources.configuration.locales[0]),
    )
}.getOrDefault(iso)

internal fun resolvedGenresFor(summary: ReplaySummary): List<ReplayRow> {
    val direct = summary.genreRows(5)
    if (direct.isNotEmpty()) return direct
    val msByGenre = LinkedHashMap<String, Long>()
    val playsByGenre = LinkedHashMap<String, Int>()
    summary.artists.forEach { artist ->
        ArtistFacts.genresFor(artist.title).forEach { raw ->
            val key = raw.trim()
            if (key.isNotEmpty()) {
                msByGenre[key] = (msByGenre[key] ?: 0L) + artist.ms
                playsByGenre[key] = (playsByGenre[key] ?: 0) + artist.plays
            }
        }
    }
    return msByGenre.entries
        .sortedByDescending { it.value }
        .take(5)
        .mapIndexed { idx, (name, ms) ->
            ReplayRow(
                key = name,
                rank = idx + 1,
                title = name,
                subtitle = null,
                artworkUrl = null,
                ms = ms,
                plays = playsByGenre[name] ?: 0,
            )
        }
}

// ── Shared Utilities & Micro-Components ─────────────────────────────────────

private fun Modifier.rotateClockwise90(): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth,
        ),
    )
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(
            x = (placeable.height - placeable.width) / 2,
            y = (placeable.width - placeable.height) / 2,
        ) {
            rotationZ = 90f
        }
    }
}

private fun Modifier.twilightBackdrop(
    topColor: Color,
    midColor: Color,
    bottomColor: Color,
    bloomA: Triple<Offset, Float, Color>,
    bloomB: Triple<Offset, Float, Color>,
    bloomC: Triple<Offset, Float, Color>? = null,
): Modifier = this.clipToBounds().drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            0.0f to topColor,
            0.60f to midColor,
            1.0f to bottomColor,
        ),
    )
    fun drawBloom(spec: Triple<Offset, Float, Color>) {
        val center = Offset(size.width * spec.first.x, size.height * spec.first.y)
        val radius = maxOf(size.width, size.height) * spec.second
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to spec.third,
                1.0f to Color.Transparent,
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
    drawBloom(bloomA)
    drawBloom(bloomB)
    if (bloomC != null) drawBloom(bloomC)
}

@Composable
internal fun EqualizerBars(playing: Boolean, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "eq")
    val b1 by inf.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(460), RepeatMode.Reverse), label = "b1")
    val b2 by inf.animateFloat(0.95f, 0.25f, infiniteRepeatable(tween(360), RepeatMode.Reverse), label = "b2")
    val b3 by inf.animateFloat(0.38f, 0.90f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "b3")
    Row(
        modifier = modifier.height(10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(b1, b2, b3).forEach { f ->
            Box(
                Modifier
                    .width(2.dp)
                    .height(if (playing) (10f * f).dp else 2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (playing) 1f else 0.38f)),
            )
        }
    }
}

@Composable
private fun RankSwitcherRow(
    count: Int,
    activeIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { idx ->
            val active = idx == activeIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "#${idx + 1}",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 13.sp,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.44f),
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .width(18.dp)
                        .height(1.8.dp)
                        .clip(CircleShape)
                        .background(if (active) Color.White else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun AppleSentence(
    mutedPrefix: String,
    boldMain: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = buildAnnotatedString {
            if (mutedPrefix.isNotEmpty()) {
                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.62f), fontWeight = FontWeight.W800)) {
                    append(mutedPrefix)
                }
            }
            if (boldMain.isNotEmpty()) {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W800)) {
                    append(boldMain)
                }
            }
        },
        fontFamily = SFProDisplay,
        fontSize = 27.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.85).sp,
        modifier = modifier,
    )
}

private fun formatShortHour(h: Int): String = when {
    h == 0 -> "12 AM"
    h == 12 -> "12 PM"
    h < 12 -> "$h AM"
    else -> "${h - 12} PM"
}

private fun easeOutCubicLocal(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return 1f - (1f - t) * (1f - t) * (1f - t)
}


// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 0: WELCOME — DEEP TWILIGHT INDIGO-PLUM & DIVERSE COVER TRIO
// ═══════════════════════════════════════════════════════════════════════════

private data class DriftMote(val x0: Float, val y0: Float, val vx: Float, val vy: Float, val r: Float, val a: Float)

@Composable
internal fun WelcomeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    isCurrent: Boolean,
    isOffscreen: Boolean = false,
    onSelectSong: (Song) -> Unit,
    onContinue: () -> Unit,
) {
    // Picks 3 distinct covers (and distinct artists where available) from Top 5+
    val top3 = remember(summary) { pickDiverseSongs(summary, 3) }
    var order by remember(summary) { mutableStateOf(listOf(0, 1, 2)) }
    LaunchedEffect(isOffscreen) {
        if (isOffscreen) order = listOf(0, 1, 2)
    }
    val motes = remember {
        val rng = Random(42)
        List(28) {
            DriftMote(
                x0 = rng.nextFloat(),
                y0 = rng.nextFloat(),
                vx = (rng.nextFloat() - 0.5f) * 0.08f,
                vy = 0.04f + rng.nextFloat() * 0.07f,
                r = 1.0f + rng.nextFloat() * 1.8f,
                a = 0.16f + rng.nextFloat() * 0.28f,
            )
        }
    }
    val inf = rememberInfiniteTransition(label = "welcomeFx")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing)),
        label = "welcomePhase",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = Color(0xFF17122B),
                midColor = Color(0xFF110D20),
                bottomColor = Color(0xFF0C0916),
                bloomA = Triple(Offset(0.14f, 0.12f), 0.72f, Color(0xFF5C44B2).copy(alpha = 0.56f)),
                bloomB = Triple(Offset(0.88f, 0.26f), 0.68f, Color(0xFFA43676).copy(alpha = 0.44f)),
                bloomC = Triple(Offset(0.50f, 0.94f), 0.64f, Color(0xFFC46C44).copy(alpha = 0.34f)),
            ),
    ) {
        Text(
            text = "REPLAY\nREPLAY\nREPLAY",
            fontFamily = ReplayHeavyFont,
            fontWeight = FontWeight.W900,
            fontSize = 94.sp,
            lineHeight = 82.sp,
            letterSpacing = (-5).sp,
            color = Color.White.copy(alpha = 0.045f),
            textAlign = TextAlign.Center,
            maxLines = 3,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-42).dp),
        )

        if (isCurrent) {
            Canvas(Modifier.fillMaxSize()) {
                val t = phase * (2f * PI.toFloat())
                motes.forEachIndexed { idx, m ->
                    val mx = ((m.x0 + phase * m.vx + sin(t + idx) * 0.015f) % 1f + 1f) % 1f
                    val my = ((m.y0 - phase * m.vy) % 1f + 1f) % 1f
                    val tw = 0.65f + 0.35f * sin(t * 3f + idx * 1.7f)
                    drawCircle(
                        color = Color(0xFFFFF0FA).copy(alpha = (m.a * tw).coerceIn(0f, 1f)),
                        radius = m.r.dp.toPx(),
                        center = Offset(mx * size.width, my * size.height),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(start = 24.dp, end = 24.dp, top = 60.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.editionLabel,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 13.sp,
                    letterSpacing = 1.0.sp,
                    color = Color.White.copy(alpha = 0.62f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(width = 18.dp, height = 12.dp),
                    )
                    Text(
                        text = "zen",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 15.5.sp,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(width = 306.dp, height = 236.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val count = top3.size.coerceAtMost(3)
                    for (id in 0 until count) {
                        val slot = order.indexOf(id).coerceIn(0, 2)
                        val song = top3[id]
                        val targetSize by animateDpAsState(
                            targetValue = if (slot == 0) 196.dp else 142.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
                            label = "wtSize$id",
                        )
                        val targetOffsetX by animateDpAsState(
                            targetValue = when (slot) {
                                1 -> 74.dp
                                2 -> (-74).dp
                                else -> 0.dp
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
                            label = "wtX$id",
                        )
                        val targetOffsetY by animateDpAsState(
                            targetValue = if (slot == 0) 0.dp else 10.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
                            label = "wtY$id",
                        )
                        val targetRot by animateFloatAsState(
                            targetValue = when (slot) {
                                1 -> 11f
                                2 -> -11f
                                else -> 0f
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
                            label = "wtRot$id",
                        )
                        val targetAlpha by animateFloatAsState(
                            targetValue = if (slot == 0) 1f else 0.84f,
                            animationSpec = tween(320),
                            label = "wtAlpha$id",
                        )
                        val shape = RoundedCornerShape(if (slot == 0) 22.dp else 20.dp)
                        Box(
                            modifier = Modifier
                                .zIndex(if (slot == 0) 4f else 2f)
                                .offset(x = targetOffsetX, y = targetOffsetY)
                                .graphicsLayer {
                                    rotationZ = targetRot
                                    alpha = targetAlpha
                                }
                                .size(targetSize)
                                .shadow(26.dp, shape, clip = false)
                                .clip(shape)
                                .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
                                .clickable {
                                    if (count > 1) {
                                        order = if (slot == 0) {
                                            listOf(order[1], order[2], order[0])
                                        } else {
                                            val rest = order.filter { it != id }
                                            listOf(id) + rest
                                        }
                                        top3.getOrNull(order[0])?.let(onSelectSong)
                                    }
                                },
                        ) {
                            Cover(
                                url = song.thumbnailUrl,
                                fallbackText = song.title,
                                size = targetSize,
                                shape = shape,
                                px = CARD_ART_PX,
                            )
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.62f))) {
                            append("Your ")
                        }
                        append("${labels.welcomeTitleTop}\nReplay.")
                    },
                    fontFamily = ReplayHeavyFont,
                    fontWeight = FontWeight.W900,
                    fontSize = 44.sp,
                    lineHeight = 43.sp,
                    letterSpacing = (-1.6).sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onContinue),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatMinutes(summary.totalMs)} mins · ${summary.distinctArtists} artists",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.66f),
                    )
                    Text(
                        text = "Swipe up ↑",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 1: LISTENING TIME — TWILIGHT SAPPHIRE-INDIGO + SONIC CHRONOMETER
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun ListeningTimeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    isCurrent: Boolean,
    onPreviewSong: (Song) -> Unit,
    isOffscreen: Boolean = false,
    forShare: Boolean = false,
) {
    val context = LocalContext.current
    val cloudSongs = remember(summary) { pickDiverseSongs(summary, 3) }
    var unitMode by remember(summary) { mutableIntStateOf(0) }
    LaunchedEffect(isOffscreen) {
        if (isOffscreen && !forShare) unitMode = 0
    }
    val totalMins = (summary.totalMs / 60_000L).coerceAtLeast(0L)
    val totalHours = summary.totalMs / 3_600_000.0
    val totalDays = summary.totalMs / 86_400_000.0
    var liveSeconds by remember(summary) { mutableLongStateOf((summary.totalMs / 1_000L).coerceAtLeast(0L)) }

    val animProgress = remember(summary) { Animatable(if (forShare) 1f else 0f) }
    LaunchedEffect(isCurrent, summary, forShare) {
        if (forShare) {
            animProgress.snapTo(1f)
        } else if (isCurrent) {
            animProgress.snapTo(0f)
            animProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(isCurrent, unitMode, forShare) {
        if (!forShare && isCurrent && unitMode == 3) {
            while (true) {
                delay(1_000L)
                liveSeconds++
            }
        }
    }

    val inf = rememberInfiniteTransition(label = "timeFx")
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "timePhase",
    )

    val p = animProgress.value
    val bigNumber = when (unitMode) {
        0 -> grouped((totalMins * p).roundToInt().toLong())
        1 -> String.format(Locale.US, "%.1f", totalHours * p)
        2 -> String.format(Locale.US, "%.2f", totalDays * p)
        else -> grouped(liveSeconds)
    }
    val unitLabel = when (unitMode) {
        0 -> "minutes listening."
        1 -> "hours of music."
        2 -> "full days straight."
        else -> "seconds & counting."
    }
    val eqLabel = when (unitMode) {
        0 -> "NON-STOP"
        1 -> "TOTAL TIME"
        2 -> "IN HOURS"
        else -> "STATUS"
    }
    val eqValue = when (unitMode) {
        0 -> String.format(Locale.US, "%.1f days", totalDays)
        1 -> "${grouped(totalMins)} mins"
        2 -> String.format(Locale.US, "%.1f hrs", totalHours)
        else -> "Live counter"
    }

    val peakDayText = remember(summary) {
        val d = summary.busiestDay
        if (d != null) formatShortDay(context, d) else labels.badgeLabel
    }
    val peakDayMins = (summary.busiestDayMs / 60_000L).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = Color(0xFF121A3A),
                midColor = Color(0xFF101128),
                bottomColor = Color(0xFF0B0C1C),
                bloomA = Triple(Offset(0.16f, 0.12f), 0.72f, Color(0xFF3A66CE).copy(alpha = 0.58f)),
                bloomB = Triple(Offset(0.86f, 0.46f), 0.68f, Color(0xFF6C44CC).copy(alpha = 0.50f)),
                bloomC = Triple(Offset(0.50f, 0.96f), 0.58f, Color(0xFF2A86C4).copy(alpha = 0.30f)),
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.52f
            val t = wavePhase * (2f * PI.toFloat())

            val glowR = 155.dp.toPx() + sin(t * 2f) * 12.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFF7498FF).copy(alpha = 0.24f),
                    0.55f to Color(0xFF805CE8).copy(alpha = 0.10f),
                    1.0f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = glowR,
                ),
                radius = glowR,
                center = Offset(cx, cy),
            )

            for (k in 0..2) {
                val ph = ((wavePhase * 2f) + k / 3f) % 1f
                val rad = 52.dp.toPx() + ph * minOf(size.width * 0.56f, 220.dp.toPx())
                val alpha = sin(ph * PI.toFloat()) * 0.20f
                drawCircle(
                    color = Color(0xFFBAD6FF).copy(alpha = alpha.coerceIn(0f, 1f)),
                    radius = rad,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.1.dp.toPx()),
                )
            }

            drawCircle(
                color = Color(0xFFC6DAFF).copy(alpha = 0.14f),
                radius = 108.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 22f), wavePhase * 220f),
                ),
            )

            val waves = listOf(
                Triple(size.height * 0.44f, 22.dp.toPx(), Color(0xFF7AB8FF).copy(alpha = 0.18f)),
                Triple(size.height * 0.53f, 28.dp.toPx(), Color(0xFFB086FF).copy(alpha = 0.15f)),
                Triple(size.height * 0.62f, 18.dp.toPx(), Color(0xFF60D4F5).copy(alpha = 0.12f)),
            )
            waves.forEachIndexed { idx, (yBase, amp, col) ->
                val path = Path()
                val steps = 48
                for (s in 0..steps) {
                    val u = s.toFloat() / steps
                    val x = u * size.width
                    val env = sin(u * PI.toFloat())
                    val dir = if (idx % 2 == 0) 1f else -1f
                    val y = yBase + sin(u * (5.5f + idx * 1.3f) + t * dir + idx * 2f) * amp * (0.45f + 0.55f * env)
                    if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path = path, color = col, style = Stroke(width = (1.8f - idx * 0.25f).dp.toPx()))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (forShare) 74.dp else 60.dp,
                    bottom = if (forShare) 36.dp else 82.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !forShare) { unitMode = (unitMode + 1) % 4 },
            ) {
                AppleSentence(mutedPrefix = "You spent", boldMain = "")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bigNumber,
                    fontFamily = ReplayHeavyFont,
                    fontWeight = FontWeight.W900,
                    fontSize = 78.sp,
                    lineHeight = 74.sp,
                    letterSpacing = (-3.6).sp,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = unitLabel,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 24.sp,
                    letterSpacing = (-0.7).sp,
                    color = Color.White.copy(alpha = 0.86f),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val floatY = if (forShare) 0f else sin(wavePhase * 4f * PI.toFloat())
                val s0 = cloudSongs.getOrNull(0)
                val s1 = cloudSongs.getOrNull(1)
                val s2 = cloudSongs.getOrNull(2)
                val a2 = summary.artists.getOrNull(1)
                val a3 = summary.artists.getOrNull(2)

                if (s1 != null) {
                    CloudArtTile(
                        url = s1.thumbnailUrl,
                        fallback = s1.title,
                        size = 86.dp,
                        shape = RoundedCornerShape(16.dp),
                        rotation = -7f,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = 4.dp, y = (12 + floatY * 5f).dp),
                        onClick = { onPreviewSong(s1) },
                    )
                }
                if (a2 != null) {
                    CloudArtTile(
                        url = a2.artworkUrl,
                        fallback = a2.title,
                        size = 82.dp,
                        shape = CircleShape,
                        rotation = 0f,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-6).dp, y = (16 - floatY * 5f).dp),
                        onClick = { s0?.let(onPreviewSong) },
                    )
                }
                if (a3 != null) {
                    CloudArtTile(
                        url = a3.artworkUrl,
                        fallback = a3.title,
                        size = 80.dp,
                        shape = CircleShape,
                        rotation = 0f,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = 12.dp, y = (-10 - floatY * 4f).dp),
                        onClick = { s0?.let(onPreviewSong) },
                    )
                }
                if (s2 != null) {
                    CloudArtTile(
                        url = s2.thumbnailUrl,
                        fallback = s2.title,
                        size = 88.dp,
                        shape = RoundedCornerShape(16.dp),
                        rotation = 8f,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-4).dp, y = (-8 + floatY * 5f).dp),
                        onClick = { onPreviewSong(s2) },
                    )
                }
                if (s0 != null) {
                    CloudArtTile(
                        url = s0.thumbnailUrl,
                        fallback = s0.title,
                        size = 136.dp,
                        shape = RoundedCornerShape(20.dp),
                        rotation = -1.5f + floatY * 1.4f,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (floatY * -6f).dp),
                        onClick = { onPreviewSong(s0) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(14.dp, RoundedCornerShape(16.dp), clip = false)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF13172E))
                        .clickable(enabled = !forShare) { unitMode = (unitMode + 1) % 4 }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "PEAK DAY",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 10.sp,
                            letterSpacing = 1.0.sp,
                            color = Color(0xFFBAD6FF).copy(alpha = 0.74f),
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W800)) {
                                    append(peakDayText)
                                }
                                if (peakDayMins > 0L) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.68f), fontWeight = FontWeight.W600, fontSize = 13.sp)) {
                                        append(" · ${grouped(peakDayMins)} mins")
                                    }
                                }
                            },
                            fontFamily = SFProDisplay,
                            fontSize = 16.sp,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier
                            .padding(horizontal = 10.dp)
                            .width(1.dp)
                            .height(30.dp)
                            .background(Color.White.copy(alpha = 0.14f)),
                    )
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = eqLabel,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 10.sp,
                            letterSpacing = 1.0.sp,
                            color = Color(0xFFBAD6FF).copy(alpha = 0.74f),
                        )
                        Text(
                            text = eqValue,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 16.sp,
                            letterSpacing = (-0.4).sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TimeFootMetric(
                        value = grouped((summary.totalPlays * p).roundToInt().toLong()),
                        label = "Total plays",
                        align = Alignment.Start,
                    )
                    TimeFootMetric(
                        value = grouped((summary.distinctSongs * p).roundToInt().toLong()),
                        label = "Songs",
                        align = Alignment.CenterHorizontally,
                    )
                    TimeFootMetric(
                        value = grouped((summary.distinctArtists * p).roundToInt().toLong()),
                        label = "Artists",
                        align = Alignment.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudArtTile(
    url: String?,
    fallback: String,
    size: Dp,
    shape: Shape,
    rotation: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotation }
            .size(size)
            .shadow(22.dp, shape, clip = false)
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(onClick = onClick),
    ) {
        Cover(url = url, fallbackText = fallback, size = size, shape = shape, px = CARD_ART_PX)
    }
}

@Composable
private fun TimeFootMetric(value: String, label: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(
            text = value,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 24.sp,
            letterSpacing = (-0.8).sp,
            color = Color.White,
        )
        Text(
            text = label,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W500,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.62f),
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 2: TOP ARTISTS COLLECTIBLE PASS (SPOTIFY WRAPPED V26 STYLE)
// ═══════════════════════════════════════════════════════════════════════════

private val ORDINALS = listOf("1ST", "2ND", "3RD", "4TH", "5TH")
private val ARTIST_KICKERS = listOf("My #1 Artist", "My #2 Artist", "My #3 Artist", "My #4 Artist", "My #5 Artist")

private val ARTIST_PASS_BASES = listOf(
    listOf(Color(0xFFA8D8EC), Color(0xFF6364E4), Color(0xFF5142D4), Color(0xFF5D5BE0)),
    listOf(Color(0xFFB4DFF0), Color(0xFF615CE2), Color(0xFF4F41D2), Color(0xFF5A5AE0)),
    listOf(Color(0xFFA2D4F4), Color(0xFF5F5AE4), Color(0xFF6A3AD0), Color(0xFF5B4BE0)),
    listOf(Color(0xFFA8E4DF), Color(0xFF4F72DC), Color(0xFF4842CC), Color(0xFF5862DC)),
    listOf(Color(0xFFC2D6F4), Color(0xFF6D52DE), Color(0xFF5E38C8), Color(0xFF624ED8)),
)

@Composable
internal fun TopArtistsCardsSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeIndex: Int,
    isCurrent: Boolean = true,
    isOffscreen: Boolean = false,
    onActiveIndexChange: (Int) -> Unit,
    onTapArtist: (Int) -> Unit,
) {
    val artists = remember(summary) { summary.artistRows(5) }
    if (artists.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, artists.lastIndex),
        pageCount = { artists.size },
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage, isCurrent) {
        if (isCurrent && pagerState.currentPage != activeIndex) {
            onActiveIndexChange(pagerState.currentPage)
        }
    }
    LaunchedEffect(isOffscreen) {
        if (isOffscreen && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = Color(0xFF0E0D14),
                midColor = Color(0xFF0E0D14),
                bottomColor = Color(0xFF0E0D14),
                bloomA = Triple(Offset(0.10f, 0.08f), 0.66f, Color(0xFF5446B2).copy(alpha = 0.50f)),
                bloomB = Triple(Offset(0.92f, 0.92f), 0.66f, Color(0xFF4C40AE).copy(alpha = 0.52f)),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(top = 60.dp, bottom = 82.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val safeIdx = pagerState.currentPage.coerceIn(0, artists.lastIndex)
            Text(
                text = ARTIST_KICKERS.getOrElse(safeIdx) { "My #${safeIdx + 1} Artist" },
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 21.sp,
                letterSpacing = 0.4.sp,
                color = Color(0xFFC2BEF6),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(14.dp))

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 42.dp),
                pageSpacing = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(454.dp),
            ) { idx ->
                val isFocused = idx == pagerState.currentPage
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1f else 0.92f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "artScale$idx",
                )
                val alpha by animateFloatAsState(
                    targetValue = if (isFocused) 1f else 0.66f,
                    animationSpec = tween(240),
                    label = "artAlpha$idx",
                )
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtistCollectorCard(
                        artist = artists[idx],
                        rankIndex = idx,
                        labels = labels,
                        modifier = Modifier
                            .width(314.dp)
                            .height(430.dp)
                            .graphicsLayer {
                                rotationZ = 2.2f
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            }
                            .clickable {
                                if (isFocused) onTapArtist(idx)
                                else scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            RankSwitcherRow(
                count = artists.size,
                activeIndex = safeIdx,
                onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
            )
        }
    }
}

@Composable
internal fun ArtistCollectorCard(
    artist: ReplayRow,
    rankIndex: Int,
    labels: PeriodLabels,
    modifier: Modifier = Modifier,
    largeShareScale: Boolean = false,
) {
    val cardShape = RoundedCornerShape(
        topStart = if (largeShareScale) 148.dp else 136.dp,
        topEnd = 18.dp,
        bottomEnd = 18.dp,
        bottomStart = 18.dp,
    )
    val baseColors = ARTIST_PASS_BASES[rankIndex % ARTIST_PASS_BASES.size]
    val avatarSize = if (largeShareScale) 210.dp else 192.dp
    val isLongName = artist.title.length > 14
    val nameFontSize = when {
        largeShareScale && isLongName -> 30.sp
        largeShareScale -> 37.sp
        isLongName -> 27.sp
        else -> 34.sp
    }

    Box(
        modifier = modifier
            .shadow(28.dp, cardShape, clip = false)
            .clip(cardShape)
            .background(Brush.linearGradient(colors = baseColors)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFFBD586).copy(alpha = 0.88f),
                    0.35f to Color(0xFFF8E5AC).copy(alpha = 0.62f),
                    0.65f to Color(0xFFA4DEE8).copy(alpha = 0.34f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.14f, size.height * 0.04f),
                    radius = size.width * 0.82f,
                ),
                radius = size.width * 0.82f,
                center = Offset(size.width * 0.14f, size.height * 0.04f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFD4F2EC).copy(alpha = 0.72f),
                    0.48f to Color(0xFF9ACEF2).copy(alpha = 0.32f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.80f, size.height * 0.10f),
                    radius = size.width * 0.66f,
                ),
                radius = size.width * 0.66f,
                center = Offset(size.width * 0.80f, size.height * 0.10f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFF7CECBA).copy(alpha = 0.74f),
                    0.48f to Color(0xFF6CCCCC).copy(alpha = 0.28f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.82f, size.height * 0.98f),
                    radius = size.width * 0.72f,
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.82f, size.height * 0.98f),
            )

            val stars = listOf(
                Triple(0.14f, 0.58f, 1.6f), Triple(0.22f, 0.54f, 1.2f), Triple(0.28f, 0.56f, 1.8f),
                Triple(0.34f, 0.52f, 1.1f), Triple(0.42f, 0.55f, 1.4f), Triple(0.19f, 0.63f, 1.2f),
                Triple(0.26f, 0.66f, 1.6f), Triple(0.11f, 0.69f, 1.1f), Triple(0.16f, 0.73f, 1.5f),
                Triple(0.24f, 0.75f, 1.1f), Triple(0.08f, 0.79f, 1.6f), Triple(0.14f, 0.83f, 1.2f),
                Triple(0.31f, 0.71f, 1.4f), Triple(0.48f, 0.60f, 1.1f), Triple(0.56f, 0.52f, 1.3f),
                Triple(0.38f, 0.68f, 1.0f), Triple(0.20f, 0.88f, 1.2f),
            )
            stars.forEachIndexed { i, (sx, sy, sr) ->
                drawCircle(
                    color = Color.White.copy(alpha = if (i % 3 == 0) 0.82f else 0.58f),
                    radius = sr.dp.toPx(),
                    center = Offset(sx * size.width, sy * size.height),
                )
            }
        }

        Row(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 18.dp, end = 16.dp, top = 18.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .shadow(14.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.18f)),
                            ),
                        )
                        .padding(2.dp),
                ) {
                    Cover(
                        url = artist.artworkUrl,
                        fallbackText = artist.title,
                        size = avatarSize - 4.dp,
                        shape = CircleShape,
                        px = HEADER_ART_PX,
                    )
                }

                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = artist.title,
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = nameFontSize,
                        lineHeight = nameFontSize * 1.08f,
                        letterSpacing = 0.15.sp,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(13.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(Color.White.copy(alpha = 0.86f)),
                    )
                    Spacer(Modifier.height(11.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (largeShareScale) 16.dp else 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column {
                            Text(
                                text = "MINS  LISTENED",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 9.sp,
                                letterSpacing = 0.85.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            fontFamily = ReplayHeavyFont,
                                            fontWeight = FontWeight.W900,
                                            fontSize = if (largeShareScale) 27.sp else 24.sp,
                                            letterSpacing = (-0.3).sp,
                                        ),
                                    ) {
                                        append(minsNumberOnly(artist.ms))
                                    }
                                    withStyle(
                                        SpanStyle(
                                            fontFamily = SFProDisplay,
                                            fontWeight = FontWeight.W700,
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.90f),
                                        ),
                                    ) {
                                        append(" mins")
                                    }
                                },
                                color = Color.White,
                                maxLines = 1,
                            )
                        }

                        Column {
                            Text(
                                text = "PLAYS",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 9.sp,
                                letterSpacing = 0.85.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = grouped(artist.plays.toLong()),
                                fontFamily = ReplayHeavyFont,
                                fontWeight = FontWeight.W900,
                                fontSize = if (largeShareScale) 27.sp else 24.sp,
                                letterSpacing = (-0.3).sp,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .width(if (largeShareScale) 58.dp else 54.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color(0xFFE7F6EA),
                            0.20f to Color(0xFFD2E7EC),
                            0.48f to Color(0xFFA2A8E2),
                            0.74f to Color(0xFF7B77D8),
                            1.00f to Color(0xFF8CE0C5),
                        ),
                    )
                    .padding(top = 14.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0B10)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            tint = Color(0xFFDFF4EC),
                            modifier = Modifier.size(width = 13.dp, height = 9.dp),
                        )
                    }
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.W900)) {
                                append(labels.stripYearTag)
                            }
                            append(" ")
                            withStyle(SpanStyle(fontWeight = FontWeight.W700)) {
                                append(labels.stripReplayWord)
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontStyle = FontStyle.Italic,
                        fontSize = if (largeShareScale) 18.sp else 16.5.sp,
                        letterSpacing = 0.2.sp,
                        color = Color(0xFF0B0B10),
                        maxLines = 1,
                        modifier = Modifier.rotateClockwise90(),
                    )
                }

                Text(
                    text = "${ORDINALS.getOrElse(rankIndex) { "${rankIndex + 1}TH" }}  TOP  ARTIST",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 9.sp,
                    letterSpacing = 1.0.sp,
                    color = Color(0xFF161628),
                    maxLines = 1,
                    modifier = Modifier.rotateClockwise90(),
                )

                Box(
                    Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(Color(0xFF0E0E1C).copy(alpha = 0.28f)),
                )

                Text(
                    text = "ZEN",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.0.sp,
                    color = Color(0xFF121222),
                    maxLines = 1,
                    modifier = Modifier.rotateClockwise90(),
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 3: #1 / #2 / #3 SONG REVEAL — 120 FPS SINGLE-CANVAS MOSAIC + CAROUSEL
// ═══════════════════════════════════════════════════════════════════════════

private data class SongTheme(
    val topBg: Color,
    val midBg: Color,
    val botBg: Color,
    val bloom: Color,
    val dot: Color,
)

private val SONG_THEMES = listOf(
    SongTheme(Color(0xFF1B1C26), Color(0xFF111219), Color(0xFF0B0B10), Color(0xFF727698).copy(alpha = 0.42f), Color(0xFFF5D08A)),
    SongTheme(Color(0xFF27150D), Color(0xFF160C0A), Color(0xFF0E0808), Color(0xFFB66230).copy(alpha = 0.46f), Color(0xFFF6C69C)),
    SongTheme(Color(0xFF2E0810), Color(0xFF19060B), Color(0xFF0F0407), Color(0xFFA8162A).copy(alpha = 0.56f), Color(0xFFF4A8B2)),
)

// ── Unified OLED Void + Halo Visual System ──────────────────────────────────

private data class OledAccentPalette(
    val accent: Color,
    val halo: Color,
    val bloomA: Color,
    val bloomB: Color,
)

private val OLED_RESCUE_PALETTES = listOf(
    OledAccentPalette(
        accent = Color(0xFFFF4F7E),
        halo = Color(0xFFEB386C),
        bloomA = Color(0xFFD22056),
        bloomB = Color(0xFFFF7654),
    ),
    OledAccentPalette(
        accent = Color(0xFF53B8FF),
        halo = Color(0xFF3486FF),
        bloomA = Color(0xFF266CFF),
        bloomB = Color(0xFF38D6F8),
    ),
    OledAccentPalette(
        accent = Color(0xFFC47BFF),
        halo = Color(0xFFA448FF),
        bloomA = Color(0xFF9438FF),
        bloomB = Color(0xFFEC48A8),
    ),
    OledAccentPalette(
        accent = Color(0xFFF2BE72),
        halo = Color(0xFFE09E4E),
        bloomA = Color(0xFFDA984A),
        bloomB = Color(0xFFA85C3E),
    ),
    OledAccentPalette(
        accent = Color(0xFFFF62C2),
        halo = Color(0xFFF548B8),
        bloomA = Color(0xFFF438AE),
        bloomB = Color(0xFF684CFF),
    ),
)

private val SONG_EDITORIAL_KICKERS = listOf(
    "Your " to "anthem.",
    "On " to "heavy rotation.",
    "Always " to "on repeat.",
)

private val ALBUM_EDITORIAL_KICKERS = listOf(
    "Your " to "go-to record.",
    "On " to "heavy rotation.",
    "Late-night " to "soundtrack.",
)

/**
 * Extracts a vivid OLED-tuned accent from [artworkUrl] and automatically triggers
 * Monochrome Rescue when the cover is black/white/desaturated.
 */
@Composable
private fun rememberOledAccent(artworkUrl: String?, rankIndex: Int): OledAccentPalette {
    val cleanUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
    val mesh = rememberArtworkColors(cleanUrl)
    val rescue = OLED_RESCUE_PALETTES[rankIndex.coerceAtLeast(0) % OLED_RESCUE_PALETTES.size]
    return remember(cleanUrl, mesh, rescue) {
        if (cleanUrl == null) return@remember rescue
        val hsl = FloatArray(3)
        var bestColor: Color? = null
        var bestSat = 0f
        var secondColor: Color? = null
        for (c in mesh.colors) {
            ColorUtils.colorToHSL(c.toArgb(), hsl)
            val sat = hsl[1]
            val lum = hsl[2]
            if (sat >= 0.28f && lum in 0.14f..0.86f) {
                if (sat > bestSat) {
                    if (bestColor != null) secondColor = bestColor
                    bestSat = sat
                    bestColor = c
                } else if (secondColor == null) {
                    secondColor = c
                }
            }
        }
        val lead = bestColor ?: return@remember rescue
        val accentHsl = FloatArray(3)
        ColorUtils.colorToHSL(lead.toArgb(), accentHsl)
        accentHsl[1] = (accentHsl[1] * 1.18f).coerceIn(0.64f, 0.96f)
        accentHsl[2] = accentHsl[2].coerceIn(0.58f, 0.72f)
        val accent = Color(ColorUtils.HSLToColor(accentHsl))

        val haloHsl = accentHsl.copyOf()
        haloHsl[2] = 0.54f
        val halo = Color(ColorUtils.HSLToColor(haloHsl))

        val bloomAHsl = accentHsl.copyOf()
        bloomAHsl[2] = 0.44f
        val bloomA = Color(ColorUtils.HSLToColor(bloomAHsl))

        val bloomB = if (secondColor != null) {
            val bHsl = FloatArray(3)
            ColorUtils.colorToHSL(secondColor.toArgb(), bHsl)
            bHsl[1] = bHsl[1].coerceIn(0.55f, 0.90f)
            bHsl[2] = 0.42f
            Color(ColorUtils.HSLToColor(bHsl))
        } else {
            val bHsl = accentHsl.copyOf()
            bHsl[0] = (bHsl[0] + 34f) % 360f
            bHsl[2] = 0.42f
            Color(ColorUtils.HSLToColor(bHsl))
        }
        OledAccentPalette(accent = accent, halo = halo, bloomA = bloomA, bloomB = bloomB)
    }
}

private fun Modifier.oledVoidBackdrop(
    bloomA: Color,
    bloomB: Color,
): Modifier = this.clipToBounds().drawBehind {
    drawRect(color = Color.Black)
    val cA = Offset(size.width * 0.20f, size.height * 0.16f)
    val rA = maxOf(size.width, size.height) * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to bloomA.copy(alpha = 0.24f),
            0.55f to bloomA.copy(alpha = 0.08f),
            1.0f to Color.Transparent,
            center = cA,
            radius = rA,
        ),
        radius = rA,
        center = cA,
    )
    val cB = Offset(size.width * 0.84f, size.height * 0.82f)
    val rB = maxOf(size.width, size.height) * 0.58f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to bloomB.copy(alpha = 0.16f),
            0.55f to bloomB.copy(alpha = 0.05f),
            1.0f to Color.Transparent,
            center = cB,
            radius = rB,
        ),
        radius = rB,
        center = cB,
    )
}

private fun formatReplaySharePercent(ms: Long, totalMs: Long): String {
    val pct = (ms.toDouble() / totalMs.coerceAtLeast(1L).toDouble()) * 100.0
    return String.format(Locale.US, "%.1f%%", pct.coerceIn(0.0, 100.0))
}

@Composable
private fun OledEditorialKicker(
    mutedPrefix: String,
    boldMain: String,
    fontSize: androidx.compose.ui.unit.TextUnit = 22.sp,
    modifier: Modifier = Modifier,
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.52f), fontWeight = FontWeight.W800)) {
                append(mutedPrefix)
            }
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W900)) {
                append(boldMain)
            }
        },
        fontFamily = SFProDisplay,
        fontSize = fontSize,
        lineHeight = fontSize * 1.12f,
        letterSpacing = (-0.65).sp,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/**
 * Stroke-free gradient numeral (#01-#08) so Android variable fonts never draw
 * internal seam lines across overlapping glyph bars.
 */
@Composable
private fun HeroGradientRankText(
    rank: Int,
    accent: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val label = "#%02d".format(Locale.US, rank)
    val brush = remember(accent) {
        Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.98f),
            0.42f to Color.White.copy(alpha = 0.84f),
            0.82f to accent,
            1.00f to accent.copy(alpha = 0.14f),
        )
    }
    Text(
        text = label,
        style = TextStyle(
            brush = brush,
            fontFamily = ReplayHeavyFont,
            fontWeight = FontWeight.W900,
            fontSize = fontSize,
            lineHeight = fontSize * 0.88f,
            letterSpacing = (-6).sp,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

@Composable
private fun BorderlessThreeStatRow(
    plays: Int,
    ms: Long,
    totalMs: Long,
    accent: Color,
    valueSize: androidx.compose.ui.unit.TextUnit = 19.sp,
    labelSize: androidx.compose.ui.unit.TextUnit = 9.sp,
    modifier: Modifier = Modifier,
) {
    val shareText = remember(ms, totalMs) { formatReplaySharePercent(ms, totalMs) }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OledStatCell(
            value = grouped(plays.toLong()),
            label = "PLAYS",
            valueColor = Color.White,
            valueSize = valueSize,
            labelSize = labelSize,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .width(1.dp)
                .height(26.dp)
                .background(Color.White.copy(alpha = 0.14f)),
        )
        OledStatCell(
            value = minsNumberOnly(ms),
            label = "MINS",
            valueColor = Color.White,
            valueSize = valueSize,
            labelSize = labelSize,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .width(1.dp)
                .height(26.dp)
                .background(Color.White.copy(alpha = 0.14f)),
        )
        OledStatCell(
            value = shareText,
            label = "OF REPLAY",
            valueColor = accent,
            valueSize = valueSize,
            labelSize = labelSize,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OledStatCell(
    value: String,
    label: String,
    valueColor: Color,
    valueSize: androidx.compose.ui.unit.TextUnit,
    labelSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            fontFamily = ReplayHeavyFont,
            fontWeight = FontWeight.W900,
            fontSize = valueSize,
            letterSpacing = (-0.5).sp,
            color = valueColor,
            maxLines = 1,
        )
        Text(
            text = label,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = labelSize,
            letterSpacing = 1.0.sp,
            color = Color.White.copy(alpha = 0.46f),
            maxLines = 1,
        )
    }
}

@Composable
private fun ShareCardTopHeader(
    periodLabel: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = "REPLAY · ${periodLabel.uppercase(Locale.ROOT)}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 11.sp,
                letterSpacing = 1.1.sp,
                color = Color.White.copy(alpha = 0.70f),
                maxLines = 1,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(width = 18.dp, height = 12.dp),
            )
            Text(
                text = "zen",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 17.sp,
                letterSpacing = (-0.5).sp,
                color = Color.White,
            )
        }
    }
}

@Composable
internal fun SongRevealCarouselSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeIndex: Int,
    isCurrent: Boolean,
    replaySeed: Int,
    onActiveIndexChange: (Int) -> Unit,
    onTapCover: (Song) -> Unit,
    isOffscreen: Boolean = false,
    staticSettled: Boolean = false,
) {
    val context = LocalContext.current
    val top3 = remember(summary) { summary.songs.take(3) }
    if (top3.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, top3.lastIndex),
        pageCount = { top3.size },
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage, isCurrent) {
        if (!staticSettled && isCurrent && pagerState.currentPage != activeIndex) {
            onActiveIndexChange(pagerState.currentPage)
        }
    }
    LaunchedEffect(isOffscreen) {
        if (!staticSettled && isOffscreen && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    var tilesWarmedRev by remember(summary) { mutableIntStateOf(0) }
    LaunchedEffect(summary) {
        MosaicTileCache.warm(context, summary)
        tilesWarmedRev++
    }

    val safeIdx = (if (staticSettled) activeIndex else pagerState.currentPage).coerceIn(0, top3.lastIndex)
    val activePalette = rememberOledAccent(top3[safeIdx].song.thumbnailUrl, safeIdx)
    val animAccent by animateColorAsState(
        targetValue = activePalette.accent,
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "songOledAccent",
    )
    val animBloomA by animateColorAsState(
        targetValue = activePalette.bloomA,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "songOledBA",
    )
    val animBloomB by animateColorAsState(
        targetValue = activePalette.bloomB,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "songOledBB",
    )

    val mosaicArtUrls = remember(summary) {
        val pool = summary.songs.take(10).mapNotNull { it.song.thumbnailUrl }.distinct()
        List(28) { idx ->
            val row = idx / 4
            val col = idx % 4
            val pick = (col * 3 + row * 2 + (row % 2)) % pool.size.coerceAtLeast(1)
            pool.getOrNull(pick)
        }
    }

    var showMosaic by remember(staticSettled) { mutableStateOf(!staticSettled) }
    var fgRevealed by remember(staticSettled) { mutableStateOf(staticSettled) }
    var runId by remember(staticSettled) { mutableIntStateOf(0) }
    val fgAlpha = remember(staticSettled) { Animatable(if (staticSettled) 1f else 0f) }
    val fgScale = remember(staticSettled) { Animatable(if (staticSettled) 1f else 0.92f) }

    LaunchedEffect(isOffscreen, staticSettled) {
        if (!staticSettled && isOffscreen) {
            showMosaic = true
            fgRevealed = false
            fgAlpha.snapTo(0f)
            fgScale.snapTo(0.92f)
        }
    }
    LaunchedEffect(isCurrent, replaySeed, staticSettled) {
        if (staticSettled) {
            showMosaic = false
            fgRevealed = true
            fgAlpha.snapTo(1f)
            fgScale.snapTo(1f)
        } else if (isCurrent) {
            fgAlpha.snapTo(0f)
            fgScale.snapTo(0.92f)
            fgRevealed = false
            showMosaic = true
            runId++
        }
    }
    LaunchedEffect(fgRevealed, staticSettled) {
        if (staticSettled) {
            fgAlpha.snapTo(1f)
            fgScale.snapTo(1f)
        } else if (fgRevealed) {
            launch { fgAlpha.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
            launch { fgScale.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 260f)) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oledVoidBackdrop(bloomA = animBloomA, bloomB = animBloomB),
    ) {
        if (showMosaic && !staticSettled) {
            SongMosaicRevealLayer(
                active = isCurrent,
                runKey = runId,
                winnerUrl = top3[safeIdx].song.thumbnailUrl,
                tileUrls = mosaicArtUrls,
                tilesWarmedRev = tilesWarmedRev,
                onRevealForeground = { fgRevealed = true },
                onFinished = { showMosaic = false },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (staticSettled) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    top = if (staticSettled) 28.dp else 62.dp,
                    bottom = if (staticSettled) 26.dp else 82.dp,
                )
                .graphicsLayer {
                    alpha = fgAlpha.value
                    scaleX = fgScale.value
                    scaleY = fgScale.value
                },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(animAccent),
                    )
                    Text(
                        text = labels.badgeLabel.uppercase(Locale.ROOT),
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 12.sp,
                        letterSpacing = 0.7.sp,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
                if (!staticSettled && top3.size > 1) {
                    RankSwitcherRow(
                        count = top3.size,
                        activeIndex = safeIdx,
                        onSelect = { target ->
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = target,
                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
                                )
                            }
                        },
                    )
                }
            }

            if (staticSettled) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    SongPosterPane(
                        entry = top3[safeIdx],
                        rank = safeIdx + 1,
                        totalMs = summary.totalMs,
                        palette = activePalette,
                        forShare = true,
                        onTapCover = {},
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { idx ->
                    val panePalette = rememberOledAccent(top3[idx].song.thumbnailUrl, idx)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val dist = abs((pagerState.currentPage - idx) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, 1f)
                                val sc = 1f - 0.055f * dist
                                scaleX = sc
                                scaleY = sc
                                alpha = 1f - 0.36f * dist
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        SongPosterPane(
                            entry = top3[idx],
                            rank = idx + 1,
                            totalMs = summary.totalMs,
                            palette = panePalette,
                            forShare = false,
                            onTapCover = { onTapCover(top3[idx].song) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}

/**
 * Isolated draw-only 4x7 smooth spotlight-wave mosaic reveal (~2.68s total).
 */
@Composable
private fun SongMosaicRevealLayer(
    active: Boolean,
    runKey: Int,
    winnerUrl: String?,
    tileUrls: List<String?>,
    tilesWarmedRev: Int,
    onRevealForeground: () -> Unit,
    onFinished: () -> Unit,
) {
    val elapsedState = remember(runKey) { mutableFloatStateOf(0f) }
    val waypoints = remember(runKey) {
        val rng = Random(runKey.toLong() * 37L + 11L)
        val pool = (0 until 28).filter { it != 13 && it != 14 }.shuffled(rng)
        pool.take(8)
    }

    LaunchedEffect(active, runKey) {
        if (!active || runKey == 0) {
            elapsedState.floatValue = 0f
            return@LaunchedEffect
        }
        elapsedState.floatValue = 0f
        var revealedSent = false
        val startNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val ms = (nowNs - startNs) / 1_000_000f
            elapsedState.floatValue = ms
            if (!revealedSent && ms >= 2_150f) {
                revealedSent = true
                onRevealForeground()
            }
            if (ms >= 2_680f) {
                onFinished()
                break
            }
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 14.dp),
    ) {
        @Suppress("UNUSED_VARIABLE")
        val warmRev = tilesWarmedRev
        val ms = elapsedState.floatValue
        val cols = 4
        val rows = 7
        val winnerIdx = 13
        val gap = 7.dp.toPx()
        val cellW = (size.width - gap * (cols - 1)) / cols
        val cellH = (size.height - gap * (rows - 1)) / rows
        val cornerR = CornerRadius(10.dp.toPx(), 10.dp.toPx())

        val globalOpacity = if (ms < 2_200f) {
            0.94f
        } else {
            val fp = ((ms - 2_200f) / 480f).coerceIn(0f, 1f)
            0.94f * (1f - easeOutCubicLocal(fp))
        }
        if (globalOpacity <= 0.01f) return@Canvas

        val winP = easeOutCubicLocal(((ms - 1_550f) / 470f).coerceIn(0f, 1f))
        val searchU = (ms / 1_550f).coerceIn(0f, 1f)
        val segFloat = searchU * (waypoints.size - 1).coerceAtLeast(1)
        val segA = segFloat.toInt().coerceIn(0, waypoints.lastIndex)
        val segB = (segA + 1).coerceIn(0, waypoints.lastIndex)
        val segRawT = (segFloat - segA).coerceIn(0f, 1f)
        val segT = (1f - cos(segRawT * PI.toFloat())) * 0.5f
        val wA = waypoints[segA]
        val wB = waypoints[segB]
        val spotCol = (wA % cols) + ((wB % cols) - (wA % cols)) * segT
        val spotRow = (wA / cols) + ((wB / cols) - (wA / cols)) * segT
        val searchFade = (1f - winP).coerceIn(0f, 1f)

        fun drawTileAt(idx: Int, cx: Float, cy: Float, sc: Float, alpha: Float, url: String?, dropShadow: Boolean) {
            val a = (alpha * globalOpacity).coerceIn(0f, 1f)
            if (a <= 0.01f) return
            val dw = cellW * sc
            val dh = cellH * sc
            val left = cx - dw * 0.5f
            val top = cy - dh * 0.5f

            if (dropShadow && sc > 1.05f) {
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.54f * globalOpacity),
                    topLeft = Offset(left - 6.dp.toPx(), top + 8.dp.toPx()),
                    size = Size(dw + 12.dp.toPx(), dh + 12.dp.toPx()),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                )
            }
            val img = MosaicTileCache.get(url)
            if (img != null) {
                drawImage(
                    image = img,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                    alpha = a,
                    filterQuality = FilterQuality.High,
                )
            } else {
                drawRoundRect(
                    color = Color(0xFF1A1826).copy(alpha = a),
                    topLeft = Offset(left, top),
                    size = Size(dw, dh),
                    cornerRadius = cornerR,
                )
            }
        }

        for (i in 0 until 28) {
            if (i == winnerIdx) continue
            val r = i / cols
            val c = i % cols
            val cx = c * (cellW + gap) + cellW * 0.5f
            val cy = r * (cellH + gap) + cellH * 0.5f

            val dCol = c - spotCol
            val dRow = r - spotRow
            val distSq = dCol * dCol + dRow * dRow
            val spotBoost = exp(-distSq * 0.68f) * searchFade
            val wave = 0.5f + 0.5f * sin(ms * 0.0046f - (c * 0.55f + r * 0.45f))
            val baseAlpha = (0.34f + 0.16f * wave) * (1f - 0.52f * winP)
            val alpha = (baseAlpha + 0.60f * spotBoost).coerceIn(0.12f, 1f)
            val sc = 1.0f + 0.08f * spotBoost

            drawTileAt(i, cx, cy, sc, alpha, tileUrls.getOrNull(i), dropShadow = false)
        }

        val wr = winnerIdx / cols
        val wc = winnerIdx % cols
        val startCx = wc * (cellW + gap) + cellW * 0.5f
        val startCy = wr * (cellH + gap) + cellH * 0.5f
        val cx = startCx + (size.width * 0.5f - startCx) * winP
        val cy = startCy + (size.height * 0.44f - startCy) * winP
        val wAlpha = 0.46f + 0.54f * winP
        val wScale = 1.0f + 0.68f * winP
        drawTileAt(winnerIdx, cx, cy, wScale, wAlpha, winnerUrl, dropShadow = true)
    }
}

@Composable
private fun SongPosterPane(
    entry: RankedSong,
    rank: Int,
    totalMs: Long,
    palette: OledAccentPalette,
    forShare: Boolean,
    onTapCover: () -> Unit,
) {
    val context = LocalContext.current
    val lyricsRevision by ReplayLyricsCache.revision.collectAsState()

    LaunchedEffect(entry.song.videoId) {
        ReplayLyricsCache.ensureLoaded(context, entry.song)
    }

    val lyricLines = remember(entry.song.videoId, lyricsRevision) {
        ReplayLyricsCache.linesFor(entry.song.videoId)
    }
    val lyricStep = remember(entry.song.videoId, lyricsRevision) {
        ReplayLyricsCache.selectedIndex(entry.song.videoId)
    }
    val safeLyricIdx = if (lyricLines.isEmpty()) 0 else lyricStep % lyricLines.size
    val displayedLyric = lyricLines.getOrNull(safeLyricIdx)

    val kicker = SONG_EDITORIAL_KICKERS[(rank - 1).coerceAtLeast(0) % SONG_EDITORIAL_KICKERS.size]
    val coverSize = if (forShare) 212.dp else 238.dp
    val rankTopPad = if (forShare) 70.dp else 78.dp
    val rankFontSize = if (forShare) 104.sp else 120.sp
    val rankOffsetY = if (forShare) (-10).dp else (-14).dp
    val albumSub = entry.song.albumName?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals(entry.song.title.trim(), ignoreCase = true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (forShare) 12.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OledEditorialKicker(
            mutedPrefix = kicker.first,
            boldMain = kicker.second,
            fontSize = if (forShare) 20.sp else 22.sp,
        )

        Spacer(Modifier.height(if (forShare) 14.dp else 18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val haloCenter = Offset(size.width * 0.5f, size.height * 0.58f)
                    val r = coverSize.toPx() * 0.74f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to palette.halo.copy(alpha = 0.44f),
                            0.55f to palette.halo.copy(alpha = 0.14f),
                            1.0f to Color.Transparent,
                            center = haloCenter,
                            radius = r,
                        ),
                        radius = r,
                        center = haloCenter,
                    )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            HeroGradientRankText(
                rank = rank,
                accent = palette.accent,
                fontSize = rankFontSize,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = rankOffsetY),
            )

            val shape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .padding(top = rankTopPad)
                    .size(coverSize)
                    .shadow(28.dp, shape, clip = false)
                    .clip(shape)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)),
                        ),
                        shape = shape,
                    )
                    .clickable(enabled = !forShare) {
                        ReplayLyricsCache.advance(entry.song.videoId)
                        onTapCover()
                    },
            ) {
                Cover(
                    url = entry.song.thumbnailUrl,
                    fallbackText = entry.song.title,
                    size = coverSize,
                    shape = shape,
                    px = HEADER_ART_PX,
                )
            }
        }

        Spacer(Modifier.height(if (forShare) 14.dp else 18.dp))

        Text(
            text = entry.song.title,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = if (forShare) 25.sp else 28.sp,
            lineHeight = if (forShare) 27.sp else 30.sp,
            letterSpacing = (-0.9).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.song.artist,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W500,
            fontSize = if (forShare) 14.5.sp else 15.5.sp,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (albumSub != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = albumSub,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W500,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.44f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(if (forShare) 14.dp else 18.dp))

        BorderlessThreeStatRow(
            plays = entry.plays,
            ms = entry.ms,
            totalMs = totalMs,
            accent = palette.accent,
            valueSize = if (forShare) 18.sp else 19.sp,
            modifier = Modifier.width(if (forShare) 290.dp else 312.dp),
        )

        if (displayedLyric != null) {
            Spacer(Modifier.height(if (forShare) 14.dp else 18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .clickable(enabled = !forShare && lyricLines.size > 1) {
                        ReplayLyricsCache.advance(entry.song.videoId)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (forShare) {
                    Text(
                        text = displayedLyric,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W600,
                        fontSize = 14.5.sp,
                        lineHeight = 19.5.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color.White.copy(alpha = 0.90f),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    AnimatedContent(
                        targetState = displayedLyric,
                        transitionSpec = {
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                                (fadeOut(tween(180)) +
                                    slideOutVertically(tween(200)) { -it / 4 })
                        },
                        label = "lyricSwap",
                    ) { line ->
                        Text(
                            text = line,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            letterSpacing = (-0.25).sp,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (lyricLines.size > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Tap lyric to change",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W500,
                                fontSize = 11.sp,
                                letterSpacing = 0.2.sp,
                                color = Color.White.copy(alpha = 0.40f),
                            )
                            val dotCount = lyricLines.size.coerceAtMost(5)
                            val activeDot = safeLyricIdx % dotCount
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                repeat(dotCount) { dIdx ->
                                    val dotW by animateDpAsState(
                                        targetValue = if (dIdx == activeDot) 12.dp else 4.5.dp,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                        label = "lyricDot$dIdx",
                                    )
                                    Box(
                                        Modifier
                                            .width(dotW)
                                            .height(4.5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (dIdx == activeDot) Color.White
                                                else Color.White.copy(alpha = 0.30f),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 4: TOP 5 SONGS — SOLID MATTE HERO SPOTLIGHT + SCULPTED CHART (ZERO GLASS)
// ═══════════════════════════════════════════════════════════════════════════

private val TOP_SONG_BLOOMS = listOf(
    Triple(Color(0xFF220B15), Color(0xFFA42244).copy(alpha = 0.54f), Color(0xFF5C2A86).copy(alpha = 0.46f)),
    Triple(Color(0xFF26120D), Color(0xFFB65C2A).copy(alpha = 0.50f), Color(0xFF702C5C).copy(alpha = 0.44f)),
    Triple(Color(0xFF2C0811), Color(0xFFB21630).copy(alpha = 0.58f), Color(0xFF542272).copy(alpha = 0.46f)),
    Triple(Color(0xFF0D2126), Color(0xFF1E7E80).copy(alpha = 0.50f), Color(0xFF384AA2).copy(alpha = 0.46f)),
    Triple(Color(0xFF1B0F30), Color(0xFF7C3ADE).copy(alpha = 0.52f), Color(0xFFBC307A).copy(alpha = 0.46f)),
)

@Composable
internal fun TopSongsBillboardSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    muted: Boolean,
    isCurrent: Boolean,
    isOffscreen: Boolean = false,
    onTapSong: (Song) -> Unit,
) {
    val rows = remember(summary) { summary.songRows(5) }
    if (rows.isEmpty()) return
    var spotlightIdx by remember(summary) { mutableIntStateOf(0) }
    LaunchedEffect(isOffscreen) {
        if (isOffscreen && spotlightIdx != 0) spotlightIdx = 0
    }
    val safeSpot = spotlightIdx.coerceIn(0, rows.lastIndex)
    val spot = rows[safeSpot]
    val top5Plays = remember(rows) { rows.sumOf { it.plays } }
    val top5Ms = remember(rows) { rows.sumOf { it.ms } }
    val top5Share = remember(top5Ms, summary.totalMs) { formatReplaySharePercent(top5Ms, summary.totalMs) }

    val activePalette = rememberOledAccent(spot.artworkUrl, safeSpot)
    val animAccent by animateColorAsState(
        targetValue = activePalette.accent,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "t5Accent",
    )
    val animHalo by animateColorAsState(
        targetValue = activePalette.halo,
        animationSpec = tween(440, easing = FastOutSlowInEasing),
        label = "t5Halo",
    )
    val animBloomA by animateColorAsState(
        targetValue = activePalette.bloomA,
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "t5BA",
    )
    val animBloomB by animateColorAsState(
        targetValue = activePalette.bloomB,
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "t5BB",
    )

    // Buttery smooth "emerging from nothingness" animation whenever slide enters or song changes
    val heroScale = remember { Animatable(0.10f) }
    val heroAlpha = remember { Animatable(0f) }
    val haloScale = remember { Animatable(0.28f) }
    LaunchedEffect(safeSpot, isCurrent) {
        if (isCurrent) {
            heroScale.snapTo(0.10f)
            heroAlpha.snapTo(0f)
            haloScale.snapTo(0.28f)
            launch {
                heroScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
                )
            }
            launch {
                heroAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(300, easing = FastOutSlowInEasing),
                )
            }
            launch {
                haloScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 210f),
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oledVoidBackdrop(bloomA = animBloomA, bloomB = animBloomB),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(start = 22.dp, end = 22.dp, top = 58.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.48f), fontWeight = FontWeight.W800)) {
                            append("Your ")
                        }
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W900)) {
                            append("top 5 songs.")
                        }
                    },
                    fontFamily = ReplayHeavyFont,
                    fontSize = 25.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.9).sp,
                )
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 1.dp)) {
                    Text(
                        text = grouped(summary.distinctSongs.toLong()),
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 17.sp,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                    )
                    Text(
                        text = "SONGS PLAYED",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 8.5.sp,
                        letterSpacing = 0.9.sp,
                        color = Color.White.copy(alpha = 0.46f),
                    )
                }
            }

            // Big square selected artwork blooming out of nothingness on top of all 5 songs
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(174.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(226.dp)
                        .graphicsLayer {
                            val hs = haloScale.value
                            scaleX = hs
                            scaleY = hs
                            alpha = heroAlpha.value
                        }
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to animHalo.copy(alpha = 0.48f),
                                    0.56f to animHalo.copy(alpha = 0.14f),
                                    1.0f to Color.Transparent,
                                    center = center,
                                    radius = size.minDimension * 0.50f,
                                ),
                                radius = size.minDimension * 0.50f,
                                center = center,
                            )
                        },
                )
                val heroShape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .graphicsLayer {
                            val sc = heroScale.value
                            scaleX = sc
                            scaleY = sc
                            alpha = heroAlpha.value
                        }
                        .shadow(26.dp, heroShape, clip = false)
                        .clip(heroShape)
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)),
                            ),
                            shape = heroShape,
                        )
                        .clickable { summary.songs.getOrNull(safeSpot)?.song?.let(onTapSong) },
                ) {
                    Cover(
                        url = spot.artworkUrl,
                        fallbackText = spot.title,
                        size = 160.dp,
                        shape = heroShape,
                        px = HEADER_ART_PX,
                    )
                }
            }

            // 5 Songs List — Puffed / enlarged active row, ZERO progress bars, "mins" unit
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                rows.forEachIndexed { idx, row ->
                    val isSpot = idx == safeSpot
                    val rowScale by animateFloatAsState(
                        targetValue = if (isSpot) 1.032f else 0.985f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 340f),
                        label = "t5RowScale$idx",
                    )
                    val rowAlpha by animateFloatAsState(
                        targetValue = if (isSpot) 1f else 0.66f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        label = "t5RowAlpha$idx",
                    )
                    val artSize by animateDpAsState(
                        targetValue = if (isSpot) 48.dp else 38.dp,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 340f),
                        label = "t5ArtSize$idx",
                    )
                    val vertPad by animateDpAsState(
                        targetValue = if (isSpot) 11.dp else 7.dp,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 340f),
                        label = "t5VertPad$idx",
                    )
                    val bgTint by animateColorAsState(
                        targetValue = if (isSpot) animAccent.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        label = "t5RowBg$idx",
                    )
                    val borderTint by animateColorAsState(
                        targetValue = if (isSpot) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        label = "t5RowBorder$idx",
                    )
                    val rankTint by animateColorAsState(
                        targetValue = if (isSpot) animAccent else Color.White.copy(alpha = 0.36f),
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "t5RankTint$idx",
                    )
                    val rowShape = RoundedCornerShape(15.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isSpot) 3f else 1f)
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                alpha = rowAlpha
                            }
                            .clip(rowShape)
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to bgTint,
                                    0.72f to if (isSpot) Color.White.copy(alpha = 0.055f) else Color.Transparent,
                                    1.0f to if (isSpot) Color.White.copy(alpha = 0.02f) else Color.Transparent,
                                ),
                            )
                            .border(1.dp, borderTint, rowShape)
                            .clickable {
                                spotlightIdx = idx
                                summary.songs.getOrNull(idx)?.song?.let(onTapSong)
                            },
                    ) {
                        if (isSpot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(3.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                    .background(animAccent),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 11.dp, vertical = vertPad),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            Text(
                                text = "0${idx + 1}",
                                fontFamily = ReplayHeavyFont,
                                fontWeight = FontWeight.W900,
                                fontSize = if (isSpot) 18.sp else 14.sp,
                                letterSpacing = (-0.5).sp,
                                color = rankTint,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(24.dp),
                            )
                            val thumbShape = RoundedCornerShape(if (isSpot) 12.dp else 9.dp)
                            Box(
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(thumbShape)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = if (isSpot) 0.30f else 0.12f),
                                        thumbShape,
                                    ),
                            ) {
                                Cover(
                                    url = row.artworkUrl,
                                    fallbackText = row.title,
                                    size = artSize,
                                    shape = thumbShape,
                                    px = ROW_ART_PX,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = row.title,
                                        fontFamily = SFProDisplay,
                                        fontWeight = if (isSpot) FontWeight.W800 else FontWeight.W700,
                                        fontSize = if (isSpot) 16.5.sp else 14.sp,
                                        letterSpacing = (-0.3).sp,
                                        color = if (isSpot) Color.White else Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isSpot) {
                                        EqualizerBars(playing = !muted)
                                    }
                                }
                                if (!row.subtitle.isNullOrBlank()) {
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = row.subtitle,
                                        fontFamily = SFProDisplay,
                                        fontWeight = FontWeight.W500,
                                        fontSize = if (isSpot) 12.5.sp else 11.5.sp,
                                        color = Color.White.copy(alpha = if (isSpot) 0.70f else 0.48f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = formatMinsOnly(row.ms),
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = if (isSpot) 14.5.sp else 13.sp,
                                    letterSpacing = (-0.3).sp,
                                    color = if (isSpot) Color.White else Color.White.copy(alpha = 0.84f),
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${grouped(row.plays.toLong())} plays",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W600,
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = if (isSpot) 0.62f else 0.42f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Clean borderless 3-column summary footer using "mins"
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OledStatCell(
                        value = grouped(top5Plays.toLong()),
                        label = "TOP 5 PLAYS",
                        valueColor = Color.White,
                        valueSize = 15.sp,
                        labelSize = 8.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.width(1.dp).height(20.dp).background(Color.White.copy(alpha = 0.12f)))
                    OledStatCell(
                        value = formatMinsOnly(top5Ms),
                        label = "COMBINED",
                        valueColor = Color.White,
                        valueSize = 15.sp,
                        labelSize = 8.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.width(1.dp).height(20.dp).background(Color.White.copy(alpha = 0.12f)))
                    OledStatCell(
                        value = top5Share,
                        label = "OF REPLAY",
                        valueColor = animAccent,
                        valueSize = 15.sp,
                        labelSize = 8.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 5: #1 / #2 / #3 ALBUM REVEAL — PURE 3D FLIPPABLE ALBUM CAROUSEL
// ═══════════════════════════════════════════════════════════════════════════

private data class AlbumTheme(
    val topBg: Color,
    val midBg: Color,
    val botBg: Color,
    val bloomA: Color,
    val bloomB: Color,
    val dot: Color,
    val backTint: Color,
)

private val ALBUM_THEMES = listOf(
    AlbumTheme(Color(0xFF24140D), Color(0xFF121222), Color(0xFF0A0A14), Color(0xFFC26028).copy(alpha = 0.50f), Color(0xFF3856B2).copy(alpha = 0.44f), Color(0xFFF6C69C), Color(0xFF2D170E)),
    AlbumTheme(Color(0xFF1B0F30), Color(0xFF150C24), Color(0xFF0B0714), Color(0xFF7C3AED).copy(alpha = 0.52f), Color(0xFFC43680).copy(alpha = 0.44f), Color(0xFFD8B4FE), Color(0xFF21123A)),
    AlbumTheme(Color(0xFF2D0912), Color(0xFF180710), Color(0xFF0E0408), Color(0xFFA81830).copy(alpha = 0.56f), Color(0xFF5C2260).copy(alpha = 0.44f), Color(0xFFFDA4AF), Color(0xFF350B16)),
)

@Composable
internal fun AlbumFlipCarouselSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeIndex: Int,
    isCurrent: Boolean,
    replaySeed: Int,
    onActiveIndexChange: (Int) -> Unit,
    onPreviewTrack: (Song, String?) -> Unit,
    isOffscreen: Boolean = false,
    staticSettled: Boolean = false,
) {
    val top3 = remember(summary) { summary.albumRows(3) }
    if (top3.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, top3.lastIndex),
        pageCount = { top3.size },
    )
    val scope = rememberCoroutineScope()
    var resetCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(pagerState.currentPage, isCurrent) {
        if (!staticSettled && isCurrent && pagerState.currentPage != activeIndex) {
            onActiveIndexChange(pagerState.currentPage)
        }
    }
    LaunchedEffect(isOffscreen) {
        if (!staticSettled && isOffscreen) {
            if (pagerState.currentPage != 0) pagerState.scrollToPage(0)
            resetCounter++
        }
    }

    val safeIdx = (if (staticSettled) activeIndex else pagerState.currentPage).coerceIn(0, top3.lastIndex)
    val activeAlbum = top3[safeIdx]
    val activeAlbumSongArt = remember(summary, activeAlbum) {
        summary.songs.firstOrNull {
            it.song.albumName.equals(activeAlbum.title, ignoreCase = true) && !it.song.thumbnailUrl.isNullOrBlank()
        }?.song?.thumbnailUrl
    }
    val activePalette = rememberOledAccent(
        artworkUrl = activeAlbum.artworkUrl?.takeIf { it.isNotBlank() } ?: activeAlbumSongArt,
        rankIndex = safeIdx,
    )
    val animAccent by animateColorAsState(
        targetValue = activePalette.accent,
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "albOledAccent",
    )
    val animBloomA by animateColorAsState(
        targetValue = activePalette.bloomA,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "albOledBA",
    )
    val animBloomB by animateColorAsState(
        targetValue = activePalette.bloomB,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "albOledBB",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oledVoidBackdrop(bloomA = animBloomA, bloomB = animBloomB),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (staticSettled) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    top = if (staticSettled) 28.dp else 62.dp,
                    bottom = if (staticSettled) 26.dp else 82.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(animAccent),
                    )
                    Text(
                        text = labels.badgeLabel.uppercase(Locale.ROOT),
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 12.sp,
                        letterSpacing = 0.7.sp,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
                if (!staticSettled && top3.size > 1) {
                    RankSwitcherRow(
                        count = top3.size,
                        activeIndex = safeIdx,
                        onSelect = { target ->
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = target,
                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
                                )
                            }
                        },
                    )
                }
            }

            if (staticSettled) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AlbumFlipPane(
                        summary = summary,
                        album = top3[safeIdx],
                        rank = safeIdx + 1,
                        palette = activePalette,
                        labels = labels,
                        replaySeed = 0,
                        forShare = true,
                        onPreviewTrack = { _, _ -> },
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { idx ->
                    val alb = top3[idx]
                    val fallbackArt = remember(summary, alb) {
                        summary.songs.firstOrNull {
                            it.song.albumName.equals(alb.title, ignoreCase = true) && !it.song.thumbnailUrl.isNullOrBlank()
                        }?.song?.thumbnailUrl
                    }
                    val panePalette = rememberOledAccent(
                        artworkUrl = alb.artworkUrl?.takeIf { it.isNotBlank() } ?: fallbackArt,
                        rankIndex = idx,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val dist = abs((pagerState.currentPage - idx) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, 1f)
                                val sc = 1f - 0.055f * dist
                                scaleX = sc
                                scaleY = sc
                                alpha = 1f - 0.36f * dist
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        AlbumFlipPane(
                            summary = summary,
                            album = alb,
                            rank = idx + 1,
                            palette = panePalette,
                            labels = labels,
                            replaySeed = (if (idx == safeIdx) replaySeed else 0) + resetCounter * 1_000,
                            forShare = false,
                            onPreviewTrack = onPreviewTrack,
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}

private fun topTracksForAlbum(summary: ReplaySummary, album: ReplayRow, limit: Int): List<RankedSong> {
    val exact = summary.songs.filter { it.song.albumName.equals(album.title, ignoreCase = true) }
    val pool = if (exact.isNotEmpty()) {
        exact
    } else {
        album.subtitle?.let { artist ->
            summary.songs.filter { it.song.artist.contains(artist, ignoreCase = true) }
        }.orEmpty()
    }
    return pool.take(limit)
}

@Composable
private fun AlbumFlipPane(
    summary: ReplaySummary,
    album: ReplayRow,
    rank: Int,
    palette: OledAccentPalette,
    labels: PeriodLabels,
    replaySeed: Int,
    forShare: Boolean,
    onPreviewTrack: (Song, String?) -> Unit,
) {
    var flipped by remember(album.key, replaySeed) { mutableStateOf(false) }
    var activeTrackIdx by remember(album.key, replaySeed) { mutableIntStateOf(0) }
    val density = LocalDensity.current.density

    val entrance = remember(album.key, replaySeed) { Animatable(if (forShare) 1f else 0.88f) }
    LaunchedEffect(replaySeed, forShare) {
        if (!forShare) {
            entrance.snapTo(0.88f)
            entrance.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 260f))
        }
    }

    val flipDeg by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 200f),
        label = "albumFlipDeg",
    )

    val albumSongs = remember(summary, album) { topTracksForAlbum(summary, album, 5) }
    val songArt = remember(albumSongs) {
        albumSongs.firstOrNull { !it.song.thumbnailUrl.isNullOrBlank() }?.song?.thumbnailUrl
    }
    val kicker = ALBUM_EDITORIAL_KICKERS[(rank - 1).coerceAtLeast(0) % ALBUM_EDITORIAL_KICKERS.size]
    val coverSize = 238.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OledEditorialKicker(
            mutedPrefix = kicker.first,
            boldMain = kicker.second,
            fontSize = 22.sp,
        )

        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val haloCenter = Offset(size.width * 0.5f, size.height * 0.58f)
                    val r = coverSize.toPx() * 0.74f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to palette.halo.copy(alpha = 0.44f),
                            0.56f to palette.halo.copy(alpha = 0.14f),
                            1.0f to Color.Transparent,
                            center = haloCenter,
                            radius = r,
                        ),
                        radius = r,
                        center = haloCenter,
                    )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            HeroGradientRankText(
                rank = rank,
                accent = palette.accent,
                fontSize = 120.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-14).dp),
            )

            val shape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .padding(top = 78.dp)
                    .size(coverSize)
                    .graphicsLayer {
                        val turnDip = 1f - 0.055f * sin(flipDeg * (PI / 180.0)).toFloat().coerceAtLeast(0f)
                        val sc = entrance.value * turnDip
                        scaleX = sc
                        scaleY = sc
                        rotationY = flipDeg
                        cameraDistance = 15f * density
                    }
                    .shadow(28.dp, shape, clip = false)
                    .clip(shape)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)),
                        ),
                        shape = shape,
                    )
                    .clickable(enabled = !forShare) { flipped = !flipped },
            ) {
                if (flipDeg <= 90f) {
                    Cover(
                        url = album.artworkUrl?.takeIf { it.isNotBlank() } ?: songArt,
                        fallbackText = album.title,
                        size = coverSize,
                        shape = shape,
                        px = HEADER_ART_PX,
                        fallbackUrl = songArt,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                            .background(
                                Brush.linearGradient(
                                    0.0f to Color(0xFF15131D),
                                    0.60f to Color(0xFF0A090F),
                                    1.0f to Color(0xFF040407),
                                ),
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = album.title,
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 13.5.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "#$rank ALBUM",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.0.sp,
                                    color = palette.accent,
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (albumSongs.isEmpty()) {
                                Text(
                                    text = "${formatMinsOnly(album.ms)} listened across this release",
                                    fontFamily = SFProDisplay,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.68f),
                                )
                            } else {
                                albumSongs.take(4).forEachIndexed { ti, tr ->
                                    val isSel = ti == activeTrackIdx
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color.White.copy(alpha = if (isSel) 0.15f else 0.05f))
                                            .clickable {
                                                activeTrackIdx = ti
                                                onPreviewTrack(tr.song, album.artworkUrl ?: tr.song.thumbnailUrl)
                                            }
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "0${ti + 1}",
                                                fontFamily = SFProDisplay,
                                                fontWeight = FontWeight.W800,
                                                fontSize = 10.sp,
                                                color = palette.accent,
                                            )
                                            Text(
                                                text = tr.song.title,
                                                fontFamily = SFProDisplay,
                                                fontWeight = FontWeight.W700,
                                                fontSize = 12.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${tr.plays} plays",
                                            fontFamily = SFProDisplay,
                                            fontWeight = FontWeight.W600,
                                            fontSize = 9.5.sp,
                                            color = Color.White.copy(alpha = 0.54f),
                                        )
                                    }
                                }
                            }
                        }

                        Column {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "ZEN EDITION · ${labels.stripYearTag} · ${minsNumberOnly(album.ms)} MINS",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W700,
                                fontSize = 8.5.sp,
                                letterSpacing = 1.0.sp,
                                color = Color.White.copy(alpha = 0.44f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            text = album.title,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 28.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.95).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!album.subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = album.subtitle,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W500,
                fontSize = 15.5.sp,
                color = Color.White.copy(alpha = 0.70f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(18.dp))

        BorderlessThreeStatRow(
            plays = album.plays,
            ms = album.ms,
            totalMs = summary.totalMs,
            accent = palette.accent,
            modifier = Modifier.width(312.dp),
        )

        if (!forShare) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { flipped = !flipped }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (flipped) "Flip to cover" else "Tap cover for tracklist",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.54f),
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 6: TOP 5 ALBUMS — EXACT 4-BEAT DECK-SHUFFLE WITH RANDOM ROW HIGHLIGHTS
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun TopAlbumsCascadeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    isCurrent: Boolean,
    isOffscreen: Boolean = false,
    onPreviewAlbumTrack: (Song, String?) -> Unit,
) {
    val albums = remember(summary) { summary.albumRows(5) }
    if (albums.isEmpty()) return

    var activeIdx by remember(summary) { mutableIntStateOf(0) }
    // focusIdx drives BOTH the 3D cascade focus AND the highlighted album name in the Top 5 list!
    var focusIdx by remember(summary) { mutableIntStateOf(0) }
    var peelIdx by remember { mutableIntStateOf(-1) }
    var peelDir by remember { mutableIntStateOf(-1) }
    var tuckIdx by remember { mutableIntStateOf(-1) }
    var fanning by remember { mutableStateOf(false) }
    var heroPop by remember { mutableStateOf(false) }
    var fastMotion by remember { mutableStateOf(false) }
    var shuffleJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(isOffscreen) {
        if (isOffscreen) {
            shuffleJob?.cancel()
            shuffleJob = null
            activeIdx = 0
            focusIdx = 0
            peelIdx = -1
            tuckIdx = -1
            fanning = false
            heroPop = false
            fastMotion = false
        }
    }

    fun triggerShuffle(rawTarget: Int, dir: Int, notifyAudio: Boolean = true) {
        val n = albums.size
        if (n <= 1) return
        val target = if (rawTarget == activeIdx) (activeIdx + 1) % n else rawTarget.coerceIn(0, n - 1)
        val startIdx = activeIdx

        // Pick 2 distinct random intermediate albums so both the deck AND list names visibly riffle!
        val others = (0 until n).filter { it != startIdx && it != target }
        val mid1 = if (others.isNotEmpty()) others[Random.nextInt(others.size)] else target
        val mid2 = others.firstOrNull { it != mid1 } ?: mid1
        val firstDir = if (dir > 0) 1 else -1
        val secondDir = -firstDir

        shuffleJob?.cancel()
        shuffleJob = scope.launch {
            // Beat 1: Peel current front sleeve out, fan the deck, and highlight random album mid1!
            fastMotion = true
            fanning = true
            heroPop = false
            tuckIdx = -1
            peelIdx = startIdx
            peelDir = firstDir
            focusIdx = mid1
            delay(125L)

            // Beat 2: Tuck old front to back, riffle mid1 out the opposite side, highlight random album mid2!
            tuckIdx = startIdx
            peelIdx = mid1
            peelDir = secondDir
            focusIdx = mid2
            delay(130L)

            // Beat 3: Pull final target album forward with energetic hero pop & highlight final row!
            activeIdx = target
            focusIdx = target
            peelIdx = -1
            tuckIdx = mid2
            fanning = false
            heroPop = true
            if (notifyAudio) {
                val al = albums[target]
                val track = summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                    ?: summary.songs.firstOrNull()?.song
                if (track != null) onPreviewAlbumTrack(track, al.artworkUrl ?: track.thumbnailUrl)
            }
            delay(140L)

            // Beat 4: Spring settle cleanly into resting fanned cascade
            tuckIdx = -1
            heroPop = false
            fastMotion = false
        }
    }

    // Run full 4-beat riffle entry shuffle (highlighting random albums before landing on #1)
    LaunchedEffect(isCurrent, summary) {
        if (isCurrent && albums.size >= 2) {
            val target = 0
            val prev = albums.lastIndex
            activeIdx = prev
            focusIdx = prev
            triggerShuffle(target, dir = -1, notifyAudio = false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = Color(0xFF1C102D),
                midColor = Color(0xFF130B20),
                bottomColor = Color(0xFF0C0814),
                bloomA = Triple(Offset(0.80f, 0.14f), 0.72f, Color(0xFF7C3EB2).copy(alpha = 0.50f)),
                bloomB = Triple(Offset(0.16f, 0.78f), 0.68f, Color(0xFF9A3066).copy(alpha = 0.42f)),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(start = 24.dp, end = 24.dp, top = 60.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AppleSentence(mutedPrefix = "Front to back,\n", boldMain = "your top albums.")

            var dragAccum by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(206.dp)
                    .pointerInput(albums.size) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(dragAccum) > 48f && albums.size > 1) {
                                    val dir = if (dragAccum < 0f) -1 else 1
                                    val next = (activeIdx + if (dragAccum < 0f) 1 else -1 + albums.size) % albums.size
                                    triggerShuffle(next, dir)
                                }
                                dragAccum = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val n = albums.size
                val orderIndices = (0 until n).sortedBy { i ->
                    when {
                        i == tuckIdx -> 0
                        i == peelIdx -> 8
                        heroPop && i == focusIdx -> 9
                        else -> {
                            val rel = (i - focusIdx + n) % n
                            when (rel) {
                                0 -> 5
                                1 -> 4
                                2 -> 3
                                3 -> 2
                                else -> 1
                            }
                        }
                    }
                }
                orderIndices.forEach { i ->
                    val rel = (i - focusIdx + n) % n
                    val isPeel = i == peelIdx
                    val isTuck = i == tuckIdx
                    val isHero = heroPop && i == focusIdx
                    val fanBoost = if (fanning) 24f else 0f

                    val tx = when {
                        isPeel -> peelDir * 134f
                        isTuck -> 0f
                        isHero -> 0f
                        rel == 0 -> 0f
                        rel == 1 -> 70f + fanBoost
                        rel == 2 -> -(70f + fanBoost)
                        rel == 3 -> 122f + fanBoost
                        else -> -(122f + fanBoost)
                    }
                    val ty = when {
                        isPeel -> -18f
                        isTuck -> 22f
                        isHero -> -12f
                        rel == 0 -> 0f
                        rel == 1 || rel == 2 -> if (fanning) 4f else 8f
                        else -> if (fanning) 14f else 16f
                    }
                    val sc = when {
                        isPeel -> 1.04f
                        isTuck -> 0.74f
                        isHero -> 1.23f
                        rel == 0 -> 1.16f
                        rel == 1 || rel == 2 -> if (fanning) 0.94f else 0.92f
                        else -> if (fanning) 0.80f else 0.76f
                    }
                    val rot = when {
                        isPeel -> peelDir * 17f
                        isTuck -> 4f
                        isHero -> 1.4f
                        rel == 0 -> -1.5f
                        rel == 1 -> if (fanning) 9f else 5f
                        rel == 2 -> if (fanning) -9f else -5f
                        rel == 3 -> if (fanning) 14f else 10f
                        else -> if (fanning) -14f else -10f
                    }
                    val alphaTarget = when {
                        isPeel -> 0.96f
                        isTuck -> 0.36f
                        isHero -> 1f
                        rel == 0 -> 1f
                        rel == 1 || rel == 2 -> 0.88f
                        else -> 0.54f
                    }

                    val motionSpec = if (fastMotion) {
                        tween<Float>(190, easing = FastOutSlowInEasing)
                    } else {
                        spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f)
                    }

                    val ax by animateFloatAsState(tx, motionSpec, label = "cx$i")
                    val ay by animateFloatAsState(ty, motionSpec, label = "cy$i")
                    val asc by animateFloatAsState(sc, motionSpec, label = "csc$i")
                    val arot by animateFloatAsState(rot, motionSpec, label = "cr$i")
                    val aalpha by animateFloatAsState(alphaTarget, tween(if (fastMotion) 160 else 240), label = "ca$i")

                    val zOrder = when {
                        isHero -> 9f
                        isPeel -> 8f
                        isTuck -> 0f
                        else -> (6 - rel).toFloat()
                    }
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .zIndex(zOrder)
                            .offset(x = ax.dp, y = ay.dp)
                            .graphicsLayer {
                                scaleX = asc
                                scaleY = asc
                                rotationZ = arot
                                alpha = aalpha
                            }
                            .size(144.dp)
                            .shadow(if (isHero) 30.dp else 22.dp, shape, clip = false)
                            .clip(shape)
                            .border(1.dp, Color.White.copy(alpha = 0.20f), shape)
                            .clickable {
                                val clickRel = (i - activeIdx + n) % n
                                val dir = if (clickRel == 2 || clickRel == 4) 1 else -1
                                triggerShuffle(i, dir)
                            },
                    ) {
                        Cover(
                            url = albums[i].artworkUrl,
                            fallbackText = albums[i].title,
                            size = 144.dp,
                            shape = shape,
                            px = CARD_ART_PX,
                        )
                    }
                }
            }

            // Architectural hairline 5-album index list — highlights focusIdx live during the riffle shuffle!
            Column(Modifier.fillMaxWidth()) {
                albums.forEachIndexed { idx, al ->
                    if (idx > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                    val highlighted = idx == focusIdx
                    val shiftX by animateDpAsState(
                        targetValue = if (highlighted) 4.dp else 0.dp,
                        animationSpec = tween(160),
                        label = "alRowX$idx",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val dir = if (idx > activeIdx) -1 else 1
                                triggerShuffle(idx, dir)
                            }
                            .padding(vertical = 9.dp)
                            .offset(x = shiftX),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W700,
                                fontSize = 13.5.sp,
                                color = if (highlighted) Color(0xFFF8D48C) else Color.White.copy(alpha = 0.44f),
                                modifier = Modifier.width(14.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = al.title,
                                    fontFamily = SFProDisplay,
                                    fontWeight = if (highlighted) FontWeight.W800 else FontWeight.W600,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.3).sp,
                                    color = if (highlighted) Color.White else Color.White.copy(alpha = 0.66f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!al.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = al.subtitle,
                                        fontFamily = SFProDisplay,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.52f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = formatMinsOnly(al.ms),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 12.5.sp,
                            color = if (highlighted) Color.White else Color.White.copy(alpha = 0.50f),
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 7: TOP GENRES — EDITORIAL SOUNDSTAGE & 34-BAR STUDIO SPECTRUM (V23-V26)
// ═══════════════════════════════════════════════════════════════════════════

private data class GenreStyle(
    val accent: Color,
    val cardBg: Color,
    val topBg: Color,
    val midBg: Color,
    val botBg: Color,
    val bloomA: Color,
    val bloomB: Color,
    val eqSpeed: Float,
    val eqSpread: Float,
)

private val GENRE_STYLES = listOf(
    GenreStyle(Color(0xFF93C5FD), Color(0xFF121722), Color(0xFF0D1926), Color(0xFF0A101B), Color(0xFF070A12), Color(0xFF2C769C).copy(alpha = 0.44f), Color(0xFF2E448A).copy(alpha = 0.40f), 1.0f, 0.34f),
    GenreStyle(Color(0xFFF6C69C), Color(0xFF1A1414), Color(0xFF21120D), Color(0xFF130B10), Color(0xFF0B070A), Color(0xFFA8562C).copy(alpha = 0.46f), Color(0xFF5C2A4A).copy(alpha = 0.38f), 1.55f, 0.52f),
    GenreStyle(Color(0xFFF4A8B8), Color(0xFF1C1118), Color(0xFF230C16), Color(0xFF130916), Color(0xFF0B060E), Color(0xFF9A2244).copy(alpha = 0.48f), Color(0xFF4E2476).copy(alpha = 0.40f), 1.25f, 0.44f),
    GenreStyle(Color(0xFF99F6E4), Color(0xFF101A1C), Color(0xFF0C1F1F), Color(0xFF091318), Color(0xFF070B10), Color(0xFF1C7874).copy(alpha = 0.42f), Color(0xFF244A72).copy(alpha = 0.38f), 0.90f, 0.28f),
    GenreStyle(Color(0xFFC4B5FD), Color(0xFF151222), Color(0xFF171029), Color(0xFF0F0B1C), Color(0xFF080712), Color(0xFF663AB2).copy(alpha = 0.46f), Color(0xFF384898).copy(alpha = 0.38f), 1.70f, 0.58f),
)

@Composable
internal fun TopGenresSoundstageSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeGenreIndex: Int,
    muted: Boolean,
    isCurrent: Boolean,
    onSelectGenre: (Int) -> Unit,
    forShare: Boolean = false,
) {
    val genres = remember(summary) {
        val g = resolvedGenresFor(summary)
        if (g.isNotEmpty()) g else listOf(
            ReplayRow("alt", 1, "Alternative", null, null, summary.totalMs, summary.totalPlays),
        )
    }
    val safeIdx = activeGenreIndex.coerceIn(0, genres.lastIndex)
    val activeGenre = genres[safeIdx]
    val totalGenreMs = genres.sumOf { it.ms }.coerceAtLeast(1L)
    val maxGenreMs = genres.first().ms.coerceAtLeast(1L)
    val activePct = ((activeGenre.ms * 100.0) / totalGenreMs).roundToInt().coerceIn(1, 100)

    val genreDetails = remember(summary, activeGenre.title, safeIdx) {
        val matchingArtists = summary.artists.filter { a ->
            ArtistFacts.genresFor(a.title).any { it.equals(activeGenre.title, ignoreCase = true) }
        }
        val artistNames = matchingArtists.take(2).map { it.title }
            .ifEmpty { summary.artists.drop(safeIdx % summary.artists.size.coerceAtLeast(1)).take(2).map { it.title } }
        val sigSong = matchingArtists.firstOrNull()?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) }
            ?: summary.songs.getOrNull(safeIdx)?.song
            ?: summary.songs.firstOrNull()?.song

        // Strictly collect AT MOST ONE album/artwork per distinct artist in this genre!
        val perArtistCovers = buildList<Pair<String, String>> {
            val seenArtistKeys = HashSet<String>()
            val seenUrls = HashSet<String>()
            for (artist in matchingArtists) {
                if (size >= 2) break
                val key = (ListeningStats.primaryArtist(artist.title) ?: artist.title)
                    .trim().lowercase(Locale.ROOT)
                if (key.isEmpty() || !seenArtistKeys.add(key)) continue
                val topTrack = artist.browseId?.let { bid ->
                    summary.songs.firstOrNull { it.song.artistId == bid }?.song
                } ?: ReplayYear.topSongBy(summary.songs, artist.title, emptySet())
                val artUrl = topTrack?.thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }
                    ?: artist.artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
                if (artUrl != null && seenUrls.add(artUrl)) {
                    add(artUrl to (topTrack?.title ?: artist.title))
                }
            }
        }

        val frontPair = perArtistCovers.getOrNull(0)
            ?: (activeGenre.artworkUrl?.takeIf { it.isNotBlank() } ?: sigSong?.thumbnailUrl)
                ?.let { it to (sigSong?.title ?: activeGenre.title) }
        val backPair = perArtistCovers.getOrNull(1)?.takeIf { it.first != frontPair?.first }
        val countLabel = when (matchingArtists.size) {
            0 -> "Top rotation"
            1 -> "1 artist"
            else -> "${matchingArtists.size} artists"
        }
        Triple(artistNames.joinToString(", "), frontPair to backPair, (sigSong?.title ?: activeGenre.title) to countLabel)
    }

    val style = GENRE_STYLES[safeIdx % GENRE_STYLES.size]
    val animTop by animateColorAsState(style.topBg, tween(420), label = "gTop")
    val animMid by animateColorAsState(style.midBg, tween(420), label = "gMid")
    val animBot by animateColorAsState(style.botBg, tween(420), label = "gBot")
    val animBA by animateColorAsState(style.bloomA, tween(420), label = "gBA")
    val animBB by animateColorAsState(style.bloomB, tween(420), label = "gBB")
    val animCardBg by animateColorAsState(style.cardBg, tween(340), label = "gCard")

    val barProgress = remember(summary) { Animatable(if (forShare) 1f else 0f) }
    LaunchedEffect(isCurrent, summary, forShare) {
        if (forShare) barProgress.snapTo(1f)
        else if (isCurrent) {
            barProgress.snapTo(0f)
            barProgress.animateTo(1f, tween(740, easing = FastOutSlowInEasing))
        }
    }

    val inf = rememberInfiniteTransition(label = "genreEq")
    val eqPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2_800, easing = LinearEasing)),
        label = "eqPhase",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = animTop,
                midColor = animMid,
                bottomColor = animBot,
                bloomA = Triple(Offset(0.18f, 0.16f), 0.72f, animBA),
                bloomB = Triple(Offset(0.86f, 0.80f), 0.68f, animBB),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (forShare) 74.dp else 86.dp,
                    bottom = if (forShare) 36.dp else 82.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AppleSentence(mutedPrefix = "Your signature sound,\n", boldMain = "your top genres.")

            var gsDrag by remember { mutableFloatStateOf(0f) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(22.dp, RoundedCornerShape(22.dp), clip = false)
                    .clip(RoundedCornerShape(22.dp))
                    .background(animCardBg)
                    .pointerInput(genres.size, safeIdx) {
                        if (forShare || genres.size <= 1) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(gsDrag) > 48f) {
                                    val next = (safeIdx + if (gsDrag < 0f) 1 else -1 + genres.size) % genres.size
                                    onSelectGenre(next)
                                }
                                gsDrag = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> gsDrag += dragAmount },
                        )
                    }
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(style.accent))
                            Text(
                                text = "#${safeIdx + 1} TOP GENRE · $activePct%",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 10.5.sp,
                                letterSpacing = 1.3.sp,
                                color = Color.White.copy(alpha = 0.62f),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = activeGenre.title,
                            fontFamily = ReplayHeavyFont,
                            fontWeight = FontWeight.W900,
                            fontSize = 32.sp,
                            lineHeight = 32.sp,
                            letterSpacing = (-1.3).sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = formatMinsOnly(activeGenre.ms),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 13.sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                        if (genreDetails.first.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = genreDetails.first,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W500,
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                                color = Color.White.copy(alpha = 0.64f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    val backPair = genreDetails.second.second
                    val frontPair = genreDetails.second.first
                    val backArt = backPair?.first
                    val frontArt = frontPair?.first
                    val hasDuo = backArt != null
                    Box(modifier = Modifier.size(width = if (hasDuo) 94.dp else 76.dp, height = 80.dp)) {
                        if (hasDuo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .offset(x = 2.dp, y = (-6).dp)
                                    .graphicsLayer { rotationZ = -10f; alpha = 0.86f }
                                    .size(58.dp)
                                    .shadow(12.dp, RoundedCornerShape(12.dp), clip = false)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(12.dp)),
                            ) {
                                Cover(
                                    url = backArt,
                                    fallbackText = backPair?.second ?: activeGenre.title,
                                    size = 58.dp,
                                    shape = RoundedCornerShape(12.dp),
                                    px = ROW_ART_PX,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(if (hasDuo) Alignment.TopEnd else Alignment.CenterEnd)
                                .offset(y = if (hasDuo) 4.dp else 0.dp)
                                .graphicsLayer { rotationZ = if (hasDuo) 3f else 0f }
                                .size(if (hasDuo) 70.dp else 74.dp)
                                .shadow(14.dp, RoundedCornerShape(13.dp), clip = false)
                                .clip(RoundedCornerShape(13.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(13.dp)),
                        ) {
                            Cover(
                                url = frontArt,
                                fallbackText = frontPair?.second ?: activeGenre.title,
                                size = if (hasDuo) 70.dp else 74.dp,
                                shape = RoundedCornerShape(13.dp),
                                px = CARD_ART_PX,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(Modifier.height(10.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                ) {
                    val bars = 34
                    val gap = size.width / bars
                    val bw = maxOf(2.6.dp.toPx(), gap * 0.44f)
                    val baseY = size.height * 0.72f
                    val maxUp = size.height * 0.64f
                    val ampScale = if (muted && !forShare) 0.24f else 1.0f
                    val t = if (forShare) 1.4f else eqPhase * style.eqSpeed

                    for (i in 0 until bars) {
                        val u = i.toFloat() / (bars - 1)
                        val env = sin(u * PI).toFloat().coerceAtLeast(0f).pow(0.72f)
                        val w1 = sin(i * style.eqSpread + t)
                        val w2 = cos(i * (style.eqSpread * 1.7f) - t * 1.35f)
                        val w3 = sin(i * 0.9f + t * 0.65f + safeIdx * 1.4f)
                        val norm = 0.24f + 0.76f * (0.5f + 0.28f * w1 + 0.14f * w2 + 0.08f * w3)
                        val barH = maxOf(4.dp.toPx(), maxUp * env * norm * ampScale)
                        val x = i * gap + (gap - bw) * 0.5f
                        val r = CornerRadius(bw * 0.5f, bw * 0.5f)

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White,
                                0.55f to style.accent,
                                1.0f to style.accent.copy(alpha = 0.28f),
                                startY = baseY - barH,
                                endY = baseY,
                            ),
                            topLeft = Offset(x, baseY - barH),
                            size = Size(bw, barH),
                            cornerRadius = r,
                        )

                        val refH = maxOf(2.dp.toPx(), barH * 0.28f)
                        drawRoundRect(
                            color = style.accent.copy(alpha = 0.18f),
                            topLeft = Offset(x, baseY + 3.dp.toPx()),
                            size = Size(bw, refH),
                            cornerRadius = r,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append("Signature · ")
                            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.86f), fontWeight = FontWeight.W700)) {
                                append(genreDetails.third.first)
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W600,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.48f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = genreDetails.third.second,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W600,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.48f),
                    )
                }
            }

            Column(Modifier.fillMaxWidth()) {
                genres.forEachIndexed { idx, g ->
                    if (idx > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                    val active = idx == safeIdx
                    val pct = ((g.ms * 100.0) / totalGenreMs).roundToInt().coerceIn(1, 100)
                    val barFrac = ((g.ms.toFloat() / maxGenreMs.toFloat()).coerceIn(0.08f, 1f)) * barProgress.value
                    val rowAccent = GENRE_STYLES[idx % GENRE_STYLES.size].accent

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !forShare) { onSelectGenre(idx) }
                            .padding(vertical = 10.dp)
                            .offset(x = if (active) 4.dp else 0.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "0${idx + 1}",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W700,
                                    fontSize = 12.sp,
                                    color = if (active) rowAccent else Color.White.copy(alpha = 0.36f),
                                    modifier = Modifier.width(18.dp),
                                )
                                Text(
                                    text = g.title,
                                    fontFamily = SFProDisplay,
                                    fontWeight = if (active) FontWeight.W800 else FontWeight.W600,
                                    fontSize = 16.5.sp,
                                    letterSpacing = (-0.3).sp,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.56f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (active && !forShare) EqualizerBars(playing = !muted)
                                Text(
                                    text = formatMinsOnly(g.ms),
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W500,
                                    fontSize = 12.sp,
                                    color = if (active) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.40f),
                                )
                                Text(
                                    text = "$pct%",
                                    fontFamily = SFProDisplay,
                                    fontWeight = if (active) FontWeight.W800 else FontWeight.W700,
                                    fontSize = 14.sp,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.46f),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(34.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 30.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(barFrac)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        if (active) Brush.horizontalGradient(listOf(rowAccent, Color.White))
                                        else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.22f))),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 8: LISTENING RHYTHM — 24-HOUR SOUND HORIZON + FULL "mins" LABELS
// ═══════════════════════════════════════════════════════════════════════════

private data class RhythmPhase(
    val name: String,
    val peakHour: Int,
    val color: Color,
    val topBg: Color,
    val midBg: Color,
    val botBg: Color,
    val bloomA: Color,
    val bloomB: Color,
    val descSuffix: String,
)

private val RHYTHM_PHASES = listOf(
    RhythmPhase("Late Night", 22, Color(0xFFA78BFA), Color(0xFF141334), Color(0xFF191029), Color(0xFF0D0817), Color(0xFF5648BA).copy(alpha = 0.58f), Color(0xFFA43A6C).copy(alpha = 0.44f), "happens after dark."),
    RhythmPhase("Evening", 19, Color(0xFFF472B6), Color(0xFF281226), Color(0xFF1A0D22), Color(0xFF0E0814), Color(0xFFD44A72).copy(alpha = 0.52f), Color(0xFF7C3AA8).copy(alpha = 0.46f), "unwinds through golden hour."),
    RhythmPhase("Afternoon", 14, Color(0xFF38BDF8), Color(0xFF10243D), Color(0xFF0F172C), Color(0xFF090D1A), Color(0xFF2C7ECC).copy(alpha = 0.52f), Color(0xFF4456B2).copy(alpha = 0.44f), "carries your midday flow."),
    RhythmPhase("Morning", 9, Color(0xFFFBBF24), Color(0xFF241918), Color(0xFF131624), Color(0xFF0B0D17), Color(0xFFCC7C3E).copy(alpha = 0.48f), Color(0xFF386698).copy(alpha = 0.44f), "eases into the morning."),
)

private fun phaseIndexForHour(hr: Int): Int = when {
    hr >= 21 || hr <= 3 -> 0
    hr >= 17 -> 1
    hr >= 12 -> 2
    else -> 3
}

@Composable
internal fun ListeningRhythmSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    isCurrent: Boolean,
    isOffscreen: Boolean = false,
    forShare: Boolean = false,
) {
    val context = LocalContext.current
    val hours = remember(summary) {
        List(24) { idx -> summary.hourOfDay.getOrElse(idx) { 0L } }
    }
    val maxHourMs = hours.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val totalHourMs = hours.sum().coerceAtLeast(1L)
    val peakHour = summary.peakHour ?: 22
    var focusHour by remember(summary) { mutableIntStateOf(peakHour) }
    LaunchedEffect(isOffscreen, peakHour) {
        if (isOffscreen && !forShare) focusHour = peakHour
    }

    val phaseShares = remember(hours) {
        val night = (listOf(21, 22, 23, 0, 1, 2, 3).sumOf { hours[it] } * 100.0 / totalHourMs).roundToInt()
        val eve = ((17..20).sumOf { hours[it] } * 100.0 / totalHourMs).roundToInt()
        val aft = ((12..16).sumOf { hours[it] } * 100.0 / totalHourMs).roundToInt()
        val morn = (100 - night - eve - aft).coerceAtLeast(0)
        listOf(night.coerceAtLeast(1), eve.coerceAtLeast(1), aft.coerceAtLeast(1), morn.coerceAtLeast(1))
    }

    val dominantPhaseIdx = remember(phaseShares) {
        phaseShares.indices.maxByOrNull { phaseShares[it] } ?: 0
    }
    val personaTitle = when (dominantPhaseIdx) {
        0 -> "Late-Night Listener."
        1 -> "Golden-Hour Listener."
        2 -> "Midday Listener."
        else -> "Morning Listener."
    }

    val entryAnim = remember(summary) { Animatable(if (forShare) 1f else 0f) }
    LaunchedEffect(isCurrent, summary, forShare) {
        if (forShare) entryAnim.snapTo(1f)
        else if (isCurrent) {
            entryAnim.snapTo(0f)
            entryAnim.animateTo(1f, tween(840, easing = FastOutSlowInEasing))
        }
    }

    val activePhaseIdx = phaseIndexForHour(focusHour)
    val ph = RHYTHM_PHASES[activePhaseIdx]
    val animTop by animateColorAsState(ph.topBg, tween(420), label = "rTop")
    val animMid by animateColorAsState(ph.midBg, tween(420), label = "rMid")
    val animBot by animateColorAsState(ph.botBg, tween(420), label = "rBot")
    val animBA by animateColorAsState(ph.bloomA, tween(420), label = "rBA")
    val animBB by animateColorAsState(ph.bloomB, tween(420), label = "rBB")

    val focusMins = (hours[focusHour] / 60_000L).coerceAtLeast(0L)
    val dailyAvgMins = ((summary.totalMs / 60_000L) / labels.daysInPeriod.coerceAtLeast(1)).coerceAtLeast(1L)
    val peakDayLabel = summary.busiestDay?.let { formatShortDay(context, it) } ?: labels.badgeLabel
    val peakDayMins = (summary.busiestDayMs / 60_000L).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = animTop,
                midColor = animMid,
                bottomColor = animBot,
                bloomA = Triple(Offset(0.22f, 0.20f), 0.72f, animBA),
                bloomB = Triple(Offset(0.86f, 0.64f), 0.68f, animBB),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (forShare) 74.dp else 60.dp,
                    bottom = if (forShare) 36.dp else 82.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    AppleSentence(
                        mutedPrefix = "You’re a\n",
                        boldMain = personaTitle,
                        modifier = Modifier.weight(1f),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatShortHour(focusHour),
                            fontFamily = ReplayHeavyFont,
                            fontWeight = FontWeight.W900,
                            fontSize = 31.sp,
                            lineHeight = 30.sp,
                            letterSpacing = (-1.4).sp,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (focusHour == peakHour) "PEAK HOUR" else ph.name.uppercase(Locale.ROOT),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFFECE0FF).copy(alpha = 0.74f),
                        )
                    }
                }
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W700)) {
                            append("${grouped(focusMins)} mins")
                        }
                        append(" at ${formatShortHour(focusHour)} · ${phaseShares[activePhaseIdx]}% of your listening ${ph.descSuffix}")
                    },
                    fontFamily = SFProDisplay,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = Color.White.copy(alpha = 0.64f),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(238.dp)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .pointerInput(forShare) {
                                if (forShare) return@pointerInput
                                detectTapGestures { pos ->
                                    val frac = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    focusHour = (frac * 23f).roundToInt().coerceIn(0, 23)
                                }
                            }
                            .pointerInput(forShare) {
                                if (forShare) return@pointerInput
                                detectHorizontalDragGestures { change, _ ->
                                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    focusHour = (frac * 23f).roundToInt().coerceIn(0, 23)
                                }
                            },
                    ) {
                        val padX = 8.dp.toPx()
                        val usableW = size.width - padX * 2
                        val topPad = 62.dp.toPx()
                        val botPad = 14.dp.toPx()
                        val plotH = size.height - topPad - botPad
                        val baselineY = size.height - botPad
                        val prog = entryAnim.value

                        val isNight = focusHour >= 20 || focusHour <= 5
                        val stars = listOf(
                            Triple(0.08f, 0.14f, 1.3f), Triple(0.18f, 0.24f, 1.0f), Triple(0.28f, 0.10f, 1.2f),
                            Triple(0.74f, 0.12f, 1.4f), Triple(0.84f, 0.22f, 1.1f), Triple(0.92f, 0.14f, 1.5f),
                        )
                        stars.forEach { (sx, sy, sr) ->
                            drawCircle(
                                color = Color.White.copy(alpha = if (isNight) 0.34f else 0.12f),
                                radius = sr.dp.toPx(),
                                center = Offset(sx * size.width, sy * size.height),
                            )
                        }

                        listOf(topPad + plotH * 0.5f, baselineY).forEach { gy ->
                            drawLine(
                                color = Color.White.copy(alpha = 0.06f),
                                start = Offset(padX, gy),
                                end = Offset(size.width - padX, gy),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        val pts = List(24) { i ->
                            val localP = ((prog * 1.35f) - (i / 23f) * 0.35f).coerceIn(0f, 1f)
                            val eased = easeOutCubicLocal(localP)
                            val norm = (hours[i].toFloat() / maxHourMs.toFloat()).coerceIn(0.06f, 1f)
                            val x = padX + (i / 23f) * usableW
                            val barH = norm * plotH * eased
                            Triple(x, baselineY - barH, barH)
                        }

                        val veilPath = Path().apply {
                            moveTo(pts.first().first, baselineY)
                            lineTo(pts.first().first, pts.first().second)
                            for (i in 0 until pts.lastIndex) {
                                val cx = (pts[i].first + pts[i + 1].first) * 0.5f
                                cubicTo(cx, pts[i].second, cx, pts[i + 1].second, pts[i + 1].first, pts[i + 1].second)
                            }
                            lineTo(pts.last().first, baselineY)
                            close()
                        }
                        drawPath(
                            path = veilPath,
                            brush = Brush.verticalGradient(
                                0.0f to ph.color.copy(alpha = 0.28f),
                                0.72f to ph.color.copy(alpha = 0.08f),
                                1.0f to Color.Transparent,
                                startY = topPad,
                                endY = baselineY,
                            ),
                        )

                        val barW = maxOf(5.dp.toPx(), (usableW / 24f) * 0.50f)
                        for (i in 0 until 24) {
                            val (x, y, barH) = pts[i]
                            val dist = abs(i - focusHour)
                            val r = CornerRadius(barW * 0.5f, barW * 0.5f)
                            if (dist == 0) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.White,
                                        0.45f to ph.color,
                                        1.0f to ph.color.copy(alpha = 0.22f),
                                        startY = y,
                                        endY = baselineY,
                                    ),
                                    topLeft = Offset(x - barW * 0.5f, y),
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                            } else {
                                val col = when {
                                    dist <= 2 -> ph.color.copy(alpha = 0.52f)
                                    i == peakHour -> Color.White.copy(alpha = 0.34f)
                                    else -> Color.White.copy(alpha = 0.16f)
                                }
                                drawRoundRect(
                                    color = col,
                                    topLeft = Offset(x - barW * 0.5f, y),
                                    size = Size(barW, barH),
                                    cornerRadius = r,
                                )
                            }
                        }

                        val crestPath = Path().apply {
                            moveTo(pts.first().first, pts.first().second)
                            for (i in 0 until pts.lastIndex) {
                                val cx = (pts[i].first + pts[i + 1].first) * 0.5f
                                cubicTo(cx, pts[i].second, cx, pts[i + 1].second, pts[i + 1].first, pts[i + 1].second)
                            }
                        }
                        drawPath(
                            path = crestPath,
                            brush = Brush.horizontalGradient(
                                0.0f to Color.White.copy(alpha = 0.36f),
                                0.55f to ph.color,
                                1.0f to Color.White,
                                startX = padX,
                                endX = size.width - padX,
                            ),
                            style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round),
                        )

                        if (prog > 0.72f) {
                            val tx = pts[focusHour].first
                            val ty = pts[focusHour].second
                            val orbY = maxOf(22.dp.toPx(), ty - 30.dp.toPx())
                            drawLine(
                                color = Color.White.copy(alpha = 0.32f),
                                start = Offset(tx, orbY + 11.dp.toPx()),
                                end = Offset(tx, ty - 5.dp.toPx()),
                                strokeWidth = 1.1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f)),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to ph.color.copy(alpha = 0.48f),
                                    1.0f to Color.Transparent,
                                    center = Offset(tx, orbY),
                                    radius = 24.dp.toPx(),
                                ),
                                radius = 24.dp.toPx(),
                                center = Offset(tx, orbY),
                            )
                            val isDay = focusHour in 6..17
                            if (isDay) {
                                drawCircle(Color.White, 7.dp.toPx(), Offset(tx, orbY))
                            } else {
                                drawCircle(Color.White, 8.dp.toPx(), Offset(tx, orbY))
                                drawCircle(
                                    color = Color.Transparent,
                                    radius = 6.6.dp.toPx(),
                                    center = Offset(tx + 3.8.dp.toPx(), orbY - 2.6.dp.toPx()),
                                    blendMode = BlendMode.Clear,
                                )
                            }
                            drawCircle(Color.White, 4.dp.toPx(), Offset(tx, ty))
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach { tick ->
                            Text(
                                text = tick,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W600,
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.54f),
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    RHYTHM_PHASES.forEachIndexed { idx, pSpec ->
                        Box(
                            modifier = Modifier
                                .weight(phaseShares[idx].toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(pSpec.color.copy(alpha = if (idx == activePhaseIdx) 1f else 0.36f))
                                .clickable(enabled = !forShare) { focusHour = pSpec.peakHour },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RHYTHM_PHASES.forEachIndexed { idx, pSpec ->
                        val active = idx == activePhaseIdx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer { alpha = if (active) 1f else 0.50f }
                                .clickable(enabled = !forShare) { focusHour = pSpec.peakHour }
                                .padding(vertical = 2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(pSpec.color))
                                Text(
                                    text = "${phaseShares[idx]}%",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 15.sp,
                                    letterSpacing = (-0.4).sp,
                                    color = Color.White,
                                )
                            }
                            Text(
                                text = pSpec.name,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W600,
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append("Peak Day · ")
                            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W700)) {
                                append(peakDayLabel)
                                if (peakDayMins > 0L) append(" (${grouped(peakDayMins)} mins)")
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = buildAnnotatedString {
                            append("Daily Avg · ")
                            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W700)) {
                                append("${grouped(dailyAvgMins)} mins")
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 9: LISTENING AGE — WARM TERRACOTTA-BRONZE ERA PORTRAIT
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun ListeningAgeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    ageProfile: ListeningAgeProfile?,
    isCurrent: Boolean,
    onTapEraSong: (Song) -> Unit,
    isOffscreen: Boolean = false,
    forShare: Boolean = false,
) {
    val ageTarget = ageProfile?.age ?: 24
    val avgYear = ageProfile?.averageYear ?: LocalDate.now().year
    val eraTitle = ageProfile?.eraTitle ?: "Modern Rotation"
    val eraDesc = ageProfile?.eraDescription ?: "Fresh releases and timeless favorites shape your personal era."
    val decades = ageProfile?.decades.orEmpty()
    val defaultDecadeIdx = remember(ageProfile) {
        decades.indexOfFirst { it.decade == ageProfile?.peakDecade }.takeIf { it >= 0 } ?: 0
    }
    var selectedDecadeIdx by remember(ageProfile) {
        mutableIntStateOf(defaultDecadeIdx)
    }
    LaunchedEffect(isOffscreen, defaultDecadeIdx) {
        if (isOffscreen && !forShare) selectedDecadeIdx = defaultDecadeIdx
    }

    val ageAnim = remember(ageTarget) { Animatable(if (forShare) 1f else 0f) }
    LaunchedEffect(isCurrent, ageTarget, forShare) {
        if (forShare) ageAnim.snapTo(1f)
        else if (isCurrent) {
            ageAnim.snapTo(0f)
            ageAnim.animateTo(1f, tween(740, easing = FastOutSlowInEasing))
        }
    }

    val shownAge = (10 + (ageTarget - 10) * ageAnim.value).roundToInt().coerceIn(10, 99)
    val capsuleSong = ageProfile?.peakEraSong ?: summary.songs.firstOrNull()?.song
    val activeDecade = decades.getOrNull(selectedDecadeIdx)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = Color(0xFF261109),
                midColor = Color(0xFF160A0A),
                bottomColor = Color(0xFF0A0506),
                bloomA = Triple(Offset(0.18f, 0.14f), 0.68f, Color(0xFFC46A2A).copy(alpha = 0.50f)),
                bloomB = Triple(Offset(0.86f, 0.68f), 0.58f, Color(0xFF9A2A34).copy(alpha = 0.36f)),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (forShare) 74.dp else 86.dp,
                    bottom = if (forShare) 36.dp else 82.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                AppleSentence(mutedPrefix = "Your listening age is", boldMain = "")
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = shownAge.toString(),
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 96.sp,
                        lineHeight = 84.sp,
                        letterSpacing = (-4.5).sp,
                        color = Color.White,
                    )
                    Text(
                        text = "years old.",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 24.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W700)) {
                            append(eraTitle)
                        }
                        withStyle(SpanStyle(color = Color(0xFFFFE0B8).copy(alpha = 0.82f), fontWeight = FontWeight.W600)) {
                            append(" · Avg $avgYear")
                        }
                    },
                    fontFamily = SFProDisplay,
                    fontSize = 16.5.sp,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = eraDesc,
                    fontFamily = SFProDisplay,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Color.White.copy(alpha = 0.66f),
                )
            }

            Column {
                if (decades.isNotEmpty()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
                    Column(
                        modifier = Modifier.padding(vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        val maxFrac = decades.maxOfOrNull { it.fraction }?.coerceAtLeast(0.05f) ?: 1f
                        decades.forEachIndexed { idx, d ->
                            val selected = idx == selectedDecadeIdx
                            val fill = ((d.fraction / maxFrac).coerceIn(0.06f, 1f)) * ageAnim.value
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !forShare) { selectedDecadeIdx = idx }
                                    .padding(vertical = 2.dp)
                                    .offset(x = if (selected) 4.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = "${d.decade}s",
                                    fontFamily = SFProDisplay,
                                    fontWeight = if (selected) FontWeight.W800 else FontWeight.W700,
                                    fontSize = 13.5.sp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.54f),
                                    modifier = Modifier.width(46.dp),
                                )
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(4.5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(fill)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) Brush.horizontalGradient(listOf(Color(0xFFF5B461), Color.White))
                                                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.40f))),
                                            ),
                                    )
                                }
                                Text(
                                    text = "${d.percent}%",
                                    fontFamily = SFProDisplay,
                                    fontWeight = if (selected) FontWeight.W800 else FontWeight.W700,
                                    fontSize = 13.sp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.52f),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(34.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
                }

                if (capsuleSong != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !forShare) { onTapEraSong(capsuleSong) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Cover(
                            url = capsuleSong.thumbnailUrl,
                            fallbackText = capsuleSong.title,
                            size = 48.dp,
                            shape = RoundedCornerShape(10.dp),
                            px = ROW_ART_PX,
                            elevated = true,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${capsuleSong.title} · ${capsuleSong.artist}",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W700,
                                fontSize = 15.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (activeDecade != null) {
                                    "${activeDecade.decade}s Era · ${activeDecade.percent}% of listening"
                                } else {
                                    "Signature Era · ${labels.badgeLabel}"
                                },
                                fontFamily = SFProDisplay,
                                fontSize = 12.sp,
                                color = Color(0xFFFFE6C4).copy(alpha = 0.90f),
                            )
                        }
                        Text(
                            text = (activeDecade?.decade ?: avgYear).toString(),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 23.sp,
                            letterSpacing = (-0.8).sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// SLIDE 10: SUMMARY POSTER — APPLE MUSIC OLED BLACK + VIBRANT EDGE AURORA
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun SummaryPosterSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    forShare: Boolean = false,
    onPreviewSong: (Song) -> Unit = {},
) {
    val topArtists = remember(summary) { summary.artistRows(3) }
    val topSongs = remember(summary) { summary.songRows(3) }
    val topAlbums = remember(summary) { summary.albumRows(3) }

    val leadArtist = topArtists.firstOrNull()
    val leadSong = topSongs.firstOrNull()
    // Avoid stacking two identical squares when #1 Song and #1 Album share the exact same cover
    val displayAlbum = remember(topAlbums, leadSong) {
        val songArt = leadSong?.artworkUrl?.trim().orEmpty()
        topAlbums.firstOrNull { !it.artworkUrl.isNullOrBlank() && it.artworkUrl.trim() != songArt }
            ?: topAlbums.firstOrNull()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .drawBehind {
                // Pitch-black OLED canvas with Apple Music luminous golden-crimson edge aurora
                drawRect(Color.Black)

                fun glow(cx: Float, cy: Float, rFrac: Float, vararg stops: Pair<Float, Color>) {
                    val center = Offset(size.width * cx, size.height * cy)
                    val radius = maxOf(size.width, size.height) * rFrac
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = stops,
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }

                // Bright golden-amber crest across the top edge
                glow(
                    0.36f, -0.04f, 0.56f,
                    0.00f to Color(0xFFF6B800).copy(alpha = 0.88f),
                    0.34f to Color(0xFFE07D00).copy(alpha = 0.44f),
                    0.66f to Color(0xFF7A1C14).copy(alpha = 0.14f),
                    1.00f to Color.Transparent,
                )
                // Vivid crimson-rose sweep hugging the upper-left edge
                glow(
                    -0.10f, 0.20f, 0.46f,
                    0.00f to Color(0xFFE02B38).copy(alpha = 0.78f),
                    0.42f to Color(0xFF9C192C).copy(alpha = 0.30f),
                    0.78f to Color(0xFF3E0914).copy(alpha = 0.08f),
                    1.00f to Color.Transparent,
                )
                // Warm amber rim peeking behind the right edge of the artist circle
                glow(
                    1.08f, 0.28f, 0.36f,
                    0.00f to Color(0xFFE87A1E).copy(alpha = 0.62f),
                    0.46f to Color(0xFF9C3812).copy(alpha = 0.20f),
                    1.00f to Color.Transparent,
                )
                // Luminous golden glow tucked at the bottom-right corner
                glow(
                    0.96f, 1.02f, 0.34f,
                    0.00f to Color(0xFFF5A600).copy(alpha = 0.72f),
                    0.45f to Color(0xFFB8520E).copy(alpha = 0.24f),
                    1.00f to Color.Transparent,
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    top = if (forShare) 32.dp else 62.dp,
                    bottom = if (forShare) 16.dp else 84.dp,
                ),
        ) {
            // Top Apple Music-style Replay | zen header + centered hero year/period + minutes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Replay",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 22.sp,
                        letterSpacing = (-0.5).sp,
                        color = Color.White,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(width = 22.dp, height = 15.dp),
                        )
                        Text(
                            text = "zen",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 21.sp,
                            letterSpacing = (-0.5).sp,
                            color = Color.White,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = labels.posterHeading,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 36.sp,
                    letterSpacing = (-0.9).sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${formatMinutes(summary.totalMs)} minutes",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 15.sp,
                    letterSpacing = (-0.2).sp,
                    color = Color(0xFF9C9CA6),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(10.dp))

            // Main split stage: crisp editorial Top 3 lists on left, oversized edge-bleed covers on right
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.56f)
                        .fillMaxHeight()
                        .padding(start = 24.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (topArtists.isNotEmpty()) {
                        PosterListBlock(title = "Top Artists", rows = topArtists, showSubtitle = false)
                    }
                    if (topSongs.isNotEmpty()) {
                        PosterListBlock(title = "Top Songs", rows = topSongs, showSubtitle = true)
                    }
                    if (topAlbums.isNotEmpty()) {
                        PosterListBlock(title = "Top Albums", rows = topAlbums, showSubtitle = true)
                    }
                }

                // Oversized Apple Music-style right artwork stack bleeding cleanly off the right edge
                val circleSize = if (forShare) 168.dp else 174.dp
                val squareSize = if (forShare) 174.dp else 178.dp
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 18.dp, y = if (forShare) 8.dp else 0.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (leadArtist != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(3f)
                                .offset(x = 2.dp, y = 24.dp)
                                .size(circleSize)
                                .shadow(28.dp, CircleShape, clip = false)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .clickable(enabled = !forShare) {
                                    ReplayYear.topSongBy(summary.songs, leadArtist.title, emptySet())?.let(onPreviewSong)
                                },
                        ) {
                            Cover(leadArtist.artworkUrl, leadArtist.title, circleSize, CircleShape, HEADER_ART_PX)
                        }
                    }
                    if (leadSong != null) {
                        val songShape = RoundedCornerShape(14.dp)
                        Box(
                            modifier = Modifier
                                .zIndex(2f)
                                .size(squareSize)
                                .shadow(28.dp, songShape, clip = false)
                                .clip(songShape)
                                .border(0.8.dp, Color.White.copy(alpha = 0.10f), songShape)
                                .clickable(enabled = !forShare) {
                                    summary.songs.firstOrNull()?.song?.let(onPreviewSong)
                                },
                        ) {
                            Cover(leadSong.artworkUrl, leadSong.title, squareSize, songShape, HEADER_ART_PX)
                        }
                    }
                    if (displayAlbum != null) {
                        val albumShape = RoundedCornerShape(14.dp)
                        Box(
                            modifier = Modifier
                                .zIndex(1f)
                                .offset(y = (-6).dp)
                                .size(squareSize)
                                .shadow(24.dp, albumShape, clip = false)
                                .clip(albumShape)
                                .border(0.8.dp, Color.White.copy(alpha = 0.10f), albumShape),
                        ) {
                            Cover(displayAlbum.artworkUrl, displayAlbum.title, squareSize, albumShape, HEADER_ART_PX)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterListBlock(title: String, rows: List<ReplayRow>, showSubtitle: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 19.sp,
            letterSpacing = (-0.45).sp,
            color = Color.White,
        )
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${row.rank}",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 13.5.sp,
                    color = Color(0xFF7D7D87),
                    modifier = Modifier.width(14.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 14.sp,
                        lineHeight = 16.5.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showSubtitle && !row.subtitle.isNullOrBlank()) {
                        Text(
                            text = row.subtitle,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W500,
                            fontSize = 12.5.sp,
                            lineHeight = 15.5.sp,
                            color = Color(0xFF8E8E98),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// 9:16 SHAREABLE STORY RENDERER (V26 EXACT EXPORTS — ZERO LIQUID GLASS)
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun ReplayDeckShareCard(
    summary: ReplaySummary,
    slide: DeckSlide,
    artistIndex: Int,
    songIndex: Int = 0,
    albumIndex: Int = 0,
    genreIndex: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val localizedLabel = remember(summary) { summary.localizedLabel(context) }
    val labels = remember(summary, localizedLabel) { periodLabelsFor(summary, localizedLabel) }
    val effectiveSlide = if (slide is DeckSlide.Welcome) DeckSlide.SummaryPoster else slide

    Box(modifier = modifier.background(Color(0xFF0E0D14))) {
        when (effectiveSlide) {
            DeckSlide.TopArtistsCards -> {
                val artists = remember(summary) { summary.artistRows(5) }
                val safeIdx = artistIndex.coerceIn(0, (artists.size - 1).coerceAtLeast(0))
                val artist = artists.getOrNull(safeIdx)
                if (artist != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .twilightBackdrop(
                                topColor = Color(0xFF0E0D14),
                                midColor = Color(0xFF0E0D14),
                                bottomColor = Color(0xFF0E0D14),
                                bloomA = Triple(Offset(0.10f, 0.08f), 0.66f, Color(0xFF5446B6).copy(alpha = 0.52f)),
                                bloomB = Triple(Offset(0.92f, 0.94f), 0.66f, Color(0xFF4E42B2).copy(alpha = 0.56f)),
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 52.dp, bottom = 34.dp, start = 24.dp, end = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = ARTIST_KICKERS.getOrElse(safeIdx) { "My #${safeIdx + 1} Artist" },
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 26.sp,
                                letterSpacing = 0.4.sp,
                                color = Color(0xFFC2BEF6),
                                textAlign = TextAlign.Center,
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                ArtistCollectorCard(
                                    artist = artist,
                                    rankIndex = safeIdx,
                                    labels = labels,
                                    largeShareScale = true,
                                    modifier = Modifier
                                        .width(344.dp)
                                        .height(470.dp)
                                        .graphicsLayer { rotationZ = 2.4f },
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFC5C1FB)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_logo),
                                        contentDescription = null,
                                        tint = Color(0xFF141226),
                                        modifier = Modifier.size(width = 20.dp, height = 14.dp),
                                    )
                                }
                                Text(
                                    text = "ZEN  MUSIC  /  REPLAY",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 14.5.sp,
                                    letterSpacing = 1.0.sp,
                                    color = Color(0xFFC5C1FB),
                                )
                            }
                        }
                    }
                } else {
                    SummaryPosterSlide(summary, labels, forShare = true)
                }
            }

            DeckSlide.TopSongsList -> Top5EditorialSharePoster(
                heading = "My Top 5 Songs",
                subline = "${labels.badgeLabel} Rotation · ${summary.distinctSongs} songs played",
                footerLeft = "${grouped(summary.totalPlays.toLong())} TOTAL PLAYS",
                rows = remember(summary) { summary.songRows(5) },
                isAlbums = false,
            )

            DeckSlide.TopAlbumsList -> Top5EditorialSharePoster(
                heading = "My Top 5 Albums",
                subline = "Front to Back · ${labels.badgeLabel}",
                footerLeft = "${formatMinutes(summary.albums.take(5).sumOf { it.ms })} ALBUM MINS",
                rows = remember(summary) { summary.albumRows(5) },
                isAlbums = true,
            )

            DeckSlide.ListeningTime -> ListeningTimeSlide(summary, labels, isCurrent = true, onPreviewSong = {}, forShare = true)
            DeckSlide.SongRevealCarousel -> SongShareStoryCard(
                summary = summary,
                labels = labels,
                songIndex = songIndex,
            )
            DeckSlide.AlbumRevealCarousel -> AlbumShareStoryCard(
                summary = summary,
                labels = labels,
                albumIndex = albumIndex,
            )
            DeckSlide.TopGenres -> TopGenresSoundstageSlide(
                summary = summary,
                labels = labels,
                activeGenreIndex = genreIndex,
                muted = false,
                isCurrent = true,
                onSelectGenre = {},
                forShare = true,
            )
            DeckSlide.ListeningRhythm -> ListeningRhythmSlide(summary, labels, isCurrent = true, forShare = true)
            DeckSlide.ListeningAge -> ListeningAgeSlide(
                summary = summary,
                labels = labels,
                ageProfile = remember(summary) { computeListeningAge(summary) },
                isCurrent = true,
                onTapEraSong = {},
                forShare = true,
            )
            DeckSlide.Welcome, DeckSlide.SummaryPoster -> SummaryPosterSlide(summary, labels, forShare = true)
        }

        val needsHeader = effectiveSlide !is DeckSlide.SummaryPoster &&
            effectiveSlide !is DeckSlide.TopArtistsCards &&
            effectiveSlide !is DeckSlide.SongRevealCarousel &&
            effectiveSlide !is DeckSlide.AlbumRevealCarousel &&
            effectiveSlide !is DeckSlide.TopSongsList &&
            effectiveSlide !is DeckSlide.TopAlbumsList
        if (needsHeader) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Replay",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 20.sp,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(width = 20.dp, height = 13.dp),
                    )
                    Text(
                        text = "zen",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 19.sp,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun SongShareStoryCard(
    summary: ReplaySummary,
    labels: PeriodLabels,
    songIndex: Int,
) {
    val top3 = remember(summary) { summary.songs.take(3) }
    val safeIdx = songIndex.coerceIn(0, (top3.size - 1).coerceAtLeast(0))
    val entry = top3.getOrNull(safeIdx)
    if (entry == null) {
        SummaryPosterSlide(summary, labels, forShare = true)
        return
    }
    val palette = rememberOledAccent(entry.song.thumbnailUrl, safeIdx)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oledVoidBackdrop(bloomA = palette.bloomA, bloomB = palette.bloomB),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 28.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ShareCardTopHeader(
                periodLabel = labels.badgeLabel,
                accent = palette.accent,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                SongPosterPane(
                    entry = entry,
                    rank = safeIdx + 1,
                    totalMs = summary.totalMs,
                    palette = palette,
                    forShare = true,
                    onTapCover = {},
                )
            }

            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ZEN REPLAY · ${labels.badgeLabel.uppercase(Locale.ROOT)}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp,
                        color = Color.White.copy(alpha = 0.44f),
                    )
                    Text(
                        text = "#%02d SONG".format(Locale.US, safeIdx + 1),
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp,
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

/**
 * Larger Split Gatefold Share Card for Top 3 Albums ONLY:
 * Left-shifted album cover + stroke-free #01 on left, Top 5 tracks of that album on right,
 * bold album metadata & borderless 3-column stats below (zero "Tap cover for tracklist").
 */
@Composable
private fun AlbumShareStoryCard(
    summary: ReplaySummary,
    labels: PeriodLabels,
    albumIndex: Int,
) {
    val top3 = remember(summary) { summary.albumRows(3) }
    val safeIdx = albumIndex.coerceIn(0, (top3.size - 1).coerceAtLeast(0))
    val album = top3.getOrNull(safeIdx)
    if (album == null) {
        SummaryPosterSlide(summary, labels, forShare = true)
        return
    }
    val albumTracks = remember(summary, album) { topTracksForAlbum(summary, album, 5) }
    val songArt = remember(albumTracks) {
        albumTracks.firstOrNull { !it.song.thumbnailUrl.isNullOrBlank() }?.song?.thumbnailUrl
    }
    val palette = rememberOledAccent(
        artworkUrl = album.artworkUrl?.takeIf { it.isNotBlank() } ?: songArt,
        rankIndex = safeIdx,
    )
    val kicker = ALBUM_EDITORIAL_KICKERS[safeIdx % ALBUM_EDITORIAL_KICKERS.size]
    val coverSize = 180.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oledVoidBackdrop(bloomA = palette.bloomA, bloomB = palette.bloomB),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth()) {
                ShareCardTopHeader(
                    periodLabel = labels.badgeLabel,
                    accent = palette.accent,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.48f), fontWeight = FontWeight.W800)) {
                            append(kicker.first)
                        }
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W900)) {
                            append(kicker.second)
                        }
                    },
                    fontFamily = ReplayHeavyFont,
                    fontSize = 29.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-1.0).sp,
                )
            }

            // Larger Split Gatefold Hero: #01 + Album Cover on Left, Top 5 Album Tracks on Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(242.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(coverSize)
                        .fillMaxHeight()
                        .drawBehind {
                            val haloCenter = Offset(size.width * 0.5f, size.height - coverSize.toPx() * 0.48f)
                            val r = coverSize.toPx() * 0.78f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to palette.halo.copy(alpha = 0.48f),
                                    0.58f to palette.halo.copy(alpha = 0.14f),
                                    1.0f to Color.Transparent,
                                    center = haloCenter,
                                    radius = r,
                                ),
                                radius = r,
                                center = haloCenter,
                            )
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    HeroGradientRankText(
                        rank = safeIdx + 1,
                        accent = palette.accent,
                        fontSize = 94.sp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-8).dp),
                    )
                    val shape = RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .size(coverSize)
                            .shadow(26.dp, shape, clip = false)
                            .clip(shape)
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)),
                                ),
                                shape = shape,
                            ),
                    ) {
                        Cover(
                            url = album.artworkUrl?.takeIf { it.isNotBlank() } ?: songArt,
                            fallbackText = album.title,
                            size = coverSize,
                            shape = shape,
                            px = HEADER_ART_PX,
                            fallbackUrl = songArt,
                        )
                    }
                }

                // Vertical hairline divider + Top 5 Tracks of this Album
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.13f)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = 12.dp, top = 4.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (albumTracks.size >= 5) "TOP 5 TRACKS" else "TOP TRACKS",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 9.5.sp,
                            letterSpacing = 1.2.sp,
                            color = palette.accent,
                        )
                        if (albumTracks.isEmpty()) {
                            Text(
                                text = "${formatMinsOnly(album.ms)} listened",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W600,
                                fontSize = 12.5.sp,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                            Spacer(Modifier.height(1.dp))
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 8.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                albumTracks.forEachIndexed { ti, tr ->
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Text(
                                                text = "0${ti + 1}",
                                                fontFamily = SFProDisplay,
                                                fontWeight = FontWeight.W800,
                                                fontSize = 10.5.sp,
                                                color = if (ti == 0) palette.accent else Color.White.copy(alpha = 0.38f),
                                                modifier = Modifier.padding(top = 1.dp),
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = tr.song.title,
                                                    fontFamily = SFProDisplay,
                                                    fontWeight = if (ti == 0) FontWeight.W800 else FontWeight.W700,
                                                    fontSize = if (ti == 0) 13.5.sp else 12.5.sp,
                                                    lineHeight = 15.sp,
                                                    letterSpacing = (-0.25).sp,
                                                    color = if (ti == 0) Color.White else Color.White.copy(alpha = 0.90f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${grouped(tr.plays.toLong())} plays",
                                                    fontFamily = SFProDisplay,
                                                    fontWeight = FontWeight.W600,
                                                    fontSize = 9.5.sp,
                                                    color = Color.White.copy(alpha = 0.44f),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        if (ti < albumTracks.lastIndex) {
                                            Spacer(Modifier.height(5.dp))
                                            HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Larger Album Metadata + Bold Borderless Stats + Footer
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.11f))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = album.title,
                    fontFamily = ReplayHeavyFont,
                    fontWeight = FontWeight.W900,
                    fontSize = 31.sp,
                    lineHeight = 33.sp,
                    letterSpacing = (-1.05).sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!album.subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = album.subtitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 16.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                Spacer(Modifier.height(14.dp))

                BorderlessThreeStatRow(
                    plays = album.plays,
                    ms = album.ms,
                    totalMs = summary.totalMs,
                    accent = palette.accent,
                    valueSize = 24.sp,
                    labelSize = 9.sp,
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ZEN REPLAY · ${labels.badgeLabel.uppercase(Locale.ROOT)}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp,
                        color = Color.White.copy(alpha = 0.44f),
                    )
                    Text(
                        text = "#%02d ALBUM".format(Locale.US, safeIdx + 1),
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 10.sp,
                        letterSpacing = 1.0.sp,
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareCardBrandFooter(accentColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accentColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color(0xFF141226),
                modifier = Modifier.size(width = 20.dp, height = 14.dp),
            )
        }
        Text(
            text = "ZEN  MUSIC  /  REPLAY",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 14.5.sp,
            letterSpacing = 1.0.sp,
            color = accentColor,
        )
    }
}

@Composable
private fun Top5EditorialSharePoster(
    heading: String,
    subline: String,
    footerLeft: String,
    rows: List<ReplayRow>,
    isAlbums: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .twilightBackdrop(
                topColor = if (isAlbums) Color(0xFF1D1030) else Color(0xFF270B18),
                midColor = if (isAlbums) Color(0xFF130B22) else Color(0xFF150916),
                bottomColor = if (isAlbums) Color(0xFF0A0714) else Color(0xFF0B060E),
                bloomA = if (isAlbums) Triple(Offset(0.84f, 0.14f), 0.72f, Color(0xFF8644C6).copy(alpha = 0.60f))
                else Triple(Offset(0.14f, 0.12f), 0.72f, Color(0xFFBE224E).copy(alpha = 0.62f)),
                bloomB = if (isAlbums) Triple(Offset(0.14f, 0.78f), 0.68f, Color(0xFFB0306C).copy(alpha = 0.50f))
                else Triple(Offset(0.88f, 0.72f), 0.68f, Color(0xFF622C98).copy(alpha = 0.56f)),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Replay",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 20.sp,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(width = 20.dp, height = 13.dp),
                    )
                    Text(
                        text = "zen",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 19.sp,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                    )
                }
            }

            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    rows.getOrNull(1)?.let { r2 ->
                        Box(
                            modifier = Modifier
                                .offset(x = (-82).dp, y = 8.dp)
                                .graphicsLayer { rotationZ = -10f; alpha = 0.90f }
                                .size(106.dp)
                                .shadow(20.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp)),
                        ) { Cover(r2.artworkUrl, r2.title, 106.dp, RoundedCornerShape(16.dp), CARD_ART_PX) }
                    }
                    rows.getOrNull(2)?.let { r3 ->
                        Box(
                            modifier = Modifier
                                .offset(x = 82.dp, y = 8.dp)
                                .graphicsLayer { rotationZ = 10f; alpha = 0.90f }
                                .size(106.dp)
                                .shadow(20.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp)),
                        ) { Cover(r3.artworkUrl, r3.title, 106.dp, RoundedCornerShape(16.dp), CARD_ART_PX) }
                    }
                    rows.getOrNull(0)?.let { r1 ->
                        Box(
                            modifier = Modifier
                                .zIndex(3f)
                                .graphicsLayer { rotationZ = -1.5f }
                                .size(134.dp)
                                .shadow(24.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(16.dp)),
                        ) { Cover(r1.artworkUrl, r1.title, 134.dp, RoundedCornerShape(16.dp), CARD_ART_PX) }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = heading,
                    fontFamily = ReplayHeavyFont,
                    fontWeight = FontWeight.W900,
                    fontSize = 27.sp,
                    letterSpacing = (-0.9).sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = subline,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (idx == 0) Color(0xFF23162A) else Color(0xFF16101C))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontFamily = ReplayHeavyFont,
                                fontWeight = FontWeight.W900,
                                fontSize = 15.sp,
                                color = if (idx == 0) Color(0xFFF8D48C) else Color.White.copy(alpha = 0.50f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(18.dp),
                            )
                            Cover(row.artworkUrl, row.title, 40.dp, RoundedCornerShape(8.dp), ROW_ART_PX)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = row.title,
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 14.5.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!row.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = row.subtitle,
                                        fontFamily = SFProDisplay,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.64f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isAlbums) formatMinsOnly(row.ms) else grouped(row.plays.toLong()),
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W800,
                                    fontSize = 13.sp,
                                    color = Color.White,
                                )
                                Text(
                                    text = if (isAlbums) "${row.plays} plays" else formatMinsOnly(row.ms),
                                    fontFamily = SFProDisplay,
                                    fontSize = 10.5.sp,
                                    color = Color.White.copy(alpha = 0.54f),
                                )
                            }
                        }
                    }
                }
            }

            Column {
                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = footerLeft,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = Color.White.copy(alpha = 0.64f),
                    )
                    Text(
                        text = "ZEN MUSIC / REPLAY",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = Color.White.copy(alpha = 0.64f),
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// TOP 20 SONGS BOTTOM SHEET (SOLID MATTE DARK — ZERO LIQUID GLASS)
// ═══════════════════════════════════════════════════════════════════════════

@Composable
internal fun Top20SongsSheetContent(
    summary: ReplaySummary,
    labels: PeriodLabels,
    onSelectSong: (Song) -> Unit,
    onClose: () -> Unit,
) {
    val songs = remember(summary) { summary.songs.take(20) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 18.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Top ${songs.size} Songs · ${labels.sheetLabel}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 20.sp,
                letterSpacing = (-0.4).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22212E))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(songs, key = { idx, item -> "$idx-${item.song.videoId}" }) { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1924))
                        .clickable { onSelectSong(entry.song) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${idx + 1}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        color = if (idx == 0) Color(0xFFF8D48C) else Color.White.copy(alpha = 0.48f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Cover(
                        url = entry.song.thumbnailUrl,
                        fallbackText = entry.song.title,
                        size = 44.dp,
                        shape = RoundedCornerShape(10.dp),
                        px = ROW_ART_PX,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = entry.song.title,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 14.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = entry.song.artist,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W400,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${grouped(entry.plays.toLong())} plays",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 13.sp,
                            color = Color.White,
                        )
                        Text(
                            text = formatMinsOnly(entry.ms),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W500,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.50f),
                        )
                    }
                }
            }
        }
    }
}
