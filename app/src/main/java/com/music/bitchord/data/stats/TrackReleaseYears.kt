package com.music.bitchord.data.stats

import android.content.Context
import android.net.Uri
import android.util.Log
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Resolves and caches song release years locally using the zero-key iTunes Search API
 * so Replay can compute a playtime-weighted Listening Age and decade breakdown.
 */
object TrackReleaseYears {

    private const val TAG = "BitChordTrackYears"
    private const val FILE_NAME = "track_release_years.json"
    private const val USER_AGENT = "BitChord/${BuildConfig.VERSION_NAME}"
    private const val REQUEST_SPACING_MS = 340L
    private const val SAVE_INTERVAL_MS = 4_000L
    private const val RETRY_MISS_MS = 15 * 60 * 1_000L
    private const val MAX_ENTRIES = 3_000
    private const val MIN_YEAR = 1940

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val known = ConcurrentHashMap<String, StoredTrackYear>()
    private val queued = ConcurrentHashMap.newKeySet<String>()
    private val requests = Channel<Song>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)

    @Volatile
    private var file: File? = null

    @Volatile
    private var dirty = false

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun ensureInit(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        file = File(context.applicationContext.filesDir, FILE_NAME)
        scope.launch {
            load()
            _revision.value++
            worker()
        }
        scope.launch {
            while (true) {
                delay(SAVE_INTERVAL_MS)
                save()
            }
        }
    }

    fun yearFor(song: Song): Int? = known[keyOf(song)]?.year

    fun noticeAll(songs: List<Song>) {
        if (!initialized.get()) return
        val now = System.currentTimeMillis()
        songs.forEach { song ->
            val k = keyOf(song)
            if (k.isBlank()) return@forEach
            val existing = known[k]
            if (existing != null) {
                if (existing.year != null) return@forEach
                if (now - existing.checkedAt < RETRY_MISS_MS) return@forEach
            }
            if (!queued.add(k)) return@forEach
            requests.trySend(song)
        }
    }

    private suspend fun worker() {
        for (song in requests) {
            val k = keyOf(song)
            if (known[k]?.year == null) {
                runCatching { fetchReleaseYear(song) }
                    .onFailure { Log.w(TAG, "Year lookup failed for ${song.title}", it) }
                _revision.value++
                delay(REQUEST_SPACING_MS)
            }
        }
    }

    private fun fetchReleaseYear(song: Song) {
        val leadArtist = ListeningStats.primaryArtist(song.artist) ?: song.artist.trim()
        val cleanTitle = stripTitleDecorations(song.title)
        val term = "$cleanTitle $leadArtist".trim()
        if (term.isBlank()) return

        val url = "https://itunes.apple.com/search?term=${Uri.encode(term)}&entity=song&limit=6"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val body = Http.client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return
            res.body?.string()
        } ?: return

        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return
        val targetTitle = norm(cleanTitle)
        val targetArtist = norm(leadArtist)
        val maxYear = LocalDate.now().year

        // Collect all matching candidates and take the earliest plausible release year
        // so later compilations/remasters don't skew a classic track forward by 20 years.
        var bestExactYear: Int? = null
        var bestArtistYear: Int? = null
        var fallbackYear: Int? = null

        for (i in 0 until results.length()) {
            val obj = results.getJSONObject(i)
            val year = obj.optString("releaseDate").take(4).toIntOrNull()
                ?.takeIf { it in MIN_YEAR..maxYear }
                ?: continue
            val candTitle = norm(stripTitleDecorations(obj.optString("trackName")))
            val candArtist = norm(obj.optString("artistName"))

            val artistMatches = targetArtist.isNotEmpty() &&
                (candArtist == targetArtist || candArtist.contains(targetArtist) || targetArtist.contains(candArtist))
            val titleMatches = targetTitle.isNotEmpty() &&
                (candTitle == targetTitle || candTitle.contains(targetTitle) || targetTitle.contains(candTitle))

            if (artistMatches && titleMatches) {
                bestExactYear = if (bestExactYear == null) year else minOf(bestExactYear, year)
            } else if (artistMatches) {
                bestArtistYear = if (bestArtistYear == null) year else minOf(bestArtistYear, year)
            } else if (fallbackYear == null) {
                fallbackYear = year
            }
        }

        val resolved = bestExactYear ?: bestArtistYear ?: fallbackYear
        known[keyOf(song)] = StoredTrackYear(
            key = keyOf(song),
            year = resolved,
            checkedAt = System.currentTimeMillis(),
        )
        dirty = true
    }

    private fun stripTitleDecorations(raw: String): String = raw
        .replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
        .replace(Regex("""\s*-\s*(remaster|deluxe|bonus|single|live|acoustic|explicit).*$""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun norm(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun keyOf(song: Song): String {
        val lead = ListeningStats.primaryArtist(song.artist) ?: song.artist
        return "${norm(stripTitleDecorations(song.title))}|${norm(lead)}"
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            json.decodeFromString(Stored.serializer(), f.readText())
        }.onSuccess { stored ->
            stored.tracks.forEach { known[it.key] = it }
        }.onFailure {
            Log.w(TAG, "Discarding unreadable track years cache", it)
            f.delete()
        }
    }

    private fun save() {
        val f = file ?: return
        if (!dirty) return
        dirty = false
        runCatching {
            val stored = Stored(
                tracks = known.values
                    .sortedByDescending { it.checkedAt }
                    .take(MAX_ENTRIES),
            )
            f.writeText(json.encodeToString(Stored.serializer(), stored))
        }.onFailure { Log.w(TAG, "Could not write track years cache", it) }
    }

    @Serializable
    private data class Stored(val version: Int = 1, val tracks: List<StoredTrackYear> = emptyList())

    @Serializable
    private data class StoredTrackYear(
        val key: String,
        val year: Int? = null,
        val checkedAt: Long = 0L,
    )
}

data class DecadeShare(
    val decade: Int,
    val label: String,
    val fraction: Float,
    val percent: Int,
)

data class ListeningAgeProfile(
    val age: Int,
    val averageYear: Int,
    val peakDecade: Int,
    val eraTitle: String,
    val eraDescription: String,
    val decades: List<DecadeShare>,
    val oldestTrack: Pair<Song, Int>?,
    val newestTrack: Pair<Song, Int>?,
    val peakEraSong: Song?,
    val matchedTrackCount: Int,
)

/**
 * Computes a playtime-weighted Listening Age from cached track release years.
 * Uses the formative-listening anchor (~19 years old when a track was released),
 * clamped cleanly to 16..85.
 */
fun computeListeningAge(summary: ReplaySummary): ListeningAgeProfile? {
    val currentYear = LocalDate.now().year
    val matched = summary.songs.take(35).mapNotNull { entry ->
        val y = TrackReleaseYears.yearFor(entry.song) ?: return@mapNotNull null
        val weight = entry.ms.coerceAtLeast(15_000L)
        Triple(entry.song, y, weight)
    }
    if (matched.isEmpty()) return null

    val totalWeight = matched.sumOf { it.third }.toDouble().coerceAtLeast(1.0)
    val weightedYear = matched.sumOf { it.second.toDouble() * it.third.toDouble() } / totalWeight
    val avgYear = weightedYear.roundToInt().coerceIn(1940, currentYear)
    val age = (19.0 + (currentYear - weightedYear).coerceAtLeast(0.0))
        .roundToInt()
        .coerceIn(16, 85)

    val byDecade = LinkedHashMap<Int, Long>()
    matched.forEach { (_, y, w) ->
        val dec = (y / 10) * 10
        byDecade[dec] = (byDecade[dec] ?: 0L) + w
    }
    val peakDecade = byDecade.maxByOrNull { it.value }?.key ?: ((avgYear / 10) * 10)

    val decades = byDecade.entries
        .sortedBy { it.key }
        .takeLast(5)
        .map { (dec, w) ->
            val frac = (w.toDouble() / totalWeight).toFloat().coerceIn(0.02f, 1f)
            val shortLabel = "${(dec % 100).toString().padStart(2, '0')}s"
            DecadeShare(
                decade = dec,
                label = shortLabel,
                fraction = frac,
                percent = (frac * 100f).roundToInt().coerceIn(1, 100),
            )
        }

    val oldest = matched.minByOrNull { it.second }?.let { it.first to it.second }
    val newest = matched.maxByOrNull { it.second }?.let { it.first to it.second }
    val peakEraSong = matched
        .filter { (it.second / 10) * 10 == peakDecade }
        .maxByOrNull { it.third }
        ?.first
        ?: matched.first().first

    val (eraTitle, eraDesc) = when {
        avgYear >= 2022 -> "Right Now" to "Your rotation lives in the present, tuned into fresh releases from the 2020s."
        avgYear >= 2015 -> "Late 2010s Wave" to "Modern indie nostalgia and late-2010s records anchor your everyday sound."
        avgYear >= 2010 -> "Early 2010s Soul" to "You gravitate toward early-2010s classics that still feel timeless."
        avgYear >= 2000 -> "2000s Throwback" to "Your ears feel right at home in the defining albums of the 2000s."
        avgYear >= 1990 -> "90s Gold" to "Iconic 90s records carry the heaviest weight in your listening history."
        avgYear >= 1980 -> "80s Vintage" to "Synths, tape warmth, and 1980s staples give your taste an old-school pulse."
        else -> "Timeless Old Soul" to "Deep-cut classics from decades past define your musical DNA."
    }

    return ListeningAgeProfile(
        age = age,
        averageYear = avgYear,
        peakDecade = peakDecade,
        eraTitle = eraTitle,
        eraDescription = eraDesc,
        decades = decades,
        oldestTrack = oldest,
        newestTrack = newest,
        peakEraSong = peakEraSong,
        matchedTrackCount = matched.size,
    )
}
