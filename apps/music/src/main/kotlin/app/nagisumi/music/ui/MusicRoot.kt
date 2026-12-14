// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import app.nagisumi.core.design.components.NagisumiNavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.nagisumi.core.design.components.FloatingGlassNav
import app.nagisumi.core.design.components.GlassScreen
import app.nagisumi.core.design.components.LargeTitle
import app.nagisumi.core.design.components.LicenseText
import app.nagisumi.core.design.components.NavItem
import app.nagisumi.core.design.components.OpenSourceLicensesScreen
import app.nagisumi.core.design.components.collapsedState
import app.nagisumi.core.design.theme.NgSpace
import app.nagisumi.core.media.data.db.MediaKind
import app.nagisumi.core.servers.ui.LocalNetworkPrompt
import app.nagisumi.music.AppContainer
import app.nagisumi.music.LocalContainer
import app.nagisumi.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MusicRoot(
    container: AppContainer,
    externalAudio: Uri?,
    onCloseExternal: () -> Unit,
    openPlayer: Boolean,
    onPlayerOpened: () -> Unit,
) {
    val context = LocalContext.current
    val nav = rememberNavController()
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var folderError by rememberSaveable { mutableStateOf(false) }
    val defaultFolderName = stringResource(R.string.music_folder_name)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        source = it?.toString()
    }
    LaunchedEffect(source, defaultFolderName) {
        val uri = source?.let(Uri::parse) ?: return@LaunchedEffect
        try {
            container.library.addLocalFolder(
                uri,
                uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultFolderName,
            )
        } catch (_: SecurityException) {
            folderError = true
        } catch (_: java.io.IOException) {
            folderError = true
        }
        source = null
    }
    val player = { nav.navigate("player") { launchSingleTop = true } }
    val about = { nav.navigate("about") { launchSingleTop = true } }
    val servers = { nav.navigate("servers") { launchSingleTop = true } }
    val accounts by container.accounts.accounts.collectAsStateWithLifecycle()
    val back: () -> Unit = { nav.popBackStack() }
    val title = stringResource(R.string.music_music)
    val aboutTitle = stringResource(R.string.music_about)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    CompositionLocalProvider(LocalContainer provides container) {
        NagisumiNavHost(navController = nav, startDestination = "library") {
            composable("library") {
                Box(Modifier.fillMaxSize()) {
                    MusicScreen(
                        onOpenList = { nav.navigate(it.route()) },
                        onOpenPlaylist = { nav.navigate("playlist/$it") },
                        onAddFolder = { picker.launch(null) },
                        onOpenAbout = servers,
                    )
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)) {
                        MiniPlayer(onOpen = player)
                        FloatingGlassNav(
                            items = listOf(
                                NavItem("library", title, Icons.Outlined.LibraryMusic),
                                NavItem("about", aboutTitle, Icons.Outlined.Info),
                            ),
                            selected = "library",
                            onSelect = { if (it == "about") about() },
                        )
                    }
                }
            }
            composable(
                "music/{kind}?arg={arg}",
                arguments = listOf(navArgument("arg") { defaultValue = "" }),
            ) { entry ->
                val kind = entry.arguments?.getString("kind").orEmpty()
                val arg = entry.arguments?.getString("arg").orEmpty()
                MusicListScreen(MusicList.from(kind, arg), back, player)
            }
            composable(
                "playlist/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                PlaylistSongsScreen(id, back, player)
            }
            composable("player") { PlayerScreen(back) }
            composable("servers") { MusicServersScreen(container, back) }
            composable("about") { MusicAbout(context, back) }
        }
        LaunchedEffect(openPlayer) {
            if (openPlayer) {
                player()
                onPlayerOpened()
            }
        }
        LocalNetworkPrompt(
            container.localNetwork,
            accounts.flatMap { listOfNotNull(it.baseUrl, it.altUrl) },
        )
        if (folderError) {
            AlertDialog(
                onDismissRequest = { folderError = false },
                title = { Text(stringResource(R.string.music_folder_error)) },
                confirmButton = {
                    TextButton(onClick = { folderError = false }) {
                        Text(stringResource(R.string.music_close))
                    }
                },
            )
        }
        if (externalAudio != null) ExternalAudioDialog(externalAudio, onCloseExternal)
    }
}

@Composable
private fun PlaylistSongsScreen(id: Long, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val container = LocalContainer.current
    val library = container.library
    val list by remember(id) { library.playlist(id) }.collectAsStateWithLifecycle(null)
    val items by remember(id) { library.playlistItems(id, false) }
        .collectAsStateWithLifecycle(emptyList())
    val songs = items.filter { it.kind == MediaKind.AUDIO.id }
    val title = list?.name ?: stringResource(R.string.music_playlists)
    val scroll = rememberLazyListState()
    val collapsed by scroll.collapsedState()
    var actions by remember { mutableStateOf<app.nagisumi.core.media.data.db.MediaEntity?>(null) }
    GlassScreen(title, collapsed, onBack = onBack, overlay = {
        MiniPlayer(
            onOpen = onOpenPlayer,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }) { modifier ->
        LazyColumn(
            modifier.padding(horizontal = NgSpace.m),
            state = scroll,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    + NgSpace.xxl * 3,
            ),
        ) {
            item { LargeTitle(title) }
            songRows(songs, { container.music.play(songs, it) }, { actions = it })
        }
    }
    actions?.let { item -> SongActionsSheet(item, onDismiss = { actions = null }) }
}

@Composable
private fun MusicAbout(context: Context, onBack: () -> Unit) {
    val texts by produceState(emptyList<LicenseText>(), context) {
        value = withContext(Dispatchers.IO) {
            listOf(
                license(
                    context,
                    R.string.music_gpl,
                    R.string.music_gpl_summary,
                    "licenses/GPL-3.0.txt",
                ),
                license(
                    context,
                    R.string.music_notices,
                    R.string.music_notices_summary,
                    "licenses/third-party.md",
                ),
            )
        }
    }
    OpenSourceLicensesScreen(
        title = stringResource(R.string.music_about),
        intro = stringResource(R.string.music_about_intro),
        texts = texts,
        onBack = onBack,
    )
}

private fun license(context: Context, title: Int, summary: Int, path: String): LicenseText =
    LicenseText(
        context.getString(title),
        context.getString(summary),
        context.assets.open(path).bufferedReader().use { it.readText() },
    )

/** Play a granted content URI without adding it to the persistent library. */
@Composable
private fun ExternalAudioDialog(uri: Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    val container = LocalContainer.current
    var media by remember(uri) { mutableStateOf<MediaPlayer?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var playing by remember(uri) { mutableStateOf(false) }
    DisposableEffect(uri) {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            player.setOnPreparedListener { media = it }
            player.setOnCompletionListener { playing = false }
            player.setOnErrorListener { _, _, _ ->
                failed = true
                media = null
                true
            }
            player.setDataSource(context, uri)
            player.prepareAsync()
        } catch (_: java.io.IOException) {
            failed = true
        } catch (_: SecurityException) {
            failed = true
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        onDispose { player.release() }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.music_external_audio)) },
        text = { if (failed) Text(stringResource(R.string.music_external_failed)) },
        confirmButton = {
            Button(
                onClick = {
                    media?.let {
                        if (playing) it.pause() else {
                            val music = container.music
                            if (music.state.value.playing) music.toggle()
                            it.start()
                        }
                        playing = it.isPlaying
                    }
                },
                enabled = media != null,
            ) {
                Text(stringResource(if (playing) R.string.music_pause else R.string.music_play))
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.music_close)) }
        },
        icon = { androidx.compose.material3.Icon(Icons.Outlined.PlayArrow, null) },
    )
}
