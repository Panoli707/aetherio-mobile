package com.panoli707.aetherio.nativeapp.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.panoli707.aetherio.nativeapp.data.StreamSubtitle
import java.io.IOException
import okhttp3.OkHttpClient

@androidx.annotation.OptIn(UnstableApi::class)
internal object PlaybackMedia {
    private val client = OkHttpClient()

    fun dataSource(origin: String, headers: Map<String, String>, allowDesktopHttp: Boolean, youtube: Boolean = false): DataSource.Factory {
        fun validate(url: String): String = try {
            if (youtube) YoutubeTrailerResolver.validateUrl(url) else MediaUrlPolicy.validate(url, allowDesktopHttp)
        } catch (_: IllegalArgumentException) {
            throw IOException("Destino de video no permitido")
        }
        val scopedClient = client.newBuilder().addNetworkInterceptor { chain ->
            val request = chain.request()
            validate(request.url.toString())
            val requestHeaders = request.headers.names().associateWith { request.header(it).orEmpty() }
            val allowed = PlaybackHeaders.forDestination(requestHeaders, origin, request.url)
            val safe = request.newBuilder()
            (requestHeaders.keys - allowed.keys).forEach(safe::removeHeader)
            chain.proceed(safe.build())
        }.build()
        return ResolvingDataSource.Factory(OkHttpDataSource.Factory(scopedClient).setDefaultRequestProperties(headers)) { spec ->
            spec.withUri(Uri.parse(validate(spec.uri.toString())))
        }
    }

    fun item(url: String, mime: String?, subtitles: List<StreamSubtitle>): MediaItem {
        val configs = subtitles.take(200).mapNotNull { sub ->
            val type = sub.mimeType?.takeIf { it in setOf("text/vtt", "application/x-subrip", "text/x-ssa", "application/ttml+xml") }
                ?: return@mapNotNull null
            val uri = runCatching { Uri.parse(MediaUrlPolicy.validate(sub.url)) }.getOrNull() ?: return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(type)
                .setLanguage(sub.lang.take(80)).setId(sub.id.take(256)).build()
        }
        return MediaItem.Builder().setUri(url).setMimeType(mime).setSubtitleConfigurations(configs).build()
    }
}
