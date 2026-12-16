// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music

import android.content.Context
import app.nagisumi.core.crash.CrashLogStore
import app.nagisumi.core.media.data.db.MediaDatabase
import app.nagisumi.core.media.data.prefs.SettingsStore
import app.nagisumi.core.media.data.repo.LibraryRepository
import app.nagisumi.core.media.data.source.MediaSourceRegistry
import app.nagisumi.core.playback.player.MusicPlayer
import app.nagisumi.core.playback.player.Playback
import app.nagisumi.core.servers.accounts.AccountStore
import app.nagisumi.core.servers.accounts.CredentialStore
import app.nagisumi.core.servers.accounts.MusicServers
import app.nagisumi.core.servers.accounts.ServerManager
import app.nagisumi.core.servers.remote.LocalNetworkAccess
import app.nagisumi.core.servers.remote.RemoteAuth
import app.nagisumi.core.servers.remote.fs.RemoteStorage
import app.nagisumi.core.servers.remote.webdav.WebDavClient
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val crashLog = CrashLogStore(File(context.filesDir, "crash-logs"))
    val accounts = AccountStore(context, CredentialStore(context))
    val auth = RemoteAuth()
    val http = OkHttpClient.Builder().addInterceptor(auth.interceptor).build()
    val servers = ServerManager(accounts, auth, http, appScope)
    private val sources = MediaSourceRegistry(context, accounts, WebDavClient(http))
    val settings = SettingsStore(context)
    private val database = MediaDatabase.build(context)
    val library = LibraryRepository(context, database, sources, appScope, settings)
    val localNetwork = LocalNetworkAccess(context)
    val musicServers = MusicServers(
        accounts,
        servers,
        auth,
        http,
        BuildConfig.VERSION_NAME,
        library::addMusicServerSource,
    )
    internal val playlists = MusicPlaylists(context, library)
    val music = MusicPlayer(context, appScope, library)
    val playback = Playback(context, http, auth, RemoteStorage(accounts))
}
