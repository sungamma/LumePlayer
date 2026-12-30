package app.lumeplayer.player

/**
 * 一集播完判定纯逻辑（可单测）：自动连播触发的兜底判定。
 *
 * 真机根因（v0.4.7 修复后仍不连播）：
 * - mpv 开了 keep-open=yes，播到片尾只是暂停在最后一帧、文件保持
 *   打开，END_FILE(EOF) 不保证触发；此前没观察 eof-reached 属性，
 *   结束回调可能永不来。
 * - 集尾轮询兜底要求「正在播放且位置进最后 1 秒」：EOF 时 mpv 先
 *   暂停（playing 变 false），且容器 duration 常比实际可播末尾长
 *   1 秒以上（MKV 常见），位置永远进不了窗口，兜底也漏。
 * - 界面每 500ms 用引擎位置覆盖 positionMs，播完后引擎位置归零会
 *   把「最后已知位置」也冲掉，结束判定误判提前结束、只弹错误。
 *
 * 因此：位置/时长都保留本集峰值（只增不减、切集清零），判定用
 * 峰值兜底；集尾触发不要求当下正在播放，只要求不是用户手动暂停
 * 在片尾（用户暂停不抢播下一集）。
 */
object EndedLogic {

    /** 结束位置与时长差在这个范围内算正常播完（片尾字幕/黑场余量）。 */
    const val ENDED_TOLERANCE_MS = 30_000L

    /** 集尾轮询触发窗口：进入最后这么多毫秒视为播到片尾。 */
    const val TAIL_WINDOW_MS = 1_500L

    sealed interface Decision {
        /** 正常播完：用 pos/dur 上报停止并走连播/退出。 */
        data class Finished(val posMs: Long, val durMs: Long) : Decision

        /** 远未播完就结束（断流/解码失败）：提示重试，不连播。 */
        data class TooEarly(val posMs: Long, val durMs: Long) : Decision
    }

    /**
     * 结束判定：rawPos/rawDur 是引擎结束回调当下读到的值（可能已
     * 归零），lastPos/lastDur 是界面轮询的最后已知值，peakPos 是
     * 本集到达过的最大位置。三者取最大，避免归零误判提前结束。
     * 时长完全未知（dur<=0）时不当提前结束，按播完处理。
     */
    fun decide(rawPosMs: Long, lastPosMs: Long, peakPosMs: Long,
               rawDurMs: Long, lastDurMs: Long): Decision {
        val pos = maxOf(rawPosMs, lastPosMs, peakPosMs).coerceAtLeast(0)
        val dur = maxOf(rawDurMs, lastDurMs).coerceAtLeast(0)
        return if (dur > 0 && pos < dur - ENDED_TOLERANCE_MS) {
            Decision.TooEarly(pos, dur)
        } else {
            Decision.Finished(pos, dur)
        }
    }

    /**
     * 集尾轮询是否应触发播完流程（结束回调没来时的兜底）：
     * 剧集、已真正开始播放、位置进最后窗口、且不是用户手动暂停。
     * EOF 暂停（playing=false 但 userPaused=false）也要触发——这正是
     * keep-open 下 mpv 的片尾状态。用户手动暂停在片尾不触发，
     * 按播放继续后位置仍在窗口内会正常触发。
     */
    fun shouldTriggerTail(isEpisode: Boolean, hasStartedPlaying: Boolean,
                          positionMs: Long, durationMs: Long,
                          userPaused: Boolean,
                          alreadyEnded: Boolean): Boolean {
        if (!isEpisode || !hasStartedPlaying || alreadyEnded) return false
        if (userPaused) return false
        if (durationMs <= 0 || positionMs <= 0) return false
        return positionMs >= durationMs - TAIL_WINDOW_MS
    }

    /** 峰值位置更新：只增不减，引擎归零/回退不冲掉峰值。 */
    fun updatedPeak(peakMs: Long, positionMs: Long): Long =
        maxOf(peakMs, positionMs).coerceAtLeast(0)
}
