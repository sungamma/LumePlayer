package app.lumeplayer.ui

/**
 * 播放页方向判定纯逻辑（无 Android 依赖，可单测）。
 *
 * 竖屏视频（手机拍的 9:16 等）竖屏播放，可视面积才大；
 * 横屏/方形视频横屏播放；TV 盒子始终不干预方向（系统本就是横屏）。
 * 进入播放先用媒体源元数据（宽/高/旋转）预判，拿到引擎实际视频
 * 尺寸后再校正，尺寸变化时跟随调整。
 */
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

    fun decide(isTv: Boolean, width: Int?, height: Int?,
               rotationDegrees: Int = 0,
               pixelAspect: Float = 1f): PlayerOrientation =
        decide(isTv, displayAspect(width, height, rotationDegrees, pixelAspect))
}
