package com.music.bitchord.data.discord

import android.content.Context
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.youTubeThumbnailFallback
import java.net.URLEncoder

class DiscordRPC(val context: Context, token: String) {
    suspend fun updateSong(
        song: Song, currentPlaybackTimeMillis: Long, durationMillis: Long, playbackSpeed: Float = 1.0f,
        useDetails: Boolean = false, status: String = "online", button1Text: String = "", button1Visible: Boolean = true,
        button2Text: String = "", button2Visible: Boolean = true, activityType: String = "listening",
        activityName: String = "", audioQuality: String? = null,
    ) = runCatching {
        if (!DiscordAuthManager.hasOAuthSession(context)) return@runCatching
        val rawArt = song.artworkAt(480)?.let { youTubeThumbnailFallback(it) ?: it }.orEmpty()
        val art = when {
            rawArt.contains("googleusercontent.com") || rawArt.contains("mzstatic.com") || rawArt.contains("scdn.co") -> rawArt
            rawArt.startsWith("http") -> "https://wsrv.nl/?url=${URLEncoder.encode(rawArt, "UTF-8")}&w=600&h=600&fit=cover"
            Regex("[A-Za-z0-9_-]{11}").matches(song.videoId) -> "https://wsrv.nl/?url=${URLEncoder.encode("https://i.ytimg.com/vi/${song.videoId}/hq720.jpg", "UTF-8")}&w=600&h=600&fit=cover"
            else -> ""
        }
        val kind = when (activityType.lowercase()) { "playing" -> "Playing"; "watching" -> "Watching"; "competing" -> "Competing"; else -> "Listening" }
        val url = if (button1Visible && Regex("[A-Za-z0-9_-]{11}").matches(song.videoId)) watchUrl(song) else ""
        DiscordNative.setStatus(status)
        DiscordNative.sendPresence(context, DiscordNative.Presence(
            name = activityName.ifBlank { DEFAULT_APP_NAME },
            details = song.title.take(128),
            state = song.artist.take(128),
            largeImage = art,
            largeText = (song.albumName ?: audioQuality ?: song.title).take(128),
            type = kind,
            posMs = currentPlaybackTimeMillis.coerceAtLeast(0L),
            durMs = durationMillis.coerceAtLeast(0L),
            url = url,
        ))
    }

    suspend fun close() = DiscordNative.clearRichPresence()
    fun closeRPC() = DiscordNative.clearRichPresence()

    companion object {
        const val DEFAULT_APP_NAME = "Zen"
        const val PROJECT_URL = "https://github.com/pxper_-source/Apple-Moozic"
        const val DEFAULT_BUTTON_1 = "Listen on YouTube Music"
        const val DEFAULT_BUTTON_2 = "Zen"
        fun watchUrl(song: Song): String = "https://music.youtube.com/watch?v=${song.videoId}"
        fun resolveVariables(text: String, song: Song): String = text.replace("{song_name}", song.title).replace("{artist_name}", song.artist).replace("{album_name}", song.albumName ?: "")
    }
}
