package com.vaultindex.tv

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.vaultindex.tv.data.ArchiveRepository
import com.vaultindex.tv.data.StreamProxyServer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VaultApp : Application(), ImageLoaderFactory {

  private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    ArchiveRepository.initCache(cacheDir)
    initScope.launch {
      StreamProxyServer.ensureStarted()
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .okHttpClient(ArchiveRepository.httpClient)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.18)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "poster_cache"))
          .maxSizeBytes(64L * 1024L * 1024L)
          .build()
      }
      .allowRgb565(true)
      .crossfade(160)
      .respectCacheHeaders(false)
      .build()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    @Suppress("DEPRECATION")
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
      StreamProxyServer.clearMemoryCache()
    }
  }
}
