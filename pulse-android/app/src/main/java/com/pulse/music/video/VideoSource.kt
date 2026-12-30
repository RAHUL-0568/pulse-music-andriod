@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pulse.music.video

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource

/** Marks a video item. [audio] is set when picture and sound are two separate files. */
data class VideoTag(val audio: Uri? = null)

/** Songs keep the normal cached source; videos and downloaded files are read directly. */
class VideoAwareSourceFactory(
    context: Context,
    private val songs: DefaultMediaSourceFactory
) : MediaSource.Factory by songs {
    private val direct = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory().setUserAgent(YouTubeVideo.USER_AGENT))
    )

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val local = mediaItem.localConfiguration
        val tag = local?.tag as? VideoTag
        if (tag == null && local?.uri?.scheme != "file") return songs.createMediaSource(mediaItem)
        val main = direct.createMediaSource(mediaItem)
        val audio = tag?.audio ?: return main
        return MergingMediaSource(main, direct.createMediaSource(MediaItem.fromUri(audio)))
    }
}
