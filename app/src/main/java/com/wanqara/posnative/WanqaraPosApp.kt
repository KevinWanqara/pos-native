package com.wanqara.posnative

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.print.PrinterAppLauncher
import com.wanqara.posnative.core.session.SessionStore
import com.wanqara.posnative.feature.auth.data.AuthRepository
import com.wanqara.posnative.feature.pos.data.PosRepository

/**
 * Manual dependency container (no DI framework: less startup work and less
 * code to load on low-end devices).
 */
class AppContainer(val app: Application) {
    val api = ApiClient()
    val sessions = SessionStore(app, api, api.json)
    val auth = AuthRepository(api, sessions)
    val pos = PosRepository(api)
    val printer = PrinterAppLauncher(app)
}

class WanqaraPosApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /**
     * Image loading tuned for 4 GB devices: small memory cache, disk cache for
     * product thumbnails, RGB_565 to halve bitmap memory, shared OkHttp client.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            // Same connection pool, but without the auth interceptor: image URLs
            // can be pre-signed storage links that reject an Authorization header.
            .okHttpClient { container.api.http.newBuilder().apply { interceptors().clear() }.build() }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("product_images"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
}
