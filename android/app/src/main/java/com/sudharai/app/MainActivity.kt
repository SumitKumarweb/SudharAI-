package com.sudharai.app

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.sudharai.app.data.local.AppSettings
import com.sudharai.app.ui.navigation.AppNav
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.SudharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Phones are portrait-first; tablets may rotate. The mock test switches to landscape itself.
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val container = (application as SudharApp).container
        setContent {
            val settings by container.settings.flow.collectAsState(initial = AppSettings())
            SudharTheme(settings.theme) {
                val c = AppTheme.colors
                // Status/nav bar icons follow the resolved theme (dark icons on paper, light on charcoal).
                LaunchedEffect(c.isDark) {
                    val style = if (c.isDark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                Surface(Modifier.fillMaxSize(), color = c.bg) {
                    AppNav(modifier = Modifier.fillMaxSize().safeDrawingPadding())
                }
            }
        }
    }
}
