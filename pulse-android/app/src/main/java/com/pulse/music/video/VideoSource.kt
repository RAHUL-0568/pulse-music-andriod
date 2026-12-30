@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pulse.music.video

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.WrappingMediaSource

/** The picture (no sound) to show over a song. [lengthMs] is the song's length, 0 when unknown. */
data class VideoTag(val picture: Uri, val lengthMs: Long = 0)

/** The sound is always the song itself, so lyrics stay in time; a video only adds its picture. */
class VideoAwareSourceFactory(
    context: Context,
    private val songs: DefaultMediaSourceFactory
) : MediaSource.Factory by songs {
    private val direct = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory().setUserAgent(YouTubeVideo.USER_AGENT))
    )

    // The player would keep the old source when only the picture changes (the song's address is the same),
    // so say no to that and it builds a new one.
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val picture = mediaItem.localConfiguration?.tag
        return object : WrappingMediaSource(build(mediaItem)) {
            override fun canUpdateMediaItem(item: MediaItem) =
                item.localConfiguration?.tag == picture && super.canUpdateMediaItem(item)
        }
    }

    private fun build(mediaItem: MediaItem): MediaSource {
        val local = mediaItem.localConfiguration
        val song = (if (local?.uri?.scheme == "file") direct else songs).createMediaSource(mediaItem)
        val tag = local?.tag as? VideoTag ?: return song
        val item = MediaItem.Builder().setUri(tag.picture)
        if (tag.picture.scheme != "file") item.setMimeType(MimeTypes.APPLICATION_M3U8)
        var picture = direct.createMediaSource(item.build())
        // a longer video must not play on after the song
        if (tag.lengthMs > 0) picture = ClippingMediaSource(picture, 0, tag.lengthMs * 1000)
        // the song goes first: its timeline is the one the player shows
        return MergingMediaSource(song, picture)
    }
}
