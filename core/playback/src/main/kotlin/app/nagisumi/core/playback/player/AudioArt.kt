// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.core.playback.player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.nagisumi.core.media.core.AudioArtUri
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.Buffer

/** Embedded cover art of local audio files, exposed to Coil as `audioart:<encoded file uri>`. */
object AudioArt {
    const val SCHEME = AudioArtUri.SCHEME

    fun uriFor(fileUri: String): String = AudioArtUri.forFile(fileUri)

    fun fileUriOf(artUri: String): String = AudioArtUri.fileUriOf(artUri)

    fun read(context: Context, fileUri: String): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(fileUri))
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory : Fetcher.Factory<coil3.Uri> {
        override fun create(
            data: coil3.Uri,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher? = if (data.scheme == SCHEME) {
            Fetcher { fetch(data.toString(), options) }
        } else {
            null
        }

        private fun fetch(art: String, options: Options): FetchResult? {
            val bytes = read(options.context, fileUriOf(art)) ?: return null
            return SourceFetchResult(
                source = ImageSource(Buffer().write(bytes), options.fileSystem),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        }
    }
}
