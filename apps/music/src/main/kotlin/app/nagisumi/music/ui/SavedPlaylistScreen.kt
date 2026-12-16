// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nagisumi.core.design.components.GlassPill
import app.nagisumi.core.design.components.GlassScreen
import app.nagisumi.core.design.components.LargeTitle
import app.nagisumi.core.design.components.SettingsRow
import app.nagisumi.core.design.components.collapsedState
import app.nagisumi.core.design.theme.NgSpace
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.music.LocalContainer
import app.nagisumi.music.PlaylistChange
import app.nagisumi.music.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun SavedPlaylistScreen(id: Long, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val container = LocalContainer.current
    val repo = container.library
    val store = container.playlists
    val list by remember(repo, id) { repo.playlist(id) }.collectAsStateWithLifecycle(null)
    val entries by remember(store, id) { store.tracks(id) }.collectAsStateWithLifecycle(emptyList())
    val playable = remember(entries) { entries.filter { it.media != null } }
    val title = list?.name ?: stringResource(R.string.music_playlists)
    val scroll = rememberLazyListState()
    val collapsed by scroll.collapsedState()
    val scope = rememberCoroutineScope()
    val feedback = remember { SnackbarHostState() }
    val editFailed = stringResource(R.string.music_playlist_edit_failed)
    val undoFailed = stringResource(R.string.music_playlist_undo_failed)
    val undoLabel = stringResource(R.string.music_playlist_undo)
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    var selection by remember(id) { mutableStateOf<Set<String>>(emptySet()) }
    var renaming by rememberSaveable(id) { mutableStateOf(false) }
    var name by rememberSaveable(id) { mutableStateOf("") }
    var actionSong by remember(id) { mutableStateOf<MediaEntity?>(null) }

    fun change(action: suspend () -> PlaylistChange?, description: String) {
        scope.launch {
            try {
                val result = action() ?: return@launch
                feedback.currentSnackbarData?.dismiss()
                if (feedback.showSnackbar(description, actionLabel = undoLabel,
                        withDismissAction = true, duration = SnackbarDuration.Long
                    ) == SnackbarResult.ActionPerformed && !store.undo(result)
                ) feedback.showSnackbar(undoFailed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                feedback.showSnackbar(editFailed)
            }
        }
    }

    fun play(start: Int, shuffle: Boolean) {
        // A fresh snapshot is made only on an explicit Play or Shuffle tap.
        container.music.play(playable.mapNotNull { it.media }, start, shuffle)
    }

    GlassScreen(title, collapsed, onBack = onBack, overlay = {
        MiniPlayer(
            onOpen = onOpenPlayer,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
        SnackbarHost(
            feedback,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(bottom = NgSpace.xxl * 3),
        )
    }) { modifier ->
        LazyColumn(
            modifier.padding(horizontal = NgSpace.m),
            state = scroll,
            contentPadding = PaddingValues(
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                    NgSpace.xxl * 3,
            ),
        ) {
            item {
                LargeTitle(title, stringResource(R.string.music_saved_playlist_subtitle))
                if (list != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(NgSpace.s)) {
                        if (editing) {
                            TextButton(onClick = {
                                name = title
                                renaming = true
                            }) { Text(stringResource(R.string.music_playlist_rename)) }
                            GlassPill(
                                stringResource(R.string.music_playlist_done),
                                selected = true,
                                onClick = { editing = false; selection = emptySet() },
                            )
                        } else {
                            GlassPill(
                                stringResource(R.string.music_playlist_edit),
                                selected = false, onClick = { editing = true },
                            )
                            if (playable.isNotEmpty()) GlassPill(
                                stringResource(R.string.music_shuffle), selected = true,
                                onClick = { play(0, true) },
                            )
                        }
                    }
                }
                if (editing && selection.isNotEmpty()) {
                    val removed = stringResource(R.string.music_playlist_removed)
                    TextButton(onClick = {
                        val selected = selection
                        selection = emptySet()
                        change({ store.remove(id, selected) }, removed)
                    }) { Text(stringResource(R.string.music_playlist_remove_selected, selection.size)) }
                }
            }
            itemsIndexed(entries, key = { _, row -> row.entry.key }) { index, row ->
                val item = row.media
                val key = row.entry.key
                if (editing) {
                    val moved = stringResource(R.string.music_playlist_moved)
                    val checked = key in selection
                    fun select() {
                        selection = if (checked) selection - key else selection + key
                    }
                    ListRow(
                        title = item?.songTitle ?: stringResource(R.string.music_playlist_missing),
                        subtitle = stringResource(R.string.music_playlist_position, index + 1),
                        leading = { Checkbox(checked, onCheckedChange = { select() }) },
                        onClick = ::select,
                        trailing = {
                            Row {
                                IconButton(enabled = index > 0,
                                    onClick = { change({ store.move(id, key, -1) }, moved) }) {
                                    Icon(Icons.Outlined.KeyboardArrowUp,
                                        stringResource(R.string.music_playlist_move_up, index + 1))
                                }
                                IconButton(enabled = index < entries.lastIndex,
                                    onClick = { change({ store.move(id, key, 1) }, moved) }) {
                                    Icon(Icons.Outlined.KeyboardArrowDown,
                                        stringResource(R.string.music_playlist_move_down, index + 1))
                                }
                            }
                        },
                    )
                } else if (item != null) {
                    SongRow(item, onClick = {
                        val start = playable.indexOfFirst { it.entry.key == key }
                        if (start >= 0) play(start, false)
                    }, onMore = { actionSong = item })
                } else SettingsRow(
                    title = stringResource(R.string.music_playlist_missing),
                    subtitle = stringResource(R.string.music_playlist_position, index + 1),
                )
            }
        }
    }

    if (renaming) {
        val renamed = stringResource(R.string.music_playlist_renamed)
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.music_playlist_rename)) },
            text = {
                OutlinedTextField(name, { name = it.take(100) },
                    label = { Text(stringResource(R.string.music_playlist_name)) }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && name.trim() != title, onClick = {
                    val old = title
                    val next = name.trim()
                    renaming = false
                    scope.launch {
                        try {
                            repo.renamePlaylist(id, next)
                            feedback.currentSnackbarData?.dismiss()
                            if (feedback.showSnackbar(renamed, actionLabel = undoLabel,
                                    withDismissAction = true, duration = SnackbarDuration.Long,
                                ) == SnackbarResult.ActionPerformed
                            ) {
                                if (repo.playlist(id).first()?.name == next) repo.renamePlaylist(id, old)
                                else feedback.showSnackbar(undoFailed)
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            feedback.showSnackbar(editFailed)
                        }
                    }
                }) { Text(stringResource(R.string.music_playlist_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
    actionSong?.let { SongActionsSheet(it) { actionSong = null } }
}
