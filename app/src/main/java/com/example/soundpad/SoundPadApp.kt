package com.example.soundpad

import android.app.Application

/** Общие настройки и библиотека для экрана и плавающего окна. */
class SoundPadApp : Application() {
    val settings by lazy { Settings(this) }
    val library by lazy { Library(this) }
}
