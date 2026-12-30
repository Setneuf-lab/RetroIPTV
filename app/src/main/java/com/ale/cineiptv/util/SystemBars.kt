package com.ale.cineiptv.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ale.cineiptv.data.Prefs

/**
 * Pantalla de extremo a extremo (obligatoria desde Android 15): la app se dibuja también detrás de la
 * barra de estado y la de navegación, y aquí se añade el margen justo para que nada quede tapado.
 * En las teles esas barras no existen, así que el margen es 0 y no cambia nada.
 */
object SystemBars {

    /** Llamar en onCreate antes de setContentView. */
    fun enable(activity: ComponentActivity) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
    }

    /** Añade al [root] el hueco de las barras del sistema (y del notch), conservando su padding propio. */
    fun pad(root: View) {
        val (h, v) = extraMargin(root.context)
        val l = root.paddingLeft + h; val t = root.paddingTop + v
        val r = root.paddingRight + h; val b = root.paddingBottom + v
        root.setPadding(l, t, r, b)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val s = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(l + s.left, t + s.top, r + s.right, b + s.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    /**
     * Margen añadido por el usuario (Ajustes → Margen de la pantalla) en teles que recortan más de
     * lo normal: 2,5 % o 5 % de la pantalla por cada lado. Devuelve (horizontal, vertical) en píxeles.
     */
    fun extraMargin(ctx: Context): Pair<Int, Int> {
        if (!isTv(ctx)) return 0 to 0
        val share = Prefs(ctx).screenFit * 0.025f
        val m = ctx.resources.displayMetrics
        return (m.widthPixels * share).toInt() to (m.heightPixels * share).toInt()
    }

    fun isTv(ctx: Context) =
        ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
}
