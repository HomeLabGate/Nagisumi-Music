// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.core.playback.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.nagisumi.core.servers.remote.RemoteAuth
import app.nagisumi.core.servers.remote.fs.RemoteFsDataSource
import app.nagisumi.core.servers.remote.fs.RemotePaths
import app.nagisumi.core.servers.remote.fs.RemoteStorage
import java.io.File
import java.io.IOException
import okhttp3.OkHttpClient

internal enum class PlaybackRoute { LOCAL, REMOTE_HTTP, REMOTE_FILE }

internal fun playbackRoute(uri: String, isRemote: Boolean): PlaybackRoute = when {
    uri.startsWith(RemotePaths.SCHEME + "://") -> PlaybackRoute.REMOTE_FILE
    isRemote -> PlaybackRoute.REMOTE_HTTP
    else -> PlaybackRoute.LOCAL
}

/**
 * Builds players for local content and remote media. Remote reads use a cache keyed by the stable
 * library URI, then resolve custom schemes and stream through authenticated OkHttp or remote FS.
 */
@OptIn(UnstableApi::class)
class Playback(
    private val context: Context,
    http: OkHttpClient,
    private val auth: RemoteAuth,
    storage: RemoteStorage,
) {
    val cache: SimpleCache by lazy {
        SimpleCache(
            File(context.cacheDir, "media"),
            LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    private val remoteUpstream: DataSource.Factory = ResolvingDataSource.Factory(
        OkHttpDataSource.Factory(http),
    ) { spec ->
        spec.withUri(Uri.parse(auth.resolve(spec.uri.toString())))
    }

    private val remote: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(remoteUpstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Cache SFTP/SMB media so rewatching does not repeatedly hit the server. */
    private val network: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory { RemoteFsDataSource(storage) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private val local: DataSource.Factory = DefaultDataSource.Factory(context)

    val dataSourceFactory: DataSource.Factory = DataSource.Factory {
        Routing(
            local.createDataSource(),
            remote.createDataSource(),
            network.createDataSource(),
            auth,
        )
    }

    /** Feed player takes audio focus, pausing background music while a video plays. */
    fun newPlayer(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .build()

    /** Pick the local or remote chain for each opened URI. */
    private class Routing(
        private val local: DataSource,
        private val remote: DataSource,
        private val network: DataSource,
        private val auth: RemoteAuth,
    ) : DataSource {
        private var current: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            local.addTransferListener(transferListener)
            remote.addTransferListener(transferListener)
            network.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val uri = dataSpec.uri.toString()
            val source = when (playbackRoute(uri, auth.isRemote(uri))) {
                PlaybackRoute.REMOTE_FILE -> network
                PlaybackRoute.REMOTE_HTTP -> remote
                PlaybackRoute.LOCAL -> local
            }
            current = source
            return source.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            (current ?: throw IOException("No open source")).read(buffer, offset, length)

        override fun getUri(): Uri? = current?.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            current?.responseHeaders.orEmpty()

        override fun close() {
            current?.close()
            current = null
        }
    }

    private companion object {
        const val CACHE_BYTES = 512L * 1024 * 1024
    }
}
