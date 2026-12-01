package com.music.bitchord.data.discord

import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.music.bitchord.data.settings.AppSettings

object DiscordAuthManager {
    const val SDK_TOKEN_PREFIX = "sdk:"
    const val OAUTH_TOKEN_PREFIX = "oauth2:"

    fun getApplicationId(context: Context): String = DiscordNative.APPLICATION_ID.toString()
    fun saveApplicationId(context: Context, rawAppId: String): Boolean = DiscordNative.initialize(context)
    fun hasOAuthSession(context: Context): Boolean = DiscordNative.hasSavedTokens(context)
    fun consumeRedirectIntent(context: Context, intent: Intent?) {}
    suspend fun syncUserProfile(context: Context, explicitToken: String? = null) { DiscordNative.initialize(context) }
    fun disconnect(context: Context) { DiscordNative.forgetAuthorization(context) }

    fun launchOneTapAuthorize(context: Context) {
        DiscordNative.forgetAuthorization(context)
        DiscordNative.authorize(context) { ok, user, detail ->
            if (ok) {
                val u = user.ifBlank { "Discord User" }
                AppSettings.setDiscordAccount(u, u, DiscordNative.currentProfile?.avatarUrl)
                AppSettings.setDiscordToken("$OAUTH_TOKEN_PREFIX$u")
                AppSettings.setDiscordRpcEnabled(true)
                Toast.makeText(context, "Connected to Discord as $u", Toast.LENGTH_LONG).show()
            } else if (detail.isNotBlank()) {
                Toast.makeText(context, detail, Toast.LENGTH_LONG).show()
            }
        }
    }
}
