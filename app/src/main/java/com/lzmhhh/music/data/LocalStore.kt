package com.lzmhhh.music.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/**
 * 本地持久化（v1：SharedPreferences + JSON；登录为游客态，不做 QQ 登录）。
 * 收藏、播放历史、设置（默认源/主题/音质/播放模式/音量）。
 */
class LocalStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("mm_music", Context.MODE_PRIVATE)

    var defaultSource: MusicSource
        get() = runCatching { MusicSource.valueOf(prefs.getString("source", MusicSource.QQ.name) ?: "QQ") }.getOrDefault(MusicSource.QQ)
        set(v) { prefs.edit().putString("source", v.name).apply() }

    var accentIndex: Int
        get() = prefs.getInt("accent", 0)
        set(v) { prefs.edit().putInt("accent", v).apply() }

    var quality: Quality
        get() = runCatching { Quality.valueOf(prefs.getString("quality", Quality.HIGH.name) ?: "HIGH") }.getOrDefault(Quality.HIGH)
        set(v) { prefs.edit().putString("quality", v.name).apply() }

    var playMode: PlayMode
        get() = runCatching { PlayMode.valueOf(prefs.getString("playMode", PlayMode.ORDER.name) ?: "ORDER") }.getOrDefault(PlayMode.ORDER)
        set(v) { prefs.edit().putString("playMode", v.name).apply() }

    var volume: Float
        get() = prefs.getFloat("volume", 0.8f)
        set(v) { prefs.edit().putFloat("volume", v).apply() }

    var speed: Float
        get() = prefs.getFloat("speed", 1f)
        set(v) { prefs.edit().putFloat("speed", v).apply() }

    fun favorites(): List<UnifiedSong> = readSongs("favorites")

    fun isFavorite(song: UnifiedSong): Boolean =
        favorites().any { it.canonicalId == song.canonicalId }

    fun toggleFavorite(song: UnifiedSong): Boolean {
        val list = favorites().toMutableList()
        val exists = list.any { it.canonicalId == song.canonicalId }
        if (exists) list.removeAll { it.canonicalId == song.canonicalId } else list.add(0, song)
        writeSongs("favorites", list)
        return !exists
    }

    fun history(): List<UnifiedSong> = readSongs("history")

    fun addHistory(song: UnifiedSong) {
        val list = history().toMutableList()
        list.removeAll { it.canonicalId == song.canonicalId }
        list.add(0, song)
        writeSongs("history", list.take(100))
    }

    fun clearHistory() {
        prefs.edit().remove("history").apply()
    }

    private fun readSongs(key: String): List<UnifiedSong> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { UnifiedSong.fromJson(arr.optJSONObject(it) ?: return@mapNotNull null) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeSongs(key: String, songs: List<UnifiedSong>) {
        val arr = JSONArray()
        songs.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
