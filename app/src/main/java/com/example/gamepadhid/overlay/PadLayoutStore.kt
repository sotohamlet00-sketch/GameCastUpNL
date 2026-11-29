package com.example.gamepadhid.overlay

import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.example.gamepadhid.Prefs
import com.example.gamepadhid.R
import com.example.gamepadhid.hardware.HwActions
import com.example.gamepadhid.mapping.ControlIds
import com.example.gamepadhid.mapping.PadLayout
import org.json.JSONObject

/** Plantillas del mando flotante que se pueden personalizar (las tres plantillas de mapeo y el perfil Modo App). */
enum class PadTemplate(val key: String, val layoutRes: Int, val labelRes: Int) {
    XBOX("xbox", R.layout.view_pad, R.string.layout_xbox),
    PSP("psp", R.layout.view_pad_psp, R.string.layout_psp),
    DS("ds", R.layout.view_pad_ds, R.string.layout_ds),
    APP("app", R.layout.view_pad_app, R.string.pad_tpl_app);

    companion object {
        fun of(layout: PadLayout) = when (layout) {
            PadLayout.XBOX -> XBOX
            PadLayout.PSP -> PSP
            PadLayout.DS -> DS
        }
    }
}

/** Ajuste de una pieza del mando: desplazamiento (fracción del tamaño del mando), escala y si está activa. */
class UnitCfg(var dx: Float = 0f, var dy: Float = 0f, var scale: Float = 1f, var enabled: Boolean = true) {
    val isDefault get() = dx == 0f && dy == 0f && scale == 1f && enabled
}

/**
 * Disposición personalizada del mando (lo que se ve en el teléfono): mover, agrandar/achicar y activar/desactivar
 * cada pieza, por plantilla. Se aplica con transformaciones sobre las vistas del layout (translation y scale), así
 * los toques siguen a la pieza. Las piezas son botones sueltos y dos grupos: ABXY («FACE») y la cruceta («DPAD»).
 * Es independiente del MAPA (dónde toca cada botón en el juego): el mapa va en el mapeador.
 */
object PadLayoutStore {

    const val FACE = "FACE"
    const val DPAD = "DPAD"
    const val STICK_L = ControlIds.STICK_L
    const val STICK_R = ControlIds.STICK_R
    const val MOUSE = ControlIds.MOUSEPAD
    const val APP_BACK = "APP_BACK"
    const val APP_SWIPE_UP = "APP_SWIPE_UP"
    const val APP_SWIPE_DOWN = "APP_SWIPE_DOWN"
    const val APP_TRACK = "APP_TRACK"

    private val FACE_KEYS = listOf(ControlIds.A, ControlIds.B, ControlIds.X, ControlIds.Y)
    private val DPAD_KEYS = listOf(ControlIds.D_UP, ControlIds.D_DOWN, ControlIds.D_LEFT, ControlIds.D_RIGHT)

    /** Pieza → id de la vista en los layouts view_pad*. */
    private val viewIds = mapOf(
        ControlIds.A to R.id.padA, ControlIds.B to R.id.padB, ControlIds.X to R.id.padX, ControlIds.Y to R.id.padY,
        ControlIds.L1 to R.id.padL1, ControlIds.R1 to R.id.padR1, ControlIds.L2 to R.id.padL2, ControlIds.R2 to R.id.padR2,
        ControlIds.START to R.id.padStart, ControlIds.SELECT to R.id.padSelect,
        ControlIds.D_UP to R.id.padDUp, ControlIds.D_DOWN to R.id.padDDown,
        ControlIds.D_LEFT to R.id.padDLeft, ControlIds.D_RIGHT to R.id.padDRight,
        STICK_L to R.id.padLeftStick, STICK_R to R.id.padRightStick, MOUSE to R.id.padMouse,
        APP_BACK to R.id.padBack, APP_SWIPE_UP to R.id.padSwipeUp, APP_SWIPE_DOWN to R.id.padSwipeDown,
        APP_TRACK to R.id.padTrackFrame
    )

    /** Vista del botón → botón del mando (para imágenes propias en la vista previa). */
    val controlOfView: Map<Int, String> = viewIds.filterKeys { it in HwActions.buttons }.entries.associate { it.value to it.key }

    fun unitsFor(template: PadTemplate): List<String> = when (template) {
        PadTemplate.XBOX -> listOf(
            ControlIds.L2, ControlIds.L1, ControlIds.R2, ControlIds.R1, ControlIds.SELECT, ControlIds.START,
            STICK_L, STICK_R, FACE, ControlIds.A, ControlIds.B, ControlIds.X, ControlIds.Y, DPAD
        ) + DPAD_KEYS
        PadTemplate.PSP -> listOf(
            ControlIds.L1, ControlIds.R1, ControlIds.SELECT, ControlIds.START, STICK_L,
            FACE, ControlIds.A, ControlIds.B, ControlIds.X, ControlIds.Y, DPAD
        ) + DPAD_KEYS
        PadTemplate.DS -> listOf(
            ControlIds.L1, ControlIds.R1, ControlIds.SELECT, ControlIds.START,
            FACE, ControlIds.A, ControlIds.B, ControlIds.X, ControlIds.Y, DPAD
        ) + DPAD_KEYS + MOUSE
        PadTemplate.APP -> listOf(APP_BACK, APP_SWIPE_UP, APP_SWIPE_DOWN, APP_TRACK)
    }

    fun isGroup(key: String) = key == FACE || key == DPAD

    /** ¿La pieza [key] pertenece al grupo [group]? */
    fun belongsTo(key: String, group: String) =
        (group == FACE && key in FACE_KEYS) || (group == DPAD && key in DPAD_KEYS)

    fun label(context: Context, key: String): String = when (key) {
        FACE -> context.getString(R.string.pad_unit_face)
        DPAD -> context.getString(R.string.pad_unit_dpad)
        STICK_L -> context.getString(R.string.pad_unit_stick_l)
        STICK_R -> context.getString(R.string.pad_unit_stick_r)
        MOUSE -> context.getString(R.string.pad_unit_mouse)
        APP_BACK -> context.getString(R.string.pad_unit_back)
        APP_SWIPE_UP -> context.getString(R.string.pad_unit_swipe_up)
        APP_SWIPE_DOWN -> context.getString(R.string.pad_unit_swipe_down)
        APP_TRACK -> context.getString(R.string.pad_unit_track)
        else -> HwActions.label(context, key)
    }

    fun viewOf(root: View, key: String): View? = when (key) {
        FACE -> root.findViewById<View?>(R.id.padA)?.parent as? View
        DPAD -> root.findViewById<View?>(R.id.padDUp)?.parent as? View
        else -> viewIds[key]?.let { root.findViewById<View?>(it) }
    }

    // ------------------------------------------------------------------ Guardado

    fun load(context: Context, template: PadTemplate): MutableMap<String, UnitCfg> {
        val out = HashMap<String, UnitCfg>()
        val json = Prefs.padLayoutJson(context, template.key) ?: return out
        try {
            val o = JSONObject(json)
            for (key in o.keys()) {
                val j = o.getJSONObject(key)
                out[key] = UnitCfg(
                    dx = j.optDouble("dx", 0.0).toFloat().coerceIn(-1f, 1f),
                    dy = j.optDouble("dy", 0.0).toFloat().coerceIn(-1f, 1f),
                    scale = j.optDouble("s", 1.0).toFloat().coerceIn(0.3f, 2.5f),
                    enabled = j.optBoolean("on", true)
                )
            }
        } catch (e: Exception) {
            out.clear() // ajustes dañados: disposición por defecto
        }
        return out
    }

    fun save(context: Context, template: PadTemplate, cfg: Map<String, UnitCfg>) {
        val o = JSONObject()
        for ((k, c) in cfg) {
            if (c.isDefault) continue
            o.put(k, JSONObject().put("dx", c.dx.toDouble()).put("dy", c.dy.toDouble()).put("s", c.scale.toDouble()).put("on", c.enabled))
        }
        Prefs.setPadLayoutJson(context, template.key, if (o.length() == 0) null else o.toString())
    }

    /** Tamaño general del mando flotante (1 = el de siempre). */
    fun windowScale(context: Context): Float = Prefs.padWindowScale(context).coerceIn(0.7f, 1.3f)

    // ------------------------------------------------------------------ Aplicar

    /** Las piezas movidas o agrandadas salen de su contenedor: hay que dejar de recortar. */
    fun disableClipping(v: View) {
        if (v is ViewGroup) {
            v.clipChildren = false
            v.clipToPadding = false
            for (i in 0 until v.childCount) disableClipping(v.getChildAt(i))
        }
    }

    /**
     * Aplica la disposición. En el mando real, una pieza desactivada se oculta (INVISIBLE: no recoloca el resto ni recibe
     * toques). En el editor ([editor] = true) se deja a media opacidad para poder reactivarla.
     */
    fun apply(root: View, template: PadTemplate, cfg: Map<String, UnitCfg>, padW: Int, padH: Int, editor: Boolean = false) {
        disableClipping(root)
        for (key in unitsFor(template)) {
            val view = viewOf(root, key) ?: continue
            val c = cfg[key]
            applyUnit(view, c, padW, padH, editor)
        }
    }

    fun applyUnit(view: View, c: UnitCfg?, padW: Int, padH: Int, editor: Boolean) {
        val cfg = c ?: UnitCfg()
        view.translationX = cfg.dx * padW
        view.translationY = cfg.dy * padH
        view.scaleX = cfg.scale
        view.scaleY = cfg.scale
        view.setTag(R.id.fx_base_scale, cfg.scale) // la animación de pulsación vuelve a este tamaño
        if (editor) {
            view.alpha = if (cfg.enabled) 1f else 0.3f
        } else if (!cfg.enabled) {
            view.visibility = View.INVISIBLE
            view.isEnabled = false
        }
    }
}
