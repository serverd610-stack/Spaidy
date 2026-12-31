package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.example.ai.configureAppCheck
import com.example.ui.screens.SpaidyDashboardScreen
import com.example.ui.screens.SpaidySplashScreen
import com.example.ui.theme.SpaidyTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            SpaidyTheme {
                SpaidyPhaseOneApp()
            }
        }
    }
}

@Composable
private fun SpaidyPhaseOneApp() {
    var showSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(1400L)
            showSplash = false
        }
    }

    Crossfade(
        targetState = showSplash,
        animationSpec = tween(durationMillis = 420),
        label = "spaidy_screen_transition",
    ) { isSplashVisible ->
        if (isSplashVisible) {
            SpaidySplashScreen(
                onContinue = { showSplash = false },
            )
        } else {
            SpaidyDashboardScreen(
                onReplaySplash = { showSplash = true },
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050608)
@Composable
private fun SpaidyDashboardPreview() {
    SpaidyTheme {
        SpaidyDashboardScreen(onReplaySplash = {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050608)
@Composable
private fun SpaidySplashPreview() {
    SpaidyTheme {
        SpaidySplashScreen(onContinue = {})
    }
}
