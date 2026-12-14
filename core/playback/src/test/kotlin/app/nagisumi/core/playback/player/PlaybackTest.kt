// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.core.playback.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackTest {
    @Test
    fun routesEachStorageKind() {
        assertEquals(PlaybackRoute.REMOTE_FILE, playbackRoute("rfs://account/song", false))
        assertEquals(PlaybackRoute.REMOTE_HTTP, playbackRoute("subsonic:account/song", true))
        assertEquals(
            PlaybackRoute.REMOTE_HTTP,
            playbackRoute("https://cloud.example.com/song", true),
        )
        assertEquals(PlaybackRoute.LOCAL, playbackRoute("content://media/1", false))
        assertEquals(PlaybackRoute.LOCAL, playbackRoute("file:///song.mp3", false))
    }

    @Test
    fun repeatCyclesOffAllOneOff() {
        val all = nextRepeatMode(Player.REPEAT_MODE_OFF)
        val one = nextRepeatMode(all)
        assertEquals(Player.REPEAT_MODE_ALL, all)
        assertEquals(Player.REPEAT_MODE_ONE, one)
        assertEquals(Player.REPEAT_MODE_OFF, nextRepeatMode(one))
        assertEquals(Player.REPEAT_MODE_OFF, nextRepeatMode(-1))
    }

    @Test
    fun initialMusicStateIsIdle() {
        val state = MusicState()
        assertNull(state.currentId)
        assertFalse(state.playing)
        assertFalse(state.buffering)
        assertFalse(state.shuffle)
        assertEquals(Player.REPEAT_MODE_OFF, state.repeat)
        assertEquals(emptyList<Long>(), state.queue)
        assertEquals(0, state.index)
        assertNull(state.error)
    }
}
