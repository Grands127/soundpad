package com.example.soundpad

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    settings: Settings,
    library: Library,
    engine: SoundEngine,
    onToggle: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<File?>(null) }

    val folders = remember(library.revision) { library.folders() }
    val index = tab.coerceIn(0, maxOf(0, folders.lastIndex))
    val folder = folders.getOrNull(index)

    // Путь хранится строкой, чтобы пережить поворот экрана во время выбора файла.
    var importPath by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = importPath?.let(::File) ?: return@rememberLauncherForActivityResult
        val failed = uris.count { !library.import(it, target) }
        if (failed > 0) Toast.makeText(context, "Не добавлено файлов: $failed", Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (FloatingOverlayService.running) "ВКЛЮЧЕНО" else "ВЫКЛЮЧЕНО",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text("Плавающая кнопка поверх звонков")
            }
            Switch(checked = FloatingOverlayService.running, onCheckedChange = onToggle)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showSettings = true }) { Text("Настройки") }
            Button(onClick = { newFolder = true }) { Text("+ Папка") }
            Button(onClick = { engine.stop() }) { Text("Стоп") }
        }

        if (folder == null) {
            Text("Создайте папку для звуков", Modifier.padding(16.dp))
        } else {
            ScrollableTabRow(selectedTabIndex = index, edgePadding = 0.dp) {
                folders.forEachIndexed { i, f ->
                    Tab(i == index, onClick = { tab = i }, text = { Text(f.name) })
                }
            }
            Row {
                TextButton(onClick = {
                    importPath = folder.absolutePath
                    picker.launch(arrayOf("audio/*", "application/ogg"))
                }) { Text("+ Добавить звук") }
                TextButton(onClick = { toDelete = folder }) { Text("Удалить папку") }
            }
            val sounds = remember(library.revision, folder) { library.sounds(folder) }
            LazyVerticalGrid(
                GridCells.Adaptive(110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sounds, key = { it.absolutePath }) { sound ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.height(80.dp).combinedClickable(
                            onClick = { engine.play(sound) },
                            onLongClick = { toDelete = sound }
                        )
                    ) {
                        Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                            Text(sound.nameWithoutExtension, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            SettingsPanel(settings, engine)
        }
    }

    if (newFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("Новая папка") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { library.addFolder(name); newFolder = false }) { Text("Создать") }
            }
        )
    }

    toDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить «${file.name}»?") },
            confirmButton = {
                TextButton(onClick = { engine.stop(); library.delete(file); toDelete = null }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun SettingsPanel(s: Settings, engine: SoundEngine) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Сейчас: ${engine.callStatus()}")

        Text("Для себя (наушники): ${(s.localVolume * 100).toInt()}%")
        Slider(s.localVolume, { s.localVolume = it })

        Text("Для собеседника (динамик): ${(s.lineVolume * 100).toInt()}%")
        Slider(s.lineVolume, { s.lineVolume = it })
        Toggle("Boost (+12 дБ)", s.boost) { s.boost = it }
        Text(
            "Без root собеседник слышит звук через ваш микрофон. Включите громкую связь " +
                "и отключите шумоподавление и эхоподавление в Discord или Telegram. " +
                "Без наушников действует большая из двух громкостей.",
            style = MaterialTheme.typography.bodySmall
        )
        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Toggle("Вибрация", s.vibro) { s.vibro = it }
        Text("Сила: ${(s.vibroPower * 100).toInt()}%")
        Slider(s.vibroPower, { s.vibroPower = it }, enabled = s.vibro, onValueChangeFinished = engine::vibrate)
        Text("Длительность: ${s.vibroMs.toInt()} мс")
        Slider(s.vibroMs, { s.vibroMs = it }, enabled = s.vibro, valueRange = 10f..300f,
            onValueChangeFinished = engine::vibrate)
        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        Toggle("Root-режим (только сотовые звонки)", s.rootMode) { s.rootMode = it }
        if (s.rootMode) {
            Text("Команды выполняются от имени root. Вводите только то, что понимаете.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(s.rootOn, { s.rootOn = it }, Modifier.fillMaxWidth(),
                label = { Text("Команда включения") })
            OutlinedTextField(s.rootOff, { s.rootOff = it }, Modifier.fillMaxWidth(),
                label = { Text("Команда выключения") })
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
