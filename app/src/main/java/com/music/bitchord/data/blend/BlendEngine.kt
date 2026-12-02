package com.music.bitchord.data.blend

import android.content.Context
import android.content.Intent
import android.util.Base64
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ReplayPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BlendTrackSeed(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val durationSec: Int? = null,
)

data class BlendArtistSeed(
    val name: String,
    val weight: Int,
)

data class BlendProfile(
    val id: String,
    val name: String,
    val tracks: List<BlendTrackSeed>,
    val artists: List<BlendArtistSeed>,
    val updatedAt: Long,
)

enum class BlendOwner(val wire: String) {
    A("a"),
    B("b"),
    BOTH("both");

    companion object {
        fun fromWire(raw: String): BlendOwner =
            entries.firstOrNull { it.wire == raw } ?: A
    }
}

data class BlendedTrack(
    val seed: BlendTrackSeed,
    val owner: BlendOwner,
) {
    val resolvedArtworkUrl: String
        get() = BlendEngine.resolveArtworkUrl(seed.artworkUrl, seed.videoId)

    fun toSong(): Song = Song(
        videoId = seed.videoId,
        title = seed.title,
        artist = seed.artist,
        thumbnailUrl = resolvedArtworkUrl,
        durationText = seed.durationSec?.let { sec ->
            val m = sec / 60
            val s = sec % 60
            "%d:%02d".format(Locale.US, m, s)
        },
    )
}

data class SavedBlend(
    val id: String,
    val roomCode: String? = null,
    val title: String,
    val profileA: BlendProfile,
    val profileB: BlendProfile,
    val matchPercent: Int,
    val sharedArtists: List<String>,
    val tracks: List<BlendedTrack>,
    val updatedAt: Long,
)

data class PendingBlend(
    val code: String,
    val shareUrl: String,
    val profileA: BlendProfile,
    val createdAt: Long,
)

data class BlendPayloadV1(
    val v: Int = 1,
    val kind: String, // "invite" | "merged"
    val blendId: String,
    val a: BlendProfile,
    val b: BlendProfile? = null,
)

sealed interface ParsedBlendInput {
    data class Room(val code: String) : ParsedBlendInput
    data class Payload(val payload: BlendPayloadV1) : ParsedBlendInput
}

/** Relays incoming `zen://blend`, `https://.../blend`, or shared Blend links to Compose. */
object BlendInviteLink {
    private const val EXTRA_CONSUMED = "bitchord.blendInviteConsumed"

    private val _pending = MutableStateFlow<ParsedBlendInput?>(null)
    val pending: StateFlow<ParsedBlendInput?> = _pending.asStateFlow()

    fun consume(intent: Intent?): Boolean {
        if (intent == null || intent.getBooleanExtra(EXTRA_CONSUMED, false)) return false
        val candidate: String? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        val parsed = BlendEngine.parseInput(candidate) ?: return false
        intent.putExtra(EXTRA_CONSUMED, true)
        _pending.value = parsed
        return true
    }

    fun handled() {
        _pending.value = null
    }
}

object BlendEngine {
    private const val PREF_NAME = "zen_blend_store_v1"
    private const val KEY_SAVED = "saved_blends_json"
    private const val KEY_PENDING = "pending_blends_json"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_SERVER_URL = "blend_server_url"
    private const val WEB_ORIGIN = "https://zen-web-umber.vercel.app"
    private const val DEFAULT_BACKEND = "https://zen-listen-together.onrender.com"

    private val _blends = MutableStateFlow<List<SavedBlend>>(emptyList())
    val blends: StateFlow<List<SavedBlend>> = _blends.asStateFlow()

    private val _pendingBlends = MutableStateFlow<List<PendingBlend>>(emptyList())
    val pendingBlends: StateFlow<List<PendingBlend>> = _pendingBlends.asStateFlow()

    private var loaded = false

    fun resolveArtworkUrl(artworkUrl: String?, videoId: String): String {
        val clean = artworkUrl?.trim()
        if (!clean.isNullOrBlank() && clean != "null") return clean
        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getServerUrl(context: Context): String {
        val saved = prefs(context).getString(KEY_SERVER_URL, null)?.trim().orEmpty()
        return saved.ifBlank { DEFAULT_BACKEND }.trimEnd('/')
    }

    fun setServerUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_SERVER_URL, url.trim().trimEnd('/')).apply()
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        p.getString(KEY_SAVED, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                _blends.value = buildList {
                    for (i in 0 until arr.length()) {
                        parseSavedBlend(arr.getJSONObject(i))?.let(::add)
                    }
                }
            }
        }
        p.getString(KEY_PENDING, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                _pendingBlends.value = buildList {
                    for (i in 0 until arr.length()) {
                        parsePendingBlend(arr.getJSONObject(i))?.let(::add)
                    }
                }
            }
        }
    }

    fun getUserId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_USER_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "u_" + UUID.randomUUID().toString().replace("-", "").take(8)
        p.edit().putString(KEY_USER_ID, created).apply()
        return created
    }

    fun getDisplayName(context: Context): String =
        prefs(context).getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() } ?: "You"

    fun setDisplayName(context: Context, name: String) {
        val clean = name.trim().ifBlank { "You" }
        prefs(context).edit().putString(KEY_DISPLAY_NAME, clean).apply()
    }

    suspend fun buildMyProfile(context: Context, overrideName: String? = null): BlendProfile =
        withContext(Dispatchers.IO) {
            val name = (overrideName ?: getDisplayName(context)).trim().ifBlank { "You" }
            setDisplayName(context, name)

            val trackWeights = LinkedHashMap<String, Pair<BlendTrackSeed, Int>>()
            fun addSong(song: Song, weight: Int) {
                if (song.videoId.isBlank() || song.title.isBlank()) return
                val resolvedArt = resolveArtworkUrl(song.thumbnailUrl, song.videoId)
                val existing = trackWeights[song.videoId]
                if (existing != null) {
                    val mergedSeed = existing.first.copy(
                        artworkUrl = existing.first.artworkUrl ?: resolvedArt,
                    )
                    trackWeights[song.videoId] = mergedSeed to (existing.second + weight)
                } else {
                    trackWeights[song.videoId] = BlendTrackSeed(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist.ifBlank { "Unknown Artist" },
                        artworkUrl = resolvedArt,
                        durationSec = parseDurationSec(song.durationText),
                    ) to weight
                }
            }

            runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME) }.getOrNull()?.let { allTime ->
                allTime.songs.take(30).forEachIndexed { idx, ranked ->
                    val w = max(2, 12 - idx / 3) + min(6, ranked.plays)
                    addSong(ranked.song, w)
                }
            }
            runCatching { ListeningStats.summary(ReplayPeriod.THIS_MONTH) }.getOrNull()?.let { month ->
                month.songs.take(15).forEachIndexed { idx, ranked ->
                    addSong(ranked.song, max(1, 5 - idx / 3))
                }
            }

            if (trackWeights.size < 10) {
                LocalPlaylistStore.playlists.value.flatMap { it.songs }.take(30).forEach { song ->
                    addSong(song, 2)
                }
            }

            val rankedTracks = trackWeights.values
                .sortedByDescending { it.second }
                .take(24)

            val artistMap = LinkedHashMap<String, Pair<String, Int>>()
            for ((seed, weight) in rankedTracks) {
                val lead = leadArtist(seed.artist)
                if (lead.isBlank() || lead.equals("Unknown Artist", ignoreCase = true)) continue
                val key = lead.lowercase(Locale.ROOT)
                val prev = artistMap[key]
                artistMap[key] = if (prev != null) prev.first to (prev.second + weight) else lead to weight
            }

            val topArtists = artistMap.values
                .sortedByDescending { it.second }
                .take(12)
                .map { BlendArtistSeed(name = it.first, weight = it.second) }

            BlendProfile(
                id = getUserId(context),
                name = name,
                tracks = rankedTracks.map { it.first },
                artists = topArtists,
                updatedAt = System.currentTimeMillis(),
            )
        }

    // ── Backend Room Sync ────────────────────────────────────────────────────

    suspend fun createRoomOnServer(context: Context, profile: BlendProfile): PendingBlend? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("profile", profileToJson(profile)).toString()
                val (code, respText) = httpPost("${getServerUrl(context)}/api/blends", body)
                if (code !in 200..299) return@runCatching null
                val obj = JSONObject(respText)
                val roomCode = obj.optString("code", "").trim().uppercase(Locale.US)
                if (roomCode.length != 6) return@runCatching null
                val pending = PendingBlend(
                    code = roomCode,
                    shareUrl = buildRoomUrl(roomCode),
                    profileA = profile,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                )
                upsertPending(context, pending)
                pending
            }.getOrNull()
        }

    suspend fun joinRoomOnServer(context: Context, code: String, profile: BlendProfile): Result<SavedBlend> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = code.trim().uppercase(Locale.US)
                val body = JSONObject().put("profile", profileToJson(profile)).toString()
                val (status, respText) = httpPost(
                    "${getServerUrl(context)}/api/blends/${URLEncoder.encode(clean, "UTF-8")}/join",
                    body,
                )
                val obj = runCatching { JSONObject(respText) }.getOrNull() ?: JSONObject()
                if (status !in 200..299) {
                    error(obj.optString("message", "Blend room not found or expired."))
                }
                val a = obj.optJSONObject("profileA")?.let(::parseProfile) ?: error("Invalid Blend room data.")
                val b = obj.optJSONObject("profileB")?.let(::parseProfile) ?: error("Could not merge Blend room.")
                val mixed = mixProfiles(a, b, blendId = "room_$clean", roomCode = clean)
                upsertBlend(context, mixed)
                removePending(context, clean)
                mixed
            }
        }

    suspend fun pollRoomOnServer(context: Context, code: String): SavedBlend? =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = code.trim().uppercase(Locale.US)
                val (status, respText) = httpGet(
                    "${getServerUrl(context)}/api/blends/${URLEncoder.encode(clean, "UTF-8")}",
                )
                if (status !in 200..299) return@runCatching null
                val obj = JSONObject(respText)
                if (obj.optString("status") != "ready") return@runCatching null
                val a = obj.optJSONObject("profileA")?.let(::parseProfile) ?: return@runCatching null
                val b = obj.optJSONObject("profileB")?.let(::parseProfile) ?: return@runCatching null
                val mixed = mixProfiles(a, b, blendId = "room_$clean", roomCode = clean)
                upsertBlend(context, mixed)
                removePending(context, clean)
                mixed
            }.getOrNull()
        }

    suspend fun refreshRoomOnServer(context: Context, code: String, profile: BlendProfile): SavedBlend? =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = code.trim().uppercase(Locale.US)
                val body = JSONObject().put("profile", profileToJson(profile)).toString()
                val (status, respText) = httpPost(
                    "${getServerUrl(context)}/api/blends/${URLEncoder.encode(clean, "UTF-8")}/refresh",
                    body,
                )
                if (status !in 200..299) return@runCatching null
                val obj = JSONObject(respText)
                val a = obj.optJSONObject("profileA")?.let(::parseProfile) ?: return@runCatching null
                val b = obj.optJSONObject("profileB")?.let(::parseProfile) ?: return@runCatching null
                val mixed = mixProfiles(a, b, blendId = "room_$clean", roomCode = clean)
                upsertBlend(context, mixed)
                mixed
            }.getOrNull()
        }

    private fun httpGet(urlStr: String): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPost(urlStr: String, jsonBody: String): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    // ── Deterministic Mixer & Storage ────────────────────────────────────────

    fun mixProfiles(a: BlendProfile, b: BlendProfile, blendId: String? = null, roomCode: String? = null): SavedBlend {
        val bTrackIds = b.tracks.mapTo(HashSet()) { it.videoId }
        val aTrackIds = a.tracks.mapTo(HashSet()) { it.videoId }

        val sharedTracks = mutableListOf<BlendedTrack>()
        val seenShared = HashSet<String>()
        for (t in a.tracks) {
            if (t.videoId in bTrackIds && seenShared.add(t.videoId)) {
                sharedTracks.add(BlendedTrack(seed = t, owner = BlendOwner.BOTH))
            }
        }

        val aArtistMap = LinkedHashMap<String, String>()
        for (ar in a.artists) aArtistMap[normArtist(ar.name)] = ar.name
        for (t in a.tracks) {
            val k = normArtist(t.artist)
            if (k.isNotBlank() && k !in aArtistMap) {
                aArtistMap[k] = leadArtist(t.artist)
            }
        }

        val bArtistKeys = HashSet<String>()
        for (ar in b.artists) bArtistKeys.add(normArtist(ar.name))
        for (t in b.tracks) bArtistKeys.add(normArtist(t.artist))

        val sharedArtists = aArtistMap.entries
            .filter { (k, display) -> k in bArtistKeys && !display.equals("Unknown Artist", ignoreCase = true) }
            .map { it.value }

        val uniqueA = a.tracks.filter { it.videoId !in bTrackIds }.map { BlendedTrack(it, BlendOwner.A) }
        val uniqueB = b.tracks.filter { it.videoId !in aTrackIds }.map { BlendedTrack(it, BlendOwner.B) }

        val mixed = mutableListOf<BlendedTrack>()
        val usedIds = HashSet<String>()
        fun pushUnique(item: BlendedTrack?) {
            if (item == null) return
            if (usedIds.add(item.seed.videoId)) mixed.add(item)
        }

        var ia = 0
        var ib = 0
        var isIdx = 0
        while (mixed.size < 40 && (ia < uniqueA.size || ib < uniqueB.size || isIdx < sharedTracks.size)) {
            if (ia < uniqueA.size) pushUnique(uniqueA[ia++])
            if (ib < uniqueB.size) pushUnique(uniqueB[ib++])
            if (isIdx < sharedTracks.size) pushUnique(sharedTracks[isIdx++])
            if (ia < uniqueA.size) pushUnique(uniqueA[ia++])
            if (ib < uniqueB.size) pushUnique(uniqueB[ib++])
        }

        val minTracks = max(1, min(a.tracks.size, b.tracks.size))
        val minArtists = max(1, min(aArtistMap.size, bArtistKeys.size))
        val trackRatio = min(1.0, sharedTracks.size.toDouble() / minTracks)
        val artistRatio = min(1.0, sharedArtists.size.toDouble() / minArtists)
        val rawScore = 42 + (trackRatio * 34.0 + artistRatio * 23.0).roundToInt()
        val matchPercent = rawScore.coerceIn(38, 99)

        val resolvedId = blendId
            ?: roomCode?.let { "room_$it" }
            ?: ("blend_" + listOf(a.id, b.id).sorted().joinToString("_"))
        return SavedBlend(
            id = resolvedId,
            roomCode = roomCode,
            title = "${a.name} + ${b.name}",
            profileA = a,
            profileB = b,
            matchPercent = matchPercent,
            sharedArtists = sharedArtists.take(6),
            tracks = mixed,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun upsertBlend(context: Context, blend: SavedBlend) {
        ensureLoaded(context)
        val next = listOf(blend) + _blends.value.filterNot { it.id == blend.id }
        _blends.value = next
        persistBlends(context, next)
    }

    fun deleteBlend(context: Context, id: String) {
        ensureLoaded(context)
        val next = _blends.value.filterNot { it.id == id }
        _blends.value = next
        persistBlends(context, next)
    }

    fun upsertPending(context: Context, pending: PendingBlend) {
        ensureLoaded(context)
        val next = (listOf(pending) + _pendingBlends.value.filterNot { it.code == pending.code }).take(10)
        _pendingBlends.value = next
        persistPending(context, next)
    }

    fun removePending(context: Context, code: String) {
        ensureLoaded(context)
        val clean = code.trim().uppercase(Locale.US)
        val next = _pendingBlends.value.filterNot { it.code == clean }
        _pendingBlends.value = next
        persistPending(context, next)
    }

    fun buildRoomUrl(code: String): String =
        "$WEB_ORIGIN/blend?code=${code.trim().uppercase(Locale.US)}"

    fun buildWebUrl(payload: BlendPayloadV1): String =
        "$WEB_ORIGIN/blend#${encodePayload(payload)}"

    fun encodePayload(payload: BlendPayloadV1): String {
        val compact = payload.copy(
            a = payload.a.copy(tracks = payload.a.tracks.take(20), artists = payload.a.artists.take(10)),
            b = payload.b?.copy(tracks = payload.b.tracks.take(20), artists = payload.b.artists.take(10)),
        )
        val json = payloadToJson(compact).toString().toByteArray(StandardCharsets.UTF_8)
        return Base64.encodeToString(json, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun decodePayload(raw: String): BlendPayloadV1? = runCatching {
        val token = raw.trim().removePrefix("#")
        if (token.isBlank()) return@runCatching null
        val bytes = Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val obj = JSONObject(String(bytes, StandardCharsets.UTF_8))
        if (obj.optInt("v", 0) != 1) return@runCatching null
        val kind = obj.optString("kind", "")
        if (kind != "invite" && kind != "merged") return@runCatching null
        val aObj = obj.optJSONObject("a") ?: return@runCatching null
        val a = parseProfile(aObj) ?: return@runCatching null
        val b = obj.optJSONObject("b")?.let(::parseProfile)
        val blendId = obj.optString("blendId", "").ifBlank { "blend_${System.currentTimeMillis()}" }
        BlendPayloadV1(v = 1, kind = kind, blendId = blendId, a = a, b = b)
    }.getOrNull()

    fun parseInput(raw: String?): ParsedBlendInput? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return null

        if (Regex("^[A-Za-z0-9]{6}$").matches(text)) {
            return ParsedBlendInput.Room(text.uppercase(Locale.US))
        }

        val urlToken = Regex("""(?:https?://|zen://)\S+""").find(text)?.value ?: text
        val hashIdx = urlToken.indexOf('#')
        if (hashIdx != -1) {
            decodePayload(urlToken.substring(hashIdx + 1))?.let { return ParsedBlendInput.Payload(it) }
        }
        runCatching {
            val uri = URI(urlToken)
            val pathMatch = Regex("""/blend/([A-Za-z0-9]{6})$""").find(uri.path.orEmpty())
            if (pathMatch != null) {
                return ParsedBlendInput.Room(pathMatch.groupValues[1].uppercase(Locale.US))
            }
            val query = uri.rawQuery.orEmpty()
            for (pair in query.split('&')) {
                val idx = pair.indexOf('=')
                if (idx <= 0) continue
                val k = pair.substring(0, idx)
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                if (k == "code" && Regex("^[A-Za-z0-9]{6}$").matches(v.trim())) {
                    return ParsedBlendInput.Room(v.trim().uppercase(Locale.US))
                }
                if (k == "data" || k == "b") {
                    decodePayload(v)?.let { return ParsedBlendInput.Payload(it) }
                }
            }
        }
        return decodePayload(urlToken)?.let { ParsedBlendInput.Payload(it) }
    }

    private fun persistBlends(context: Context, list: List<SavedBlend>) {
        val arr = JSONArray()
        list.forEach { arr.put(savedBlendToJson(it)) }
        prefs(context).edit().putString(KEY_SAVED, arr.toString()).apply()
    }

    private fun persistPending(context: Context, list: List<PendingBlend>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("code", p.code)
                put("shareUrl", p.shareUrl)
                put("profileA", profileToJson(p.profileA))
                put("createdAt", p.createdAt)
            })
        }
        prefs(context).edit().putString(KEY_PENDING, arr.toString()).apply()
    }

    private fun parsePendingBlend(obj: JSONObject): PendingBlend? {
        val code = obj.optString("code", "").takeIf { it.length == 6 } ?: return null
        val url = obj.optString("shareUrl", "").ifBlank { buildRoomUrl(code) }
        val a = obj.optJSONObject("profileA")?.let(::parseProfile) ?: return null
        return PendingBlend(
            code = code,
            shareUrl = url,
            profileA = a,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun payloadToJson(p: BlendPayloadV1): JSONObject = JSONObject().apply {
        put("v", p.v)
        put("kind", p.kind)
        put("blendId", p.blendId)
        put("a", profileToJson(p.a))
        if (p.b != null) put("b", profileToJson(p.b))
    }

    private fun profileToJson(p: BlendProfile): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("updatedAt", p.updatedAt)
        put("tracks", JSONArray().apply {
            p.tracks.forEach { t ->
                put(JSONObject().apply {
                    put("videoId", t.videoId)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("artworkUrl", t.artworkUrl ?: JSONObject.NULL)
                    if (t.durationSec != null) put("durationSec", t.durationSec)
                })
            }
        })
        put("artists", JSONArray().apply {
            p.artists.forEach { a ->
                put(JSONObject().apply {
                    put("name", a.name)
                    put("weight", a.weight)
                })
            }
        })
    }

    private fun parseProfile(obj: JSONObject): BlendProfile? {
        val id = obj.optString("id", "").ifBlank { "u_peer" }
        val name = obj.optString("name", "").ifBlank { "Friend" }
        val tracksArr = obj.optJSONArray("tracks") ?: return null
        val tracks = buildList {
            for (i in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(i) ?: continue
                val vid = t.optString("videoId", "")
                val title = t.optString("title", "")
                if (vid.isBlank() || title.isBlank()) continue
                val art = t.optString("artworkUrl", "").takeIf { it.isNotBlank() && it != "null" }
                val dur = if (t.has("durationSec") && !t.isNull("durationSec")) t.optInt("durationSec") else null
                add(
                    BlendTrackSeed(
                        videoId = vid,
                        title = title,
                        artist = t.optString("artist", "Unknown Artist"),
                        artworkUrl = art,
                        durationSec = dur,
                    )
                )
            }
        }
        val artistsArr = obj.optJSONArray("artists")
        val artists = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val a = artistsArr.optJSONObject(i) ?: continue
                    val aName = a.optString("name", "")
                    if (aName.isNotBlank()) add(BlendArtistSeed(aName, a.optInt("weight", 1)))
                }
            }
        }
        return BlendProfile(
            id = id,
            name = name,
            tracks = tracks,
            artists = artists,
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun savedBlendToJson(b: SavedBlend): JSONObject = JSONObject().apply {
        put("id", b.id)
        if (!b.roomCode.isNullOrBlank()) put("roomCode", b.roomCode)
        put("title", b.title)
        put("profileA", profileToJson(b.profileA))
        put("profileB", profileToJson(b.profileB))
        put("matchPercent", b.matchPercent)
        put("updatedAt", b.updatedAt)
        put("sharedArtists", JSONArray().apply { b.sharedArtists.forEach(::put) })
        put("tracks", JSONArray().apply {
            b.tracks.forEach { bt ->
                put(JSONObject().apply {
                    put("videoId", bt.seed.videoId)
                    put("title", bt.seed.title)
                    put("artist", bt.seed.artist)
                    put("artworkUrl", bt.seed.artworkUrl ?: JSONObject.NULL)
                    if (bt.seed.durationSec != null) put("durationSec", bt.seed.durationSec)
                    put("owner", bt.owner.wire)
                })
            }
        })
    }

    private fun parseSavedBlend(obj: JSONObject): SavedBlend? {
        val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: return null
        val roomCode = obj.optString("roomCode", "").takeIf { it.isNotBlank() }
        val title = obj.optString("title", "").takeIf { it.isNotBlank() } ?: return null
        val a = obj.optJSONObject("profileA")?.let(::parseProfile) ?: return null
        val b = obj.optJSONObject("profileB")?.let(::parseProfile) ?: return null
        val sharedArr = obj.optJSONArray("sharedArtists")
        val shared = buildList {
            if (sharedArr != null) {
                for (i in 0 until sharedArr.length()) {
                    sharedArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
        val tracks = buildList {
            for (i in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(i) ?: continue
                val vid = t.optString("videoId", "")
                val tTitle = t.optString("title", "")
                if (vid.isBlank() || tTitle.isBlank()) continue
                val art = t.optString("artworkUrl", "").takeIf { it.isNotBlank() && it != "null" }
                val dur = if (t.has("durationSec") && !t.isNull("durationSec")) t.optInt("durationSec") else null
                add(
                    BlendedTrack(
                        seed = BlendTrackSeed(
                            videoId = vid,
                            title = tTitle,
                            artist = t.optString("artist", "Unknown Artist"),
                            artworkUrl = art,
                            durationSec = dur,
                        ),
                        owner = BlendOwner.fromWire(t.optString("owner", "a")),
                    )
                )
            }
        }
        return SavedBlend(
            id = id,
            roomCode = roomCode,
            title = title,
            profileA = a,
            profileB = b,
            matchPercent = obj.optInt("matchPercent", 75),
            sharedArtists = shared,
            tracks = tracks,
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun leadArtist(raw: String): String =
        raw.split(',', '&', '•').firstOrNull()?.trim().orEmpty().ifBlank { raw.trim() }

    private fun normArtist(raw: String): String =
        leadArtist(raw).lowercase(Locale.ROOT)

    private fun parseDurationSec(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        val parts = text.trim().split(':').mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }
}
