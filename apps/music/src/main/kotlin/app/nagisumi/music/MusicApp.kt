// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.nagisumi.core.playback.player.AudioArt
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import app.nagisumi.core.crash.CrashReporter
import app.nagisumi.core.playback.player.MusicServiceHost

class MusicApp : Application(), MusicServiceHost, SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override val playback get() = container.playback
    override val music get() = container.music
    override val appScope get() = container.appScope
    override val sessionActivity: PendingIntent
        get() = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(AudioArt.Factory())
            // Remote covers use the same authenticated client as playback.
            add(OkHttpNetworkFetcherFactory(callFactory = { container.http }))
        }
        .build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CrashReporter.install(this, container.crashLog)
    }
}
