package com.music.bitchord.data.discord

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.*

object DiscordNative {
    const val APPLICATION_ID = 1575110541645455441L
    data class UserProfile(val username: String, val avatarUrl: String)
    data class Presence(val name: String, val details: String, val state: String, val largeImage: String, val largeText: String, val type: String, val posMs: Long, val durMs: Long, val url: String, val atMs: Long = SystemClock.elapsedRealtime())

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var nativeOk = false
    @Volatile private var sdkInit = false
    @Volatile private var tokenStore: DiscordOAuthTokenStore? = null
    @Volatile private var authCb: ((Boolean, String, String) -> Unit)? = null
    @Volatile var currentProfile: UserProfile? = null
    @Volatile private var lastPresence: Presence? = null

    init {
        nativeOk = runCatching {
            System.loadLibrary("discord_partner_sdk")
            System.loadLibrary("bitchord_discord")
            true
        }.getOrElse { Log.e("AuralisDiscord", "Load failed", it); false }
        scope.launch {
            while (isActive) {
                if (sdkInit) runCatching { nativePumpCallbacks() }
                delay(50L)
            }
        }
    }

    fun isSdkBinaryLoaded(): Boolean = nativeOk && runCatching { nativeIsSdkLoaded() }.getOrDefault(false)

    fun bindActivity(activity: Activity) {
        if (!nativeOk) return
        val appCtx = activity.applicationContext
        runCatching {
            com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(activity)
            com.discord.org.webrtc.ContextUtils.initialize(appCtx)
            com.discord.socialsdk.DiscordSocialSdkInit::class.java
                .getDeclaredMethod("nativeSetContext", Context::class.java)
                .apply { isAccessible = true }.invoke(null, appCtx)
        }
        scope.launch { runCatching { initialize(appCtx) } }
    }

    @Synchronized
    fun initialize(context: Context? = null): Boolean {
        if (!nativeOk) return false
        if (context != null && tokenStore == null) tokenStore = DiscordOAuthTokenStore(context.applicationContext)
        if (!sdkInit) {
            if (!runCatching { nativeInitialize(APPLICATION_ID) }.getOrDefault(false)) return false
            sdkInit = true
            tokenStore?.load()?.let { t -> runCatching { nativeResumeAuthorization(t.accessToken, t.refreshToken, t.expiresAtMs) } }
        }
        return true
    }

    fun hasSavedTokens(context: Context): Boolean {
        val s = tokenStore ?: DiscordOAuthTokenStore(context.applicationContext).also { tokenStore = it }
        return s.load()?.accessToken?.isNotBlank() == true
    }

    fun authorize(context: Context, cb: (Boolean, String, String) -> Unit) {
        if (!initialize(context)) { cb(false, "", "Discord SDK unavailable"); return }
        authCb = cb
        nativeAuthorize()
    }

    fun sendPresence(context: Context, p: Presence) {
        if (!initialize(context)) return
        lastPresence = p
        runCatching { nativeUpdatePresence(p.name, p.details, p.state, p.largeImage, p.largeText, "", "", p.type, true, p.posMs, p.durMs, false, p.url) }
    }

    fun setStatus(s: String) {
        if (!sdkInit) return
        val code = when (s.lowercase()) { "idle" -> 3; "dnd" -> 4; "invisible" -> 5; else -> 0 }
        runCatching { nativeSetOnlineStatus(code) }
    }

    fun clearRichPresence() { lastPresence = null; if (sdkInit) runCatching { nativeClearPresence() } }
    fun forgetAuthorization(context: Context) { (tokenStore ?: DiscordOAuthTokenStore(context.applicationContext)).clear(); clearRichPresence() }

    @JvmStatic fun onAuthorizationResult(ok: Boolean, user: String, msg: String) {
        mainHandler.post { authCb?.invoke(ok, user, msg); authCb = null }
    }

    @JvmStatic fun onSdkReady() {
        mainHandler.post {
            setStatus(AppSettings.discordStatus.value)
            lastPresence?.let { p ->
                val waited = (SystemClock.elapsedRealtime() - p.atMs).coerceAtLeast(0L)
                runCatching { nativeUpdatePresence(p.name, p.details, p.state, p.largeImage, p.largeText, "", "", p.type, true, p.posMs + waited, p.durMs, false, p.url) }
            }
        }
    }

    @JvmStatic fun onCurrentUserProfile(user: String, avatar: String) {
        currentProfile = UserProfile(user, avatar)
        mainHandler.post { if (user.isNotBlank()) AppSettings.setDiscordAccount(user, user, avatar) }
    }

    @JvmStatic fun onAuthorizationTokens(access: String, refresh: String, exp: Int) {
        mainHandler.post {
            tokenStore?.save(DiscordOAuthTokens(access, refresh, System.currentTimeMillis() + exp.coerceAtLeast(0) * 1000L))
            val u = currentProfile?.username.orEmpty().ifBlank { "authorized" }
            AppSettings.setDiscordToken("oauth2:$u")
            AppSettings.setDiscordRpcEnabled(true)
        }
    }

    private external fun nativeIsSdkLoaded(): Boolean
    private external fun nativeInitialize(applicationId: Long): Boolean
    private external fun nativeUpdatePresence(name: String, details: String, state: String, largeImage: String, largeText: String, smallImage: String, smallText: String, activityType: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, showWhenPaused: Boolean, listenUrl: String)
    private external fun nativeSetOnlineStatus(status: Int)
    private external fun nativeAuthorize()
    private external fun nativeResumeAuthorization(accessToken: String, refreshToken: String, expiresAtMs: Long)
    private external fun nativeClearPresence()
    private external fun nativePumpCallbacks()
}
