package com.lzmhhh.music.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** 前台播放服务：MediaSessionService 自动在播放时出通知并保活后台播放。 */
class PlayerService : MediaSessionService() {
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return PlayerManager.session ?: run {
            PlayerManager.ensure(this)
            PlayerManager.session
        }
    }
}
