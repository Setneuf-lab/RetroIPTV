package com.ale.cineiptv.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import com.ale.cineiptv.R
import com.ale.cineiptv.data.Prefs
import com.google.android.material.color.MaterialColors
import java.util.Locale

/** Color del tema elegido (R.attr.c_…). */
@ColorInt
fun Context.themeColor(@AttrRes attr: Int): Int = MaterialColors.getColor(this, attr, 0)

/** Temas de color (Ajustes → Tema). Todos parten de Theme.Cine y solo cambian los colores c_… */
object AppTheme {
    val MODES = listOf("cine", "night", "contrast")

    @StringRes
    fun label(mode: String): Int = when (mode) {
        "night" -> R.string.theme_night
        "contrast" -> R.string.theme_contrast
        else -> R.string.theme_cine
    }

    /** Llamar en onCreate antes de super.onCreate. */
    fun apply(activity: Activity, mode: String) {
        when (mode) {
            "night" -> activity.theme.applyStyle(R.style.Overlay_Cine_Night, true)
            "contrast" -> activity.theme.applyStyle(R.style.Overlay_Cine_Contrast, true)
        }
    }
}

/** Idioma de la app (Ajustes → Idioma). "auto" = el del aparato: español si está en español, inglés si no. */
object AppLang {
    val MODES = listOf("auto", "es", "en")

    @StringRes
    fun label(mode: String): Int = when (mode) {
        "es" -> R.string.applang_es
        "en" -> R.string.applang_en
        else -> R.string.applang_auto
    }

    /** El mismo contexto con los textos en el idioma elegido. */
    fun wrap(base: Context): Context {
        val mode = Prefs(base).appLang
        if (mode == "auto") return base
        val conf = Configuration().apply {
            fontScale = 0f                  // 0 = no tocar el tamaño de letra del sistema
            setLocale(Locale(mode))
        }
        return base.createConfigurationContext(conf)
    }

    /** Para fechas, números y orden alfabético: el idioma en el que se están viendo los textos. */
    fun locale(ctx: Context): Locale =
        if (ctx.getString(R.string.lang_code) == "es") Locale("es", "ES") else Locale.UK
}

/** Textos para el código que no es una pantalla (carga de listas, servidor…). */
@SuppressLint("StaticFieldLeak")   // es el contexto de la aplicación, vive siempre
object Texts {
    private lateinit var app: Context

    fun init(ctx: Context) { app = ctx }

    fun get(@StringRes id: Int, vararg args: Any): String = AppLang.wrap(app).getString(id, *args)

    /**
     * Nombre de grupo para mostrar. "Sin grupo" y "Sin categoría" se guardan siempre en español
     * (favoritos y bloqueos dependen de ese nombre) y solo se traducen en pantalla.
     */
    fun group(name: String): String = when {
        name.endsWith(NO_GROUP) -> name.removeSuffix(NO_GROUP) + get(R.string.group_none)
        name.endsWith(NO_CATEGORY) -> name.removeSuffix(NO_CATEGORY) + get(R.string.group_no_category)
        else -> name
    }

    const val NO_GROUP = "Sin grupo"
    const val NO_CATEGORY = "Sin categoría"
}
