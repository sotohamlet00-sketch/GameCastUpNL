package com.example.gamepadhid.hid

import android.content.Context
import com.example.gamepadhid.Prefs
import org.json.JSONObject

/**
 * Disposiciones rápidas del mando táctil. Un mando físico y uno digital no se sujetan igual, así que además de la de
 * fábrica hay una pensada para los pulgares, un espejo para zurdos y tres ranuras propias.
 */
object HidLayoutPresets {

    class Snapshot(val positions: Map<String, Pair<Float, Float>>, val scale: Float, val opacity: Float)

    /** Piezas que al hacer el espejo intercambian su sitio. */
    private val MIRROR = mapOf(
        "L1" to "R1", "R1" to "L1", "L2" to "R2", "R2" to "L2", "STICK_L" to "STICK_R", "STICK_R" to "STICK_L",
        "L3" to "R3", "R3" to "L3", "D-left" to "D-right", "D-right" to "D-left", "X" to "B", "B" to "X",
        "SELECT" to "START", "START" to "SELECT"
    )

    /** «Pulgares»: gatillos en las esquinas, sticks y botones más abajo, donde descansa el pulgar. */
    val ergonomic: Map<String, Pair<Float, Float>> = mapOf(
        "L2" to (0.05f to 0.09f), "L1" to (0.15f to 0.09f), "R1" to (0.85f to 0.09f), "R2" to (0.95f to 0.09f),
        "STICK_L" to (0.13f to 0.60f),
        "D-up" to (0.31f to 0.62f), "D-left" to (0.26f to 0.77f), "D-right" to (0.36f to 0.77f), "D-down" to (0.31f to 0.91f),
        "Y" to (0.87f to 0.40f), "X" to (0.80f to 0.56f), "B" to (0.94f to 0.56f), "A" to (0.87f to 0.72f),
        "STICK_R" to (0.70f to 0.76f),
        "SELECT" to (0.43f to 0.92f), "MODE" to (0.50f to 0.92f), "START" to (0.57f to 0.92f),
        "L3" to (0.22f to 0.38f), "R3" to (0.78f to 0.38f)
    )

    fun mirror(current: Map<String, Pair<Float, Float>>): Map<String, Pair<Float, Float>> =
        HidLayoutStore.units.associate { u ->
            val src = MIRROR[u.key] ?: u.key
            val p = current[src] ?: HidLayoutStore.unit(src)?.let { it.x to it.y } ?: (u.x to u.y)
            u.key to ((1f - p.first).coerceIn(0.02f, 0.98f) to p.second)
        }

    // ---- Ranuras propias (1 a 3)
    fun slotUsed(context: Context, n: Int) = Prefs.hidSlot(context, n) != null

    fun saveSlot(context: Context, n: Int, s: Snapshot) {
        val pos = JSONObject()
        for ((k, p) in s.positions) pos.put(k, JSONObject().put("x", p.first.toDouble()).put("y", p.second.toDouble()))
        Prefs.setHidSlot(context, n, JSONObject().put("pos", pos).put("scale", s.scale.toDouble()).put("alpha", s.opacity.toDouble()).toString())
    }

    fun loadSlot(context: Context, n: Int): Snapshot? {
        val json = Prefs.hidSlot(context, n) ?: return null
        return try {
            val o = JSONObject(json)
            val pos = HashMap<String, Pair<Float, Float>>()
            val p = o.getJSONObject("pos")
            for (k in p.keys()) {
                val j = p.getJSONObject(k)
                pos[k] = j.getDouble("x").toFloat().coerceIn(0.02f, 0.98f) to j.getDouble("y").toFloat().coerceIn(0.02f, 0.98f)
            }
            Snapshot(pos, o.optDouble("scale", 1.0).toFloat().coerceIn(0.5f, 2f), o.optDouble("alpha", 1.0).toFloat().coerceIn(0.2f, 1f))
        } catch (e: Exception) {
            null
        }
    }
}
