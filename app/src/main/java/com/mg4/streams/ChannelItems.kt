package com.mg4.streams

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi

/** A station as the player's item, and back. Used by the screen, and by the player when it starts alone. */
@UnstableApi
object ChannelItems {
    /** The tab the station came from ([Tab.name]): the player keeps only radio stations for the next car start. */
    private const val EXTRA_TAB = "mg4.tab"

    fun item(channel: Channel): MediaItem {
        // Headers and the guide id travel to PlaybackService in the metadata extras.
        val extras = Bundle().apply {
            channel.userAgent?.let { putString(StreamMediaSourceFactory.EXTRA_USER_AGENT, it) }
            channel.referrer?.let { putString(StreamMediaSourceFactory.EXTRA_REFERRER, it) }
            channel.tvgId?.let { putString(StreamMediaSourceFactory.EXTRA_TVG_ID, it) }
            putString(EXTRA_TAB, channel.source.name)
        }
        return MediaItem.Builder()
            .setMediaId(channel.url)
            .setUri(channel.url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(channel.name)
                    .setArtist(channel.group)
                    .setArtworkUri(channel.logo?.let(Uri::parse))
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    /** The station of [item], or null when it isn't one made by [item] (a USB file). */
    fun channel(item: MediaItem): Channel? {
        val meta = item.mediaMetadata
        val extras = meta.extras ?: return null
        val tab = extras.getString(EXTRA_TAB) ?: return null
        return Channel(
            name = meta.title?.toString() ?: return null,
            url = item.mediaId,
            group = meta.artist?.toString(),
            logo = meta.artworkUri?.toString(),
            tvgId = extras.getString(StreamMediaSourceFactory.EXTRA_TVG_ID),
            userAgent = extras.getString(StreamMediaSourceFactory.EXTRA_USER_AGENT),
            referrer = extras.getString(StreamMediaSourceFactory.EXTRA_REFERRER),
            source = Tab.fromName(tab),
        )
    }
}
