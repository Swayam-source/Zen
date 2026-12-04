package com.music.bitchord.data.stats

import android.content.Context
import android.net.Uri
import android.util.Log
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.AppleCatalogue
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.AppleArtistArtRepository
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.settings.AppSettings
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * What the Replay knows about an artist beyond their name: their portrait, their
 * page, and what kind of music they make.
 */
object ArtistFacts {

    private lateinit var file: File

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** artist (lowercased) → what is known about them. */
    private val known = ConcurrentHashMap<String, StoredArtist>()

    /** Names already queued this session, so a track on repeat asks once. */
    private val queued = ConcurrentHashMap.newKeySet<String>()

    /** Played track titles per artist to disambiguate same-named Apple Music artists. */
    private val titleHints = ConcurrentHashMap<String, List<String>>()

    private val requests = Channel<String>(Channel.UNLIMITED)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var dirty = false

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun init(context: Context) {
        file = File(context.filesDir, FILE_NAME)
        scope.launch {
            load()
            worker()
        }
        scope.launch {
            while (true) {
                delay(SAVE_INTERVAL_MS)
                save()
            }
        }
    }

    private val ready: Boolean get() = this::file.isInitialized

    /** Whether a genre chart can be drawn (works even without a Last.fm key via iTunes Search). */
    val genresAvailable: Boolean
        get() = AppSettings.replayGenres.value

    // ── Reading ─────────────────────────────────────────────────────────────

    fun genresFor(artist: String): List<String> {
        if (!genresAvailable) return emptyList()
        return known[key(artist)]?.genres.orEmpty()
    }

    /** A portrait of the artist, or null to fall back to whatever the row has. */
    fun imageFor(artist: String): String? = known[key(artist)]?.image?.takeIf { it.isNotBlank() }

    /** The artist's page, so a chart row opens it without searching first. */
    fun browseIdFor(artist: String): String? = known[key(artist)]?.browseId?.takeIf { it.isNotBlank() }

    /**
     * An artist was played or displayed on Replay. Looks them up if their
     * portrait, page, or genres are still missing.
     */
    /** Whether [artist] still needs a portrait upgrade, browse id, or genre lookup. */
    fun needsRefresh(artist: String): Boolean {
        val entry = known[key(artist)] ?: return true
        return entry.wants()
    }

    fun noticed(artist: String, sampleTitles: List<String> = emptyList()) {
        if (!ready) return
        val key = key(artist)
        if (key.isEmpty() || key.length > MAX_NAME_LENGTH) return
        if (sampleTitles.isNotEmpty()) {
            titleHints[key] = sampleTitles.take(12)
        }
        val entry = known[key]
        if (entry != null && !entry.wants()) return
        if (!queued.add(key)) return
        requests.trySend(artist.trim())
    }

    private fun StoredArtist.wants(): Boolean {
        val now = System.currentTimeMillis()
        val wantsUpgrade = imageVersion < IMAGE_SCHEMA_VERSION
        val wantsImage = wantsUpgrade || (image.isNullOrBlank() && now - cardAt > RETRY_MISS_MS)
        val wantsBrowse = browseId.isNullOrBlank() && now - cardAt > TimeUnit.DAYS.toMillis(RETRY_DAYS)
        val wantsGenres = genresAvailable && genres.isEmpty() && now - genresAt > RETRY_MISS_MS
        return wantsImage || wantsBrowse || wantsGenres
    }

    // ── The lookups ─────────────────────────────────────────────────────────

    private suspend fun worker() {
        for (name in requests) {
            val existing = known[key(name)]
            if (
                existing == null ||
                existing.image.isNullOrBlank() ||
                existing.browseId.isNullOrBlank() ||
                existing.imageVersion < IMAGE_SCHEMA_VERSION
            ) {
                runCatching { fetchCard(name) }
                    .onFailure { Log.w(TAG, "Artist lookup failed for $name", it) }
            }
            if (genresAvailable && existing?.genres.isNullOrEmpty()) {
                runCatching { fetchGenres(name) }
                    .onFailure { Log.w(TAG, "Genre lookup failed for $name", it) }
            }
            _revision.value++
            delay(REQUEST_SPACING_MS)
        }
    }

    /**
     * Resolves the artist's hero photo and browse page to match the artist detail page:
     * 1. Cached Apple Music hero photo (if the artist page was already opened)
     * 2. Fresh Apple Music artist hero photo (same source as DetailScreen)
     * 3. YouTube Music artist page banner (DetailScreen's own fallback)
     * 4. YouTube Music artist search thumbnail
     */
    private suspend fun fetchCard(name: String) {
        val k = key(name)
        val existing = known[k]

        var resolvedBrowseId = existing?.browseId?.takeIf { it.isNotBlank() }
        var searchThumb: String? = null
        if (resolvedBrowseId == null) {
            val results = YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull()
                ?.filterIsInstance<SearchResult.Browse>()
                .orEmpty()
            val targetNorm = normalizeName(name)
            val hit = results.firstOrNull { it.item.title.equals(name, ignoreCase = true) }?.item
                ?: results.firstOrNull { normalizeName(it.item.title) == targetNorm }?.item
                ?: results.firstOrNull()?.item?.takeIf {
                    val cand = normalizeName(it.title)
                    cand.isNotEmpty() && (cand.startsWith(targetNorm) || targetNorm.startsWith(cand))
                }
            resolvedBrowseId = hit?.browseId?.takeIf { it.isNotBlank() }
            searchThumb = hit?.thumbnailUrl?.takeIf { it.isNotBlank() }
        }

        val hints = titleHints[k].orEmpty()
        var resolvedImage = resolvedBrowseId?.let { AppleArtistArtRepository.cached(it)?.heroUrl }
        if (resolvedImage == null) {
            resolvedImage = runCatching { fetchAppleArtistPortrait(name, hints) }.getOrNull()
        }
        if (resolvedImage == null && resolvedBrowseId != null) {
            resolvedImage = runCatching {
                YtMusicRepository.artistPage(resolvedBrowseId).getOrNull()?.thumbnailUrl
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        if (resolvedImage == null) {
            resolvedImage = searchThumb
        }

        val entry = existing ?: StoredArtist(key = k)
        known[k] = entry.copy(
            image = resolvedImage ?: entry.image,
            browseId = resolvedBrowseId ?: entry.browseId,
            cardAt = System.currentTimeMillis(),
            imageVersion = IMAGE_SCHEMA_VERSION,
        )
        dirty = true
    }

    private fun fetchAppleArtistPortrait(name: String, sampleTitles: List<String>): String? {
        val searchUrl = "https://itunes.apple.com/search?term=${Uri.encode(name)}&entity=musicArtist&limit=5"
        val searchBody = httpGet(searchUrl, BROWSER_UA) ?: return null
        val results = JSONObject(searchBody).optJSONArray("results") ?: return null
        val targetKey = AppleCatalogue.matchKey(name)
        val titleKeys = if (sampleTitles.isNotEmpty()) AppleCatalogue.keys(sampleTitles) else emptySet()

        val candidates = mutableListOf<Pair<Long, String>>()
        for (i in 0 until results.length()) {
            val r = results.getJSONObject(i)
            val rName = r.optString("artistName")
            if (AppleCatalogue.matchKey(rName) != targetKey) continue
            val id = r.optLong("artistId").takeIf { it > 0 } ?: continue
            val url = r.optString("artistLinkUrl").substringBefore('?').takeIf { it.isNotBlank() }
                ?: "https://music.apple.com/us/artist/$id"
            candidates += id to url
        }
        if (candidates.isEmpty()) return null

        val orderedUrls = buildList {
            if (titleKeys.isNotEmpty()) {
                candidates.firstOrNull { (id, _) -> AppleCatalogue.sharesTitles(id, titleKeys) }
                    ?.let { add(it.second) }
            }
            candidates.forEach { (_, url) -> if (url !in this) add(url) }
        }

        for (pageUrl in orderedUrls) {
            val html = httpGet(pageUrl, BROWSER_UA) ?: continue
            val heroUrl = parseAppleHeroUrl(html)
            if (heroUrl != null) return heroUrl
        }
        return null
    }

    private fun parseAppleHeroUrl(html: String): String? {
        val marker = html.indexOf("id=\"serialized-server-data\"")
        if (marker < 0) return null
        val start = html.indexOf('>', marker) + 1
        val end = html.indexOf("</script>", start)
        if (start <= 0 || end < 0) return null
        val header = findAppleHeader(JSONObject("{\"d\":${html.substring(start, end)}}").get("d")) ?: return null
        val hero = (header.optJSONObject("artwork") ?: header.optJSONObject("colorBackdropArtwork"))
            ?.optJSONObject("dictionary") ?: return null
        val template = hero.optString("url")
        if (template.isBlank() || !template.contains("{w}")) return null
        val heroW = hero.optInt("width").takeIf { it > 0 } ?: 800
        val heroH = hero.optInt("height").takeIf { it > 0 } ?: 800
        val targetW = 800
        val targetH = ((targetW.toLong() * heroH) / heroW).toInt().coerceIn(400, 1200)
        return template
            .replace("{w}", targetW.toString())
            .replace("{h}", targetH.toString())
            .replace("{c}", "bb")
            .replace("{f}", "jpg")
    }

    private fun findAppleHeader(node: Any?): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has("artistLogo")) return node
                val keys = node.keys()
                while (keys.hasNext()) findAppleHeader(node.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findAppleHeader(node.opt(i))?.let { return it }
        }
        return null
    }

    private fun fetchGenres(name: String) {
        var genres: List<String> = emptyList()

        if (BuildConfig.LASTFM_API_KEY.isNotBlank()) {
            val url = "https://ws.audioscrobbler.com/2.0/?method=artist.gettoptags" +
                "&artist=${Uri.encode(name)}" +
                "&api_key=${Uri.encode(BuildConfig.LASTFM_API_KEY)}" +
                "&autocorrect=1&format=json"
            val body = httpGet(url, USER_AGENT)
            if (body != null) {
                val tags = runCatching {
                    Json.parseToJsonElement(body).jsonObject["toptags"]
                        ?.jsonObject?.get("tag")?.jsonArray
                        ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
                }.getOrNull().orEmpty()
                genres = tags.asSequence()
                    .mapNotNull { canonical(it) }
                    .distinct()
                    .take(MAX_GENRES_PER_ARTIST)
                    .toList()
            }
        }

        if (genres.isEmpty()) {
            genres = fetchItunesGenres(name)
        }

        val entry = known[key(name)] ?: StoredArtist(key = key(name))
        known[key(name)] = entry.copy(
            genres = if (genres.isNotEmpty()) genres else entry.genres,
            genresAt = System.currentTimeMillis(),
        )
        dirty = true
    }

    private fun fetchItunesGenres(name: String): List<String> {
        val url = "https://itunes.apple.com/search?term=${Uri.encode(name)}&entity=musicArtist&limit=5"
        val body = httpGet(url, USER_AGENT) ?: return emptyList()
        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return emptyList()
        val targetNorm = normalizeName(name)
        var primary: String? = null
        for (i in 0 until results.length()) {
            val obj = results.getJSONObject(i)
            val cand = obj.optString("artistName")
            val g = obj.optString("primaryGenreName").trim()
            if (g.isEmpty()) continue
            if (normalizeName(cand) == targetNorm) {
                primary = g
                break
            }
            if (primary == null) primary = g
        }
        val raw = primary ?: return emptyList()
        val mapped = canonical(raw)
        if (mapped != null) return listOf(mapped)
        return if (!raw.equals("Music", ignoreCase = true) && raw.length <= 28) listOf(raw) else emptyList()
    }

    private fun httpGet(url: String, userAgent: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun canonical(tag: String): String? {
        val cleaned = tag.trim().lowercase(Locale.ROOT)
            .replace('-', ' ')
            .replace("&", "and")
            .replace(Regex("[^a-z0-9 ]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return null
        return VOCABULARY[cleaned] ?: VOCABULARY[ALIASES[cleaned] ?: return null]
    }

    private fun key(artist: String): String = artist.trim().lowercase(Locale.ROOT)

    // ── Persistence ─────────────────────────────────────────────────────────

    private fun load() {
        if (!ready || !file.exists()) return
        runCatching {
            json.decodeFromString(Stored.serializer(), file.readText())
        }.onSuccess { stored ->
            stored.artists.forEach { known[it.key] = it }
        }.onFailure {
            Log.w(TAG, "Discarding unreadable artist cache", it)
            file.delete()
        }
    }

    private fun save() {
        if (!ready || !dirty) return
        dirty = false
        runCatching {
            val stored = Stored(
                artists = known.values
                    .sortedByDescending { maxOf(it.cardAt, it.genresAt) }
                    .take(MAX_ARTISTS),
            )
            file.writeText(json.encodeToString(Stored.serializer(), stored))
        }.onFailure { Log.w(TAG, "Could not write artist cache", it) }
    }

    @Serializable
    private data class Stored(val version: Int = 3, val artists: List<StoredArtist> = emptyList())

    @Serializable
    data class StoredArtist(
        val key: String,
        val genres: List<String> = emptyList(),
        val genresAt: Long = 0L,
        val image: String? = null,
        val browseId: String? = null,
        val cardAt: Long = 0L,
        val imageVersion: Int = 0,
    )

    private const val TAG = "BitChordArtists"
    private const val FILE_NAME = "artist_facts.json"
    private const val USER_AGENT = "BitChord/${BuildConfig.VERSION_NAME}"
    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
    private const val MAX_NAME_LENGTH = 120
    private const val MAX_GENRES_PER_ARTIST = 2
    private const val MAX_ARTISTS = 4_000
    private const val REQUEST_SPACING_MS = 450L
    private const val SAVE_INTERVAL_MS = 5_000L
    private const val RETRY_MISS_MS = 5 * 60 * 1_000L
    private const val RETRY_DAYS = 14L
    private const val IMAGE_SCHEMA_VERSION = 3

    private val SPELLINGS = mapOf(
        "randb" to "R&B",
        "edm" to "EDM",
        "lo fi" to "Lo-Fi",
        "hip hop" to "Hip-Hop",
        "k pop" to "K-Pop",
        "j pop" to "J-Pop",
        "j rock" to "J-Rock",
        "c pop" to "C-Pop",
        "drum and bass" to "Drum & Bass",
        "singer songwriter" to "Singer-Songwriter",
        "post punk" to "Post-Punk",
        "post rock" to "Post-Rock",
        "bossa nova" to "Bossa Nova",
    )

    private val VOCABULARY: Map<String, String> = listOf(
        "pop", "rock", "hip hop", "rap", "randb", "soul", "funk", "jazz", "blues",
        "country", "folk", "indie", "indie pop", "indie rock", "alternative",
        "alternative rock", "metal", "heavy metal", "punk", "punk rock", "hardcore",
        "electronic", "house", "deep house", "techno", "trance", "dubstep",
        "drum and bass", "edm", "ambient", "lo fi", "synthpop", "disco",
        "classical", "opera", "soundtrack", "instrumental", "acoustic",
        "reggae", "reggaeton", "dancehall", "ska", "latin", "salsa", "bossa nova",
        "afrobeats", "afrobeat", "k pop", "j pop", "j rock", "c pop",
        "bollywood", "punjabi", "desi", "bhangra", "hindi", "sufi", "ghazal",
        "singer songwriter", "emo", "grunge", "shoegaze", "psychedelic",
        "progressive rock", "hard rock", "garage rock", "post punk", "new wave",
        "gospel", "christian", "world", "experimental", "trap", "drill", "grime",
        "phonk", "hyperpop", "chillout", "downtempo", "jungle", "garage",
        "bluegrass", "americana", "swing", "big band", "motown", "britpop",
        "dream pop", "art pop", "noise", "industrial", "gothic", "doom metal",
        "black metal", "death metal", "thrash metal", "metalcore", "post rock",
        "math rock", "jam band", "surf rock", "rockabilly", "boom bap",
        "cloud rap", "conscious hip hop", "west coast rap", "east coast rap",
    ).associateWith { normalised ->
        SPELLINGS[normalised] ?: normalised.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercase(Locale.ROOT) }
        }
    }

    private val ALIASES = mapOf(
        "rnb" to "randb",
        "r and b" to "randb",
        "rhythm and blues" to "randb",
        "contemporary randb" to "randb",
        "randbsoul" to "randb",
        "r and b soul" to "randb",
        "hiphop" to "hip hop",
        "hip hop rap" to "hip hop",
        "hip hoprap" to "hip hop",
        "lofi" to "lo fi",
        "lo fi hip hop" to "lo fi",
        "chillhop" to "lo fi",
        "kpop" to "k pop",
        "jpop" to "j pop",
        "jrock" to "j rock",
        "cpop" to "c pop",
        "korean" to "k pop",
        "dnb" to "drum and bass",
        "drum n bass" to "drum and bass",
        "drumandbass" to "drum and bass",
        "electronica" to "electronic",
        "electro" to "electronic",
        "dance" to "electronic",
        "electropop" to "synthpop",
        "synth pop" to "synthpop",
        "indierock" to "indie rock",
        "indiepop" to "indie pop",
        "alt rock" to "alternative rock",
        "altrock" to "alternative rock",
        "singersongwriter" to "singer songwriter",
        "female vocalists" to "pop",
        "hindi pop" to "bollywood",
        "indian" to "desi",
        "filmi" to "bollywood",
        "afro beats" to "afrobeats",
        "afropop" to "afrobeats",
        "amapiano" to "afrobeats",
        "regueton" to "reggaeton",
        "latin pop" to "latin",
        "trip hop" to "downtempo",
        "nu metal" to "metal",
        "classic rock" to "rock",
        "soft rock" to "rock",
        "pop rock" to "rock",
        "pop punk" to "punk",
        "hardcore punk" to "hardcore",
        "orchestral" to "classical",
        "film score" to "soundtrack",
        "score" to "soundtrack",
        "ost" to "soundtrack",
        "chill" to "chillout",
        "chillwave" to "chillout",
        "worship" to "christian",
        "rap rock" to "rap",
        "gangsta rap" to "rap",
        "underground hip hop" to "hip hop",
    )
}
