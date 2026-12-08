package com.soneview.power

/**
 * Generador mínimo de tramas NEC (38 kHz) para el Soneview LCD-4000.
 *
 * Custom Code descubierto: 0x04FB (dirección 0x04, complemento 0xFB).
 * Comando de Power: 0x08 (complemento 0xF7).
 */
object NecProtocol {

    const val CARRIER_FREQUENCY = 38000

    private const val HEADER_MARK = 9000
    private const val HEADER_SPACE = 4500
    private const val BIT_MARK = 560
    private const val ZERO_SPACE = 560
    private const val ONE_SPACE = 1690
    private const val STOP_MARK = 560

    fun buildPattern(customCode: Int, command: Int): IntArray {
        val custom = customCode and 0xFFFF
        val cmd = command and 0xFF
        val invertedCommand = cmd.inv() and 0xFF

        // En el aire: dirección (byte alto), complemento (byte bajo), cmd, ~cmd.
        val addressByte = (custom shr 8) and 0xFF
        val invertedAddressByte = custom and 0xFF

        val data = addressByte or
            (invertedAddressByte shl 8) or
            (cmd shl 16) or
            (invertedCommand shl 24)

        val pattern = IntArray(2 + 64 + 1)
        var index = 0
        pattern[index++] = HEADER_MARK
        pattern[index++] = HEADER_SPACE

        for (bit in 0 until 32) {
            pattern[index++] = BIT_MARK
            val isOne = ((data shr bit) and 1) == 1
            pattern[index++] = if (isOne) ONE_SPACE else ZERO_SPACE
        }

        pattern[index] = STOP_MARK
        return pattern
    }
}
