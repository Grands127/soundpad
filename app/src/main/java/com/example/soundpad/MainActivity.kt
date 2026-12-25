package com.example.soundpad

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var engine: SoundEngine

    private val notifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as SoundPadApp
        engine = SoundEngine(this, app.settings)
        if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Box(Modifier.safeDrawingPadding()) {
                        MainScreen(app.settings, app.library, engine, ::toggle)
                    }
                }
            }
        }
    }

    private fun toggle(on: Boolean) {
        val service = Intent(this, FloatingOverlayService::class.java)
        if (!on) {
            engine.stop()
            stopService(service)
        } else if (!SystemSettings.canDrawOverlays(this)) {
            Toast.makeText(this, "Разрешите «Поверх других приложений» и включите снова", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } else {
            ContextCompat.startForegroundService(this, service)
        }
    }

    override fun onDestroy() {
        engine.shutdown()
        super.onDestroy()
    }
}
