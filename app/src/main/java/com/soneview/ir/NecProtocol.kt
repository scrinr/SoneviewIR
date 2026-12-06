package com.soneview.ir

/**
 * Construye tramas NEC estándar de 32 bits.
 *
 * Trama: dirección (16 bits, LSB primero), comando (8 bits) y complemento del
 * comando (8 bits), precedidos por la cabecera y terminados en el stop bit.
 *
 * Los Custom Codes usados por la app (0x00FF, 0x20DF, ...) ya incluyen la
 * dirección y su complemento, por lo que se envían tal cual.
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

        // El Custom Code se escribe como dirección + complemento (p. ej. 0x00FF).
        // En el aire viaja primero el byte de dirección (byte alto) y luego su
        // complemento (byte bajo), ambos LSB-first: 0x00, 0xFF, cmd, ~cmd.
        val addressByte = (custom shr 8) and 0xFF
        val invertedAddressByte = custom and 0xFF

        val data = addressByte or
            (invertedAddressByte shl 8) or
            (cmd shl 16) or
            (invertedCommand shl 24)

        // 2 pulsos de cabecera + 32 bits (2 pulsos cada uno) + stop bit.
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
