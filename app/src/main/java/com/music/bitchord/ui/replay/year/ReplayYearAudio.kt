package com.music.bitchord.ui.replay.year

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.AudioCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Replay story soundtrack: two alternating ExoPlayer decks so the next slide's
 * clip can be pre-buffered before the user swipes, with generation-guarded fades
 * so rapid scrolling never cancels or silences the active track.
 *
 * Main thread only, like ExoPlayer.
 */
@OptIn(UnstableApi::class)
class YearClipPlayer(private val context: Context, private val scope: CoroutineScope) {

    /** A clip: what to read, and where to start. [key] identifies it across cards. */
    class Clip(val key: String, val startMs: Long, val source: () -> MediaSource)

    private class Deck(val player: ExoPlayer) {
        var key: String? = null
        var fade: Job? = null
        var primeJob: Job? = null
        var token: Long = 0L
    }

    private val decks = Array(2) { idx ->
        val p = newPlayer()
        val d = Deck(p)
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Clear cached key on stream failure so the next play() cleanly retries.
                d.key = null
            }
        })
        d
    }

    /** Which deck is the one being heard. */
    private var live = 0

    private var held = false

    private var released = false

    var muted: Boolean = false
        set(value) {
            field = value
            val deck = decks[live]
            if (deck.key != null) fade(deck, if (value) 0f else 1f, MUTE_FADE_MS)
        }

    private fun newPlayer(): ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            false,
        )
        // Loop preview clips seamlessly while the user reads or inspects a slide.
        repeatMode = Player.REPEAT_MODE_ONE
        volume = 0f
    }

    /**
     * [song]'s audio from [startMs], or null when there is none to read.
     */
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

    /** Loads [clip] on the waiting deck so [play] can start it with zero delay. */
    fun prime(clip: Clip?) {
        if (released || clip == null || decks[live].key == clip.key) return
        val deck = decks[1 - live]
        if (deck.key == clip.key && deck.player.playbackState != Player.STATE_IDLE) return
        deck.primeJob?.cancel()
        val fading = deck.fade
        val expectedDeck = deck
        deck.primeJob = scope.launch {
            fading?.join()
            if (released) return@launch
            if (decks[live] !== expectedDeck && expectedDeck.key != clip.key) {
                load(expectedDeck, clip)
            }
        }
    }

    /**
     * Fades the clip being heard out and [clip] in. Null fades to silence.
     * Safe against rapid scrolling: every deck carries a monotonic [Deck.token] so
     * an earlier slide's fade-out can never pause or wipe a deck that was reclaimed.
     */
    fun play(clip: Clip?) {
        if (released) return
        val current = decks[live]
        if (clip != null && current.key == clip.key) {
            current.primeJob?.cancel()
            current.fade?.cancel()
            current.token++
            val state = current.player.playbackState
            if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
                load(current, clip)
            }
            if (!held) current.player.play()
            fadeWhenReady(current, if (muted) 0f else 1f, FADE_IN_MS)
            return
        }

        stop(current, FADE_OUT_MS)
        if (clip == null) return

        val next = decks[1 - live]
        next.primeJob?.cancel()
        next.fade?.cancel()
        val needsLoad = next.key != clip.key ||
            next.player.playbackState == Player.STATE_IDLE ||
            next.player.playbackState == Player.STATE_ENDED
        if (needsLoad) {
            load(next, clip)
        } else {
            next.token++
        }
        live = 1 - live
        next.player.volume = 0f
        if (!held) next.player.play()
        fadeWhenReady(next, if (muted) 0f else 1f, FADE_IN_MS)
    }

    /** A finger is on the card, or the share sheet is up: everything holds. */
    fun hold(holding: Boolean) {
        if (released || held == holding) return
        held = holding
        val deck = decks[live]
        if (deck.key == null) return
        if (holding) {
            deck.player.pause()
        } else {
            deck.player.play()
            if (!muted && deck.player.volume < 0.99f) {
                fadeWhenReady(deck, 1f, MUTE_FADE_MS)
            }
        }
    }

    /**
     * Fades out and lets go of both players on an independent scope so closing
     * the screen never leaks a playing ExoPlayer.
     */
    fun release() {
        if (released) return
        released = true
        val after = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        decks.forEach { deck ->
            deck.primeJob?.cancel()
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

    private fun load(deck: Deck, clip: Clip) {
        deck.primeJob?.cancel()
        deck.fade?.cancel()
        deck.token++
        deck.player.playWhenReady = false
        deck.player.stop()
        deck.player.clearMediaItems()
        deck.player.volume = 0f
        deck.player.setMediaSource(clip.source(), clip.startMs)
        deck.player.prepare()
        deck.key = clip.key
    }

    private fun stop(deck: Deck, millis: Long) {
        deck.primeJob?.cancel()
        if (deck.key == null) return
        deck.fade?.cancel()
        val myToken = ++deck.token
        deck.fade = scope.launch {
            ramp(deck.player, 0f, millis)
            if (deck.token != myToken || decks[live] === deck) return@launch
            deck.player.pause()
            deck.player.stop()
            deck.key = null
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

    /**
     * Waits briefly for ExoPlayer to finish buffering before ramping volume up,
     * so uncached tracks fade in smoothly as audio begins rather than spending
     * the whole fade window in silence.
     */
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
                decks[live] === deck &&
                deck.player.playbackState == Player.STATE_BUFFERING &&
                waited < READY_WAIT_CAP_MS
            ) {
                delay(24L)
                waited += 24L
            }
            if (released || deck.token != myToken || decks[live] !== deck) return@launch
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
        const val FADE_IN_MS = 380L
        const val FADE_OUT_MS = 320L
        const val MUTE_FADE_MS = 180L
        const val READY_WAIT_CAP_MS = 3_500L
        const val STEP_MS = 16L
    }
}
