package com.ale.cineiptv.util

import android.app.Activity
import com.ale.cineiptv.ui.HelpDialogs

/**
 * Versión de Google Play: las actualizaciones las hace la propia tienda.
 * No descarga ni instala nada (Play no permite que una app se instale a sí misma).
 */
object Updater {
    @Suppress("UNUSED_PARAMETER")
    fun onHomeResumed(activity: Activity) = Unit

    fun onHomePaused() = Unit

    @Suppress("UNUSED_PARAMETER")
    fun onSettingsResumed(activity: Activity) = Unit

    fun onSettingsPaused() = Unit

    /** Ajustes → "Buscar actualizaciones": abre la ficha en la tienda, que ofrece "Actualizar" si hay versión nueva. */
    fun checkNow(activity: Activity) = HelpDialogs.openStore(activity)
}
