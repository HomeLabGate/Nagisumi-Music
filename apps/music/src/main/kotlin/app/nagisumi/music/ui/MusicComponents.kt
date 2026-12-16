// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nagisumi.core.design.components.GlassIconButton
import app.nagisumi.core.design.components.GlassSheet
import app.nagisumi.core.design.components.SettingsRow
import app.nagisumi.core.design.theme.NgColors
import app.nagisumi.core.design.theme.NgRadius
import app.nagisumi.core.design.theme.NgSpace
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.core.playback.player.AudioArt
import app.nagisumi.music.LocalContainer
import app.nagisumi.music.R
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListRow(
    title: String,
    subtitle: String? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(NgSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NgSpace.m),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    color = NgColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

@Composable
internal fun MediaThumb(
    song: MediaEntity,
    modifier: Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val auth = LocalContainer.current.auth
    val art = song.thumbUri
    Box(modifier.background(NgColors.Surface), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.LibraryMusic, null, tint = NgColors.TextTertiary)
        if (art != null) {
            val model = remember(art, context, auth) {
                val uri = if (art.startsWith(AudioArt.SCHEME + ":")) {
                    art
                } else {
                    auth.resolve(art)
                }
                ImageRequest.Builder(context).data(uri).memoryCacheKey(art).build()
            }
            AsyncImage(model, null, Modifier.matchParentSize(), contentScale = contentScale)
        }
    }
}

@Composable
internal fun SheetTitle(title: String) {
    Text(
        title,
        color = NgColors.TextPrimary,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(bottom = NgSpace.m),
    )
}

internal object Fmt {
    fun duration(ms: Long): String {
        val seconds = ms.coerceAtLeast(0L) / 1000
        val minutes = seconds / 60
        return if (minutes < 60) String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60)
    }
}

@Composable
internal fun PlaylistSheet(item: MediaEntity, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val repo = container.library
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val failure = stringResource(R.string.music_playlist_edit_failed)
    val lists by remember(container.playlists) { container.playlists.lists() }.collectAsStateWithLifecycle(emptyList())
    var name by rememberSaveable(item.id) { mutableStateOf("") }
    GlassSheet(onDismiss) {
        SheetTitle(stringResource(R.string.music_add_to_playlist))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NgSpace.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                name,
                { name = it },
                placeholder = { Text(stringResource(R.string.music_new_playlist)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = NgRadius.Card,
            )
            GlassIconButton(
                Icons.Outlined.Add,
                stringResource(R.string.music_create_playlist),
                onClick = {
                    val title = name.trim()
                    if (title.isNotEmpty()) {
                        name = ""
                        scope.launch {
                            try {
                                container.playlists.add(repo.createPlaylist(title), item.id)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                android.widget.Toast.makeText(context, failure, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                label = null,
            )
        }
        LazyColumn(Modifier.heightIn(max = NgSpace.xxl * 10)) {
            items(lists, key = { it.id }) { playlist ->
                SettingsRow(
                    title = playlist.name,
                    subtitle = stringResource(R.string.music_item_count, playlist.count),
                    icon = Icons.AutoMirrored.Outlined.PlaylistPlay,
                    onClick = {
                        scope.launch {
                            try {
                                container.playlists.add(playlist.id, item.id)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                android.widget.Toast.makeText(context, failure, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    trailing = { Icon(Icons.Outlined.Add, stringResource(R.string.music_playlist_add_one)) },
                )
            }
        }
        if (lists.isEmpty()) {
            Text(
                stringResource(R.string.music_no_playlists),
                Modifier.padding(vertical = NgSpace.m),
                color = NgColors.TextSecondary,
            )
        }
    }
}
