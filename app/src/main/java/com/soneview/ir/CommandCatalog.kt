package com.soneview.ir

/** Botones del control remoto y comando NEC por defecto (ajustable). */
enum class RemoteKey(
    val label: String,
    val tag: String,
    val defaultCommand: Int
) {
    POWER("POWER", "power", 0x08),
    MUTE("MUTE", "mute", 0x0C),
    VOL_UP("VOL +", "vol_up", 0x10),
    VOL_DOWN("VOL -", "vol_down", 0x11),
    CH_UP("CH +", "ch_up", 0x12),
    CH_DOWN("CH -", "ch_down", 0x13),
    INPUT("INPUT", "input", 0x0B),
    MENU("MENU", "menu", 0x1A),
    EXIT("EXIT", "exit", 0x1F),
    OK("OK", "ok", 0x1C),
    UP("▲", "up", 0x40),
    DOWN("▼", "down", 0x41),
    LEFT("◀", "left", 0x42),
    RIGHT("▶", "right", 0x43)
}

object CommandCatalog {

    /** Custom Codes NEC más comunes en televisores OEM asiáticos. */
    val CUSTOM_CODES: IntArray = intArrayOf(
        0x00FF, 0x20DF, 0x40BF, 0x04FB, 0x08F7, 0x807F, 0x7F80,
        0xEF10, 0x02FD, 0x10EF, 0x01FE, 0xC03F, 0xFF00
    )

    /** Comandos de Power más habituales. */
    val POWER_COMMANDS: IntArray = intArrayOf(
        0x08, 0x12, 0x02, 0x0C, 0x10, 0x40, 0x00, 0x1A, 0x0B, 0x1F, 0x0A, 0x48
    )

    val TOTAL_COMBINATIONS: Int = CUSTOM_CODES.size * POWER_COMMANDS.size

    /**
     * El Custom Code permanece fijo durante 12 intentos (todos los comandos de
     * Power) y después pasa al siguiente Custom Code.
     */
    fun customAt(index: Int): Int =
        CUSTOM_CODES[(index / POWER_COMMANDS.size) % CUSTOM_CODES.size]

    fun commandAt(index: Int): Int =
        POWER_COMMANDS[index % POWER_COMMANDS.size]
}
