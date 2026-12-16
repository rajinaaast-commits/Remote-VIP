package com.example

import android.content.ComponentCallbacks2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.optimization.TvMemoryCacheOptimizer
import com.example.ui.TvDashboardScreen
import com.example.ui.theme.AuraDarkBg
import com.example.ui.theme.AuraRemoteTheme
import com.example.volume.TvVolumeController

class MainActivity : ComponentActivity() {

    private lateinit var volumeController: TvVolumeController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        volumeController = TvVolumeController(this)

        setContent {
            AuraRemoteTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AuraDarkBg
                ) {
                    TvDashboardScreen(volumeController = volumeController)
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            TvMemoryCacheOptimizer.trimLightweightMemory()
        }
    }
}
