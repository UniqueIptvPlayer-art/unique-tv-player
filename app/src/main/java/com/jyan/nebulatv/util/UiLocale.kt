package com.jyan.nebulatv.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object UiLocale {
    private const val PREFS = "nebula_ui"
    private const val KEY = "ui_language"

    fun save(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
    }

    /** Idioma guardado; si nunca se eligió, inglés (idioma principal por defecto). */
    fun read(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "en") ?: "en"

    /** null = el usuario nunca eligió (se usa inglés); "" = Automático (seguir el sistema). */
    fun readRaw(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    /** Envuelve el contexto con el locale elegido (usar en attachBaseContext). */
    fun wrap(base: Context): Context {
        // Sin preferencia guardada se arranca en inglés; "Automático" guarda "".
        val tag = readRaw(base) ?: "en"
        Strings.setLanguage(tag, Locale.getDefault().language)
        if (tag.isBlank()) return base
        val locale = localeFor(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /**
     * Guarda el idioma y lo aplica EN CALIENTE: se actualiza el diccionario de
     * cadenas y la actividad se recrea sola (el usuario no tiene que reiniciar).
     */
    fun apply(activity: Activity, tag: String) {
        save(activity, tag)
        Strings.setLanguage(tag, Locale.getDefault().language)
        val locale = if (tag.isBlank()) Locale.getDefault() else localeFor(tag)
        Locale.setDefault(locale)
        val res = activity.resources
        val config = Configuration(res.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
        activity.recreate()
    }

    private fun localeFor(tag: String): Locale = when (tag.lowercase(Locale.ROOT)) {
        "zh" -> Locale.SIMPLIFIED_CHINESE
        "ar" -> Locale("ar")
        else -> Locale.forLanguageTag(tag)
    }

    fun isRtlTag(tag: String): Boolean = tag.lowercase(Locale.ROOT).startsWith("ar")
}
