package com.example.soundpad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Compose в окне сервиса требует своего Lifecycle и SavedStateRegistry. */
class FloatingOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private var view: ComposeView? = null
    private lateinit var engine: SoundEngine
    private lateinit var library: Library

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        val app = application as SoundPadApp
        engine = SoundEngine(this, app.settings)
        library = app.library
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, 1, notification(),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
        if (view == null) showOverlay()
        running = true
        return START_NOT_STICKY // выключенный сервис сам не возвращается
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("pad", "SoundPad", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, javaClass).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "pad")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("SoundPad включён")
            .addAction(Notification.Action.Builder(null, "Выключить", stop).build())
            .build()
    }

    private fun showOverlay() {
        val windows = getSystemService(WindowManager::class.java)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, // не забираем клавиатуру
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 20; y = 200 }

        view = ComposeView(this).also { v ->
            v.setViewTreeLifecycleOwner(this)
            v.setViewTreeSavedStateRegistryOwner(this)
            v.setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Panel { dx, dy ->
                        params.x += dx.toInt()
                        params.y += dy.toInt()
                        windows.updateViewLayout(v, params)
                    }
                }
            }
            windows.addView(v, params)
        }
        registry.currentState = Lifecycle.State.RESUMED
    }

    @Composable
    private fun Panel(move: (Float, Float) -> Unit) {
        var open by remember { mutableStateOf(false) }
        var tab by remember { mutableIntStateOf(0) }
        val drag = Modifier.pointerInput(Unit) {
            detectDragGestures { change, d -> change.consume(); move(d.x, d.y) }
        }
        if (!open) {
            FloatingActionButton(onClick = { open = true }, modifier = drag) { Text("🔊") }
            return
        }
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(Modifier.width(280.dp).padding(8.dp)) {
                Row {
                    Text("☰ SoundPad", drag.weight(1f).padding(12.dp))
                    TextButton(onClick = { engine.stop() }) { Text("Стоп") }
                    TextButton(onClick = { open = false }) { Text("✕") }
                }
                val folders = remember(library.revision) { library.folders() }
                if (folders.isEmpty()) {
                    Text("Нет папок", Modifier.padding(12.dp))
                } else {
                    val index = tab.coerceIn(0, folders.lastIndex)
                    ScrollableTabRow(selectedTabIndex = index, edgePadding = 0.dp) {
                        folders.forEachIndexed { i, f ->
                            Tab(i == index, onClick = { tab = i }, text = { Text(f.name) })
                        }
                    }
                    val sounds = remember(library.revision, index) { library.sounds(folders[index]) }
                    LazyVerticalGrid(GridCells.Fixed(2), Modifier.heightIn(max = 260.dp)) {
                        items(sounds) { s ->
                            Button(onClick = { engine.play(s) }, Modifier.padding(3.dp)) {
                                Text(s.nameWithoutExtension, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        running = false
        engine.shutdown()
        view?.let { getSystemService(WindowManager::class.java).removeView(it) }
        view = null
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.soundpad.STOP"
        var running by mutableStateOf(false)
            private set
    }
}
