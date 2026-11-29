package com.example.gamepadhid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import com.example.gamepadhid.cast.ProjectionService
import com.example.gamepadhid.hardware.HwActions
import com.example.gamepadhid.hardware.HwKey
import com.example.gamepadhid.hardware.HwKeyDispatcher
import com.example.gamepadhid.hid.CalibrationWizard
import com.example.gamepadhid.hid.HidLayoutPresets
import com.example.gamepadhid.hid.HidLayoutStore
import com.example.gamepadhid.hid.HidManager
import com.example.gamepadhid.hid.HidProfiles
import com.example.gamepadhid.hid.HidRemap
import com.example.gamepadhid.hid.HidSession
import com.example.gamepadhid.hid.HidSignals
import com.example.gamepadhid.hid.HidTexts
import com.example.gamepadhid.hid.PairingDialog
import com.example.gamepadhid.theme.ButtonSkins
import com.example.gamepadhid.theme.SoundBank
import com.example.gamepadhid.theme.ThemeApplier
import com.example.gamepadhid.ui.Fx
import com.example.gamepadhid.ui.Haptics
import com.example.gamepadhid.ui.JoystickView
import com.example.gamepadhid.ui.applySystemBarsPadding

/**
 * Mando táctil del Modo HID (siempre horizontal). Envía por Bluetooth SOLO si el modo "Mando HID" está activo.
 *
 *  - Engranaje: EDITAR el mando. Arrastra cualquier botón a cualquier punto de la pantalla (se guarda en Prefs), elige qué
 *    señal HID manda cada uno (por ejemplo, que el «B» de la pantalla mande la «Y» de Xbox) y ajusta el tamaño y la
 *    opacidad de todos los botones.
 *  - Probar: el mando sigue funcionando y un texto dice qué señal HID exacta se envía en cada pulsación.
 * Los controles no pueden manejar el juego de otra app del teléfono: Android no lo permite.
 */
class ControllerActivity : AppCompatActivity() {

    private lateinit var hid: HidManager
    private lateinit var root: FrameLayout
    private lateinit var dotCtl: View
    private lateinit var tvHid: TextView
    private lateinit var tvTv: TextView
    private lateinit var btnPair: TextView
    private lateinit var btnDisconnect: TextView
    private lateinit var centerColumn: View
    private lateinit var editPanel: View
    private lateinit var testBox: View
    private lateinit var tvTest: TextView
    private lateinit var tvEditSel: TextView
    private lateinit var tvEditSize: TextView
    private lateinit var tvEditAlpha: TextView
    private lateinit var spSignal: Spinner
    private lateinit var sbSize: SeekBar
    private lateinit var sbAlpha: SeekBar

    // Disposición: centro de cada pieza (fracción de la pantalla útil), tamaño y opacidad generales
    private val positions = HashMap<String, Pair<Float, Float>>()
    private var scale = 1f
    private var opacity = 1f

    private var editMode = false
    private var testMode = false
    private var selected: String? = null
    private var updating = false

    private val hidObserver: (HidManager.State, BluetoothDevice?) -> Unit = { state, device ->
        // Perfil Automático: al conectarse, se elige el reparto de botones según el equipo (un PC usa el genérico)
        if (state == HidManager.State.CONNECTED) HidProfiles.autoPick(device)
        renderHid()
    }
    private val tvListener: (ProjectionService.SessionState, String?) -> Unit =
        { state, msg -> renderTv(state, msg) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_controller)
        SoundBank.init(this)
        ThemeApplier.apply(this, background = false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = findViewById(R.id.root)
        root.applySystemBarsPadding(extraDp = 8)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        hid = HidSession.manager(this)
        dotCtl = findViewById(R.id.dotCtl)
        tvHid = findViewById(R.id.tvHid)
        tvTv = findViewById(R.id.tvTv)
        btnPair = findViewById(R.id.btnPair)
        btnDisconnect = findViewById(R.id.btnDisconnect)
        centerColumn = findViewById(R.id.centerColumn)
        editPanel = findViewById(R.id.editPanel)
        testBox = findViewById(R.id.testBox)
        tvTest = findViewById(R.id.tvTest)
        tvEditSel = findViewById(R.id.tvEditSel)
        tvEditSize = findViewById(R.id.tvEditSize)
        tvEditAlpha = findViewById(R.id.tvEditAlpha)
        spSignal = findViewById(R.id.spSignal)
        sbSize = findViewById(R.id.sbSize)
        sbAlpha = findViewById(R.id.sbAlpha)

        // Disposición y señales guardadas
        HidRemap.load(this)
        HidProfiles.load(this)
        positions.putAll(HidLayoutStore.load(this))
        scale = HidLayoutStore.scale(this)
        opacity = HidLayoutStore.opacity(this)

        btnPair.setOnClickListener { PairingDialog.show(this) }
        btnDisconnect.setOnClickListener { hid.disconnect() }
        findViewById<View>(R.id.btnHome).setOnClickListener { finish() }
        findViewById<View>(R.id.btnEdit).setOnClickListener { editMode = true; testMode = false; applyMode() }
        findViewById<View>(R.id.btnProfile).setOnClickListener { showProfileDialog() }
        findViewById<View>(R.id.btnLayouts).setOnClickListener { showLayoutsDialog() }
        listOf<View>(btnPair, btnDisconnect, findViewById<View>(R.id.btnHome), findViewById<View>(R.id.btnProfile), findViewById<View>(R.id.btnLayouts))
            .forEach { Fx.attachPress(it) }

        setupEditor()
        applyMode()
        // Las piezas se colocan cuando ya se conoce el tamaño de la pantalla y cada vez que cambia
        root.doOnLayout { placeAll() }
        root.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) placeAll()
        }
        for (u in HidLayoutStore.units) u.control?.let { c -> findViewById<View?>(u.viewId)?.let { ButtonSkins.applyTo(it, c) } }
    }

    override fun onStart() {
        super.onStart()
        HidSession.addObserver(hidObserver)
        ProjectionService.addListener(tvListener)
        renderHid()
        renderTv(ProjectionService.state, ProjectionService.message)
    }

    override fun onStop() {
        ProjectionService.removeListener(tvListener)
        HidSession.removeObserver(hidObserver)
        hid.gamepad.reset() // no dejar botones "pegados" al salir de la pantalla
        super.onStop()
    }

    // ------------------------------------------------------------------ Estado

    private fun renderHid() {
        val active = HidSession.active
        val state = hid.state
        tvHid.text = if (active) {
            HidTexts.describe(this, state, HidSession.lastDevice?.let { hid.label(it) } ?: "")
        } else {
            getString(R.string.ctl_hid_off)
        }
        val (color, pulse) = when {
            !active -> R.color.pad_text_muted to false
            state == HidManager.State.CONNECTED -> R.color.pad_accent2 to false
            state == HidManager.State.READY || state == HidManager.State.CONNECTING ||
                state == HidManager.State.IDLE -> R.color.pad_accent2 to true
            else -> R.color.pad_danger to false
        }
        Fx.setDot(dotCtl, ContextCompat.getColor(this, color), pulse)
        Fx.setEnabled(btnPair, active)
        Fx.setEnabled(btnDisconnect, active && state == HidManager.State.CONNECTED)
    }

    private fun renderTv(state: ProjectionService.SessionState, msg: String?) {
        tvTv.text = when (state) {
            ProjectionService.SessionState.STREAMING -> msg ?: getString(R.string.status_streaming_generic)
            ProjectionService.SessionState.STARTING -> getString(R.string.status_starting)
            ProjectionService.SessionState.ERROR -> msg ?: getString(R.string.err_generic)
            ProjectionService.SessionState.IDLE -> getString(R.string.ctl_tv_off)
        }
    }

    // ------------------------------------------------------------------ Colocación de las piezas

    private fun contentW() = (root.width - root.paddingLeft - root.paddingRight).coerceAtLeast(1)
    private fun contentH() = (root.height - root.paddingTop - root.paddingBottom).coerceAtLeast(1)

    private fun placeAll() {
        if (root.width <= 0) return
        for (u in HidLayoutStore.units) place(u)
    }

    private fun place(u: HidLayoutStore.HidUnit) {
        val v = findViewById<View>(u.viewId)
        val p = positions[u.key] ?: (u.x to u.y)
        v.scaleX = scale
        v.scaleY = scale
        v.setTag(R.id.fx_base_scale, scale) // la animación de pulsación vuelve a este tamaño, no a 1
        v.alpha = opacity
        v.x = root.paddingLeft + p.first * contentW() - v.width / 2f
        v.y = root.paddingTop + p.second * contentH() - v.height / 2f
    }

    // ------------------------------------------------------------------ Modos: normal, edición y prueba

    /** Reengancha cada pieza según el modo (jugar/probar o editar) y muestra u oculta los paneles. */
    @SuppressLint("ClickableViewAccessibility")
    private fun applyMode() {
        hid.gamepad.reset() // al cambiar de modo no puede quedar nada pulsado
        val pad = hid.gamepad
        for (u in HidLayoutStore.units) {
            val v = findViewById<View>(u.viewId)
            v.foreground = null
            if (u.isStick) {
                val joy = v as JoystickView
                if (editMode) {
                    joy.onMove = null
                    attachDrag(u, v)
                } else {
                    v.setOnTouchListener(null)
                    val left = u.key == "STICK_L"
                    joy.onMove = { x, y ->
                        if (left) pad.setLeftStick(x, y) else pad.setRightStick(x, y)
                        if (testMode) showStick(left, x, y)
                    }
                }
            } else if (editMode) {
                attachDrag(u, v)
            } else {
                bindHold(u, v)
            }
        }
        editPanel.visibility = if (editMode) View.VISIBLE else View.GONE
        centerColumn.visibility = if (editMode) View.INVISIBLE else View.VISIBLE
        testBox.visibility = if (testMode) View.VISIBLE else View.GONE
        if (testMode) tvTest.setText(R.string.hid_test_idle)
        if (editMode) {
            // El panel nunca debe ser más alto que la pantalla: si lo es, se desplaza
            editPanel.post {
                val max = contentH()
                if (editPanel.height > max) {
                    editPanel.layoutParams = editPanel.layoutParams.apply { height = max }
                }
            }
            select(null)
        }
    }

    private val faceKeys = listOf("A", "B", "X", "Y")
    private val dpadKeys = listOf("D-up", "D-right", "D-down", "D-left")

    /**
     * Botón en juego: manda su señal HID (la de fábrica o la que el usuario le asignó) mientras está pulsado. Los botones de
     * ABXY y la cruceta forman un grupo: se puede DESLIZAR el dedo de uno a otro sin levantarlo, como en un mando de verdad.
     */
    private fun bindHold(u: HidLayoutStore.HidUnit, view: View) {
        val group = when (u.key) {
            in faceKeys -> faceKeys
            in dpadKeys -> dpadKeys
            else -> null
        }
        if (group != null) bindGroup(u, view, group) else bindSingle(u, view)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindSingle(u: HidLayoutStore.HidUnit, view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> pressKey(u.key, true)
                MotionEvent.ACTION_UP -> { pressKey(u.key, false); v.performClick() }
                MotionEvent.ACTION_CANCEL -> pressKey(u.key, false)
            }
            true
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindGroup(u: HidLayoutStore.HidUnit, view: View, group: List<String>) {
        var current: String? = null
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val target = nearestInGroup(group, event.rawX, event.rawY)
                        ?: if (event.actionMasked == MotionEvent.ACTION_DOWN) u.key else null
                    if (target != current) {
                        current?.let { pressKey(it, false) }
                        current = target
                        target?.let { pressKey(it, true) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    current?.let { pressKey(it, false) }
                    current = null
                    if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            true
        }
    }

    /** El botón del grupo más cercano al dedo (con algo de margen); null si el dedo salió del grupo. */
    private fun nearestInGroup(group: List<String>, rawX: Float, rawY: Float): String? {
        var best: String? = null
        var bestDist = Float.MAX_VALUE
        val loc = IntArray(2)
        for (key in group) {
            val unit = HidLayoutStore.unit(key) ?: continue
            val v = findViewById<View>(unit.viewId)
            v.getLocationOnScreen(loc)
            val w = v.width * v.scaleX
            val h = v.height * v.scaleY
            val dx = rawX - (loc[0] + w / 2f)
            val dy = rawY - (loc[1] + h / 2f)
            val dist = kotlin.math.hypot(dx, dy)
            if (dist <= maxOf(w, h) * 0.75f && dist < bestDist) {
                best = key
                bestDist = dist
            }
        }
        return best
    }

    /** Pulsa o suelta un botón de la pantalla con todo su feedback (animación, vibración, sonido propio y señal HID). */
    private fun pressKey(key: String, pressed: Boolean) {
        val unit = HidLayoutStore.unit(key) ?: return
        val v = findViewById<View>(unit.viewId)
        v.isPressed = pressed
        if (pressed) {
            Fx.pressDown(v)
            Haptics.press(v)
            SoundBank.play(unit.control)
        } else {
            Fx.pressUp(v)
        }
        send(key, pressed)
    }

    private fun send(uiKey: String, pressed: Boolean) {
        hid.pressUi(uiKey, pressed) // HidManager traduce el botón a la señal asignada y actualiza el GamepadState
        if (testMode) showTest(uiKey, pressed)
    }

    // ------------------------------------------------------------------ Modo de prueba

    private fun showTest(uiKey: String, pressed: Boolean) {
        val signal = HidRemap.signalFor(uiKey)
        val head = getString(
            if (pressed) R.string.hid_test_sending else R.string.hid_test_released,
            HidSignals.label(this, signal)
        )
        val detail = getString(
            R.string.hid_test_detail,
            HidLayoutStore.label(this, uiKey), HidSignals.describe(this, signal), hid.gamepad.toReportHex()
        )
        tvTest.text = head + "\n" + detail + offlineNote()
    }

    private fun showStick(left: Boolean, x: Float, y: Float) {
        val side = getString(if (left) R.string.sig_left else R.string.sig_right)
        tvTest.text = getString(R.string.hid_test_stick, side, x, y) + "\n" +
            getString(R.string.hid_test_report, hid.gamepad.toReportHex()) + offlineNote()
    }

    private fun offlineNote() =
        if (hid.state == HidManager.State.CONNECTED) "" else "\n" + getString(R.string.hid_test_offline)

    // ------------------------------------------------------------------ Editor

    private fun setupEditor() {
        // Señales HID disponibles
        val labels = HidSignals.all.map { HidSignals.label(this, it) }
        spSignal.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spSignal.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val key = selected ?: return
                val unit = HidLayoutStore.unit(key) ?: return
                if (updating || unit.isStick) return
                HidRemap.set(this@ControllerActivity, key, HidSignals.all[position])
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Tamaño (50 % a 200 %) y opacidad (20 % a 100 %) de todos los botones
        sbSize.progress = ((scale - 0.5f) * 100f).toInt().coerceIn(0, 150)
        sbAlpha.progress = ((opacity - 0.2f) * 100f).toInt().coerceIn(0, 80)
        showSliderTexts()
        sbSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                scale = 0.5f + progress / 100f
                showSliderTexts()
                placeAll()
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) = Prefs.setHidScale(this@ControllerActivity, scale)
        })
        sbAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                opacity = 0.2f + progress / 100f
                showSliderTexts()
                placeAll()
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) = Prefs.setHidAlpha(this@ControllerActivity, opacity)
        })

        findViewById<View>(R.id.btnEditDone).setOnClickListener { editMode = false; testMode = false; applyMode() }
        findViewById<View>(R.id.btnEditTest).setOnClickListener { editMode = false; testMode = true; applyMode() }
        findViewById<View>(R.id.btnTestExit).setOnClickListener { testMode = false; applyMode() }
        findViewById<View>(R.id.btnEditReset).setOnClickListener { confirmReset() }
        listOf(R.id.btnEditDone, R.id.btnEditTest, R.id.btnTestExit, R.id.btnEditReset, R.id.btnEdit)
            .forEach { Fx.attachPress(findViewById<View>(it)) }
    }

    private fun showSliderTexts() {
        tvEditSize.text = getString(R.string.hid_edit_size, (scale * 100).toInt())
        tvEditAlpha.text = getString(R.string.hid_edit_alpha, (opacity * 100).toInt())
    }

    /** Elige una pieza: se resalta y el menú muestra la señal que envía. */
    private fun select(key: String?) {
        selected = key
        val outline = GradientDrawable().apply {
            setStroke((2 * resources.displayMetrics.density).toInt(), 0xFFFFFFFF.toInt())
            cornerRadius = 14 * resources.displayMetrics.density
            setColor(0x22FFFFFF)
        }
        for (u in HidLayoutStore.units) findViewById<View>(u.viewId).foreground = if (u.key == key) outline else null
        val unit = key?.let { HidLayoutStore.unit(it) }
        tvEditSel.text = when {
            unit == null -> getString(R.string.hid_edit_none)
            unit.isStick -> HidLayoutStore.label(this, unit.key) + "\n" + getString(R.string.hid_edit_stick_note)
            else -> HidLayoutStore.label(this, unit.key)
        }
        spSignal.isEnabled = unit != null && !unit.isStick
        if (unit != null && !unit.isStick) {
            updating = true
            spSignal.setSelection(HidSignals.all.indexOf(HidRemap.signalFor(unit.key)).coerceAtLeast(0))
            updating = false
        }
    }

    /** Arrastrar y soltar: el centro de la pieza sigue al dedo y se guarda al soltar. Funciona en toda la pantalla. */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(u: HidLayoutStore.HidUnit, view: View) {
        var startX = 0f
        var startY = 0f
        var fx0 = 0f
        var fy0 = 0f
        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    select(u.key)
                    val p = positions[u.key] ?: (u.x to u.y)
                    fx0 = p.first
                    fy0 = p.second
                    startX = e.rawX
                    startY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    positions[u.key] = (fx0 + (e.rawX - startX) / contentW()).coerceIn(0.02f, 0.98f) to
                        (fy0 + (e.rawY - startY) / contentH()).coerceIn(0.02f, 0.98f)
                    place(u)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> HidLayoutStore.save(this, positions)
            }
            true
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle(R.string.hid_edit_reset_title)
            .setMessage(R.string.hid_edit_reset_msg)
            .setPositiveButton(R.string.hid_edit_reset) { _, _ ->
                positions.clear()
                scale = 1f
                opacity = 1f
                HidLayoutStore.save(this, positions)
                Prefs.setHidScale(this, 1f)
                Prefs.setHidAlpha(this, 1f)
                HidRemap.reset(this)
                sbSize.progress = 50
                sbAlpha.progress = 80
                showSliderTexts()
                placeAll()
                select(selected)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------ Perfil de botones y disposiciones

    /**
     * Perfil de botones: Automático (según el equipo), un reparto fijo, el asistente de calibración o el modo manual
     * (el editor, botón por botón). Arregla el caso en que el PC ve «B» donde el juego espera «Y».
     */
    private fun showProfileDialog() {
        val current = HidProfiles.mode()
        val resolved = HidProfiles.resolved()
        val now = if (current == HidProfiles.Mode.AUTO) {
            getString(R.string.prof_auto_now, getString(resolved.labelRes))
        } else {
            getString(current.labelRes)
        }
        val options = ArrayList<Pair<String, () -> Unit>>()
        fun use(mode: HidProfiles.Mode) = { HidProfiles.setMode(this, mode); renderHid() }
        options.add(getString(R.string.prof_auto) to use(HidProfiles.Mode.AUTO))
        options.add(getString(R.string.prof_xbox) to use(HidProfiles.Mode.XBOX))
        options.add(getString(R.string.prof_generic) to use(HidProfiles.Mode.GENERIC))
        options.add(getString(R.string.prof_ps) to use(HidProfiles.Mode.PLAYSTATION))
        if (HidProfiles.hasCustom()) options.add(getString(R.string.prof_custom) to use(HidProfiles.Mode.CUSTOM))
        options.add(getString(R.string.prof_wizard) to { CalibrationWizard(this, hid) { renderHid() }.start() })
        options.add(getString(R.string.prof_manual) to { editMode = true; testMode = false; applyMode() })
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.prof_title, now))
            .setItems(options.map { it.first }.toTypedArray()) { _, which -> options[which].second() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Disposiciones rápidas: de fábrica, pensada para los pulgares, espejo para zurdos y tres ranuras propias. */
    private fun showLayoutsDialog() {
        val items = arrayListOf(
            getString(R.string.lay_classic), getString(R.string.lay_ergo), getString(R.string.lay_mirror)
        )
        for (n in 1..3) {
            items.add(getString(R.string.lay_slot, n, getString(if (HidLayoutPresets.slotUsed(this, n)) R.string.lay_slot_saved else R.string.lay_slot_empty)))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.lay_title)
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> applyLayout(emptyMap(), 1f, 1f)
                    1 -> applyLayout(HidLayoutPresets.ergonomic, 1f, 1f)
                    2 -> applyLayout(HidLayoutPresets.mirror(positions), scale, opacity)
                    else -> slotDialog(which - 2)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun slotDialog(n: Int) {
        val used = HidLayoutPresets.slotUsed(this, n)
        val builder = AlertDialog.Builder(this)
            .setTitle(getString(R.string.lay_slot_title, n))
            .setPositiveButton(R.string.lay_save) { _, _ ->
                HidLayoutPresets.saveSlot(this, n, HidLayoutPresets.Snapshot(HashMap(positions), scale, opacity))
                android.widget.Toast.makeText(this, R.string.lay_saved, android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
        if (used) {
            builder.setNeutralButton(R.string.lay_load) { _, _ ->
                HidLayoutPresets.loadSlot(this, n)?.let { applyLayout(it.positions, it.scale, it.opacity) }
            }
        }
        builder.show()
    }

    private fun applyLayout(newPositions: Map<String, Pair<Float, Float>>, newScale: Float, newOpacity: Float) {
        positions.clear()
        positions.putAll(newPositions)
        scale = newScale
        opacity = newOpacity
        HidLayoutStore.save(this, positions)
        Prefs.setHidScale(this, scale)
        Prefs.setHidAlpha(this, opacity)
        sbSize.progress = ((scale - 0.5f) * 100f).toInt().coerceIn(0, 150)
        sbAlpha.progress = ((opacity - 0.2f) * 100f).toInt().coerceIn(0, 80)
        showSliderTexts()
        placeAll()
    }

    // ------------------------------------------------------------------ Botones físicos

    /**
     * Con el mando en pantalla, Volumen se consume aquí (el volumen no cambia) y se manda al gamepad según los ajustes.
     * Encendido nunca llega a las apps; ese lo cubre HidService con Shizuku.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = HwKey.fromKeyCode(event.keyCode)
        if (key == null || key == HwKey.POWER) return super.dispatchKeyEvent(event)
        val action = HwActions.effective(this, null)[key] ?: HwActions.NONE
        if (action == HwActions.NONE) return super.dispatchKeyEvent(event)
        if (event.repeatCount == 0) HwKeyDispatcher.toHid(hid.gamepad, action, event.action == KeyEvent.ACTION_DOWN)
        return true
    }
}
