package com.example.gamepadhid.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import com.example.gamepadhid.Prefs

/**
 * Vibración de los botones del mando, configurable (apagada, suave, media o fuerte). Sustituye al háptico del sistema,
 * que cada fabricante ajusta a su gusto y a veces desactiva. Es la ÚNICA vía de vibración al pulsar: así no se duplica.
 */
object Haptics {

    enum class Level(val ms: Long, val amplitude: Int) {
        OFF(0, 0), LIGHT(10, 70), MEDIUM(16, 140), STRONG(26, 255)
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    fun level(context: Context): Level = Level.values()[Prefs.vibLevel(context).coerceIn(0, Level.values().size - 1)]

    /** Pulsación de un botón. */
    fun press(view: View) {
        val app = view.context.applicationContext
        if (!Prefs.vibEnabled(app)) return
        val l = level(app)
        if (l == Level.OFF) return
        pulse(app, l.ms, l.amplitude)
    }

    fun pulse(context: Context, ms: Long, amplitude: Int) {
        val v = vibrator(context) ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
    }

    /** Patrón de prueba: tres golpes que suben de intensidad. */
    fun test(context: Context) {
        val v = vibrator(context) ?: return
        if (!v.hasVibrator()) return
        val timings = longArrayOf(0, 40, 70, 60, 70, 110)
        val amplitudes = intArrayOf(0, 70, 0, 150, 0, 255)
        v.vibrate(
            if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amplitudes, -1)
            else VibrationEffect.createWaveform(timings, -1)
        )
    }
}
