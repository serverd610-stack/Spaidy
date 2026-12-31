package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.SpaidyOrbitalRings
import com.example.ui.components.SpaidyPhaseBadge
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedHairline
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyVoid
import com.example.ui.theme.SpaidyWhite

/**
 * Full-screen cinematic splash screen echoing the circular launcher emblem,
 * red/black obsidian palette, and futuristic typography.
 */
@Composable
fun SpaidySplashScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.spaidy_launcher_icon_1798732150609)
    } else {
        null
    }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SpaidyObsidian,
                        SpaidyVoid,
                        SpaidyObsidian,
                    ),
                ),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onContinue,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            // Circular emblem framed by matching static orbital rings
            Box(
                modifier = Modifier.size(240.dp),
                contentAlignment = Alignment.Center,
            ) {
                SpaidyOrbitalRings(
                    modifier = Modifier.fillMaxSize(),
                    angleOffsetDegrees = -14f,
                    cyanDominance = false,
                    showAmbientGlow = true,
                )
                Surface(
                    modifier = Modifier.size(144.dp),
                    shape = CircleShape,
                    color = SpaidyVoid,
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                ) {
                    AsyncImage(
                        model = R.drawable.spaidy_launcher_icon_1798732150609,
                        contentDescription = stringResource(R.string.cd_launcher_emblem),
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.spaidy_brand),
                style = MaterialTheme.typography.displayLarge,
                color = SpaidyWhite,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Crisp crimson-to-cyan architectural divider line
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(SpaidyRed, SpaidyCyan),
                        ),
                    ),
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.spaidy_splash_tagline),
                style = MaterialTheme.typography.labelMedium,
                color = SpaidySlate,
            )

            Spacer(modifier = Modifier.height(16.dp))

            SpaidyPhaseBadge(text = stringResource(R.string.spaidy_phase_badge))
        }
    }
}
