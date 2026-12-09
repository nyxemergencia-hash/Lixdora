package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import com.example.data.remote.DoramasflixClient
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit

class LixdoraApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = sharedHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("lixdora_image_cache"))
                    .maxSizeBytes(60L * 1024L * 1024L)
                    .build()
            }
            .bitmapFactoryMaxParallelism(2)
            .respectCacheHeaders(false)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            activeClientRef?.get()?.trimCaches()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            runCatching { imageLoader.memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { imageLoader.memoryCache?.clear() }
        activeClientRef?.get()?.trimCaches()
    }

    companion object {
        val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = 16
                        maxRequestsPerHost = 6
                    }
                )
                .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(14, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .build()
        }

        @Volatile
        private var activeClientRef: WeakReference<DoramasflixClient>? = null

        fun registerClient(client: DoramasflixClient) {
            activeClientRef = WeakReference(client)
        }
    }
}
