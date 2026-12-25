package com.example.soundpad

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Настройки. Сохраняются сразу при изменении, интерфейс обновляется сам. */
class Settings(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _local = mutableStateOf(p.getFloat("local", 0.5f))
    var localVolume: Float
        get() = _local.value
        set(v) { _local.value = v; p.edit().putFloat("local", v).apply() }

    private val _line = mutableStateOf(p.getFloat("line", 1f))
    var lineVolume: Float
        get() = _line.value
        set(v) { _line.value = v; p.edit().putFloat("line", v).apply() }

    private val _boost = mutableStateOf(p.getBoolean("boost", false))
    var boost: Boolean
        get() = _boost.value
        set(v) { _boost.value = v; p.edit().putBoolean("boost", v).apply() }

    private val _vibro = mutableStateOf(p.getBoolean("vibro", true))
    var vibro: Boolean
        get() = _vibro.value
        set(v) { _vibro.value = v; p.edit().putBoolean("vibro", v).apply() }

    private val _power = mutableStateOf(p.getFloat("power", 0.5f))
    var vibroPower: Float
        get() = _power.value
        set(v) { _power.value = v; p.edit().putFloat("power", v).apply() }

    private val _ms = mutableStateOf(p.getFloat("ms", 50f))
    var vibroMs: Float
        get() = _ms.value
        set(v) { _ms.value = v; p.edit().putFloat("ms", v).apply() }

    private val _root = mutableStateOf(p.getBoolean("root", false))
    var rootMode: Boolean
        get() = _root.value
        set(v) { _root.value = v; p.edit().putBoolean("root", v).apply() }

    // Имена контролов микшера зависят от чипа. Это пример для части Qualcomm.
    private val _on = mutableStateOf(
        p.getString("on", "tinymix 'Incall_Music Audio Mixer MultiMedia1' 1")!!
    )
    var rootOn: String
        get() = _on.value
        set(v) { _on.value = v; p.edit().putString("on", v).apply() }

    private val _off = mutableStateOf(
        p.getString("off", "tinymix 'Incall_Music Audio Mixer MultiMedia1' 0")!!
    )
    var rootOff: String
        get() = _off.value
        set(v) { _off.value = v; p.edit().putString("off", v).apply() }
}

/** Папка на экране = папка на диске. */
class Library(private val context: Context) {
    private val root = File(context.filesDir, "sounds").apply { mkdirs() }

    /** Меняется после каждой правки, чтобы Compose перерисовал списки. */
    var revision by mutableIntStateOf(0)
        private set

    init {
        if (root.listFiles().isNullOrEmpty()) {
            listOf("Мемы", "Реакции", "Фоновые").forEach { File(root, it).mkdirs() }
        }
    }

    fun folders(): List<File> =
        root.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }

    fun sounds(folder: File): List<File> =
        folder.listFiles { f -> f.isFile }.orEmpty().sortedBy { it.name }

    private fun clean(name: String) =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.').take(80)

    fun addFolder(name: String) {
        val n = clean(name)
        if (n.isNotEmpty()) { File(root, n).mkdirs(); revision++ }
    }

    fun delete(file: File) {
        file.deleteRecursively()
        revision++
    }

    /** Возвращает false, если файл не удалось скопировать. */
    fun import(uri: Uri, folder: File): Boolean = try {
        val original = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        }
        val name = clean(original ?: "").ifEmpty { "sound_${System.currentTimeMillis()}" }
        var target = File(folder, name)
        var n = 1
        while (target.exists()) target = File(folder, "${n++}_$name")
        context.contentResolver.openInputStream(uri)!!.use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        revision++
        true
    } catch (e: Exception) {
        false
    }
}
