package com.ale.cineiptv.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.ale.cineiptv.BuildConfig
import com.ale.cineiptv.R
import com.ale.cineiptv.util.showFocused
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Ajustes → Ayuda (guía y preguntas frecuentes) y, en la versión Google Play, valorar y sugerencias. */
object HelpDialogs {

    fun open(activity: Activity) {
        val questions = activity.resources.getStringArray(R.array.help_questions)
        val answers = activity.resources.getStringArray(R.array.help_answers)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.help_title)
            .setItems(arrayOf(activity.getString(R.string.help_guide), *questions)) { _, which ->
                if (which == 0) GuideActivity.start(activity)
                else MaterialAlertDialogBuilder(activity)
                    .setTitle(questions[which - 1])
                    .setMessage(answers[which - 1])
                    .setPositiveButton(R.string.help_back) { _, _ -> open(activity) }
                    .showFocused()
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    fun rate(activity: Activity) = openStore(activity)

    /** Abre la ficha de la app en Google Play. */
    fun openStore(activity: Activity) {
        val id = activity.packageName
        val opened = listOf("market://details?id=$id", "https://play.google.com/store/apps/details?id=$id").any {
            runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }.isSuccess
        }
        if (!opened) Toast.makeText(activity, R.string.open_failed, Toast.LENGTH_LONG).show()
    }

    /** Correo con sugerencias; en las teles no suele haber app de correo, así que se muestra la dirección. */
    fun feedback(activity: Activity) {
        val mail = activity.getString(R.string.feedback_email)
        val subject = activity.getString(R.string.feedback_subject, BuildConfig.VERSION_NAME)
        val isTv = activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
        val opened = !isTv && runCatching {
            activity.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$mail?subject=" + Uri.encode(subject))))
        }.isSuccess
        if (!opened) MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.feedback_send)
            .setMessage(activity.getString(R.string.feedback_no_mail, mail))
            .setPositiveButton(R.string.close, null)
            .showFocused()
    }
}
