package com.fivesky.fbpublisher.i18n

import java.util.Locale
import java.util.ResourceBundle

/** Languages the UI is translated to. English is strings.properties, the others strings_<language>.properties. */
val LANGUAGES = listOf("en", "uk")

/**
 * The chosen language, asked on every [str] call; "" is the system one. A function, so the desktop app
 * can back it with Compose state and everything on screen is retranslated the moment it changes.
 */
@Volatile
var language: () -> String = { "" }

// Without a fallback: otherwise choosing English on a Ukrainian system would find strings_uk first.
private val noFallback = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES)

private val strings: ResourceBundle // cached by ResourceBundle itself
    get() = ResourceBundle.getBundle("i18n.strings", language().let { if (it.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(it) }, noFallback)

/** Language actually shown, so dates and guides match the rest of the UI. */
val stringsLocale: Locale get() = strings.locale.takeIf { it != Locale.ROOT } ?: Locale.ENGLISH

/** Text for [key] with its `%s` placeholders filled from [args]. */
fun str(key: String, vararg args: Any?): String =
    strings.getString(key).let { if (args.isEmpty()) it else it.format(*args) }
