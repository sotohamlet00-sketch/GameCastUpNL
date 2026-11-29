package com.example.gamepadhid.hid

import android.content.Context
import com.example.gamepadhid.Prefs
import org.json.JSONObject

/**
 * Reasignación de señales: qué señal HID envía cada botón de la pantalla. Se carga una vez (load) y se consulta en cada
 * pulsación sin tocar el disco. Lo que no está reasignado usa la señal por defecto del botón.
 */
object HidRemap {

    private var map = HashMap<String, String>()

    fun load(context: Context) {
        map = HashMap()
        val json = Prefs.hidSignalsJson(context) ?: return
        try {
            val o = JSONObject(json)
            for (k in o.keys()) {
                val s = o.getString(k)
                if (s in HidSignals.all) map[k] = s
            }
        } catch (e: Exception) {
            map = HashMap() // ajustes dañados: señales por defecto
        }
    }

    fun signalFor(uiKey: String): String = map[uiKey] ?: HidSignals.defaultFor(uiKey)

    fun set(context: Context, uiKey: String, signal: String) {
        if (signal == HidSignals.defaultFor(uiKey)) map.remove(uiKey) else map[uiKey] = signal
        save(context)
    }

    fun reset(context: Context) {
        map.clear()
        save(context)
    }

    private fun save(context: Context) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        Prefs.setHidSignalsJson(context, if (o.length() == 0) null else o.toString())
    }
}
