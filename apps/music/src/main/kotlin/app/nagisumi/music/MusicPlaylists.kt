// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music

import android.content.Context
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.core.media.data.repo.LibraryRepository
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Positional identity lives on an occurrence, not on the library track it points to. */
internal data class PlaylistOccurrence(val key: String, val mediaId: Long)
internal data class PlaylistTrack(val entry: PlaylistOccurrence, val media: MediaEntity?)

internal fun movePlaylistOccurrence(
    entries: List<PlaylistOccurrence>,
    key: String,
    delta: Int,
): List<PlaylistOccurrence> {
    val from = entries.indexOfFirst { it.key == key }
    if (from < 0 || delta !in -1..1) return entries
    val to = (from + delta).coerceIn(entries.indices)
    if (to == from) return entries
    return entries.toMutableList().apply { add(to, removeAt(from)) }
}

internal data class PlaylistChange(
    val playlistId: Long,
    val before: List<PlaylistOccurrence>,
    val after: List<PlaylistOccurrence>,
)

/**
 * Music's copy-on-write ordering. Legacy playlist entries remain readable unchanged until the
 * first Music edit; other suite apps keep the legacy format. Nothing here owns a playback queue.
 */
internal class MusicPlaylists(context: Context, private val library: LibraryRepository) {
    private val prefs = context.getSharedPreferences("music_playlist_order", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val orders = MutableStateFlow(load())

    fun lists() = library.playlists(false).combine(orders) { lists, saved ->
        lists.map { list -> saved[list.id]?.let { list.copy(count = it.size) } ?: list }
    }

    fun tracks(playlistId: Long) = combine(
        library.playlistEntryIds(playlistId), library.rawPlaylistSongs(), orders,
    ) { ids, media, saved ->
        val byId = media.associateBy { it.id }
        (saved[playlistId] ?: legacy(ids)).map { PlaylistTrack(it, byId[it.mediaId]) }
    }.flowOn(Dispatchers.Default)

    suspend fun add(playlistId: Long, mediaId: Long): PlaylistChange? =
        change(playlistId) { it + PlaylistOccurrence(UUID.randomUUID().toString(), mediaId) }

    suspend fun move(playlistId: Long, key: String, delta: Int): PlaylistChange? =
        change(playlistId) { movePlaylistOccurrence(it, key, delta) }

    suspend fun remove(playlistId: Long, selected: Set<String>): PlaylistChange? =
        change(playlistId) { entries -> entries.filterNot { it.key in selected } }

    suspend fun undo(change: PlaylistChange): Boolean = mutex.withLock {
        if (orders.value[change.playlistId] != change.after) return@withLock false
        persist(change.playlistId, change.before)
        true
    }

    private suspend fun change(
        playlistId: Long,
        edit: (List<PlaylistOccurrence>) -> List<PlaylistOccurrence>,
    ): PlaylistChange? = mutex.withLock {
        if (library.playlist(playlistId).first() == null) return@withLock null
        val before = orders.value[playlistId] ?: legacy(library.playlistEntryIds(playlistId).first())
        val after = edit(before)
        if (before == after) return@withLock null
        if (after.size > 5000) throw IOException("Playlist limit reached")
        persist(playlistId, after)
        PlaylistChange(playlistId, before, after)
    }

    private suspend fun persist(id: Long, entries: List<PlaylistOccurrence>) {
        withContext(Dispatchers.IO) {
            val array = JSONArray()
            entries.forEach { item ->
                array.put(JSONObject().put("id", item.key).put("track", item.mediaId))
            }
            if (!prefs.edit().putString("p_$id", array.toString()).commit()) {
                throw IOException("Cannot save playlist order")
            }
            orders.value = orders.value + (id to entries)
        }
    }

    private fun load(): Map<Long, List<PlaylistOccurrence>> = buildMap {
        prefs.all.forEach { (key, raw) ->
            val id = key.removePrefix("p_").toLongOrNull() ?: return@forEach
            if (raw !is String) return@forEach
            runCatching {
                val rows = JSONArray(raw)
                val entries = (0 until rows.length()).map { i ->
                    val item = rows.getJSONObject(i)
                    PlaylistOccurrence(item.getString("id"), item.getLong("track"))
                }.distinctBy { it.key }
                put(id, entries)
            }
        }
    }

    private fun legacy(ids: List<Long>) = ids.map { PlaylistOccurrence("legacy:$it", it) }
}
