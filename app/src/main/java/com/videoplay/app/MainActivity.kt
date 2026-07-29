package com.videoplay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.videoplay.app.ui.navigation.VideoPlayNavHost
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.VideoPlayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VideoPlayTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LpBg
                ) {
                    VideoPlayNavHost()
                }
            }
        }
    }
}
