// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music

import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalContainer = staticCompositionLocalOf<AppContainer> {
    error("Music container not provided")
}
