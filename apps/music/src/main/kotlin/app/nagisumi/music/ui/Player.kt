// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import app.nagisumi.core.media.data.db.MediaEntity
import app.nagisumi.core.playback.ui.components.MusicMiniPlayerFrame
import app.nagisumi.music.LocalContainer
import app.nagisumi.music.R
import app.nagisumi.core.design.components.GlassSheet
import app.nagisumi.core.design.components.chromeGlass
import app.nagisumi.core.design.components.rememberHaptics
import app.nagisumi.core.design.theme.NgColors
import app.nagisumi.core.design.theme.NgRadius
import app.nagisumi.core.design.theme.NgSpace
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
private fun currentSong(): MediaEntity? {
    val c = LocalContainer.current
    val state by c.music.state.collectAsStateWithLifecycle()
    val id = state.currentId
    val item by remember(id) { if (id == null) flowOf(null) else c.library.item(id) }.collectAsStateWithLifecycle(null)
    return item
}

@Composable
private fun rememberPosition(): Long {
    val c = LocalContainer.current
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { pos = c.music.position(); delay(500) } }
    return pos
}

/** Floating glass mini player (same fixed chrome token as the bottom nav). */
@Composable
fun MiniPlayer(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val state by c.music.state.collectAsStateWithLifecycle()
    val song = currentSong()
    MusicMiniPlayerFrame(visible = song != null, onOpen = onOpen, modifier = modifier) {
        val s = song ?: return@MusicMiniPlayerFrame
        val pos = rememberPosition()
        Row(Modifier.padding(NgSpace.s), verticalAlignment = Alignment.CenterVertically) {
            MediaThumb(s, Modifier.size(44.dp).clip(NgRadius.Small))
            Column(Modifier.weight(1f).padding(horizontal = NgSpace.m)) {
                Text(s.songTitle, style = MaterialTheme.typography.bodyMedium, color = NgColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.error ?: s.songSubtitle, style = MaterialTheme.typography.bodySmall, color = NgColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { c.music.toggle() }) {
                Icon(if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (state.playing) stringResource(R.string.music_pause) else stringResource(R.string.music_play), tint = NgColors.TextPrimary)
            }
            IconButton(onClick = { c.music.next() }) { Icon(Icons.Outlined.SkipNext, stringResource(R.string.music_next), tint = NgColors.TextPrimary) }
        }
        val dur = state.durationMs.takeIf { it > 0 } ?: s.durationMs
        if (dur > 0) Box(Modifier.fillMaxWidth().padding(horizontal = NgSpace.m).padding(bottom = 6.dp).height(2.dp).clip(NgRadius.Pill).background(NgColors.GlassFillStrong)) {
            Box(Modifier.fillMaxWidth((pos.toFloat() / dur).coerceIn(0f, 1f)).height(2.dp).background(NgColors.TextPrimary))
        }
    }
}

/** Full-screen player with artwork, seek bar, controls, like, queue and add-to-playlist. */
@Composable
fun PlayerScreen(onBack: () -> Unit) {
    val c = LocalContainer.current
    val haptics = rememberHaptics()
    val state by c.music.state.collectAsStateWithLifecycle()
    val song = currentSong()
    val pos = rememberPosition()
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var queue by remember { mutableStateOf(false) }
    var playlist by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(NgColors.Background)) {
        // Soft blurred artwork wash behind everything (monochrome-friendly, low opacity).
        song?.let { MediaThumb(it, Modifier.fillMaxSize().background(NgColors.Background), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(NgColors.Background.copy(alpha = 0.86f)))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = NgSpace.xl)) {
            Row(Modifier.fillMaxWidth().padding(vertical = NgSpace.s), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.music_close_player), tint = NgColors.TextPrimary) }
                Text(stringResource(R.string.music_now_playing), style = MaterialTheme.typography.labelLarge, color = NgColors.TextSecondary, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { queue = true }) { Icon(Icons.AutoMirrored.Outlined.QueueMusic, stringResource(R.string.music_queue), tint = NgColors.TextPrimary) }
            }
            Spacer(Modifier.height(NgSpace.xl))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).chromeGlass(NgRadius.Large), contentAlignment = Alignment.Center) {
                if (song != null) MediaThumb(song, Modifier.fillMaxSize().clip(NgRadius.Large))
            }
            Spacer(Modifier.height(NgSpace.xxl))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song?.songTitle ?: stringResource(R.string.music_nothing_playing), style = MaterialTheme.typography.headlineSmall, color = NgColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(state.error ?: song?.songSubtitle.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = NgColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (song != null) {
                    IconButton(onClick = { playlist = true }) { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, stringResource(R.string.music_add_to_playlist), tint = NgColors.TextPrimary) }
                    IconButton(onClick = { haptics.confirm(); c.appScope.launch { c.library.setLiked(song.id, !song.liked) } }) {
                        Icon(if (song.liked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder, stringResource(R.string.music_like), tint = if (song.liked) NgColors.Like else NgColors.TextPrimary)
                    }
                }
            }
            Spacer(Modifier.height(NgSpace.l))
            val dur = (state.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0L).coerceAtLeast(1L)
            Slider(
                value = if (dragging) dragValue else (pos.toFloat() / dur).coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = { c.music.seekTo((dragValue * dur).toLong()); dragging = false },
                colors = SliderDefaults.colors(thumbColor = NgColors.TextPrimary, activeTrackColor = NgColors.TextPrimary, inactiveTrackColor = NgColors.GlassFillStrong),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(Fmt.duration(if (dragging) (dragValue * dur).toLong() else pos), style = MaterialTheme.typography.labelSmall, color = NgColors.TextTertiary)
                Spacer(Modifier.weight(1f))
                Text(Fmt.duration(dur), style = MaterialTheme.typography.labelSmall, color = NgColors.TextTertiary)
            }
            Spacer(Modifier.height(NgSpace.l))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { haptics.tick(); c.music.setShuffle(!state.shuffle) }) {
                    Icon(Icons.Outlined.Shuffle, stringResource(R.string.music_shuffle), tint = if (state.shuffle) NgColors.TextPrimary else NgColors.TextTertiary)
                }
                IconButton(onClick = { c.music.previous() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.SkipPrevious, stringResource(R.string.music_previous), tint = NgColors.TextPrimary, modifier = Modifier.size(36.dp)) }
                Box(
                    Modifier.size(76.dp).clip(NgRadius.Pill).background(NgColors.Accent).clickable { haptics.tick(); c.music.toggle() },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (state.playing) stringResource(R.string.music_pause) else stringResource(R.string.music_play), tint = NgColors.OnAccent, modifier = Modifier.size(40.dp)) }
                IconButton(onClick = { c.music.next() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.SkipNext, stringResource(R.string.music_next), tint = NgColors.TextPrimary, modifier = Modifier.size(36.dp)) }
                IconButton(onClick = { haptics.tick(); c.music.cycleRepeat() }) {
                    Icon(
                        if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat, stringResource(R.string.music_repeat),
                        tint = if (state.repeat == Player.REPEAT_MODE_OFF) NgColors.TextTertiary else NgColors.TextPrimary,
                    )
                }
            }
        }
    }
    if (queue) QueueSheet(onDismiss = { queue = false })
    if (playlist && song != null) PlaylistSheet(song, onDismiss = { playlist = false })
}

@Composable
private fun QueueSheet(onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val state by c.music.state.collectAsStateWithLifecycle()
    val songs by remember(c.library) { c.library.rawPlaylistSongs() }
        .collectAsStateWithLifecycle(emptyList())
    val byId = remember(songs) { songs.associateBy { it.id } }
    GlassSheet(onDismiss) { _ ->
        SheetTitle(stringResource(R.string.music_queue_count, state.queue.size))
        Text(stringResource(R.string.music_live_queue_subtitle), color = NgColors.TextSecondary)
        LazyColumn(Modifier.fillMaxWidth().height(NgSpace.xxl * 13), state = rememberLazyListState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))) {
            itemsIndexed(state.queue, key = { i, mediaId -> "$i-$mediaId" }) { i, mediaId ->
                val m = byId[mediaId]
                Row(
                    Modifier.fillMaxWidth().clip(NgRadius.Small).clickable(enabled = m != null) { c.music.skipTo(i) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (m != null) MediaThumb(m, Modifier.size(40.dp).clip(NgRadius.Small))
                    Column(Modifier.weight(1f).padding(horizontal = NgSpace.m)) {
                        Text(m?.songTitle ?: stringResource(R.string.music_playlist_missing), color = if (i == state.index) NgColors.TextPrimary else NgColors.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(m?.songSubtitle.orEmpty(), color = NgColors.TextTertiary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { c.music.move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.music_move_up), tint = NgColors.TextSecondary) }
                    IconButton(onClick = { c.music.move(i, i + 1) }, enabled = i < state.queue.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.music_move_down), tint = NgColors.TextSecondary) }
                    IconButton(onClick = { c.music.remove(i) }) { Icon(Icons.Outlined.Close, stringResource(R.string.music_remove), tint = NgColors.TextSecondary) }
                }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
