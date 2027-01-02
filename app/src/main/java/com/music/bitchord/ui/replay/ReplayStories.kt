package com.music.bitchord.ui.replay

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.annotation.OptIn as MediaOptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.data.stats.TrackReleaseYears
import com.music.bitchord.data.stats.computeListeningAge
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.replay.year.BestParts
import com.music.bitchord.ui.replay.year.ReplayYear
import kotlinx.coroutines.Job
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.draw.clipToBounds

/**
 * Silent background prefetcher that resolves and caches the opening ~1.5 MB of each
 * Replay song into [AudioCache] while the user browses Replay. Uses an unbounded
 * [DataSpec] matching ExoPlayer's own requests so SimpleCache stores full metadata
 * and subsequent seeks into the chorus hit disk cache immediately.
 */
internal object ReplayAudioPrefetcher {
    private const val PREFETCH_BYTES = 1_536L * 1024L
    private const val MIN_CACHED_BYTES = 32L * 1024L
    private const val MAX_TRACKS_PER_BATCH = 16

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(3)
    private val warmed = ConcurrentHashMap.newKeySet<String>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun warmSongs(
        songs: List<Song>,
        skipVideoId: String? = null,
        initialDelayMs: Long = 0L,
    ) {
        val targets = songs
            .asSequence()
            .filter { s ->
                val id = s.videoId
                id.isNotBlank() &&
                    id != skipVideoId &&
                    !id.startsWith("content://") &&
                    !id.startsWith("file://") &&
                    BestParts.isYouTubeId(id) &&
                    id !in warmed
            }
            .distinctBy { it.videoId }
            .take(MAX_TRACKS_PER_BATCH)
            .toList()
        if (targets.isEmpty()) return

        scope.launch {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            targets.forEach { song ->
                val id = song.videoId
                if (id in warmed || !inFlight.add(id)) return@forEach
                launch {
                    try {
                        gate.withPermit {
                            prefetchSingle(id)
                        }
                    } finally {
                        inFlight.remove(id)
                    }
                }
            }
        }
    }

    @MediaOptIn(UnstableApi::class)
    private suspend fun prefetchSingle(videoId: String) {
        val (factory, uri) = AudioCache.opusShareSource(videoId) ?: return
        val ds = factory.createDataSource()
        try {
            val spec = DataSpec.Builder()
                .setUri(uri)
                .build()
            ds.open(spec)
            val buffer = ByteArray(32 * 1024)
            var total = 0L
            while (total < PREFETCH_BYTES && currentCoroutineContext().isActive) {
                val read = ds.read(buffer, 0, buffer.size)
                if (read <= 0) break
                total += read
            }
            if (total >= MIN_CACHED_BYTES) {
                warmed.add(videoId)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal: ExoPlayer will stream directly if background prefetch missed.
        } finally {
            runCatching { ds.close() }
        }
    }
}

/**
 * 4-deck LRU ExoPlayer pool for zero-latency Replay story audio.
 *
 * Keeps the active track playing on 1 live deck while up to 3 neighboring tracks
 * (next carousel cards + upcoming vertical slides + previous slide) sit already
 * resolved, seeked to their preview start, and buffered in [Player.STATE_READY].
 * Switching to any primed track begins audio in <15 ms with a crisp crossfade.
 */
@MediaOptIn(UnstableApi::class)
internal class ReplayClipPool(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    class Clip(val key: String, val startMs: Long, val source: () -> MediaSource)

    private class Deck(val player: ExoPlayer) {
        var key: String? = null
        var fade: Job? = null
        var token: Long = 0L
        var lastUsed: Long = 0L
        var fadingOut: Boolean = false
    }

    private val decks = Array(POOL_SIZE) {
        val p = newPlayer()
        val d = Deck(p)
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                d.key = null
            }
        })
        d
    }

    private var liveIdx: Int = -1
    private var useClock: Long = 0L
    private var held: Boolean = false
    private var released: Boolean = false

    var muted: Boolean = false
        set(value) {
            field = value
            val live = decks.getOrNull(liveIdx) ?: return
            if (live.key != null) fade(live, if (value) 0f else 1f, MUTE_FADE_MS)
        }

    private fun newPlayer(): ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            false,
        )
        repeatMode = Player.REPEAT_MODE_ONE
        volume = 0f
    }

    fun clipFor(song: Song, startMs: Long): Clip? {
        val id = song.videoId
        val key = "$id@$startMs"
        if (id.startsWith("content://") || id.startsWith("file://")) {
            return Clip(key, startMs) {
                DefaultMediaSourceFactory(context).createMediaSource(MediaItem.fromUri(Uri.parse(id)))
            }
        }
        if (!BestParts.isYouTubeId(id)) return null
        val (factory, uri) = AudioCache.opusShareSource(id) ?: return null
        return Clip(key, startMs) {
            DefaultMediaSourceFactory(factory).createMediaSource(MediaItem.fromUri(uri))
        }
    }

    /** Plays [clip] immediately — instant zero-wait start if already warm in the 4-deck pool. */
    fun play(clip: Clip?) {
        if (released) return
        val current = decks.getOrNull(liveIdx)
        if (clip != null && current != null && current.key == clip.key) {
            current.fade?.cancel()
            current.fadingOut = false
            current.token++
            current.lastUsed = ++useClock
            val state = current.player.playbackState
            if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
                prepareDeck(current, clip)
            }
            if (!held) current.player.play()
            fadeWhenReady(current, if (muted) 0f else 1f, FADE_IN_MS)
            return
        }

        if (current != null) {
            fadeOutToStandby(current, FADE_OUT_MS)
        }
        if (clip == null) {
            liveIdx = -1
            return
        }

        // Hit warm deck if already prepared, else pick the least-recently-used non-live deck
        val existingIdx = decks.indexOfFirst { it.key == clip.key }
        val targetIdx = if (existingIdx >= 0) existingIdx else pickStandbyDeckIndex(avoidKeys = emptySet())
        val target = decks[targetIdx]
        target.fade?.cancel()
        target.fadingOut = false
        val needsLoad = target.key != clip.key ||
            target.player.playbackState == Player.STATE_IDLE ||
            target.player.playbackState == Player.STATE_ENDED
        if (needsLoad) {
            prepareDeck(target, clip)
        } else {
            target.token++
        }
        liveIdx = targetIdx
        target.lastUsed = ++useClock
        target.player.volume = 0f
        if (!held) target.player.play()
        fadeWhenReady(target, if (muted) 0f else 1f, FADE_IN_MS)
    }

    /** Pre-buffers up to 3 upcoming/neighboring clips into standby decks in parallel. */
    fun primeAll(clips: List<Clip>) {
        if (released || clips.isEmpty()) return
        val unique = clips.distinctBy { it.key }.take(POOL_SIZE - 1)
        val keepKeys = buildSet {
            decks.getOrNull(liveIdx)?.key?.let(::add)
            unique.forEach { add(it.key) }
        }
        unique.forEach { clip ->
            val already = decks.firstOrNull {
                it.key == clip.key &&
                    it.player.playbackState != Player.STATE_IDLE &&
                    it.player.playbackState != Player.STATE_ENDED
            }
            if (already != null) return@forEach
            val idx = pickStandbyDeckIndex(avoidKeys = keepKeys)
            val deck = decks[idx]
            if (idx == liveIdx || deck.fadingOut) return@forEach
            prepareDeck(deck, clip)
            deck.lastUsed = ++useClock
        }
    }

    fun hold(holding: Boolean) {
        if (released || held == holding) return
        held = holding
        val live = decks.getOrNull(liveIdx) ?: return
        if (live.key == null) return
        if (holding) {
            live.player.pause()
        } else {
            live.player.play()
            if (!muted && live.player.volume < 0.99f) {
                fadeWhenReady(live, 1f, MUTE_FADE_MS)
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        val after = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        decks.forEach { deck ->
            deck.fade?.cancel()
            deck.token++
            val player = deck.player
            if (!player.isPlaying) {
                player.release()
                return@forEach
            }
            after.launch {
                try {
                    ramp(player, 0f, FADE_OUT_MS)
                } finally {
                    player.release()
                }
            }
        }
    }

    private fun pickStandbyDeckIndex(avoidKeys: Set<String>): Int {
        // Prefer an idle/empty non-live deck first
        decks.indices.firstOrNull { it != liveIdx && !decks[it].fadingOut && decks[it].key == null }
            ?.let { return it }
        // Next prefer LRU non-live, non-fading deck whose key isn't in avoidKeys
        decks.indices
            .filter { it != liveIdx && !decks[it].fadingOut && decks[it].key !in avoidKeys }
            .minByOrNull { decks[it].lastUsed }
            ?.let { return it }
        // Fallback: any non-live deck with oldest lastUsed
        return decks.indices
            .filter { it != liveIdx }
            .minByOrNull { decks[it].lastUsed }
            ?: 0
    }

    private fun prepareDeck(deck: Deck, clip: Clip) {
        deck.fade?.cancel()
        deck.fadingOut = false
        deck.token++
        deck.player.playWhenReady = false
        deck.player.stop()
        deck.player.clearMediaItems()
        deck.player.volume = 0f
        deck.player.setMediaSource(clip.source(), clip.startMs)
        deck.player.prepare()
        deck.key = clip.key
    }

    /**
     * Fades the outgoing deck to silence and pauses it WITHOUT destroying its buffer,
     * so swiping back to the previous slide/card resumes instantaneously!
     */
    private fun fadeOutToStandby(deck: Deck, millis: Long) {
        if (deck.key == null) return
        deck.fade?.cancel()
        deck.fadingOut = true
        val myToken = ++deck.token
        deck.fade = scope.launch {
            ramp(deck.player, 0f, millis)
            if (deck.token != myToken || decks.getOrNull(liveIdx) === deck) return@launch
            deck.player.pause()
            deck.fadingOut = false
        }
    }

    private fun fade(deck: Deck, to: Float, millis: Long) {
        deck.fade?.cancel()
        val myToken = deck.token
        deck.fade = scope.launch {
            if (deck.token != myToken) return@launch
            ramp(deck.player, to, millis)
        }
    }

    private fun fadeWhenReady(deck: Deck, to: Float, millis: Long) {
        deck.fade?.cancel()
        val myToken = deck.token
        deck.fade = scope.launch {
            if (to <= 0f) {
                deck.player.volume = 0f
                return@launch
            }
            var waited = 0L
            while (
                !released &&
                deck.token == myToken &&
                decks.getOrNull(liveIdx) === deck &&
                deck.player.playbackState == Player.STATE_BUFFERING &&
                waited < READY_WAIT_CAP_MS
            ) {
                delay(16L)
                waited += 16L
            }
            if (released || deck.token != myToken || decks.getOrNull(liveIdx) !== deck) return@launch
            ramp(deck.player, if (muted) 0f else to, millis)
        }
    }

    private suspend fun ramp(player: ExoPlayer, to: Float, millis: Long) {
        val from = player.volume
        val steps = (millis / STEP_MS).coerceAtLeast(1)
        for (i in 1..steps) {
            delay(STEP_MS)
            val t = i.toFloat() / steps
            val eased = if (to > from) kotlin.math.sqrt(t) else t * t
            player.volume = from + (to - from) * eased
        }
        player.volume = to
    }

    private companion object {
        const val POOL_SIZE = 4
        const val FADE_IN_MS = 160L
        const val FADE_OUT_MS = 180L
        const val MUTE_FADE_MS = 140L
        const val READY_WAIT_CAP_MS = 3_500L
        const val STEP_MS = 16L
    }
}

/**
 * Full-screen Twilight v26 vertical-scroll Replay experience driven by whichever
 * period or historical year was selected on [ReplayScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayStories(
    summary: ReplaySummary,
    start: ReplayStoryPage,
    onClose: () -> Unit,
    onShare: (ReplayStoryPage) -> Unit,
    paused: Boolean = false,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    remember(summary) { ReplayYtArtFallback.register(summary) }
    val localizedLabel = remember(summary) { summary.localizedLabel(context) }
    val labels = remember(summary, localizedLabel) { periodLabelsFor(summary, localizedLabel) }
    val slides = remember(summary) { buildDeckSlides(summary) }
    val initialIdx = remember(slides, start) { initialSlideIndexFor(slides, start) }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { slides.size })

    var activeArtistIdx by remember(summary) { mutableIntStateOf(0) }
    var activeSongIdx by remember(summary) { mutableIntStateOf(0) }
    var activeAlbumIdx by remember(summary) { mutableIntStateOf(0) }
    var activeGenreIdx by remember(summary) { mutableIntStateOf(0) }
    var replaySeed by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var hudHidden by remember { mutableStateOf(false) }
    var showTop20 by remember { mutableStateOf(false) }
    var previewOverride by remember { mutableStateOf<Pair<Song?, String?>?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val hidden = !lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    // True immersive fullscreen: hide both status bar and navigation bar while Replay is open
    DisposableEffect(view) {
        val window = view.context.findActivityWindow()
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevBehavior = controller?.systemBarsBehavior
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                if (prevBehavior != null) controller.systemBarsBehavior = prevBehavior
            }
        }
    }

    LaunchedEffect(hidden, paused, showTop20) {
        if (!hidden && !paused && !showTop20) {
            val window = view.context.findActivityWindow()
            window?.let {
                val controller = WindowCompat.getInsetsController(it, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val clipPlayer = remember { ReplayClipPool(context.applicationContext, scope) }
    DisposableEffect(clipPlayer) { onDispose { clipPlayer.release() } }
    LaunchedEffect(muted) { clipPlayer.muted = muted }
    LaunchedEffect(paused, hidden, showTop20) { clipPlayer.hold(paused || hidden) }

    val currentIdx = pagerState.currentPage.coerceIn(0, slides.lastIndex)
    val settledIdx = pagerState.settledPage.coerceIn(0, slides.lastIndex)

    // Silently reset each slide's active sub-selection once the user has settled on another slide
    LaunchedEffect(settledIdx) {
        val settled = slides[settledIdx]
        if (settled !is DeckSlide.TopArtistsCards && activeArtistIdx != 0) activeArtistIdx = 0
        if (settled !is DeckSlide.SongRevealCarousel && activeSongIdx != 0) activeSongIdx = 0
        if (settled !is DeckSlide.AlbumRevealCarousel && activeAlbumIdx != 0) activeAlbumIdx = 0
        if (settled !is DeckSlide.TopGenres && activeGenreIdx != 0) activeGenreIdx = 0
    }
    val currentSlide = slides[currentIdx]

    // Auto-hide HUD briefly whenever an entrance/reveal animation plays
    LaunchedEffect(currentIdx, replaySeed) {
        previewOverride = null
        val hideMs = when (slides[currentIdx]) {
            DeckSlide.ListeningTime -> 880L
            DeckSlide.SongRevealCarousel -> 2_250L
            DeckSlide.TopSongsList -> 520L
            DeckSlide.AlbumRevealCarousel -> 620L
            DeckSlide.TopAlbumsList -> 560L
            DeckSlide.TopGenres -> 500L
            DeckSlide.ListeningRhythm -> 780L
            DeckSlide.ListeningAge -> 680L
            else -> 0L
        }
        if (hideMs > 0L) {
            hudHidden = true
            delay(hideMs)
            hudHidden = false
        } else {
            hudHidden = false
        }
    }

    val yearRevision by TrackReleaseYears.revision.collectAsState()
    LaunchedEffect(summary) {
        TrackReleaseYears.ensureInit(context)
        TrackReleaseYears.noticeAll(summary.songs.take(25).map { it.song })
    }
    val ageProfile = remember(summary, yearRevision) { computeListeningAge(summary) }
    val resolvedGenres = remember(summary) { resolvedGenresFor(summary) }

    // Pre-warm all Replay audio tracks + mosaic cover bitmaps silently in the background
    LaunchedEffect(summary) {
        val deckQueue = buildList {
            summary.songs.take(5).forEach { add(it.song) }
            summary.artists.take(5).forEach { ar ->
                ReplayYear.topSongBy(summary.songs, ar.title, emptySet())?.let(::add)
            }
            summary.albums.take(5).forEach { al ->
                summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }
                    ?.song?.let(::add)
            }
            ageProfile?.peakEraSong?.let(::add)
        }
        val firstId = summary.songs.firstOrNull()?.song?.videoId
        ReplayAudioPrefetcher.warmSongs(
            songs = deckQueue,
            skipVideoId = firstId,
            initialDelayMs = 150L,
        )
        MosaicTileCache.warm(context, summary)
        ReplayLyricsCache.warmSongs(context, summary.songs.take(3).map { it.song })
    }

    fun songAndArtFor(slide: DeckSlide): Pair<Song?, String?> {
        val topSong = summary.songs.firstOrNull()?.song
        return when (slide) {
            DeckSlide.Welcome -> topSong to (topSong?.thumbnailUrl ?: summary.artists.firstOrNull()?.artworkUrl)
            DeckSlide.ListeningTime -> topSong to (summary.artists.firstOrNull()?.artworkUrl ?: topSong?.thumbnailUrl)
            DeckSlide.TopArtistsCards -> {
                val artist = summary.artists.getOrNull(activeArtistIdx)
                val byArtist = artist?.let { ar ->
                    ar.browseId?.let { bid ->
                        summary.songs.firstOrNull { it.song.artistId == bid }?.song
                    } ?: ReplayYear.topSongBy(summary.songs, ar.title, emptySet())
                } ?: topSong
                byArtist to (artist?.artworkUrl ?: byArtist?.thumbnailUrl)
            }
            DeckSlide.SongRevealCarousel -> {
                val s = summary.songs.getOrNull(activeSongIdx)?.song ?: topSong
                s to s?.thumbnailUrl
            }
            DeckSlide.TopSongsList -> topSong to topSong?.thumbnailUrl
            DeckSlide.AlbumRevealCarousel -> {
                val album = summary.albums.getOrNull(activeAlbumIdx)
                val track = album?.let { al ->
                    summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                } ?: topSong
                track to (album?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.TopAlbumsList -> {
                val album = summary.albums.firstOrNull()
                val track = album?.let { al ->
                    summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                } ?: topSong
                track to (album?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.TopGenres -> {
                val genre = resolvedGenres.getOrNull(activeGenreIdx)?.title
                val artistForGenre = genre?.let { g ->
                    summary.artists.firstOrNull { g in ArtistFacts.genresFor(it.title) }
                }
                val track = artistForGenre?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) } ?: topSong
                track to (artistForGenre?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.ListeningRhythm -> topSong to (summary.albums.firstOrNull()?.artworkUrl ?: topSong?.thumbnailUrl)
            DeckSlide.ListeningAge -> {
                val eraSong = ageProfile?.peakEraSong ?: topSong
                eraSong to (eraSong?.thumbnailUrl ?: topSong?.thumbnailUrl)
            }
            DeckSlide.SummaryPoster -> topSong to topSong?.thumbnailUrl
        }
    }

    val slideSongAndArt = remember(
        summary, resolvedGenres, ageProfile, currentSlide,
        activeArtistIdx, activeSongIdx, activeAlbumIdx, activeGenreIdx,
    ) {
        songAndArtFor(currentSlide)
    }

    val activeSong = previewOverride?.first ?: slideSongAndArt.first

    // Gather up to 3 most-likely upcoming tracks (next horizontal carousel cards + next vertical slides)
    // so the 4-deck LRU pool keeps them STATE_READY before the user swipes!
    val standbySongs = remember(
        summary, resolvedGenres, ageProfile, currentIdx,
        activeArtistIdx, activeSongIdx, activeAlbumIdx, activeGenreIdx, activeSong?.videoId,
    ) {
        val candidates = ArrayList<Song>(5)
        when (currentSlide) {
            DeckSlide.TopArtistsCards -> {
                listOf(activeArtistIdx + 1, activeArtistIdx + 2, activeArtistIdx - 1).forEach { i ->
                    summary.artists.getOrNull(i)
                        ?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) }
                        ?.let(candidates::add)
                }
            }
            DeckSlide.SongRevealCarousel -> {
                listOf(activeSongIdx + 1, activeSongIdx + 2, activeSongIdx - 1).forEach { i ->
                    summary.songs.getOrNull(i)?.song?.let(candidates::add)
                }
            }
            DeckSlide.AlbumRevealCarousel -> {
                listOf(activeAlbumIdx + 1, activeAlbumIdx + 2, activeAlbumIdx - 1).forEach { i ->
                    summary.albums.getOrNull(i)?.let { al ->
                        summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }
                            ?.song?.let(candidates::add)
                    }
                }
            }
            DeckSlide.TopGenres -> {
                listOf(activeGenreIdx + 1, activeGenreIdx + 2).forEach { i ->
                    val g = resolvedGenres.getOrNull(i)?.title
                    val ar = g?.let { gn -> summary.artists.firstOrNull { gn in ArtistFacts.genresFor(it.title) } }
                    ar?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) }?.let(candidates::add)
                }
            }
            else -> Unit
        }
        slides.getOrNull(currentIdx + 1)?.let { songAndArtFor(it).first }?.let(candidates::add)
        slides.getOrNull(currentIdx + 2)?.let { songAndArtFor(it).first }?.let(candidates::add)
        candidates
            .filter { it.videoId != activeSong?.videoId }
            .distinctBy { it.videoId }
            .take(3)
    }

    // Play immediately on currentPage change (tiny 55ms debounce only avoids mid-fling churn,
    // eliminating the 450ms settledPage wait!). Prime all 3 standby tracks into the pool right after.
    LaunchedEffect(activeSong?.videoId, standbySongs.map { it.videoId }) {
        if (previewOverride == null && pagerState.isScrollInProgress) {
            delay(55L)
        }
        val song = activeSong
        if (song != null) {
            val clip = clipPlayer.clipFor(song, previewStartMs(song))
            clipPlayer.play(clip)
        }
        val standbyClips = standbySongs.mapNotNull { s ->
            clipPlayer.clipFor(s, previewStartMs(s))
        }
        clipPlayer.primeAll(standbyClips)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100E18)),
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val slide = slides[pageIdx]
            val isCurrent = pageIdx == pagerState.currentPage
            val isOffscreen = pageIdx != pagerState.currentPage && pageIdx != pagerState.settledPage
            Box(Modifier.fillMaxSize().clipToBounds()) {
            when (slide) {
                DeckSlide.Welcome -> WelcomeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onSelectSong = { song -> previewOverride = song to song.thumbnailUrl },
                    onContinue = {
                        if (slides.size > 1) {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    },
                )
                DeckSlide.ListeningTime -> ListeningTimeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onPreviewSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.TopArtistsCards -> TopArtistsCardsSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeArtistIdx,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onActiveIndexChange = { next ->
                        if (next != activeArtistIdx) {
                            activeArtistIdx = next
                            previewOverride = null
                        }
                    },
                    onTapArtist = { idx ->
                        val artist = summary.artists.getOrNull(idx)
                        val track = artist?.let { ar ->
                            ar.browseId?.let { bid ->
                                summary.songs.firstOrNull { it.song.artistId == bid }?.song
                            } ?: ReplayYear.topSongBy(summary.songs, ar.title, emptySet())
                        }
                        if (track != null) previewOverride = track to (artist.artworkUrl ?: track.thumbnailUrl)
                    },
                )
                DeckSlide.SongRevealCarousel -> SongRevealCarouselSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeSongIdx,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    replaySeed = replaySeed,
                    onActiveIndexChange = { next ->
                        if (next != activeSongIdx) {
                            activeSongIdx = next
                            previewOverride = null
                        }
                    },
                    onTapCover = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.TopSongsList -> TopSongsBillboardSlide(
                    summary = summary,
                    labels = labels,
                    muted = muted,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onTapSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.AlbumRevealCarousel -> AlbumFlipCarouselSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeAlbumIdx,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    replaySeed = replaySeed,
                    onActiveIndexChange = { next ->
                        if (next != activeAlbumIdx) {
                            activeAlbumIdx = next
                            previewOverride = null
                        }
                    },
                    onPreviewTrack = { song, art -> previewOverride = song to art },
                )
                DeckSlide.TopAlbumsList -> TopAlbumsCascadeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onPreviewAlbumTrack = { song, art -> previewOverride = song to art },
                )
                DeckSlide.TopGenres -> TopGenresSoundstageSlide(
                    summary = summary,
                    labels = labels,
                    activeGenreIndex = activeGenreIdx,
                    muted = muted,
                    isCurrent = isCurrent,
                    onSelectGenre = { idx ->
                        activeGenreIdx = idx
                        previewOverride = null
                    },
                )
                DeckSlide.ListeningRhythm -> ListeningRhythmSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                )
                DeckSlide.ListeningAge -> ListeningAgeSlide(
                    summary = summary,
                    labels = labels,
                    ageProfile = ageProfile,
                    isCurrent = isCurrent,
                    isOffscreen = isOffscreen,
                    onTapEraSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.SummaryPoster -> SummaryPosterSlide(
                    summary = summary,
                    labels = labels,
                    onPreviewSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
            }
            }
        }

        // Clean Borderless Top HUD (Zero liquid glass — auto-hides during animations)
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { -it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(260)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0xFF0A0910).copy(alpha = 0.62f),
                            0.62f to Color(0xFF0A0910).copy(alpha = 0.18f),
                            1.0f to Color.Transparent,
                        ),
                    )
                    .displayCutoutPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close Replay",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { muted = !muted }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    EqualizerBars(playing = !muted && activeSong != null)
                    Text(
                        text = buildAnnotatedString {
                            if (activeSong != null) {
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W600)) {
                                    append(activeSong.title)
                                }
                                if (activeSong.artist.isNotBlank()) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.62f), fontWeight = FontWeight.W400)) {
                                        append(" · ")
                                        append(activeSong.artist)
                                    }
                                }
                            } else {
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W600)) {
                                    append("Replay · ${labels.badgeLabel}")
                                }
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontSize = 12.5.sp,
                        letterSpacing = (-0.1).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { muted = !muted },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (muted) "Unmute" else "Mute",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // Fine Right Progress Thread (auto-hides during reveal animations)
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                slides.indices.forEach { idx ->
                    val active = idx == currentIdx
                    val dotHeight by animateDpAsState(
                        targetValue = if (active) 18.dp else 5.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "railDot",
                    )
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(dotHeight)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.24f))
                            .clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                    )
                }
            }
        }

        // Crisp Solid Bottom Action Bar (Zero liquid glass — auto-hides during animations)
        val isRevealSlide = currentSlide is DeckSlide.SongRevealCarousel || currentSlide is DeckSlide.AlbumRevealCarousel
        val isTopSongsSlide = currentSlide is DeckSlide.TopSongsList && summary.songs.size > 5
        val primaryLabel = when (currentSlide) {
            DeckSlide.Welcome -> "Begin"
            DeckSlide.SummaryPoster -> "Share Poster"
            else -> "Share"
        }

        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(260)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.42f to Color(0xFF0A0910).copy(alpha = 0.14f),
                            1.0f to Color(0xFF0A0910).copy(alpha = 0.62f),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .shadow(12.dp, RoundedCornerShape(999.dp), clip = false)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .clickable {
                            if (currentSlide is DeckSlide.Welcome && slides.size > 1) {
                                scope.launch { pagerState.animateScrollToPage(1) }
                            } else {
                                ReplayShareSelection.capture(
                                    slide = currentSlide,
                                    artistIndex = activeArtistIdx,
                                    songIndex = activeSongIdx,
                                    albumIndex = activeAlbumIdx,
                                    genreIndex = activeGenreIdx,
                                )
                                onShare(currentSlide.toStoryPage())
                            }
                        }
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (currentSlide !is DeckSlide.Welcome) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = null,
                            tint = Color(0xFF0B0A10),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = primaryLabel,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color(0xFF0B0A10),
                        maxLines = 1,
                    )
                }

                ContextSlotVisibility(isRevealSlide) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(10.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(Color(0xFF1C1B26))
                            .clickable { replaySeed++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Replay reveal",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                ContextSlotVisibility(isTopSongsSlide) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .shadow(10.dp, RoundedCornerShape(999.dp), clip = false)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF1C1B26))
                            .clickable { showTop20 = true }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Top ${summary.songs.size.coerceAtMost(20)}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 13.sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (showTop20) {
            ModalBottomSheet(
                onDismissRequest = { showTop20 = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF13121A),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                Top20SongsSheetContent(
                    summary = summary,
                    labels = labels,
                    onSelectSong = { song ->
                        previewOverride = song to song.thumbnailUrl
                        showTop20 = false
                    },
                    onClose = { showTop20 = false },
                )
            }
        }
    }
}

@Composable
private fun ContextSlotVisibility(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.84f),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.84f),
    ) {
        content()
    }
}

private fun android.content.Context.findActivityWindow(): Window? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}

private fun previewStartMs(song: Song): Long {
    val parts = song.durationText?.split(":")?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()
    val totalSec = when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> return 25_000L
    }
    return ((totalSec * 1000L) / 4L).coerceIn(0L, 35_000L)
}

// ── Shared Internal Helpers (Used by ReplayYearStories & ReplayYearSlides) ──

@Composable
internal fun StoryFrame(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val fitsByWidth = maxWidth / maxHeight < STORY_ASPECT
        Box(
            Modifier
                .then(if (fitsByWidth) Modifier.fillMaxWidth() else Modifier.fillMaxHeight())
                .aspectRatio(STORY_ASPECT),
        ) {
            content()
        }
    }
}

@Composable
internal fun Segment(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(2.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.28f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(2.5.dp)
                .background(Color.White),
        )
    }
}

internal object ReplayYtArtFallback {
    private val byUrl = ConcurrentHashMap<String, String>()
    private val byTitle = ConcurrentHashMap<String, String>()
    private val ytIdInUrl = Regex("/(?:vi|vi_webp)/([A-Za-z0-9_-]{11})/")

    fun register(summary: ReplaySummary) {
        summary.songs.forEach { ranked ->
            val id = ranked.song.videoId.trim()
            if (!BestParts.isYouTubeId(id)) return@forEach
            ranked.song.thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { byUrl[it] = id }
            ranked.song.title.trim().lowercase(java.util.Locale.ROOT)
                .takeIf { it.isNotEmpty() }?.let { byTitle.putIfAbsent(it, id) }
        }
        summary.albums.forEach { album ->
            val track = summary.songs.firstOrNull {
                it.song.albumName.equals(album.title, ignoreCase = true) &&
                    BestParts.isYouTubeId(it.song.videoId)
            }?.song ?: album.subtitle?.let { artist ->
                summary.songs.firstOrNull {
                    it.song.artist.contains(artist, ignoreCase = true) &&
                        BestParts.isYouTubeId(it.song.videoId)
                }?.song
            }
            val id = track?.videoId?.trim()?.takeIf { BestParts.isYouTubeId(it) } ?: return@forEach
            album.artworkUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { byUrl.putIfAbsent(it, id) }
            album.title.trim().lowercase(java.util.Locale.ROOT)
                .takeIf { it.isNotEmpty() }?.let { byTitle.putIfAbsent(it, id) }
        }
        summary.artists.forEach { artist ->
            val track = artist.browseId?.let { bid ->
                summary.songs.firstOrNull {
                    it.song.artistId == bid && BestParts.isYouTubeId(it.song.videoId)
                }?.song
            } ?: ReplayYear.topSongBy(summary.songs, artist.title, emptySet())
            val id = track?.videoId?.trim()?.takeIf { BestParts.isYouTubeId(it) } ?: return@forEach
            artist.artworkUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { byUrl.putIfAbsent(it, id) }
            artist.title.trim().lowercase(java.util.Locale.ROOT)
                .takeIf { it.isNotEmpty() }?.let { byTitle.putIfAbsent(it, id) }
        }
    }

    fun ytUrlsFor(url: String?, fallbackText: String, fallbackUrl: String? = null): List<String> {
        val u1 = url?.trim()?.takeIf { it.isNotEmpty() }
        val u2 = fallbackUrl?.trim()?.takeIf { it.isNotEmpty() }
        val titleKey = fallbackText.trim().lowercase(java.util.Locale.ROOT).takeIf { it.isNotEmpty() }
        val id = u1?.let { byUrl[it] }
            ?: u2?.let { byUrl[it] }
            ?: titleKey?.let { byTitle[it] }
            ?: u1?.let { ytIdInUrl.find(it)?.groupValues?.get(1) }
            ?: u2?.let { ytIdInUrl.find(it)?.groupValues?.get(1) }
            ?: return emptyList()
        return listOf(
            "https://i.ytimg.com/vi/$id/maxresdefault.jpg",
            "https://i.ytimg.com/vi/$id/hq720.jpg",
            "https://i.ytimg.com/vi/$id/mqdefault.jpg",
            "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        )
    }
}

@Composable
internal fun Cover(
    url: String?,
    fallbackText: String,
    size: Dp,
    shape: Shape,
    px: Int,
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    fallbackUrl: String? = null,
) {
    val base = modifier
        .size(size)
        .let { if (elevated) it.shadow(18.dp, shape, clip = false) else it }
        .clip(shape)
    val candidates = remember(url, fallbackUrl, fallbackText, px) {
        buildList {
            val primary = url?.trim()?.takeIf { it.isNotEmpty() }
            if (primary != null) {
                val resized = primary.artworkAt(px)
                add(resized)
                if (resized != primary) add(primary)
            }
            val secondary = fallbackUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (secondary != null && secondary != primary) {
                val resized = secondary.artworkAt(px)
                if (resized !in this) add(resized)
                if (secondary !in this) add(secondary)
            }
            ReplayYtArtFallback.ytUrlsFor(primary, fallbackText, secondary).forEach { yt ->
                if (yt !in this) add(yt)
            }
        }
    }
    var attempt by remember(candidates) { mutableIntStateOf(0) }
    val activeModel = candidates.getOrNull(attempt)
    when {
        activeModel != null -> AsyncImage(
            model = activeModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { attempt++ },
            modifier = base.background(Color(0xFF161520)),
        )
        fallbackText.isNotBlank() -> Box(base) { InitialTile(fallbackText, size, shape) }
        else -> Box(base.background(Color.White.copy(alpha = 0.10f)))
    }
}

internal fun MeshPalette.rotated(degrees: Float): MeshPalette {
    if (degrees == 0f) return this
    return MeshPalette(
        colors.map { color ->
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color.toArgb(), hsl)
            hsl[0] = (hsl[0] + degrees) % 360f
            Color(ColorUtils.HSLToColor(hsl))
        },
    )
}

internal val CHROME_HEIGHT = 96.dp
internal const val BACK_ZONE = 0.32f
private const val STORY_ASPECT = 9f / 16f
