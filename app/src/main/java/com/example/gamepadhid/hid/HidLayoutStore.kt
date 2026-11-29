package com.example.gamepadhid.hid

import android.content.Context
import com.example.gamepadhid.Prefs
import com.example.gamepadhid.R
import com.example.gamepadhid.mapping.ControlIds
import org.json.JSONObject

/**
 * Disposición del mando de la pantalla del Modo HID: cada pieza tiene una posición libre (su CENTRO, como fracción del
 * ancho y alto útiles de la pantalla), más un tamaño y una opacidad generales. Se guardan en Prefs.
 */
object HidLayoutStore {

    /** [control] = botón equivalente del mando flotante (para sonido e imagen propios); null si no tiene. */
    class HidUnit(val key: String, val viewId: Int, val x: Float, val y: Float, val isStick: Boolean = false, val control: String? = null)

    /** Posiciones por defecto: lo más parecido a la disposición de siempre (izquierda | centro | derecha). */
    val units = listOf(
        HidUnit("L2", R.id.btnL2, 0.07f, 0.10f, control = ControlIds.L2),
        HidUnit("L1", R.id.btnL1, 0.19f, 0.10f, control = ControlIds.L1),
        HidUnit("STICK_L", R.id.joyLeft, 0.15f, 0.40f, isStick = true),
        HidUnit("D-up", R.id.dpUp, 0.15f, 0.64f, control = ControlIds.D_UP),
        HidUnit("D-left", R.id.dpLeft, 0.09f, 0.78f, control = ControlIds.D_LEFT),
        HidUnit("D-right", R.id.dpRight, 0.21f, 0.78f, control = ControlIds.D_RIGHT),
        HidUnit("D-down", R.id.dpDown, 0.15f, 0.92f, control = ControlIds.D_DOWN),
        HidUnit("R1", R.id.btnR1, 0.81f, 0.10f, control = ControlIds.R1),
        HidUnit("R2", R.id.btnR2, 0.93f, 0.10f, control = ControlIds.R2),
        HidUnit("Y", R.id.btnY, 0.86f, 0.28f, control = ControlIds.Y),
        HidUnit("X", R.id.btnX, 0.80f, 0.44f, control = ControlIds.X),
        HidUnit("B", R.id.btnB, 0.92f, 0.44f, control = ControlIds.B),
        HidUnit("A", R.id.btnA, 0.86f, 0.60f, control = ControlIds.A),
        HidUnit("STICK_R", R.id.joyRight, 0.85f, 0.83f, isStick = true),
        HidUnit("SELECT", R.id.btnSelect, 0.40f, 0.90f, control = ControlIds.SELECT),
        HidUnit("MODE", R.id.btnMode, 0.50f, 0.90f),
        HidUnit("START", R.id.btnStart, 0.60f, 0.90f, control = ControlIds.START),
        HidUnit("L3", R.id.btnL3, 0.28f, 0.58f),
        HidUnit("R3", R.id.btnR3, 0.72f, 0.58f)
    )

    fun unit(key: String): HidUnit? = units.firstOrNull { it.key == key }

    fun label(context: Context, key: String): String = when (key) {
        "STICK_L" -> context.getString(R.string.pad_unit_stick_l)
        "STICK_R" -> context.getString(R.string.pad_unit_stick_r)
        "MODE" -> context.getString(R.string.hid_unit_mode)
        "L3", "R3" -> context.getString(R.string.hid_unit_stick_click, key)
        "D-up", "D-down", "D-left", "D-right" -> context.getString(R.string.hw_act_dpad, ControlIds.label(key))
        else -> context.getString(R.string.hw_act_button, key)
    }

    fun load(context: Context): MutableMap<String, Pair<Float, Float>> {
        val out = HashMap<String, Pair<Float, Float>>()
        val json = Prefs.hidLayoutJson(context) ?: return out
        try {
            val o = JSONObject(json)
            for (k in o.keys()) {
                val j = o.getJSONObject(k)
                out[k] = j.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f) to
                    j.optDouble("y", 0.5).toFloat().coerceIn(0.02f, 0.98f)
            }
        } catch (e: Exception) {
            out.clear() // ajustes dañados: posiciones por defecto
        }
        return out
    }

    fun save(context: Context, positions: Map<String, Pair<Float, Float>>) {
        val o = JSONObject()
        for ((k, p) in positions) o.put(k, JSONObject().put("x", p.first.toDouble()).put("y", p.second.toDouble()))
        Prefs.setHidLayoutJson(context, if (o.length() == 0) null else o.toString())
    }

    /** Tamaño de las piezas: 0,5 a 2,0 (1 = el de siempre). */
    fun scale(context: Context) = Prefs.hidScale(context).coerceIn(0.5f, 2f)

    /** Opacidad de las piezas: 0,2 a 1. */
    fun opacity(context: Context) = Prefs.hidAlpha(context).coerceIn(0.2f, 1f)
}
