package com.mg4.streams

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.CopyOnWriteArraySet

/**
 * The player as the media session sees it, with the song playing (title, artist) and its cover art
 * in the metadata. ExoPlayer lets the playlist's own metadata (the station's name and group) win
 * over what the stream sends, so the song has to be put in here.
 *
 * SnapeOS shows this on its media card and passes it to the driver's display. Changing it never
 * touches the playlist, so the stream doesn't reload. Call the setters on the main thread.
 *
 * [fallbackArt] is shown for a station without a logo.
 */
@UnstableApi
class ArtworkPlayer(player: Player, private val fallbackArt: Uri) : ForwardingPlayer(player) {

    private val listeners = CopyOnWriteArraySet<Player.Listener>()
    private var artwork: Uri? = null
    private var line: String? = null

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        listeners += listener
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        listeners -= listener
    }

    override fun getMediaMetadata(): MediaMetadata {
        val metadata = super.getMediaMetadata()
        val item = currentMediaItem ?: return metadata
        // USB files: the episode and its show, as they are.
        if (item.localConfiguration?.uri?.scheme == "file") return metadata
        val station = item.mediaMetadata
        val text = SongInfo.sessionText(station.title?.toString(), station.artist?.toString(), line)
        val extras = Bundle(metadata.extras ?: Bundle.EMPTY)
        line?.let { extras.putString(EXTRA_LINE, it) }
        if (artwork == null) extras.putString(SnapeOs.EXTRA_ART_KIND, SnapeOs.ART_LOGO)
        return metadata.buildUpon()
            .setTitle(text.title)
            .setArtist(text.artist)
            .setAlbumTitle(text.album)
            .setStation(station.title)
            .setArtworkUri(artwork ?: station.artworkUri ?: fallbackArt)
            .setExtras(extras)
            .build()
    }

    /** The song or show the station says is playing ([SongInfo.line]), or null for the station alone. */
    fun setLine(text: String?) {
        if (text == line) return
        line = text
        changed()
    }

    /** Cover art for the song playing, or null for the station logo (the item's artwork). */
    fun setArtwork(uri: Uri?) {
        if (uri == artwork) return
        artwork = uri
        changed()
    }

    private fun changed() {
        val metadata = mediaMetadata
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build())
        listeners.forEach {
            it.onMediaMetadataChanged(metadata)
            it.onEvents(this, events)
        }
    }

    companion object {
        /** Extra: the song on one line ("Artist - Song"), or the station's other text. Absent if none. */
        const val EXTRA_LINE = "mg4.nowPlaying"
    }
}
