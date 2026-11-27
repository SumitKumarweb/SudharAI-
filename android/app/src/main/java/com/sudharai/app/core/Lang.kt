package com.sudharai.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App language. HINGLISH is the default (Roman Hindi + simple English); ENGLISH is plain English. */
enum class AppLang(val header: String, val label: String) { HINGLISH("hi-en", "Hinglish"), ENGLISH("en", "English") }

/**
 * Current language as Compose snapshot state: any composable that calls [tr] re-renders when the user
 * switches language in Settings, and ViewModels / workers can read it too. Set from SudharApp.
 */
object Lang {
    var current by mutableStateOf(AppLang.HINGLISH)
    val english: Boolean get() = current == AppLang.ENGLISH
}

/** Pick the Hinglish or English text for the current language. */
fun tr(hinglish: String, english: String): String = if (Lang.english) english else hinglish
