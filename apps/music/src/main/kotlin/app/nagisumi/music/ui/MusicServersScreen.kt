// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nagisumi.core.media.data.prefs.Settings
import app.nagisumi.core.servers.accounts.ServerAccount
import app.nagisumi.core.servers.accounts.SharedAccountsClient
import app.nagisumi.core.servers.remote.ProbeKind
import app.nagisumi.core.servers.ui.MusicDuplicateStats
import app.nagisumi.core.servers.ui.MusicDuplicatesCard
import app.nagisumi.core.servers.ui.MusicSourceChoice
import app.nagisumi.core.servers.ui.ServersCallbacks
import app.nagisumi.core.servers.ui.ServersScreen
import app.nagisumi.music.AppContainer
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Account management and view-only duplicate merging for local and remote music. */
@Composable
internal fun MusicServersScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by container.accounts.accounts.collectAsStateWithLifecycle()
    val sources by container.library.observeSources().collectAsStateWithLifecycle(emptyList())
    val settings by container.settings.settings.collectAsStateWithLifecycle(Settings())
    val duplicates by container.library.musicDuplicates.collectAsStateWithLifecycle()
    val callbacks = remember(container, context) {
        ServersCallbacks(
            // Nextcloud's library-wide metadata sync is not part of the standalone Music app.
            onSetSyncEnabled = { id, enabled ->
                container.accounts.update(id) { it.copy(syncEnabled = enabled) }
            },
            onSyncNow = { null },
            onAddMusicSource = container.musicServers::addSource,
            onSignOut = { id ->
                container.library.removeAccountSources(id)
                container.servers.remove(id)
                container.library.invalidateSources()
            },
            onTestConnection = container.servers::testConnection,
            onEnsureLocalNetwork = { urls ->
                container.localNetwork.ensure(*urls.toTypedArray())
            },
            onResolveAddress = { kind, url ->
                withContext(Dispatchers.IO) { container.servers.resolveNewAddress(kind, url) }
            },
            onSaveAlternate = container.servers::setAlternate,
            onAddNextcloud = { url -> addNextcloud(container, context, url) },
            onAddMusicServer = { type, url, user, password ->
                container.localNetwork.require(url)
                container.musicServers.signIn(type, url, user, password)
            },
        )
    }
    ServersScreen(
        accounts = accounts,
        callbacks = callbacks,
        onBack = onBack,
        onBrowseNextcloud = {},
        onImportShared = { SharedAccountsClient.importInto(context, container.accounts) },
        musicDuplicatesContent = { modifier ->
            MusicDuplicatesCard(
                stats = MusicDuplicateStats(duplicates.mergedSongs, duplicates.hiddenCopies),
                sources = sources.map {
                    MusicSourceChoice(it.id, it.displayName, it.audioCount)
                },
                hideDuplicates = settings.hideMusicDuplicates,
                preferredSourceIds = settings.musicSourceOrder,
                onHideDuplicatesChanged = {
                    scope.launch { container.settings.setHideMusicDuplicates(it) }
                },
                onSourceOrderChanged = {
                    scope.launch { container.settings.setMusicSourceOrder(it) }
                },
                modifier = modifier,
            )
        },
    )
}

/** Resolve the real server address before using the same base for browser login and polling. */
private suspend fun addNextcloud(
    container: AppContainer,
    context: android.content.Context,
    url: String,
): ServerAccount {
    container.localNetwork.require(url)
    val probe = withContext(Dispatchers.IO) {
        container.servers.resolveNewAddress(ProbeKind.NEXTCLOUD, url)
    }
    if (!probe.reachable) throw IOException(probe.problem ?: "Server not reachable")
    val base = if (probe.recognised) probe.canonical ?: probe.address else probe.address
    val start = try {
        withContext(Dispatchers.IO) { container.servers.loginFlow.start(base) }
    } catch (failure: app.nagisumi.core.servers.remote.HttpException) {
        throw IOException(probe.problem ?: failure.message)
    }
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(start.loginUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    val result = withContext(Dispatchers.IO) { container.servers.loginFlow.poll(start) }
    return container.servers.addNextcloud(result, start.base)
}
