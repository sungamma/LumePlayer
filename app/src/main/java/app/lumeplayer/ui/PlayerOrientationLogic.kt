package app.lumeplayer.ui

/**
 * 播放页方向判定纯逻辑（无 Android 依赖，可单测）。
 *
 * 竖屏视频（手机拍的 9:16 等）竖屏播放，可视面积才大；
 * 横屏/方形视频横屏播放；TV 盒子始终不干预方向（系统本就是横屏）。
 * 进入播放先用媒体源元数据（宽/高/旋转）预判，拿到引擎实际视频
 * 尺寸后再校正，尺寸变化时跟随调整。
 */
/**
 * 播放方向模式（用户手动选择并记住）：
 * 自动=按视频比例（竖屏视频竖屏播）；横屏/竖屏=手动锁定，
 * 不再跟随视频比例。TV 始终不干预。
 */
enum class OrientationMode(val label: String) {
    Auto("自动"), Landscape("横屏"), Portrait("竖屏");

    fun next(): OrientationMode = when (this) {
        Auto -> Landscape
        Landscape -> Portrait
        Portrait -> Auto
    }

    companion object {
        fun fromStorage(raw: String?): OrientationMode =
            entries.firstOrNull { it.name == raw } ?: Auto
    }
}

enum class PlayerOrientation {
    Portrait, Landscape,
    /** 不干预（TV）：保持系统方向 */
    Unspecified,
}

object PlayerOrientationLogic {
    /** 宽高比小于此值判竖屏；方形/接近方形（>=0.9）保持横屏 */
    const val PORTRAIT_ASPECT_THRESHOLD = 0.9f

    /**
     * 显示宽高比（宽/高）：考虑像素宽高比与旋转，
     * rotation 90/270 度时宽高互换。尺寸无效返回 null。
     */
    fun displayAspect(width: Int?, height: Int?, rotationDegrees: Int = 0,
                      pixelAspect: Float = 1f): Float? {
        if (width == null || height == null || width <= 0 || height <= 0) {
            return null
        }
        val par = if (pixelAspect > 0f) pixelAspect else 1f
        val aspect = width * par / height
        val rotation = ((rotationDegrees % 360) + 360) % 360
        return if (rotation == 90 || rotation == 270) 1f / aspect else aspect
    }

    /**
     * 方向判定：TV 不干预；宽高比未知时保持原有横屏习惯，
     * 等引擎报实际尺寸后再校正；竖屏比值判竖屏，其余横屏。
     */
    fun decide(isTv: Boolean, aspect: Float?): PlayerOrientation = when {
        isTv -> PlayerOrientation.Unspecified
        aspect == null || aspect <= 0f || aspect.isNaN() ->
            PlayerOrientation.Landscape
        aspect < PORTRAIT_ASPECT_THRESHOLD -> PlayerOrientation.Portrait
        else -> PlayerOrientation.Landscape
    }

    /**
     * 带手动模式的方向判定：TV 不干预；手动横屏/竖屏直接锁定；
     * 自动时按视频比例判定（同 decide(isTv, aspect)）。
     */
    fun decide(mode: OrientationMode, isTv: Boolean,
               aspect: Float?): PlayerOrientation = when {
        isTv -> PlayerOrientation.Unspecified
        mode == OrientationMode.Landscape -> PlayerOrientation.Landscape
        mode == OrientationMode.Portrait -> PlayerOrientation.Portrait
        else -> decide(isTv, aspect)
    }

    fun decide(isTv: Boolean, width: Int?, height: Int?,
               rotationDegrees: Int = 0,
               pixelAspect: Float = 1f): PlayerOrientation =
        decide(isTv, displayAspect(width, height, rotationDegrees, pixelAspect))

    /**
     * 手动方向与视频比例冲突时是否需要把画面旋转 90 度铺满：
     * 有些视频本身竖拍但元数据/引擎报成横屏（横放），用户手动切竖屏后
     * 若只 fit 横屏画面，会变成中间一小条。此时旋转画面，有效宽高比
     * 取倒数，按新方向铺满。手动横屏 + 竖屏视频同理。自动模式不旋转
     * （方向本就跟随视频）；方形附近不旋转，避免无谓翻转。TV 不干预。
     */
    fun shouldRotateVideo(mode: OrientationMode, isTv: Boolean,
                          aspect: Float?): Boolean {
        if (isTv || aspect == null || aspect <= 0f || aspect.isNaN()) {
            return false
        }
        return when (mode) {
            OrientationMode.Portrait -> aspect >= 1f / PORTRAIT_ASPECT_THRESHOLD
            OrientationMode.Landscape -> aspect < PORTRAIT_ASPECT_THRESHOLD
            OrientationMode.Auto -> false
        }
    }

    /** 旋转后的有效显示宽高比（不旋转时原样返回，无效返回 null）。 */
    fun effectiveAspect(mode: OrientationMode, isTv: Boolean,
                        aspect: Float?): Float? {
        if (aspect == null || aspect <= 0f || aspect.isNaN()) return null
        return if (shouldRotateVideo(mode, isTv, aspect)) 1f / aspect
            else aspect
    }
}
