package com.arca.expressive

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.video.VideoFrameDecoder
import dagger.hilt.android.HiltAndroidApp
import java.io.File

data class ApkIconRequest(val apkPath: String)

class ApkIconFetcher(
    private val context: Context,
    private val data: ApkIconRequest
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(data.apkPath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(data.apkPath, 0)
        } ?: return null
        val appInfo = info.applicationInfo ?: return null
        appInfo.sourceDir = data.apkPath
        appInfo.publicSourceDir = data.apkPath
        val drawable = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull() ?: return null
        return ImageFetchResult(
            image = drawable.asImage(),
            isSampled = false,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<ApkIconRequest> {
        override fun create(data: ApkIconRequest, options: Options, imageLoader: ImageLoader): Fetcher =
            ApkIconFetcher(context, data)
    }
}

@HiltAndroidApp
class ZApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
                add(ApkIconFetcher.Factory(context))
            }
            .build()
    }
}
