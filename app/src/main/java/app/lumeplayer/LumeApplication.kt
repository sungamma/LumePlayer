package app.lumeplayer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import app.lumeplayer.data.SharedHttp

class LumeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // 两条线路代理配置载入（更新/服务器分开，动态选择器即时生效）
        SharedHttp.init(this)
        // 更新完成后删除更新包（当前版本已不低于包版本时）
        Thread {
            runCatching {
                app.lumeplayer.data.UpdateManager
                    .cleanupInstalledPackages(this)
            }
        }.start()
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
            // 海报走服务器线路代理（与 API/播放同一连接池）
            .okHttpClient { SharedHttp.serverClient }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
}
