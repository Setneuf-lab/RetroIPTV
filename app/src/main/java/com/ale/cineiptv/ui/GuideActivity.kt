package com.ale.cineiptv.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import androidx.core.view.isInvisible
import com.ale.cineiptv.R
import com.ale.cineiptv.data.PlaylistRepository
import com.ale.cineiptv.data.Prefs
import com.ale.cineiptv.data.RemoteRepository
import com.ale.cineiptv.databinding.ActivityGuideBinding
import com.ale.cineiptv.util.SystemBars

/** Guía rápida de 4 pasos: sale sola en una instalación nueva y se puede repetir desde Ajustes → Ayuda. */
class GuideActivity : BaseActivity() {

    private class Step(val icon: Int, val title: Int, val text: Int)

    private val steps = listOf(
        Step(R.drawable.ic_list, R.string.guide1_title,
            if (RemoteRepository.isConfigured) R.string.guide1_text_panel else R.string.guide1_text),
        Step(R.drawable.ic_star, R.string.guide2_title, R.string.guide2_text),
        Step(R.drawable.ic_live_tv, R.string.guide3_title, R.string.guide3_text),
        Step(R.drawable.ic_settings, R.string.guide4_title, R.string.guide4_text),
    )
    private lateinit var b: ActivityGuideBinding
    private var step = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityGuideBinding.inflate(layoutInflater)
        SystemBars.enable(this)
        setContentView(b.root)
        SystemBars.pad(b.root)
        step = savedInstanceState?.getInt(STATE_STEP) ?: 0

        b.btnSkip.setOnClickListener { done() }
        b.btnPrev.setOnClickListener { if (step > 0) show(step - 1) }
        b.btnNext.setOnClickListener { if (step < steps.lastIndex) show(step + 1) else done() }
        onBackPressedDispatcher.addCallback(this) { if (step > 0) show(step - 1) else done() }
        show(step)
    }

    private fun show(n: Int) {
        step = n
        val s = steps[n]
        b.imageStep.setImageResource(s.icon)
        b.textTitle.setText(s.title)
        b.textBody.setText(s.text)
        b.textStep.text = getString(R.string.guide_step_fmt, n + 1, steps.size)
        b.btnPrev.isInvisible = n == 0
        b.btnSkip.isInvisible = n == steps.lastIndex
        b.btnNext.setText(if (n == steps.lastIndex) R.string.guide_done else R.string.guide_next)
        b.scroll.scrollTo(0, 0)
        b.btnNext.requestFocus()
    }

    private fun done() {
        Prefs(this).guideSeen = true
        if (intent.getBooleanExtra(EXTRA_FIRST_RUN, false)) MainActivity.open(this)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, step)
    }

    companion object {
        private const val STATE_STEP = "state_step"
        private const val EXTRA_FIRST_RUN = "extra_first_run"

        /** Solo en instalaciones nuevas: quien ya tiene una lista puesta no necesita la guía. */
        fun isNeeded(ctx: Context): Boolean {
            val p = Prefs(ctx)
            return !p.guideSeen && p.loadedSignature.isEmpty() && p.m3uUrl.isEmpty() && p.xtHost.isEmpty() &&
                p.fileUri.isEmpty() && !PlaylistRepository.hasCache(ctx)
        }

        fun start(ctx: Context, firstRun: Boolean = false) {
            ctx.startActivity(Intent(ctx, GuideActivity::class.java).putExtra(EXTRA_FIRST_RUN, firstRun))
        }
    }
}
