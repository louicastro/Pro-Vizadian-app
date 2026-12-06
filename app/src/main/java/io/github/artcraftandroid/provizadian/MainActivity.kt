package io.github.artcraftandroid.provizadian

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.artcraftandroid.provizadian.canvas.StudioPanel
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.ui.CanvasWorkspace
import io.github.artcraftandroid.provizadian.ui.GalleryScreen
import io.github.artcraftandroid.provizadian.ui.PvTheme

class MainActivity : ComponentActivity() {

    private val studioVm: StudioViewModel by viewModels {
        androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        runCatching { enableEdgeToEdge() }
        super.onCreate(savedInstanceState)

        // Enable wide color gamut ONLY when the tablet hardware display actually advertises it,
        // avoiding black/blank SurfaceFlinger swaps on mid-range & non-P3 panels.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            resources.configuration.isScreenWideColorGamut
        ) {
            runCatching {
                window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
            }
        }

        setContent {
            val scheme = if (PvTheme.dark) {
                darkColorScheme(primary = PvTheme.BrandBlue)
            } else {
                lightColorScheme(primary = PvTheme.BrandBlue)
            }
            MaterialTheme(colorScheme = scheme) {
                BackHandler(enabled = !studioVm.inGallery || studioVm.activePanel != StudioPanel.NONE) {
                    if (studioVm.activePanel != StudioPanel.NONE) {
                        studioVm.activePanel = StudioPanel.NONE
                    } else if (!studioVm.inGallery) {
                        studioVm.saveAndReturnToGallery()
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PvTheme.GalleryBackground),
                ) {
                    if (studioVm.inGallery) {
                        GalleryScreen(vm = studioVm)
                    } else {
                        CanvasWorkspace(vm = studioVm)
                    }
                }
            }
        }

        // Configure transient system bars safely after window decor view attaches
        window.decorView.post {
            runCatching {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        if (!studioVm.inGallery) {
            studioVm.saveCurrentArtwork(async = true)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return
        val uri = intent.data
            ?: IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
            ?: return
        studioVm.importFileFromUri(this, uri)
    }
}
