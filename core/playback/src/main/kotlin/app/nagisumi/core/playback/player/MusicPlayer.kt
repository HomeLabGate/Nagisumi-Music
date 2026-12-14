// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.core.playback.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.core.media.data.repo.LibraryRepository
import app.nagisumi.core.playback.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MusicState(
    val currentId: Long? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    /** Player.REPEAT_MODE_OFF / ONE / ALL. */
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<Long> = emptyList(),
    val index: Int = 0,
    val error: String? = null,
)

internal fun nextRepeatMode(current: Int): Int = when (current) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

/** UI-side wrapper around a [MediaController] connected to [MusicService]. */
class MusicPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
) {
    private val _state = MutableStateFlow(MusicState())
    val state: StateFlow<MusicState> = _state.asStateFlow()
    private var controller: MediaController? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.mediaId?.toLongOrNull()?.let { id ->
                scope.launch { library.markWatched(id) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = if (error.errorCode in 2000..2999) {
                R.string.playback_server_unreachable
            } else {
                R.string.playback_song_failed
            }
            _state.value = _state.value.copy(error = context.getString(message))
        }
    }

    private suspend fun connect(): MediaController {
        controller?.let { return it }
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val connected = MediaController.Builder(context, token).buildAsync().await()
        connected.addListener(listener)
        controller = connected
        publish(connected)
        return connected
    }

    /** Reattach to a running service after activity recreation. */
    fun attach() {
        scope.launch(Dispatchers.Main) { runCatching { connect() } }
    }

    private fun publish(player: Player) {
        val ids = (0 until player.mediaItemCount).mapNotNull {
            player.getMediaItemAt(it).mediaId.toLongOrNull()
        }
        _state.value = MusicState(
            currentId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            playing = player.isPlaying,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            durationMs = player.duration.coerceAtLeast(0),
            shuffle = player.shuffleModeEnabled,
            repeat = player.repeatMode,
            queue = ids,
            index = player.currentMediaItemIndex,
            error = _state.value.error.takeIf { player.playerError != null },
        )
    }

    fun position(): Long = controller?.currentPosition ?: 0L

    private fun item(media: MediaEntity) = MediaItem.Builder()
        .setMediaId(media.id.toString())
        .build()

    fun play(songs: List<MediaEntity>, start: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        scope.launch(Dispatchers.Main) {
            val connected = connect()
            connected.shuffleModeEnabled = shuffle
            val startIndex = if (shuffle && start == 0) {
                songs.indices.random()
            } else {
                start.coerceIn(songs.indices)
            }
            connected.setMediaItems(songs.map(::item), startIndex, 0)
            connected.prepare()
            connected.play()
        }
    }

    fun playNext(song: MediaEntity) = withController { controller ->
        if (controller.mediaItemCount == 0) {
            controller.setMediaItem(item(song))
            controller.prepare()
            controller.play()
        } else {
            controller.addMediaItem(controller.currentMediaItemIndex + 1, item(song))
        }
    }

    fun enqueue(song: MediaEntity) = withController { controller ->
        if (controller.mediaItemCount == 0) {
            controller.setMediaItem(item(song))
            controller.prepare()
            controller.play()
        } else {
            controller.addMediaItem(item(song))
        }
    }

    fun toggle() = withController { controller ->
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
            controller.play()
        }
    }

    fun next() = withController { it.seekToNextMediaItem() }

    fun previous() = withController { it.seekToPrevious() }

    fun seekTo(ms: Long) = withController { it.seekTo(ms) }

    fun skipTo(index: Int) = withController {
        it.seekToDefaultPosition(index)
        it.play()
    }

    fun remove(index: Int) = withController { it.removeMediaItem(index) }

    fun move(from: Int, to: Int) = withController {
        if (to in 0 until it.mediaItemCount) it.moveMediaItem(from, to)
    }

    fun setShuffle(on: Boolean) = withController { it.shuffleModeEnabled = on }

    fun cycleRepeat() = withController { it.repeatMode = nextRepeatMode(it.repeatMode) }

    fun stop() = withController {
        it.stop()
        it.clearMediaItems()
    }

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch(Dispatchers.Main) { runCatching { block(connect()) } }
    }

    /** Service side: resolve a media id to a playable item with metadata and artwork. */
    suspend fun resolve(request: MediaItem): MediaItem? = withContext(Dispatchers.IO) {
        val media = request.mediaId.toLongOrNull()?.let { library.itemNow(it) }
            ?: return@withContext null
        val playUri = library.playback(media).uri
        val metadata = MediaMetadata.Builder()
            .setTitle(media.title ?: media.name.substringBeforeLast('.'))
            .setArtist(media.artist)
            .setAlbumTitle(media.album)
            .setTrackNumber(media.trackNo.takeIf { it > 0 })
            .setIsPlayable(true)
            .setIsBrowsable(false)
        val thumb = media.thumbUri
        when {
            thumb == null -> Unit
            thumb.startsWith(AudioArt.SCHEME + ":") -> {
                AudioArt.read(context, AudioArt.fileUriOf(thumb))?.let {
                    metadata.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            else -> metadata.setArtworkUri(Uri.parse(thumb))
        }
        MediaItem.Builder()
            .setMediaId(request.mediaId)
            .setUri(playUri)
            .setMimeType(media.mime)
            .setMediaMetadata(metadata.build())
            .build()
    }
}
