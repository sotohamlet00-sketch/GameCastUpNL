package com.example.gamepadhid.overlay

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.example.gamepadhid.Prefs
import com.example.gamepadhid.R
import com.example.gamepadhid.theme.AppTheme
import com.example.gamepadhid.theme.ButtonSkins
import com.example.gamepadhid.theme.ThemeApplier
import com.example.gamepadhid.ui.AspectFrameLayout
import com.example.gamepadhid.ui.Fx
import com.example.gamepadhid.ui.applySystemBarsPadding
import kotlin.math.min

/**
 * EDITOR DE LA DISPOSICIÓN DEL MANDO. Muestra el mando de la plantilla elegida y permite arrastrar cada pieza,
 * agrandarla o achicarla, desactivarla, y cambiar el tamaño general del mando flotante. Los grupos (ABXY y cruceta)
 * se eligen con su botón de abajo y se mueven tocando cualquiera de sus botones. Todo se guarda al instante.
 */
class PadEditorActivity : AppCompatActivity() {

    private lateinit var stage: FrameLayout
    private lateinit var host: FrameLayout
    private lateinit var tplRow: LinearLayout
    private lateinit var unitRow: LinearLayout
    private lateinit var tvSel: TextView
    private lateinit var tvScale: TextView
    private lateinit var tvWindow: TextView
    private lateinit var sbScale: SeekBar
    private lateinit var sbWindow: SeekBar
    private lateinit var btnEnable: TextView

    private var template = PadTemplate.XBOX
    private var cfg = HashMap<String, UnitCfg>()
    private var root: View? = null
    private var selected: String? = null
    private var padW = 1
    private var padH = 1
    private var updating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_pad_editor)
        ThemeApplier.apply(this)
        findViewById<View>(R.id.root).applySystemBarsPadding()

        stage = findViewById(R.id.stage)
        host = findViewById(R.id.host)
        tplRow = findViewById(R.id.tplRow)
        unitRow = findViewById(R.id.unitRow)
        tvSel = findViewById(R.id.tvSel)
        tvScale = findViewById(R.id.tvScale)
        tvWindow = findViewById(R.id.tvWindow)
        sbScale = findViewById(R.id.sbScale)
        sbWindow = findViewById(R.id.sbWindow)
        btnEnable = findViewById(R.id.btnEnable)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnMinus).setOnClickListener { nudgeScale(-0.05f) }
        findViewById<View>(R.id.btnPlus).setOnClickListener { nudgeScale(+0.05f) }
        btnEnable.setOnClickListener { toggleEnabled() }
        findViewById<View>(R.id.btnResetUnit).setOnClickListener { resetSelected() }
        findViewById<View>(R.id.btnResetAll).setOnClickListener {
            cfg.clear()
            persist()
            buildPreview()
        }
        listOf(R.id.btnMinus, R.id.btnPlus, R.id.btnEnable, R.id.btnResetUnit, R.id.btnResetAll)
            .forEach { Fx.attachPress(findViewById<View>(it)) }

        // Escala de una pieza: 40 % a 230 % (progreso 0..190)
        sbScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser && !updating) setScale((40 + progress) / 100f)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) = persist()
        })
        // Tamaño general del mando flotante: 70 % a 130 % (progreso 0..60)
        sbWindow.progress = ((PadLayoutStore.windowScale(this) - 0.7f) * 100f).toInt()
        tvWindow.text = getString(R.string.pad_editor_window, (PadLayoutStore.windowScale(this) * 100).toInt())
        sbWindow.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                val v = 0.7f + progress / 100f
                tvWindow.text = getString(R.string.pad_editor_window, (v * 100).toInt())
                if (fromUser) Prefs.setPadWindowScale(this@PadEditorActivity, v)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        buildTemplateChips()
        stage.post { buildPreview() }
    }

    override fun onPause() {
        persist()
        super.onPause()
    }

    // ------------------------------------------------------------------ Vista previa

    private fun buildTemplateChips() {
        tplRow.removeAllViews()
        for (t in PadTemplate.values()) {
            val chip = chip(getString(t.labelRes), t == template)
            chip.setOnClickListener {
                persist()
                template = t
                selected = null
                buildTemplateChips()
                buildPreview()
            }
            tplRow.addView(chip)
        }
    }

    private fun chip(text: String, on: Boolean): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            setTextColor(if (on) 0xFFFFFFFF.toInt() else 0xFFB6BED2.toInt())
            textSize = 14f
            setPadding((14 * density).toInt(), (8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 20 * density
                setColor(if (on) AppTheme.current(this@PadEditorActivity).accent else 0x22FFFFFF)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = (6 * density).toInt() }
        }
    }

    private fun buildPreview() {
        val sw = stage.width
        val sh = stage.height
        if (sw <= 0 || sh <= 0) return
        host.removeAllViews()
        // El mando real tiene proporción 2,2:1; la vista previa la respeta
        val w = min(sw * 0.96f, sh * 0.96f * ASPECT).toInt()
        val h = (w / ASPECT).toInt()
        padW = w
        padH = h
        host.layoutParams = FrameLayout.LayoutParams(w, h, android.view.Gravity.CENTER)

        val view = layoutInflater.inflate(template.layoutRes, host, false)
        host.addView(view, FrameLayout.LayoutParams(-1, -1))
        root = view
        ThemeApplier.stylePad(view, AppTheme.current(this))
        for ((viewId, control) in PadLayoutStore.controlOfView) view.findViewById<View?>(viewId)?.let { ButtonSkins.applyTo(it, control) }
        view.findViewById<AspectFrameLayout?>(R.id.padTrackFrame)?.aspect = 16f / 9f

        cfg = HashMap(PadLayoutStore.load(this, template))
        PadLayoutStore.apply(view, template, cfg, padW, padH, editor = true)
        for (key in PadLayoutStore.unitsFor(template)) PadLayoutStore.viewOf(view, key)?.let { attachDrag(key, it) }
        buildUnitChips()
        select(null)
    }

    private fun buildUnitChips() {
        unitRow.removeAllViews()
        val r = root ?: return
        for (key in PadLayoutStore.unitsFor(template)) {
            if (PadLayoutStore.viewOf(r, key) == null) continue
            val chip = chip(PadLayoutStore.label(this, key), key == selected)
            chip.setOnClickListener { select(key) }
            unitRow.addView(chip)
        }
    }

    // ------------------------------------------------------------------ Selección y arrastre

    private fun select(key: String?) {
        selected = key
        val r = root
        if (r != null) {
            val outline = GradientDrawable().apply {
                setStroke((2 * resources.displayMetrics.density).toInt(), 0xFFFFFFFF.toInt())
                cornerRadius = 12 * resources.displayMetrics.density
                setColor(0x22FFFFFF)
            }
            for (k in PadLayoutStore.unitsFor(template)) PadLayoutStore.viewOf(r, k)?.foreground = if (k == key) outline else null
        }
        buildUnitChips()
        val c = key?.let { cfg[it] } ?: UnitCfg()
        updating = true
        sbScale.progress = ((c.scale * 100f).toInt() - 40).coerceIn(0, 190)
        updating = false
        tvSel.text = if (key == null) getString(R.string.pad_editor_none) else PadLayoutStore.label(this, key)
        tvScale.text = if (key == null) "" else getString(R.string.pad_editor_scale, (c.scale * 100).toInt())
        btnEnable.text = getString(if (c.enabled) R.string.pad_editor_disable else R.string.pad_editor_enable)
        val has = key != null
        for (id in intArrayOf(R.id.btnMinus, R.id.btnPlus, R.id.btnEnable, R.id.btnResetUnit)) findViewById<View>(id).isEnabled = has
        sbScale.isEnabled = has
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(key: String, view: View) {
        var target = key
        var startX = 0f
        var startY = 0f
        var startDx = 0f
        var startDy = 0f
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    val sel = selected
                    // Con un grupo elegido, tocar cualquiera de sus botones arrastra el grupo entero
                    target = if (sel != null && PadLayoutStore.isGroup(sel) && PadLayoutStore.belongsTo(key, sel)) sel else key
                    select(target)
                    val c = cfg.getOrPut(target) { UnitCfg() }
                    startDx = c.dx
                    startDy = c.dy
                    startX = e.rawX
                    startY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val moved = PadLayoutStore.viewOf(root ?: return@setOnTouchListener true, target) ?: return@setOnTouchListener true
                    val c = cfg.getOrPut(target) { UnitCfg() }
                    val s = ancestorScale(moved)
                    val oldDx = c.dx
                    val oldDy = c.dy
                    c.dx = (startDx + (e.rawX - startX) / s / padW).coerceIn(-1f, 1f)
                    c.dy = (startDy + (e.rawY - startY) / s / padH).coerceIn(-1f, 1f)
                    moved.translationX = c.dx * padW
                    moved.translationY = c.dy * padH
                    if (!insideHost(moved)) { // no dejar que la pieza se salga del mando
                        c.dx = oldDx
                        c.dy = oldDy
                        moved.translationX = oldDx * padW
                        moved.translationY = oldDy * padH
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> persist()
            }
            true
        }
    }

    /** Escala acumulada de los contenedores (un grupo agrandado hace que el dedo recorra menos en su propio espacio). */
    private fun ancestorScale(v: View): Float {
        var s = 1f
        var p = v.parent
        while (p is View && p !== host) {
            s *= p.scaleX
            p = p.parent
        }
        return s.coerceAtLeast(0.1f)
    }

    private fun insideHost(v: View): Boolean {
        val a = IntArray(2)
        val b = IntArray(2)
        v.getLocationOnScreen(a)
        host.getLocationOnScreen(b)
        val cx = a[0] + v.width * v.scaleX * ancestorScale(v) / 2f
        val cy = a[1] + v.height * v.scaleY * ancestorScale(v) / 2f
        return cx >= b[0] && cx <= b[0] + host.width && cy >= b[1] && cy <= b[1] + host.height
    }

    // ------------------------------------------------------------------ Escala, activar y restablecer

    private fun setScale(scale: Float) {
        val key = selected ?: return
        val c = cfg.getOrPut(key) { UnitCfg() }
        c.scale = scale.coerceIn(0.4f, 2.3f)
        root?.let { PadLayoutStore.viewOf(it, key) }?.let { it.scaleX = c.scale; it.scaleY = c.scale }
        tvScale.text = getString(R.string.pad_editor_scale, (c.scale * 100).toInt())
    }

    private fun nudgeScale(delta: Float) {
        val key = selected ?: return
        val c = cfg.getOrPut(key) { UnitCfg() }
        setScale(c.scale + delta)
        updating = true
        sbScale.progress = ((cfg[key]!!.scale * 100f).toInt() - 40).coerceIn(0, 190)
        updating = false
        persist()
    }

    private fun toggleEnabled() {
        val key = selected ?: return
        val c = cfg.getOrPut(key) { UnitCfg() }
        c.enabled = !c.enabled
        root?.let { PadLayoutStore.viewOf(it, key) }?.alpha = if (c.enabled) 1f else 0.3f
        btnEnable.text = getString(if (c.enabled) R.string.pad_editor_disable else R.string.pad_editor_enable)
        persist()
    }

    private fun resetSelected() {
        val key = selected ?: return
        cfg.remove(key)
        root?.let { r -> PadLayoutStore.viewOf(r, key)?.let { PadLayoutStore.applyUnit(it, null, padW, padH, true) } }
        persist()
        select(key)
    }

    private fun persist() {
        PadLayoutStore.save(this, template, cfg)
    }

    private companion object {
        const val ASPECT = 2.2f // el mismo del mando flotante
    }
}
