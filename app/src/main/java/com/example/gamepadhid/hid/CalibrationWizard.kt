package com.example.gamepadhid.hid

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.gamepadhid.R

/**
 * ASISTENTE DE CALIBRACIÓN («automático»). Manda al PC los botones HID del 1 en adelante, de uno en uno, y tú dices qué
 * botón vio el juego (o el probador de mandos de Windows). Con tus respuestas se construye una tabla a medida:
 * «para que el juego vea Y hay que mandar el botón HID n». Se puede terminar en cualquier momento.
 */
class CalibrationWizard(
    private val activity: Activity,
    private val hid: HidManager,
    private val onDone: () -> Unit
) {
    private val targets = listOf("A", "B", "X", "Y", "LB", "RB", "LT", "RT", "BACK", "START", "LS", "RS")
    private val found = HashMap<String, Int>()
    private val handler = Handler(Looper.getMainLooper())
    private var bit = 0

    fun start() {
        if (hid.state != HidManager.State.CONNECTED) {
            Toast.makeText(activity, R.string.wiz_not_connected, Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.wiz_intro_title)
            .setMessage(R.string.wiz_intro)
            .setPositiveButton(R.string.wiz_start) { _, _ -> next() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun next() {
        if (bit >= TOTAL) {
            finish()
            return
        }
        probe()
        ask()
    }

    /** Pulsa el botón HID [bit] durante casi un segundo para que se vea en el PC. */
    private fun probe() {
        val signal = "RAW$bit"
        hid.gamepad.press("wizard", signal, true)
        handler.postDelayed({ hid.gamepad.press("wizard", signal, false) }, 900)
    }

    private fun ask() {
        val labels = targets.map { HidSignals.label(activity, it) } + activity.getString(R.string.wiz_nothing)
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.wiz_title, bit + 1, TOTAL))
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < targets.size) found[targets[which]] = bit
                bit++
                next()
            }
            .setNeutralButton(R.string.wiz_repeat) { _, _ -> probe(); ask() }
            .setNegativeButton(R.string.wiz_finish) { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }

    private fun finish() {
        hid.gamepad.press("wizard", HidSignals.NONE, false)
        if (found.isEmpty()) {
            Toast.makeText(activity, R.string.wiz_none, Toast.LENGTH_LONG).show()
        } else {
            HidProfiles.setCustom(activity, found)
            Toast.makeText(activity, activity.getString(R.string.wiz_learned, found.size), Toast.LENGTH_LONG).show()
        }
        onDone()
    }

    private companion object {
        const val TOTAL = 14 // botones HID 1 a 14
    }
}
