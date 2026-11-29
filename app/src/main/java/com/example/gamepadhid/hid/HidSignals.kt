package com.example.gamepadhid.hid

import android.content.Context
import com.example.gamepadhid.R

/**
 * Las señales HID que puede enviar un botón de la pantalla. Las nombradas siguen el reparto tipo Xbox del descriptor
 * (A=bit 0, B=1, X=3, Y=4, LB=6, RB=7, Back=10, Start=11, Guide=12, LS=13, RS=14; los gatillos son ejes analógicos y
 * además activan su botón digital 8 / 9). «Botón HID n» manda el bit n-1 tal cual, para juegos que esperan «el botón 3».
 */
object HidSignals {

    const val NONE = "NONE"

    private val NAMED = listOf(
        "A", "B", "X", "Y", "LB", "RB", "LT", "RT", "BACK", "START", "GUIDE", "LS", "RS",
        "DUP", "DRIGHT", "DDOWN", "DLEFT"
    )

    /** Orden del menú desplegable. */
    val all: List<String> = listOf(NONE) + NAMED + (0..15).map { "RAW$it" }

    /** Lo que una señal aporta al reporte. */
    class Effect(val bits: Int, val dpad: Int, val l2: Int, val r2: Int)

    private fun button(bit: Int) = Effect(1 shl bit, 0, 0, 0)
    private fun dir(d: Int) = Effect(0, d, 0, 0)

    fun effect(signal: String): Effect = when (signal) {
        "A", "B", "X", "Y", "LB", "RB", "BACK", "START", "GUIDE", "LS", "RS" -> button(HidProfiles.bitFor(signal) ?: 0)
        "LT" -> Effect(1 shl (HidProfiles.bitFor("LT") ?: 8), 0, 255, 0)
        "RT" -> Effect(1 shl (HidProfiles.bitFor("RT") ?: 9), 0, 0, 255)
        "DUP" -> dir(GamepadState.DPAD_UP)
        "DRIGHT" -> dir(GamepadState.DPAD_RIGHT)
        "DDOWN" -> dir(GamepadState.DPAD_DOWN)
        "DLEFT" -> dir(GamepadState.DPAD_LEFT)
        else -> if (signal.startsWith("RAW")) button(signal.removePrefix("RAW").toIntOrNull()?.coerceIn(0, 15) ?: 0)
        else Effect(0, 0, 0, 0)
    }

    /** Señal por defecto de cada botón de la pantalla (clave de HidLayoutStore). */
    fun defaultFor(uiKey: String): String = when (uiKey) {
        "A" -> "A"
        "B" -> "B"
        "X" -> "X"
        "Y" -> "Y"
        "L1" -> "LB"
        "R1" -> "RB"
        "L2" -> "LT"
        "R2" -> "RT"
        "SELECT" -> "BACK"
        "START" -> "START"
        "MODE" -> "GUIDE"
        "L3" -> "LS"
        "R3" -> "RS"
        "D-up" -> "DUP"
        "D-right" -> "DRIGHT"
        "D-down" -> "DDOWN"
        "D-left" -> "DLEFT"
        else -> NONE
    }

    fun label(context: Context, signal: String): String = when (signal) {
        NONE -> context.getString(R.string.sig_none)
        "A" -> context.getString(R.string.sig_a)
        "B" -> context.getString(R.string.sig_b)
        "X" -> context.getString(R.string.sig_x)
        "Y" -> context.getString(R.string.sig_y)
        "LB" -> context.getString(R.string.sig_lb)
        "RB" -> context.getString(R.string.sig_rb)
        "LT" -> context.getString(R.string.sig_lt)
        "RT" -> context.getString(R.string.sig_rt)
        "BACK" -> context.getString(R.string.sig_back)
        "START" -> context.getString(R.string.sig_start)
        "GUIDE" -> context.getString(R.string.sig_guide)
        "LS" -> context.getString(R.string.sig_ls)
        "RS" -> context.getString(R.string.sig_rs)
        "DUP" -> context.getString(R.string.sig_dup)
        "DRIGHT" -> context.getString(R.string.sig_dright)
        "DDOWN" -> context.getString(R.string.sig_ddown)
        "DLEFT" -> context.getString(R.string.sig_dleft)
        else -> context.getString(R.string.sig_raw, (signal.removePrefix("RAW").toIntOrNull() ?: 0) + 1)
    }

    /** Descripción técnica para el modo de prueba: qué bit o eje se activa exactamente. */
    fun describe(context: Context, signal: String): String {
        if (signal == NONE) return context.getString(R.string.sig_desc_none)
        val e = effect(signal)
        return when {
            e.l2 > 0 || e.r2 > 0 -> context.getString(
                R.string.sig_desc_trigger,
                context.getString(if (e.l2 > 0) R.string.sig_left else R.string.sig_right),
                Integer.numberOfTrailingZeros(e.bits) + 1, Integer.numberOfTrailingZeros(e.bits)
            )
            e.dpad != 0 -> context.getString(R.string.sig_desc_dpad, label(context, signal))
            else -> context.getString(
                R.string.sig_desc_button,
                Integer.numberOfTrailingZeros(e.bits) + 1, Integer.numberOfTrailingZeros(e.bits)
            )
        }
    }
}
