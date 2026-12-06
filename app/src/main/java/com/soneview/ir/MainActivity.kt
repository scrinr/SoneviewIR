package com.soneview.ir

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.hardware.ConsumerIrManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private var irManager: ConsumerIrManager? = null
    private var hasIrEmitter = false

    private val handler = Handler(Looper.getMainLooper())

    private var scanning = false
    private var scanIndex = 0          // Próxima combinación que enviará el escáner.
    private var lastSentIndex = -1     // Última combinación realmente enviada.
    private var savedCustom = -1
    private var lastRemoteSendAt = 0L

    private lateinit var tvIrWarning: TextView
    private lateinit var tvScanCode: TextView
    private lateinit var tvScanProgress: TextView
    private lateinit var tvScanStatus: TextView
    private lateinit var tvSavedCode: TextView
    private lateinit var tvRemoteHint: TextView
    private lateinit var tvRemoteStatus: TextView
    private lateinit var btnScanStart: Button
    private lateinit var btnScanStop: Button
    private lateinit var btnPrev: Button
    private lateinit var btnNext: Button
    private lateinit var remoteContainer: LinearLayout
    private val remoteButtons = mutableListOf<Pair<Button, RemoteKey>>()

    private val scanTick = object : Runnable {
        override fun run() {
            if (!scanning) return

            val index = scanIndex
            lastSentIndex = index
            sendScannerCombo(index)
            scanIndex = (index + 1) % CommandCatalog.TOTAL_COMBINATIONS

            handler.postDelayed(this, SCAN_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        irManager = getSystemService(ConsumerIrManager::class.java)
        hasIrEmitter = irManager?.hasIrEmitter() == true

        bindViews()

        savedCustom = prefs.getInt(KEY_CUSTOM_CODE, -1)
        scanIndex = prefs.getInt(KEY_SCAN_INDEX, 0)
            .coerceIn(0, CommandCatalog.TOTAL_COMBINATIONS - 1)

        renderCombo(scanIndex)
        renderSavedCode()
        configureIrAvailability()
        configureScannerButtons()
        configureRemoteButtons()
        updateRemoteEnabledState()
    }

    private fun bindViews() {
        tvIrWarning = findViewById(R.id.tvIrWarning)
        tvScanCode = findViewById(R.id.tvScanCode)
        tvScanProgress = findViewById(R.id.tvScanProgress)
        tvScanStatus = findViewById(R.id.tvScanStatus)
        tvSavedCode = findViewById(R.id.tvSavedCode)
        tvRemoteHint = findViewById(R.id.tvRemoteHint)
        tvRemoteStatus = findViewById(R.id.tvRemoteStatus)
        btnScanStart = findViewById(R.id.btnScanStart)
        btnScanStop = findViewById(R.id.btnScanStop)
        btnPrev = findViewById(R.id.btnPrev)
        btnNext = findViewById(R.id.btnNext)
        remoteContainer = findViewById(R.id.remoteButtonsContainer)
    }

    private fun configureScannerButtons() {
        btnScanStart.setOnClickListener { startScanning() }
        btnScanStop.setOnClickListener { stopAndSave() }
        btnPrev.setOnClickListener { manualStep(-1) }
        btnNext.setOnClickListener { manualStep(1) }
    }

    private fun configureRemoteButtons() {
        val bindings = listOf(
            R.id.btnPower to RemoteKey.POWER,
            R.id.btnMute to RemoteKey.MUTE,
            R.id.btnVolUp to RemoteKey.VOL_UP,
            R.id.btnVolDown to RemoteKey.VOL_DOWN,
            R.id.btnChUp to RemoteKey.CH_UP,
            R.id.btnChDown to RemoteKey.CH_DOWN,
            R.id.btnInput to RemoteKey.INPUT,
            R.id.btnMenu to RemoteKey.MENU,
            R.id.btnExit to RemoteKey.EXIT,
            R.id.btnUp to RemoteKey.UP,
            R.id.btnDown to RemoteKey.DOWN,
            R.id.btnLeft to RemoteKey.LEFT,
            R.id.btnRight to RemoteKey.RIGHT,
            R.id.btnOk to RemoteKey.OK
        )

        bindings.forEach { (id, key) ->
            val button = findViewById<Button>(id)
            remoteButtons += button to key
            button.setOnClickListener { sendRemoteCommand(key) }
            button.setOnLongClickListener {
                showCommandDialog(key)
                true
            }
        }
    }

    // ---------------------------------------------------------------------
    // Escáner
    // ---------------------------------------------------------------------

    private fun startScanning() {
        if (!hasIrEmitter) {
            toastNoIr()
            return
        }
        if (scanning) return

        scanning = true
        // Al reanudar, repetimos el código que está en pantalla y seguimos.
        scanIndex = displayedIndex()
        handler.removeCallbacks(scanTick)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateScannerUi()
        scanTick.run()
    }

    private fun stopAndSave() {
        handler.removeCallbacks(scanTick)
        scanning = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val index = displayedIndex()
        lastSentIndex = index
        val custom = CommandCatalog.customAt(index)
        val activeCommand = CommandCatalog.commandAt(index)
        savedCustom = custom

        prefs.edit()
            .putInt(KEY_CUSTOM_CODE, custom)
            .putInt(KEY_SCAN_INDEX, index)
            // El comando que estaba activo al guardar se asigna a POWER, para que
            // el botón funcione de inmediato con el código recién descubierto.
            .putInt(commandPrefKey(RemoteKey.POWER), activeCommand)
            .apply()

        renderSavedCode()
        updateScannerUi()
        updateRemoteEnabledState()
        tvScanStatus.text = getString(R.string.scanner_status_saved)

        showToast(
            getString(
                R.string.saved_toast,
                formatCustom(custom),
                formatCommand(activeCommand)
            )
        )
    }

    private fun manualStep(delta: Int) {
        if (!hasIrEmitter) {
            toastNoIr()
            return
        }

        handler.removeCallbacks(scanTick)

        val base = displayedIndex()
        val target = (base + delta + CommandCatalog.TOTAL_COMBINATIONS) %
            CommandCatalog.TOTAL_COMBINATIONS

        lastSentIndex = target
        scanIndex = target
        sendScannerCombo(target)
        scanIndex = (target + 1) % CommandCatalog.TOTAL_COMBINATIONS

        prefs.edit().putInt(KEY_SCAN_INDEX, target).apply()

        if (scanning) {
            handler.postDelayed(scanTick, SCAN_INTERVAL_MS)
        }
    }

    private fun sendScannerCombo(index: Int) {
        renderCombo(index)
        val custom = CommandCatalog.customAt(index)
        val command = CommandCatalog.commandAt(index)
        transmit(custom, command)
    }

    private fun renderCombo(index: Int) {
        val custom = CommandCatalog.customAt(index)
        val command = CommandCatalog.commandAt(index)
        tvScanCode.text = String.format(
            Locale.US,
            "Custom: 0x%04X\nCmd: 0x%02X",
            custom,
            command
        )
        tvScanProgress.text = getString(
            R.string.scanner_progress,
            index + 1,
            CommandCatalog.TOTAL_COMBINATIONS
        )
    }

    private fun displayedIndex(): Int =
        if (lastSentIndex in 0 until CommandCatalog.TOTAL_COMBINATIONS) {
            lastSentIndex
        } else {
            scanIndex
        }

    private fun updateScannerUi() {
        btnScanStart.isEnabled = hasIrEmitter && !scanning
        btnScanStop.isEnabled = hasIrEmitter
        btnPrev.isEnabled = hasIrEmitter
        btnNext.isEnabled = hasIrEmitter

        tvScanStatus.text = when {
            !hasIrEmitter -> getString(R.string.scanner_status_no_ir)
            scanning -> getString(R.string.scanner_status_running)
            else -> getString(R.string.scanner_status_ready)
        }
    }

    // ---------------------------------------------------------------------
    // Control remoto
    // ---------------------------------------------------------------------

    private fun sendRemoteCommand(key: RemoteKey) {
        if (savedCustom < 0) {
            showToast(getString(R.string.remote_save_first))
            return
        }
        if (!hasIrEmitter) {
            toastNoIr()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastRemoteSendAt < REMOTE_MIN_INTERVAL_MS) return
        lastRemoteSendAt = now

        val command = prefs.getInt(commandPrefKey(key), key.defaultCommand)
        if (transmit(savedCustom, command)) {
            tvRemoteStatus.text = getString(
                R.string.remote_sent,
                key.label,
                formatCommand(command)
            )
        }
    }

    private fun commandFor(key: RemoteKey): Int =
        prefs.getInt(commandPrefKey(key), key.defaultCommand)

    private fun commandPrefKey(key: RemoteKey): String = "cmd_${key.tag}"

    private fun showCommandDialog(key: RemoteKey) {
        val input = EditText(this).apply {
            setText(formatCommand(commandFor(key)))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(6))
            isSingleLine = true
            setSelectAllOnFocus(true)
        }

        val horizontalPadding = dp(24)
        val wrapper = FrameLayout(this).apply {
            setPadding(horizontalPadding, 0, horizontalPadding, 0)
            addView(
                input,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_command_title, key.label))
            .setMessage(
                getString(
                    R.string.dialog_command_message,
                    formatCommand(key.defaultCommand)
                )
            )
            .setView(wrapper)
            .setPositiveButton(R.string.dialog_save, null)
            .setNeutralButton(R.string.dialog_reset, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val command = parseHexByte(input.text?.toString().orEmpty())
                if (command == null) {
                    input.error = getString(R.string.dialog_command_invalid)
                } else {
                    prefs.edit().putInt(commandPrefKey(key), command).apply()
                    tvRemoteStatus.text = getString(
                        R.string.remote_remapped,
                        key.label,
                        formatCommand(command)
                    )
                    if (savedCustom >= 0) renderSavedCode()
                    dialog.dismiss()
                }
            }

            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                prefs.edit().remove(commandPrefKey(key)).apply()
                tvRemoteStatus.text = getString(
                    R.string.remote_remapped,
                    key.label,
                    formatCommand(key.defaultCommand)
                )
                if (savedCustom >= 0) renderSavedCode()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun updateRemoteEnabledState() {
        val enabled = hasIrEmitter && savedCustom >= 0
        remoteContainer.alpha = if (enabled) 1f else 0.45f
        remoteButtons.forEach { (button, _) -> button.isEnabled = enabled }

        when {
            enabled -> {
                tvRemoteHint.visibility = View.GONE
            }
            !hasIrEmitter -> {
                tvRemoteHint.visibility = View.VISIBLE
                tvRemoteHint.text = getString(R.string.remote_hint_no_ir)
            }
            else -> {
                tvRemoteHint.visibility = View.VISIBLE
                tvRemoteHint.text = getString(R.string.remote_hint)
            }
        }

        if (!enabled) {
            tvRemoteStatus.text = getString(R.string.remote_status_idle)
        }
    }

    // ---------------------------------------------------------------------
    // IR y utilidades
    // ---------------------------------------------------------------------

    private fun configureIrAvailability() {
        tvIrWarning.visibility = if (hasIrEmitter) View.GONE else View.VISIBLE
        updateScannerUi()
        updateRemoteEnabledState()
    }

    private fun transmit(customCode: Int, command: Int): Boolean {
        val manager = irManager
        if (!hasIrEmitter || manager == null) {
            toastNoIr()
            return false
        }

        return try {
            manager.transmit(
                NecProtocol.CARRIER_FREQUENCY,
                NecProtocol.buildPattern(customCode, command)
            )
            true
        } catch (error: Exception) {
            showToast(
                getString(
                    R.string.transmit_error,
                    error.message ?: error.javaClass.simpleName
                )
            )
            false
        }
    }

    private fun renderSavedCode() {
        if (savedCustom >= 0) {
            tvSavedCode.text = getString(
                R.string.saved_code_format,
                formatCustom(savedCustom),
                formatCommand(commandFor(RemoteKey.POWER))
            )
            tvSavedCode.setTextColor(getColor(R.color.success_text))
        } else {
            tvSavedCode.text = getString(R.string.saved_none)
            tvSavedCode.setTextColor(getColor(R.color.text_secondary))
        }
    }

    private fun parseHexByte(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("0x").removePrefix("0X")
        if (cleaned.length !in 1..2) return null
        return cleaned.toIntOrNull(16)?.takeIf { it in 0..0xFF }
    }

    private fun formatCustom(value: Int): String =
        String.format(Locale.US, "0x%04X", value)

    private fun formatCommand(value: Int): String =
        String.format(Locale.US, "0x%02X", value)

    private fun toastNoIr() {
        showToast(getString(R.string.no_ir_toast))
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(scanTick)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (scanning) {
            scanning = false
            updateScannerUi()
            tvScanStatus.text = getString(R.string.scanner_status_paused)
        }
        prefs.edit().putInt(KEY_SCAN_INDEX, displayedIndex()).apply()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val PREFS_NAME = "soneview_ir_prefs"
        private const val KEY_CUSTOM_CODE = "custom_code"
        private const val KEY_SCAN_INDEX = "scan_index"
        private const val SCAN_INTERVAL_MS = 1200L
        private const val REMOTE_MIN_INTERVAL_MS = 300L
    }
}
