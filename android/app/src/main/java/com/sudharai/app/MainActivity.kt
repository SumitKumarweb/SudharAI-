package com.sudharai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.sudharai.app.ui.navigation.AppNav
import com.sudharai.app.ui.theme.SColors
import com.sudharai.app.ui.theme.SudharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SudharTheme {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = SColors.Canvas) {
                    AppNav()
                }
            }
        }
    }
}
