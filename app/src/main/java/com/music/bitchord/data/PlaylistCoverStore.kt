package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

object PlaylistCoverStore {
    private const val PREF_NAME = "bitchord_custom_playlist_covers"
    private const val KEY_MAP = "covers_json"

    private lateinit var prefs: SharedPreferences
    private val emptyCovers = buildMap { put("", "") }.toMutableMap().apply { clear() }.toMap()
    private val _covers = MutableStateFlow(emptyCovers)
    val covers = _covers.asStateFlow()

    fun init(context: Context) {
        if (this::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    fun normalizeId(browseId: String?): String =
        (browseId ?: "")
            .removePrefix("local:playlist:")
            .removePrefix("local:offline:")
            .removePrefix("VL")
            .trim()

    fun getCover(browseId: String?): String? {
        if (browseId.isNullOrBlank()) return null
        val key = normalizeId(browseId)
        val uri = _covers.value[key] ?: return null
        val path = Uri.parse(uri).path ?: return uri
        return if (File(path).exists()) uri else null
    }

    fun setCover(context: Context, browseId: String, sourceUri: Uri): String? {
        init(context)
        val key = normalizeId(browseId)
        if (key.isEmpty()) return null
        val previous = _covers.value[key]
        val savedUri = runCatching {
            val dir = File(context.applicationContext.filesDir, "playlist_covers").apply { mkdirs() }
            val safeName = key.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val dest = File(dir, "${safeName}_${System.currentTimeMillis()}.jpg")
            context.applicationContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.length() <= 0L) {
                dest.delete()
                return null
            }
            previous?.let { old ->
                runCatching { Uri.parse(old).path?.let { p -> if (p != dest.absolutePath) File(p).delete() } }
            }
            Uri.fromFile(dest).toString()
        }.getOrNull() ?: return null

        _covers.value = _covers.value + (key to savedUri)
        persist()
        return savedUri
    }

    private fun load() {
        val raw = prefs.getString(KEY_MAP, null) ?: return
        runCatching {
            val obj = JSONObject(raw)
            val map = emptyCovers.toMutableMap()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (v.isNotBlank()) map[k] = v
            }
            _covers.value = map.toMap()
        }
    }

    private fun persist() {
        if (!this::prefs.isInitialized) return
        runCatching {
            val obj = JSONObject()
            _covers.value.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString(KEY_MAP, obj.toString()).apply()
        }
    }
}
