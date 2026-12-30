package com.ale.cineiptv.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import com.ale.cineiptv.R
import com.ale.cineiptv.data.Prefs
import com.ale.cineiptv.util.AppLang
import com.ale.cineiptv.util.AppTheme
import com.ale.cineiptv.util.showFocused
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Base de todas las pantallas: aplica el tema y el idioma elegidos en Ajustes. */
abstract class BaseActivity : AppCompatActivity() {

    private var look = ""

    private fun currentLook() = Prefs(this).let { it.theme + "|" + it.appLang + "|" + it.screenFit }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        look = currentLook()
        AppTheme.apply(this, Prefs(this).theme)
        super.onCreate(savedInstanceState)
    }

    /** Al volver de Ajustes, si cambió el tema o el idioma se redibuja. */
    override fun onResume() {
        super.onResume()
        refreshLook()
    }

    /** Se cambió el tema o el idioma: esta pantalla se vuelve a dibujar. */
    protected fun refreshLook() {
        if (look != currentLook()) recreate()
    }

    /** Atrás en la pantalla principal pregunta antes de cerrar la app. */
    protected fun confirmExitOnBack() {
        onBackPressedDispatcher.addCallback(this) {
            if (!isTaskRoot) { finish(); return@addCallback }
            MaterialAlertDialogBuilder(this@BaseActivity)
                .setTitle(R.string.exit_title)
                .setMessage(R.string.exit_message)
                .setPositiveButton(R.string.exit_confirm) { _, _ -> finishAffinity() }
                .setNegativeButton(R.string.cancel, null)
                .showFocused()
        }
    }
}
