package com.example.gamepadhid.hid

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.Context
import com.example.gamepadhid.Prefs
import com.example.gamepadhid.R
import org.json.JSONObject

/**
 * Perfil de botones: en qué BIT del reporte HID va cada botón con nombre. Los juegos de PC (y Steam, SDL, DirectInput)
 * interpretan los mandos genéricos por NÚMERO de botón; si el reparto no coincide con el que esperan, «Y» acaba siendo
 * otro botón. Con el perfil correcto cada botón llega con su nombre:
 *  - XBOX: reparto del Xbox One por Bluetooth (A=1, B=2, X=4, Y=5, LB=7, RB=8…): deja huecos entre los botones.
 *  - GENERIC: botones seguidos (A=1, B=2, X=3, Y=4, LB=5, RB=6, Back=7, Start=8…): lo habitual en DirectInput / SDL.
 *  - PLAYSTATION: orden de DualShock (cuadrado=1, cruz=2, círculo=3, triángulo=4…).
 *  - CUSTOM: lo aprendido por el asistente de calibración, con lo que falte tomado de GENERIC.
 *  - AUTO: elige solo según el equipo emparejado (un PC usa GENERIC; el resto, XBOX).
 */
object HidProfiles {

    enum class Mode(val labelRes: Int) {
        AUTO(R.string.prof_auto), XBOX(R.string.prof_xbox), GENERIC(R.string.prof_generic),
        PLAYSTATION(R.string.prof_ps), CUSTOM(R.string.prof_custom)
    }

    private val XBOX = mapOf(
        "A" to 0, "B" to 1, "X" to 3, "Y" to 4, "LB" to 6, "RB" to 7, "LT" to 8, "RT" to 9,
        "BACK" to 10, "START" to 11, "GUIDE" to 12, "LS" to 13, "RS" to 14
    )
    private val GENERIC = mapOf(
        "A" to 0, "B" to 1, "X" to 2, "Y" to 3, "LB" to 4, "RB" to 5, "BACK" to 6, "START" to 7,
        "LS" to 8, "RS" to 9, "GUIDE" to 10, "LT" to 11, "RT" to 12
    )
    private val PLAYSTATION = mapOf(
        "X" to 0, "A" to 1, "B" to 2, "Y" to 3, "LB" to 4, "RB" to 5, "LT" to 6, "RT" to 7,
        "BACK" to 8, "START" to 9, "LS" to 10, "RS" to 11, "GUIDE" to 12
    )

    private var mode = Mode.AUTO
    private var autoResolved = Mode.GENERIC
    private var custom = HashMap<String, Int>()

    fun load(context: Context) {
        mode = try { Mode.valueOf(Prefs.hidProfileMode(context) ?: "AUTO") } catch (e: Exception) { Mode.AUTO }
        custom = HashMap()
        Prefs.hidCustomBitsJson(context)?.let { json ->
            try {
                val o = JSONObject(json)
                for (k in o.keys()) custom[k] = o.getInt(k).coerceIn(0, 15)
            } catch (e: Exception) {
                custom = HashMap()
            }
        }
        if (mode == Mode.CUSTOM && custom.isEmpty()) mode = Mode.AUTO
    }

    fun mode(): Mode = mode
    fun hasCustom() = custom.isNotEmpty()

    fun setMode(context: Context, m: Mode) {
        mode = m
        Prefs.setHidProfileMode(context, m.name)
    }

    fun setCustom(context: Context, bits: Map<String, Int>) {
        custom = HashMap(bits)
        val o = JSONObject()
        for ((k, v) in bits) o.put(k, v)
        Prefs.setHidCustomBitsJson(context, o.toString())
        setMode(context, Mode.CUSTOM)
    }

    /** El perfil que se aplica de verdad ahora (si es AUTO, el elegido para el equipo conectado). */
    fun resolved(): Mode = if (mode == Mode.AUTO) autoResolved else mode

    fun bitFor(signal: String): Int? = when (resolved()) {
        Mode.XBOX -> XBOX[signal]
        Mode.PLAYSTATION -> PLAYSTATION[signal]
        Mode.CUSTOM -> custom[signal] ?: GENERIC[signal]
        else -> GENERIC[signal]
    }

    /** Un PC (clase Bluetooth «computador») usa el reparto genérico; TV, consola o teléfono, el de Xbox. */
    fun autoPick(device: BluetoothDevice?) {
        val major = try { device?.bluetoothClass?.majorDeviceClass } catch (e: SecurityException) { null }
        autoResolved = if (major == null || major == BluetoothClass.Device.Major.COMPUTER) Mode.GENERIC else Mode.XBOX
    }
}
