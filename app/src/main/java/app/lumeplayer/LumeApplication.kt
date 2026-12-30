package app.lumeplayer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy

class LumeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }

    /**
     * Coil 全局配置：海报内存缓存 25% 可用内存、磁盘缓存 256MB，
     * 首页/媒体库/搜索反复进出不重复下载解码。
     * 注意：allowHardware(false) 的软件渲染兜底在每个图片请求里
     * （Components.SafeAsyncImage，realme 实测崩溃），这里不改，
     * 条件开启硬件位图需真机回归后再议。
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            // 服务器图片不带缓存头也缓存，靠 URL 含条目 id 区分
            .respectCacheHeaders(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
}
