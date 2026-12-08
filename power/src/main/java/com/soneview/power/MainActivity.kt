package com.soneview.power

import android.app.Activity
import android.hardware.ConsumerIrManager
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.widget.Button
import android.widget.Toast

class MainActivity : Activity() {

    private var irManager: ConsumerIrManager? = null
    private var hasIrEmitter = false
    private var lastSendAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        irManager = getSystemService(ConsumerIrManager::class.java)
        hasIrEmitter = irManager?.hasIrEmitter() == true

        val powerButton = findViewById<Button>(R.id.btnPower)
        powerButton.setOnClickListener { togglePower(powerButton) }

        if (!hasIrEmitter) {
            powerButton.alpha = 0.55f
            Toast.makeText(this, R.string.no_ir_message, Toast.LENGTH_LONG).show()
        }
    }

    private fun togglePower(button: Button) {
        val manager = irManager
        if (!hasIrEmitter || manager == null) {
            Toast.makeText(this, R.string.no_ir_message, Toast.LENGTH_LONG).show()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastSendAt < MIN_INTERVAL_MS) return
        lastSendAt = now

        button.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)

        try {
            manager.transmit(
                NecProtocol.CARRIER_FREQUENCY,
                NecProtocol.buildPattern(SONEVIEW_CUSTOM_CODE, POWER_COMMAND)
            )
        } catch (error: Exception) {
            Toast.makeText(
                this,
                getString(
                    R.string.transmit_error,
                    error.message ?: error.javaClass.simpleName
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    companion object {
        private const val SONEVIEW_CUSTOM_CODE = 0x04FB
        private const val POWER_COMMAND = 0x08
        private const val MIN_INTERVAL_MS = 350L
    }
}
