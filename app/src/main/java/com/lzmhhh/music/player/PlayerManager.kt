package com.lzmhhh.music.player

import android.content.Context
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession

/**
 * 播放器单例：Media3 ExoPlayer + MediaSession（锁屏/通知栏控制）。
 * 后台播放由 PlayerService（MediaSessionService）保活。
 * B站地址必须带 Referer 请求头（裸链 403），其余直链直接播。
 */
object PlayerManager {
    var player: ExoPlayer? = null
        private set
    var session: MediaSession? = null
        private set

    private val listeners = mutableSetOf<PlayerListener>()

    interface PlayerListener {
        fun onPlayingChanged(isPlaying: Boolean)
        fun onPositionChanged(positionMs: Long, durationMs: Long)
        fun onEnded()
        fun onError(message: String)
    }

    fun addListener(l: PlayerListener) {
        listeners.add(l)
    }

    fun removeListener(l: PlayerListener) {
        listeners.remove(l)
    }

    @Synchronized
    fun ensure(context: Context): ExoPlayer {
        player?.let { return it }
        val appContext = context.applicationContext
        val exo = ExoPlayer.Builder(appContext).build()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                listeners.forEach { it.onPlayingChanged(isPlaying) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) listeners.forEach { it.onEnded() }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                listeners.forEach { it.onError(error.message ?: "播放失败") }
            }
        })
        player = exo
        session = MediaSession.Builder(appContext, exo).build()
        // 启动前台服务保活（MediaSessionService）
        appContext.startService(Intent(appContext, PlayerService::class.java))
        return exo
    }

    fun play(url: String, headers: Map<String, String> = emptyMap(), speed: Float = 1f) {
        val exo = player ?: return
        // B站地址必须带 Referer 请求头（裸链 403）：按本次播放设置 DataSource 请求头
        val dsFactory = if (headers.isEmpty()) {
            DefaultHttpDataSource.Factory()
        } else {
            DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
        }
        val mediaSource = ProgressiveMediaSource.Factory(dsFactory)
            .createMediaSource(MediaItem.Builder().setUri(url).build())
        exo.setMediaSource(mediaSource)
        exo.setPlaybackSpeed(speed)
        exo.prepare()
        exo.play()
    }

    fun headersFor(url: String, referer: String?): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (referer != null) map["Referer"] = referer
        return map
    }

    fun pause() {
        player?.pause()
    }

    fun resume() {
        player?.play()
    }

    fun toggle(): Boolean {
        val exo = player ?: return false
        if (exo.isPlaying) exo.pause() else exo.play()
        return exo.isPlaying
    }

    fun seekTo(ms: Long) {
        player?.seekTo(ms)
    }

    fun setVolume(v: Float) {
        player?.volume = v.coerceIn(0f, 1f)
    }

    fun setSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
    }

    val isPlaying: Boolean get() = player?.isPlaying == true
    val positionMs: Long get() = player?.currentPosition ?: 0
    val durationMs: Long get() = player?.duration?.takeIf { it > 0 } ?: 0

    fun stop() {
        player?.stop()
    }
}
