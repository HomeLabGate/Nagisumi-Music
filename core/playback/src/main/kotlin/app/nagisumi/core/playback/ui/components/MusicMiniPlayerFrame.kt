// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.core.playback.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.nagisumi.core.design.components.chromeGlass
import app.nagisumi.core.design.theme.NgRadius
import app.nagisumi.core.design.theme.NgSpace

/** Shared floating chrome for a music controller, positioned by the hosting app. */
@Composable
fun MusicMiniPlayerFrame(
    visible: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Column(
            Modifier.padding(horizontal = NgSpace.l).fillMaxWidth()
                .chromeGlass(NgRadius.Card).clickable(onClick = onOpen),
            content = content,
        )
    }
}
