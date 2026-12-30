package com.panoli707.aetherio.nativeapp.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.panoli707.aetherio.nativeapp.data.SourcePlayback
import com.panoli707.aetherio.nativeapp.data.StreamSource
import com.panoli707.aetherio.nativeapp.player.torrent.TorrentDataSourceFactory
import com.panoli707.aetherio.nativeapp.player.torrent.TorrentRequestParser
import com.panoli707.aetherio.nativeapp.player.torrent.TorrentSessionManager
import com.panoli707.aetherio.nativeapp.player.torrent.TorrentState
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Checks startup on this device without changing watch history or playing sound. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class SourcePlaybackCheck(private val context: Context, private val torrents: TorrentSessionManager) {
    suspend fun canStart(source: StreamSource): Boolean = try {
        if (source.isTorrent) {
            withTimeoutOrNull(35_000) { checkTorrent(source) } == true
        } else {
            withTimeoutOrNull(15_000) {
                val url = SourcePlayback.httpUrl(source)
                val headers = PlaybackHeaders.validate(source.headers, source.allowProviderHeaders)
                val factory = PlaybackMedia.dataSource(url, headers, source.allowDesktopHttp)
                canPrepare(factory, PlaybackMedia.item(url, source.format.mimeType, source.subtitles))
            } == true
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun checkTorrent(source: StreamSource): Boolean {
        val session = torrents.open(TorrentRequestParser.fromSource(source))
        try {
            val state = session.state.first { it !is TorrentState.Preparing }
            // An ambiguous pack is not verified for the requested episode.
            val route = (state as? TorrentState.Ready)?.route ?: return false
            val factory = TorrentDataSourceFactory(route, PlaybackMedia.dataSource(route.url, emptyMap(), false))
            return canPrepare(factory, PlaybackMedia.item(route.url, null, source.subtitles))
        } finally {
            session.close()
        }
    }

    internal suspend fun canPrepare(factory: DataSource.Factory, item: MediaItem): Boolean = withContext(Dispatchers.Main.immediate) {
        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1_000, 2_000, 250, 500).build())
            .build()
        try {
            suspendCancellableCoroutine { continuation ->
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (!continuation.isActive) return
                        when (state) {
                            Player.STATE_READY -> continuation.resume(player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO))
                            Player.STATE_ENDED -> continuation.resume(false)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                })
                player.volume = 0f
                player.setMediaItem(item)
                player.prepare()
            }
        } finally {
            player.release()
        }
    }
}
