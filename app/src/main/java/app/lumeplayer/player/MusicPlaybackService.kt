package app.lumeplayer.player

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * 音乐后台播放前台服务：承载 MusicPlayer 的 MediaSession，
 * 系统据此生成通知栏/锁屏媒体控制（播放暂停、上一首/下一首、
 * 进度），耳机线控与蓝牙媒体键也经会话到达。切后台、锁屏
 * 音乐不中断；进视频播放时界面先停音乐并停本服务，不叠声。
 * TV 上同样可用（无通知栏时仅作后台保活，遥控器操作不受影响）。
 */
class MusicPlaybackService : MediaSessionService() {
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession =
        MusicPlayer.sessionOrCreate(this)

    /** 从最近任务划掉 App：正在播则继续后台播，已暂停则停服务省电。 */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!MusicPlayer.isPlaying) stopSelf()
        super.onTaskRemoved(rootIntent)
    }
}
