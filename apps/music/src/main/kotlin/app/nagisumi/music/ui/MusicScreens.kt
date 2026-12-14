// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.nagisumi.core.design.theme.NgRadius
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.music.LocalContainer
import app.nagisumi.music.R
import app.nagisumi.core.design.components.swipeTabs
import app.nagisumi.core.design.components.EmptyState
import app.nagisumi.core.design.components.FloatingNavReserve
import app.nagisumi.core.design.components.GlassPill
import app.nagisumi.core.design.components.GlassScreen
import app.nagisumi.core.design.components.GlassSheet
import app.nagisumi.core.design.components.LargeTitle
import app.nagisumi.core.design.components.SettingsRow
import app.nagisumi.core.design.components.collapsedState
import app.nagisumi.core.design.components.rememberHaptics
import app.nagisumi.core.design.theme.NgColors
import app.nagisumi.core.design.theme.NgSpace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** What a song list shows. Encoded in the `music/{kind}?arg=` route. */
sealed class MusicList(val kind: String, val arg: String, val title: String) {
    class Artist(name: String) : MusicList("artist", name, name)
    class Album(name: String) : MusicList("album", name, name)
    class Folder(path: String) : MusicList("folder", path, path.substringAfterLast('/'))
    object Liked : MusicList("liked", "", "")
    object Recent : MusicList("recent", "", "")

    fun route() = "music/$kind?arg=${android.net.Uri.encode(arg)}"

    fun flow(repo: app.nagisumi.core.media.data.repo.LibraryRepository, showHidden: Boolean): Flow<List<MediaEntity>> = when (this) {
        is Artist -> repo.artistSongs(arg, showHidden)
        is Album -> repo.albumSongs(arg, showHidden)
        is Folder -> repo.folderSongs(arg, showHidden)
        Liked -> repo.likedSongs(showHidden)
        Recent -> repo.recentSongs(showHidden)
    }

    companion object {
        fun from(kind: String, arg: String): MusicList = when (kind) {
            "artist" -> Artist(arg)
            "album" -> Album(arg)
            "folder" -> Folder(arg)
            "recent" -> Recent
            else -> Liked
        }
    }
}

private enum class MusicTab(val label: Int) {
    SONGS(R.string.music_songs),
    ARTISTS(R.string.music_artists),
    ALBUMS(R.string.music_albums),
    FOLDERS(R.string.music_folders),
    PLAYLISTS(R.string.music_playlists),
}

val MediaEntity.songTitle: String get() = title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.')
val MediaEntity.songSubtitle: String
    @Composable get() = listOfNotNull(
        artist?.takeIf { it.isNotBlank() },
        album?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifEmpty { relativePath.ifEmpty { stringResource(R.string.music_unknown_artist) } }

/** The Music tab: songs, artists, albums, folders and playlists from every source. */
@Composable
fun MusicScreen(
    onOpenList: (MusicList) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onAddFolder: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val container = LocalContainer.current
    val repo = container.library
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(MusicTab.SONGS) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val songs by remember(repo, query) { if (query.isBlank()) repo.songs(false) else repo.searchSongs(query, false) }.collectAsStateWithLifecycle(emptyList())
    val artists by remember(repo) { repo.artists(false) }.collectAsStateWithLifecycle(emptyList())
    val albums by remember(repo) { repo.albums(false) }.collectAsStateWithLifecycle(emptyList())
    val folders by remember(repo) { repo.musicFolders(false) }.collectAsStateWithLifecycle(emptyList())
    val playlists by remember(repo) { repo.playlists(false) }.collectAsStateWithLifecycle(emptyList())
    val list = rememberLazyListState()
    val collapsed by list.collapsedState()
    var actions by remember { mutableStateOf<MediaEntity?>(null) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun play(items: List<MediaEntity>, index: Int, shuffle: Boolean = false) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        container.music.play(items, index, shuffle)
    }

    GlassScreen(
        title = stringResource(R.string.music_music),
        collapsed = collapsed,
        onSettings = onOpenAbout,
        actions = {
            IconButton(onClick = onAddFolder) {
                Icon(Icons.Outlined.Folder, stringResource(R.string.music_add_music_folder), tint = NgColors.TextPrimary)
            }
            IconButton(onClick = { tab = MusicTab.SONGS; searching = !searching; if (!searching) query = "" }) { Icon(Icons.Outlined.Search, stringResource(R.string.music_search_songs), tint = NgColors.TextPrimary) }
        },
    ) { mod ->
        LazyColumn(
            modifier = mod.swipeTabs(MusicTab.entries.size, tab.ordinal) { tab = MusicTab.entries[it] },
            state = list,
            contentPadding = PaddingValues(
                start = NgSpace.m, end = NgSpace.m,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + FloatingNavReserve + NgSpace.xxl * 2,
            ),
            verticalArrangement = Arrangement.spacedBy(NgSpace.xs / 2),
        ) {
            item { LargeTitle(stringResource(R.string.music_music), horizontalPadding = NgSpace.s) }
            if (searching) {
                item {
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text(stringResource(R.string.music_songs_artists_albums)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = NgSpace.s, vertical = NgSpace.s))
                }
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = NgSpace.s, vertical = NgSpace.s), horizontalArrangement = Arrangement.spacedBy(NgSpace.s)) {
                    MusicTab.entries.forEach { t -> GlassPill(stringResource(t.label), selected = t == tab, onClick = { tab = t }) }
                }
            }
            val s = songs
            if (s.isEmpty() && query.isBlank() && tab != MusicTab.PLAYLISTS) {
                item {
                    EmptyState(Icons.Outlined.LibraryMusic, stringResource(R.string.music_no_music_yet),
                        stringResource(R.string.music_choose_a_folder_to_add_songs_to_your_library)) {
                        GlassPill(stringResource(R.string.music_add_music_folder), selected = true, onClick = onAddFolder)
                    }
                }
            } else when (tab) {
                MusicTab.SONGS -> {
                    if (s.isNotEmpty()) item {
                        Row(Modifier.padding(horizontal = NgSpace.s, vertical = NgSpace.s), horizontalArrangement = Arrangement.spacedBy(NgSpace.s)) {
                            GlassPill(stringResource(R.string.music_play), selected = true, icon = Icons.Outlined.PlayArrow, onClick = { play(s, 0) })
                            GlassPill(stringResource(R.string.music_shuffle), selected = false, icon = Icons.Outlined.Shuffle, onClick = { play(s, 0, shuffle = true) })
                        }
                    }
                    songRows(s, onPlay = { i -> play(s, i) }, onMore = { actions = it })
                }
                MusicTab.ARTISTS -> items(artists, key = { "ar" + it.artist }) { a ->
                    ListRow(a.artist, subtitle = stringResource(R.string.music_artist_counts, a.albums, a.songs),
                        leading = { Cover(a.cover, Icons.Outlined.Person, round = true) }, onClick = { onOpenList(MusicList.Artist(a.artist)) })
                }
                MusicTab.ALBUMS -> items(albums, key = { "al" + it.album }) { a ->
                    ListRow(a.album, subtitle = listOfNotNull(a.artist, stringResource(R.string.music_song_count, a.songs)).joinToString(" · "),
                        leading = { Cover(a.cover, Icons.Outlined.Album) }, onClick = { onOpenList(MusicList.Album(a.album)) })
                }
                MusicTab.FOLDERS -> items(folders, key = { "fo" + it.folder }) { f ->
                    ListRow(f.folder.substringAfterLast('/').ifEmpty { f.folder }, subtitle = stringResource(R.string.music_folder_count, f.folder, f.songs),
                        leading = { Cover(null, Icons.Outlined.Folder) }, onClick = { onOpenList(MusicList.Folder(f.folder)) })
                }
                MusicTab.PLAYLISTS -> {
                    item { ListRow(stringResource(R.string.music_liked_songs), leading = { Cover(null, Icons.Outlined.Favorite) }, onClick = { onOpenList(MusicList.Liked) }) }
                    item { ListRow(stringResource(R.string.music_recently_played), leading = { Cover(null, Icons.Outlined.History) }, onClick = { onOpenList(MusicList.Recent) }) }
                    items(playlists, key = { "pl" + it.id }) { p ->
                        ListRow(p.name, subtitle = stringResource(R.string.music_item_count, p.count), leading = { Cover(null, Icons.AutoMirrored.Outlined.QueueMusic) }, onClick = { onOpenPlaylist(p.id) })
                    }
                }
            }
        }
    }
    actions?.let { SongActionsSheet(it, onDismiss = { actions = null }) }
}

fun LazyListScope.songRows(songs: List<MediaEntity>, onPlay: (Int) -> Unit, onMore: (MediaEntity) -> Unit) {
    itemsIndexed(songs, key = { _, m -> "s" + m.id }) { i, m -> SongRow(m, onClick = { onPlay(i) }, onMore = { onMore(m) }) }
}

@Composable
fun SongRow(m: MediaEntity, onClick: () -> Unit, onMore: () -> Unit) {
    val current by LocalContainer.current.music.state.collectAsStateWithLifecycle()
    val groups by LocalContainer.current.library.musicGroups.collectAsStateWithLifecycle()
    val copies = groups.copiesOf(m.id)
    var playFrom by remember { mutableStateOf(false) }
    if (playFrom) PlayFromSheet(m, onDismiss = { playFrom = false })
    val subtitle = m.songSubtitle
    val playing = current.currentId == m.id || copies.any { it.id == current.currentId }
    ListRow(
        title = m.songTitle,
        subtitle = buildString {
            append(subtitle)
            if (m.durationMs > 0) append(" · ").append(Fmt.duration(m.durationMs))
        },
        leading = {
            Box(contentAlignment = Alignment.Center) {
                MediaThumb(m, Modifier.size(NgSpace.xxl + NgSpace.l).clip(NgRadius.Small))
                if (playing) Box(Modifier.size(NgSpace.xxl + NgSpace.l).clip(NgRadius.Small).background(NgColors.Background.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.PlayArrow, null, tint = NgColors.TextPrimary)
                }
            }
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (copies.size > 1) {
                    Text(
                        stringResource(R.string.music_source_count, copies.size), style = MaterialTheme.typography.labelSmall, color = NgColors.TextTertiary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(NgColors.SurfaceHigh).padding(horizontal = NgSpace.xs, vertical = NgSpace.xs / 2),
                    )
                    Spacer(Modifier.width(NgSpace.xs))
                }
                if (m.liked) Icon(Icons.Outlined.Favorite, stringResource(R.string.music_liked), tint = NgColors.Like, modifier = Modifier.size(NgSpace.l))
                IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.music_more), tint = NgColors.TextSecondary) }
            }
        },
        onClick = onClick,
        onLongClick = if (copies.size > 1) ({ playFrom = true }) else null,
    )
}

/** Pick which source copy of a merged song to play. */
@Composable
fun PlayFromSheet(m: MediaEntity, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val groups by container.library.musicGroups.collectAsStateWithLifecycle()
    val names by remember { container.library.sourceNames() }.collectAsStateWithLifecycle(emptyMap())
    val copies = groups.copiesOf(m.id)
    GlassSheet(onDismiss) { close ->
        SheetTitle(stringResource(R.string.music_play_from))
        Text(m.songTitle, color = NgColors.TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = NgSpace.m))
        copies.forEachIndexed { i, c ->
            SettingsRow(
                names[c.sourceId]?.removePrefix("♫ ") ?: stringResource(R.string.music_source_name, c.sourceId),
                subtitle = listOfNotNull(
                    c.name.substringAfterLast('.', "").uppercase().takeIf { it.isNotEmpty() && it.length <= 5 },
                    c.durationMs.takeIf { it > 0 }?.let { Fmt.duration(it) },
                    if (i == 0) stringResource(R.string.music_preferred) else null,
                    if (c.liked) stringResource(R.string.music_liked) else null,
                ).joinToString(" · "),
                icon = Icons.Outlined.PlayArrow,
                onClick = { container.music.play(listOf(c), 0); close() },
            )
        }
    }
}

@Composable
fun Cover(model: String?, fallback: androidx.compose.ui.graphics.vector.ImageVector, round: Boolean = false, size: androidx.compose.ui.unit.Dp = NgSpace.xxl + NgSpace.l) {
    val auth = LocalContainer.current.auth
    val shape = if (round) NgRadius.Pill else NgRadius.Small
    Box(Modifier.size(size).clip(shape).background(app.nagisumi.core.design.theme.NgColors.Surface), contentAlignment = Alignment.Center) {
        Icon(fallback, null, tint = NgColors.TextTertiary)
        if (model != null) {
            val ctx = LocalContext.current
            val req = remember(model) { coil3.request.ImageRequest.Builder(ctx).data(auth.resolve(model)).memoryCacheKey(model).diskCacheKey(model).build() }
            coil3.compose.AsyncImage(req, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

/** Like / play next / queue / add to playlist for one song. */
@Composable
fun SongActionsSheet(m: MediaEntity, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val haptics = rememberHaptics()
    var playlist by remember { mutableStateOf(false) }
    var playFrom by remember { mutableStateOf(false) }
    if (playlist) { PlaylistSheet(m, onDismiss = { playlist = false; onDismiss() }); return }
    if (playFrom) { PlayFromSheet(m, onDismiss = { playFrom = false; onDismiss() }); return }
    GlassSheet(onDismiss) { close ->
        SheetTitle(m.songTitle)
        Text(m.songSubtitle, color = NgColors.TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = NgSpace.m))
        SettingsRow(if (m.liked) stringResource(R.string.music_unlike) else stringResource(R.string.music_like), icon = if (m.liked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder, onClick = {
            haptics.confirm(); container.appScope.launch { container.library.setLiked(m.id, !m.liked) }; close()
        })
        SettingsRow(stringResource(R.string.music_play_next), icon = Icons.Outlined.SkipNext, onClick = { container.music.playNext(m); close() })
        val groups by container.library.musicGroups.collectAsStateWithLifecycle()
        val copies = groups.copiesOf(m.id)
        if (copies.size > 1) SettingsRow(stringResource(R.string.music_play_from), subtitle = stringResource(R.string.music_source_description, copies.size), icon = Icons.Outlined.PlayArrow, onClick = { playFrom = true })
        SettingsRow(stringResource(R.string.music_add_to_queue), icon = Icons.AutoMirrored.Outlined.QueueMusic, onClick = { container.music.enqueue(m); close() })
        SettingsRow(stringResource(R.string.music_add_to_playlist), icon = Icons.AutoMirrored.Outlined.PlaylistAdd, onClick = { playlist = true })
    }
}

/** Songs of an artist / album / folder / liked / recent. */
@Composable
fun MusicListScreen(spec: MusicList, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val container = LocalContainer.current
    val songs by remember(spec) { spec.flow(container.library, false) }
        .collectAsStateWithLifecycle(emptyList())
    val title = when (spec) {
        MusicList.Liked -> stringResource(R.string.music_liked_songs)
        MusicList.Recent -> stringResource(R.string.music_recently_played)
        else -> spec.title.ifEmpty { stringResource(R.string.music_music) }
    }
    val list = rememberLazyListState()
    val collapsed by list.collapsedState()
    var actions by remember { mutableStateOf<MediaEntity?>(null) }
    GlassScreen(title = title, collapsed = collapsed, onBack = onBack, overlay = {
        MiniPlayer(onOpen = onOpenPlayer, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = NgSpace.l))
    }) { mod ->
        LazyColumn(
            modifier = mod, state = list,
            contentPadding = PaddingValues(start = NgSpace.m, end = NgSpace.m, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + FloatingNavReserve + NgSpace.xxl),
            verticalArrangement = Arrangement.spacedBy(NgSpace.xs / 2),
        ) {
            item {
                Column {
                    LargeTitle(title, stringResource(R.string.music_songs_duration, songs.size, Fmt.duration(songs.sumOf { it.durationMs.coerceAtLeast(0) })), horizontalPadding = NgSpace.s)
                    if (songs.isNotEmpty()) Row(Modifier.padding(horizontal = NgSpace.s, vertical = NgSpace.s), horizontalArrangement = Arrangement.spacedBy(NgSpace.s)) {
                        GlassPill(stringResource(R.string.music_play), selected = true, icon = Icons.Outlined.PlayArrow, onClick = { container.music.play(songs, 0) })
                        GlassPill(stringResource(R.string.music_shuffle), selected = false, icon = Icons.Outlined.Shuffle, onClick = { container.music.play(songs, 0, shuffle = true) })
                    }
                }
            }
            if (songs.isEmpty()) item { EmptyState(Icons.Outlined.LibraryMusic, stringResource(R.string.music_nothing_here), stringResource(R.string.music_no_songs_match)) }
            songRows(songs, onPlay = { container.music.play(songs, it) }, onMore = { actions = it })
        }
    }
    actions?.let { SongActionsSheet(it, onDismiss = { actions = null }) }
}

@Composable
internal fun Spacer8() = Spacer(Modifier.width(NgSpace.s))
