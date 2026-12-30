package app.lumeplayer.data

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * 全局共享 OkHttpClient：API 请求与 DV 内核（OkHttpDataSource）
 * 共用同一连接池，播放时复用已与服务器建立的连接，
 * 省掉重新 TCP/TLS 握手，起播更快。
 */
object SharedHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}
