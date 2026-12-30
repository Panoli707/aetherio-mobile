package com.panoli707.aetherio.nativeapp.player

import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.panoli707.aetherio.nativeapp.player.torrent.TorrentSessionManager
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class SourcePlaybackCheckTest {
    @Test fun checksActualVideoRatherThanAcceptingAnyResponseOrFileExtension() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val check = SourcePlaybackCheck(context, TorrentSessionManager(factory = { error("Unexpected torrent check") }))
        val factory = DefaultDataSource.Factory(context)
        val video = File.createTempFile("source-check-video", ".mp4", context.cacheDir)
        val html = File.createTempFile("source-check-page", ".mp4", context.cacheDir)
        try {
            instrumentation.context.assets.open("torrent-fixture.mp4").use { input ->
                video.outputStream().use { input.copyTo(it) }
            }
            html.writeText("<html><body>Video unavailable</body></html>")
            assertTrue(withTimeout(10_000) { check.canPrepare(factory, MediaItem.fromUri(video.toURI().toString())) })
            assertFalse(withTimeout(10_000) { check.canPrepare(factory, MediaItem.fromUri(html.toURI().toString())) })
        } finally {
            video.delete()
            html.delete()
        }
    }
}
