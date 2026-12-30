package com.ale.cineiptv.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import com.ale.cineiptv.BuildConfig
import com.ale.cineiptv.R
import com.ale.cineiptv.data.Prefs
import com.ale.cineiptv.data.SmartDns
import com.ale.cineiptv.databinding.ActivitySettingsBinding
import com.ale.cineiptv.util.AppLang
import com.ale.cineiptv.util.AppTheme
import com.ale.cineiptv.util.License
import com.ale.cineiptv.util.SystemBars
import com.ale.cineiptv.util.Updater
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Ajustes por secciones (Apariencia, Reproducción, Conexión, Familia, Ayuda), con icono y el valor actual a la derecha.
 * En pantallas anchas en horizontal (teles, tablets) va en dos columnas.
 */
class SettingsActivity : BaseActivity() {

    private lateinit var b: ActivitySettingsBinding
    private lateinit var prefs: Prefs

    private class Row(
        val icon: Int,
        val title: String,
        val desc: String? = null,
        val value: (() -> String)? = null,
        val opensMenu: Boolean = true,
        val onClick: (Row) -> Unit,
    )

    private class Section(val title: Int, val rows: List<Row>)

    /** Filas creadas, para refrescar sus valores sin rehacer la pantalla. */
    private val values = mutableListOf<Pair<Row, TextView>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        com.ale.cineiptv.util.SystemBars.enable(this)
        setContentView(b.root)
        com.ale.cineiptv.util.SystemBars.pad(b.root)
        prefs = Prefs(this)
        b.textVersion.text = getString(R.string.version_fmt, BuildConfig.VERSION_NAME)
        build()
    }

    override fun onResume() {
        super.onResume()
        refreshValues()
        Updater.onSettingsResumed(this)
    }

    override fun onPause() {
        super.onPause()
        Updater.onSettingsPaused()
    }

    private fun sections(): List<Section> = buildList {
        add(Section(R.string.set_sec_look, listOfNotNull(
            Row(R.drawable.ic_palette, getString(R.string.set_theme), value = { getString(AppTheme.label(prefs.theme)) }) {
                chooseLook(R.string.theme_title, AppTheme.MODES, AppTheme::label, prefs.theme) { prefs.theme = it }
            },
            Row(R.drawable.ic_translate, getString(R.string.set_lang), value = { getString(AppLang.label(prefs.appLang)) }) {
                chooseLook(R.string.applang_title, AppLang.MODES, AppLang::label, prefs.appLang) { prefs.appLang = it }
            },
            if (!SystemBars.isTv(this@SettingsActivity)) null
            else Row(R.drawable.ic_fit_screen, getString(R.string.set_fit), getString(R.string.set_fit_desc), value = { getString(FIT_LABELS[prefs.screenFit]) }) {
                chooseLook(R.string.fit_title, FIT_LABELS.indices.map { "$it" }, { FIT_LABELS[it.toInt()] }, "${prefs.screenFit}") { prefs.screenFit = it.toInt() }
            },
        )))
        add(Section(R.string.set_sec_playback, listOf(
            Row(R.drawable.ic_play_circle, getString(R.string.set_engine), getString(R.string.set_engine_desc), value = { engineLabel() }) { chooseEngine() },
            Row(R.drawable.ic_monitor, getString(R.string.set_afr), getString(R.string.set_afr_desc), value = { onOff(prefs.afrEnabled) }, opensMenu = false) {
                prefs.afrEnabled = !prefs.afrEnabled
                toast(if (prefs.afrEnabled) R.string.settings_afr_enabled else R.string.settings_afr_disabled)
                refreshValues()
            },
            Row(R.drawable.ic_layers, getString(R.string.set_group), getString(R.string.set_group_desc), value = { onOff(prefs.groupDuplicates) }, opensMenu = false) {
                prefs.groupDuplicates = !prefs.groupDuplicates
                refreshValues()
            },
        )))
        add(Section(R.string.set_sec_network, listOf(
            Row(R.drawable.ic_globe, getString(R.string.set_dns), getString(R.string.set_dns_desc), value = { dnsLabel() }) { chooseDns() },
        )))
        add(Section(R.string.set_sec_family, listOf(
            Row(R.drawable.ic_lock, getString(R.string.set_parental), getString(R.string.set_parental_desc)) {
                PinDialogs.openSettings(this@SettingsActivity)
            },
        )))
        License.settingsLabel(this@SettingsActivity)?.let { label ->
            add(Section(R.string.set_sec_full, listOf(
                Row(R.drawable.ic_cart, label) { License.onSettingsClick(this@SettingsActivity) { build() } },
            )))
        }
        add(Section(R.string.set_sec_help, buildList {
            add(Row(R.drawable.ic_help, getString(R.string.set_help), getString(R.string.set_help_desc)) { HelpDialogs.open(this@SettingsActivity) })
            add(Row(
                R.drawable.ic_restart, getString(R.string.set_update),
                getString(if (BuildConfig.IS_PLAY) R.string.set_update_desc_play else R.string.set_update_desc),
                value = { BuildConfig.VERSION_NAME },
            ) { Updater.checkNow(this@SettingsActivity) })
            if (BuildConfig.IS_PLAY) {
                add(Row(R.drawable.ic_star, getString(R.string.rate_app), getString(R.string.set_rate_desc)) { HelpDialogs.rate(this@SettingsActivity) })
                add(Row(R.drawable.ic_mail, getString(R.string.feedback_send), getString(R.string.set_feedback_desc)) { HelpDialogs.feedback(this@SettingsActivity) })
            }
        }))
    }

    /** Dibuja las secciones; en dos columnas si la pantalla es ancha y está en horizontal. */
    private fun build() {
        val focusedId = currentFocus?.id ?: View.NO_ID
        values.clear()
        b.col1.removeAllViews()
        b.col2.removeAllViews()
        val cfg = resources.configuration
        val twoCols = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 720
        b.col2.isVisible = twoCols
        val all = sections()
        // Primera columna: hasta la mitad de las filas, sin partir una sección
        val total = all.sumOf { it.rows.size }
        var acc = 0
        var rowId = 0
        val inflater = LayoutInflater.from(this)
        all.forEach { s ->
            val col = if (twoCols && acc >= (total + 1) / 2) b.col2 else b.col1
            acc += s.rows.size
            val header = inflater.inflate(R.layout.item_setting_header, col, false) as TextView
            header.setText(s.title)
            if (col.childCount == 0) (header.layoutParams as LinearLayout.LayoutParams).topMargin = dp(12)
            col.addView(header)
            s.rows.forEach { r ->
                val v = inflater.inflate(R.layout.item_setting, col, false)
                v.id = ROW_ID_BASE + rowId++   // id fijo: el foco vuelve a su sitio al cambiar tema o idioma
                v.findViewById<ImageView>(R.id.icon).setImageResource(r.icon)
                v.findViewById<TextView>(R.id.title).text = r.title
                v.findViewById<TextView>(R.id.desc).apply { text = r.desc; isVisible = r.desc != null }
                val value = v.findViewById<TextView>(R.id.value)
                value.isVisible = r.value != null
                v.findViewById<View>(R.id.chevron).isVisible = r.opensMenu
                v.setOnClickListener { r.onClick(r) }
                values += r to value
                col.addView(v)
            }
        }
        refreshValues()
        // En pantallas muy anchas, el contenido no ocupa todo el ancho
        val maxW = dp(if (twoCols) 1100 else 680)
        b.content.layoutParams = b.content.layoutParams.apply {
            width = if (cfg.screenWidthDp * resources.displayMetrics.density > maxW) maxW else LinearLayout.LayoutParams.MATCH_PARENT
        }
        val target = findViewById<View>(focusedId) ?: findViewById(ROW_ID_BASE)
        target?.requestFocus()
    }

    private fun refreshValues() {
        values.forEach { (r, tv) -> r.value?.let { tv.text = it() } }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun onOff(on: Boolean) = getString(if (on) R.string.set_on else R.string.set_off)

    private fun toast(textRes: Int) = Toast.makeText(this, textRes, Toast.LENGTH_LONG).show()

    private fun engineLabel() = getString(when (prefs.engineMode) {
        "vlc" -> R.string.engine_vlc_short
        "exo" -> R.string.engine_exo_short
        else -> R.string.engine_auto_short
    })

    /** Elegir tema o idioma: se aplica al momento. */
    private fun chooseLook(title: Int, modes: List<String>, label: (String) -> Int, current: String, save: (String) -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(modes.map { getString(label(it)) }.toTypedArray(), modes.indexOf(current).coerceAtLeast(0)) { d, which ->
                save(modes[which])
                d.dismiss()
                refreshLook()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Automático (VLC solo si el principal falla), siempre VLC o solo el principal. */
    private fun chooseEngine() {
        val modes = arrayOf("auto", "vlc", "exo")
        val labels = arrayOf(getString(R.string.engine_auto), getString(R.string.engine_vlc), getString(R.string.engine_exo))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.engine_title)
            .setSingleChoiceItems(labels, modes.indexOf(prefs.engineMode).coerceAtLeast(0)) { d, which ->
                prefs.engineMode = modes[which]
                d.dismiss()
                refreshValues()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun dnsLabels() = arrayOf(
        getString(R.string.dns_auto), getString(R.string.dns_system), getString(R.string.dns_cloudflare),
        getString(R.string.dns_google), getString(R.string.dns_quad9),
    )

    private fun dnsLabel() = dnsLabels()[SmartDns.MODES.indexOf(prefs.dnsMode).coerceAtLeast(0)].substringBefore(" (")

    /** DNS: el de la operadora o uno seguro (salta los bloqueos de servidores IPTV). */
    private fun chooseDns() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dns_title)
            .setSingleChoiceItems(dnsLabels(), SmartDns.MODES.indexOf(prefs.dnsMode).coerceAtLeast(0)) { d, which ->
                prefs.dnsMode = SmartDns.MODES[which]
                d.dismiss()
                refreshValues()
                Toast.makeText(this, R.string.dns_changed, Toast.LENGTH_LONG).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val ROW_ID_BASE = 0x5e7000
        private val FIT_LABELS = listOf(R.string.fit_normal, R.string.fit_large, R.string.fit_xlarge)
        fun start(ctx: Context) = ctx.startActivity(Intent(ctx, SettingsActivity::class.java))
    }
}
