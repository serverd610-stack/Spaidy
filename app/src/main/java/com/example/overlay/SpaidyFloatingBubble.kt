package com.example.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.animation.SpaidyCharacterUiState
import com.example.ui.components.SpaidyCharacterStage
import com.example.ui.model.SpaidyVisualState
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanDeep
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyWhite

/**
 * Compact 62dp circular floating SPAIDY bubble reusing the real Phase 2
 * animated character stage with live state ring and visible microphone badge.
 */
@Composable
fun SpaidyFloatingBubble(
    characterState: SpaidyCharacterUiState,
    isMicActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val visualState = characterState.currentState
    val borderColor = when {
        isMicActive -> SpaidyCyan
        visualState == SpaidyVisualState.ERROR -> SpaidyRedBright
        visualState == SpaidyVisualState.SLEEPING -> SpaidySlate
        visualState.usesCyanDominance -> SpaidyCyan
        else -> SpaidyRed
    }
    val bubbleDescription = stringResource(
        if (isMicActive) R.string.cd_floating_bubble_mic_active else R.string.cd_floating_bubble,
    )

    Box(
        modifier = modifier
            .size(64.dp)
            .semantics { contentDescription = bubbleDescription }
            .testTag("floating_spaidy_bubble"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            color = SpaidyObsidian.copy(alpha = 0.96f),
            border = BorderStroke(width = 2.dp, color = borderColor),
            shadowElevation = 8.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(SpaidyObsidian),
                contentAlignment = Alignment.Center,
            ) {
                SpaidyCharacterStage(
                    characterState = characterState,
                    showWaveform = false,
                    modifier = Modifier.size(56.dp),
                )
            }
        }

        // Unmistakable visible microphone indicator whenever the mic is open
        if (isMicActive) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .testTag("bubble_mic_indicator"),
                shape = CircleShape,
                color = SpaidyCyanDeep,
                border = BorderStroke(1.5.dp, SpaidyCyan),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.overlay_mic_live_badge),
                        tint = SpaidyWhite,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}
