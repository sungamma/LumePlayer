package app.lumeplayer.ui

/**
 * 「动画增强」开关的纯逻辑：用户手动选择优先；从未选过时按设备性能
 * 启发式给默认值——低内存/少核设备（多数电视盒子）默认关，
 * 保列表滚动与遥控器焦点流畅；性能足够的手机默认开。
 */
object AnimationLogic {

    /** 内存低于此值（MB）视为低性能。 */
    const val LOW_RAM_MB = 3072L

    /** 内存不高于此值且核数少时也视为低性能。 */
    const val MID_RAM_MB = 4096L
    const val LOW_CORES = 4

    /**
     * 默认是否开启动画增强。
     * @param totalRamMb 设备总内存 MB，取不到传 0（此时只看核数）。
     * @param cores CPU 核数，取不到传 0。
     */
    fun defaultEnabled(totalRamMb: Long, cores: Int): Boolean {
        if (totalRamMb in 1..LOW_RAM_MB) return false
        if (cores in 1..LOW_CORES && totalRamMb in 1..MID_RAM_MB) {
            return false
        }
        if (totalRamMb <= 0 && cores in 1..LOW_CORES) return false
        return true
    }

    /** 生效值：手动选择（非 null）优先，否则用设备启发式默认值。 */
    fun resolve(stored: Boolean?, totalRamMb: Long, cores: Int): Boolean =
        stored ?: defaultEnabled(totalRamMb, cores)
}
