package com.passvault.bt.hid

import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.KeyboardLayout

object HidDescriptors {
    const val REPORT_ID_KEYBOARD: Int = 0x01
    const val REPORT_ID_MOUSE: Int = 0x02
    const val REPORT_ID_CONSUMER: Int = 0x03

    /**
     * 161-byte Composite HID Report Descriptor (OpenHID / PassVault-BT protocol spec)
     * - Report ID 1: Keyboard (8-byte IN: modifiers, reserved, k0..k5; 1-byte OUT: LEDs)
     * - Report ID 2: Mouse (5-byte IN: buttons, dx, dy, vwheel, hwheel)
     * - Report ID 3: Consumer Control (2-byte IN: uint16 LE usage code)
     */
    val COMPOSITE_REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
        // Report ID 1: Keyboard
        0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01, 0x85.toByte(), 0x01,
        0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(), 0x15, 0x00,
        0x25, 0x01, 0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
        0x95.toByte(), 0x01, 0x75, 0x08, 0x81.toByte(), 0x01,
        0x95.toByte(), 0x05, 0x75, 0x01, 0x05, 0x08, 0x19, 0x01, 0x29, 0x05, 0x91.toByte(), 0x02,
        0x95.toByte(), 0x01, 0x75, 0x03, 0x91.toByte(), 0x01,
        0x95.toByte(), 0x06, 0x75, 0x08, 0x15, 0x00, 0x26, 0xFF.toByte(), 0x00,
        0x05, 0x07, 0x19, 0x00, 0x2A, 0xFF.toByte(), 0x00, 0x81.toByte(), 0x00,
        0xC0.toByte(),

        // Report ID 2: Mouse
        0x05, 0x01, 0x09, 0x02, 0xA1.toByte(), 0x01, 0x85.toByte(), 0x02,
        0x09, 0x01, 0xA1.toByte(), 0x00, 0x05, 0x09, 0x19, 0x01, 0x29, 0x05,
        0x15, 0x00, 0x25, 0x01, 0x95.toByte(), 0x05, 0x75, 0x01, 0x81.toByte(), 0x02,
        0x95.toByte(), 0x01, 0x75, 0x03, 0x81.toByte(), 0x01,
        0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38,
        0x15, 0x81.toByte(), 0x25, 0x7F, 0x75, 0x08, 0x95.toByte(), 0x03, 0x81.toByte(), 0x06,
        0x05, 0x0C, 0x0A, 0x38, 0x02,
        0x15, 0x81.toByte(), 0x25, 0x7F, 0x75, 0x08, 0x95.toByte(), 0x01, 0x81.toByte(), 0x06,
        0xC0.toByte(), 0xC0.toByte(),

        // Report ID 3: Consumer Control
        0x05, 0x0C, 0x09, 0x01, 0xA1.toByte(), 0x01, 0x85.toByte(), 0x03,
        0x15, 0x00, 0x26, 0xFF.toByte(), 0x03, 0x19, 0x00, 0x2A, 0xFF.toByte(), 0x03,
        0x75, 0x10, 0x95.toByte(), 0x01, 0x81.toByte(), 0x00,
        0xC0.toByte()
    )
}

object HidModifiers {
    const val NONE = 0x00
    const val LEFT_CTRL = 0x01
    const val LEFT_SHIFT = 0x02
    const val LEFT_ALT = 0x04
    const val LEFT_GUI = 0x08
    const val RIGHT_ALT = 0x40
}

enum class SpecialKeyCode(val usageId: Int) {
    ENTER(0x28),
    ESCAPE(0x29),
    BACKSPACE(0x2A),
    TAB(0x2B),
    SPACE(0x2C),
    DELETE(0x4C),
    HOME(0x4A),
    END(0x4D),
    PAGE_UP(0x4B),
    PAGE_DOWN(0x4E),
    RIGHT(0x4F),
    LEFT(0x50),
    DOWN(0x51),
    UP(0x52)
}

object HidKeyboardMapper {
    fun charToHid(ch: Char, layout: KeyboardLayout = KeyboardLayout.US): Pair<Int, Int>? =
        charToHidSequence(ch, layout).firstOrNull()

    fun charToHidSequence(ch: Char, layout: KeyboardLayout = KeyboardLayout.US): List<Pair<Int, Int>> {
        commonCharToHid(ch)?.let { return listOf(it) }
        return when (layout) {
            KeyboardLayout.US -> usCharToHid(ch)?.let(::listOf).orEmpty()
            KeyboardLayout.ES_ES -> esEsCharToHidSequence(ch)
            KeyboardLayout.ES_LA -> esLaCharToHidSequence(ch)
            KeyboardLayout.EN_GB -> enGbCharToHid(ch)?.let(::listOf).orEmpty()
        }
    }

    private fun commonCharToHid(ch: Char): Pair<Int, Int>? = when (ch) {
        in 'a'..'z' -> HidModifiers.NONE to (0x04 + (ch - 'a'))
        in 'A'..'Z' -> HidModifiers.LEFT_SHIFT to (0x04 + (ch - 'A'))
        '0' -> HidModifiers.NONE to 0x27
        in '1'..'9' -> HidModifiers.NONE to (0x1E + (ch - '1'))
        ' ' -> HidModifiers.NONE to 0x2C
        '\t' -> HidModifiers.NONE to 0x2B
        '\n', '\r' -> HidModifiers.NONE to 0x28
        else -> null
    }

    private fun usCharToHid(ch: Char): Pair<Int, Int>? = when (ch) {
        '-' -> HidModifiers.NONE to 0x2D
        '=' -> HidModifiers.NONE to 0x2E
        '[' -> HidModifiers.NONE to 0x2F
        ']' -> HidModifiers.NONE to 0x30
        '\\' -> HidModifiers.NONE to 0x31
        ';' -> HidModifiers.NONE to 0x33
        '\'' -> HidModifiers.NONE to 0x34
        '`' -> HidModifiers.NONE to 0x35
        ',' -> HidModifiers.NONE to 0x36
        '.' -> HidModifiers.NONE to 0x37
        '/' -> HidModifiers.NONE to 0x38
        '!' -> HidModifiers.LEFT_SHIFT to 0x1E
        '@' -> HidModifiers.LEFT_SHIFT to 0x1F
        '#' -> HidModifiers.LEFT_SHIFT to 0x20
        '$' -> HidModifiers.LEFT_SHIFT to 0x21
        '%' -> HidModifiers.LEFT_SHIFT to 0x22
        '^' -> HidModifiers.LEFT_SHIFT to 0x23
        '&' -> HidModifiers.LEFT_SHIFT to 0x24
        '*' -> HidModifiers.LEFT_SHIFT to 0x25
        '(' -> HidModifiers.LEFT_SHIFT to 0x26
        ')' -> HidModifiers.LEFT_SHIFT to 0x27
        '_' -> HidModifiers.LEFT_SHIFT to 0x2D
        '+' -> HidModifiers.LEFT_SHIFT to 0x2E
        '{' -> HidModifiers.LEFT_SHIFT to 0x2F
        '}' -> HidModifiers.LEFT_SHIFT to 0x30
        '|' -> HidModifiers.LEFT_SHIFT to 0x31
        ':' -> HidModifiers.LEFT_SHIFT to 0x33
        '"' -> HidModifiers.LEFT_SHIFT to 0x34
        '~' -> HidModifiers.LEFT_SHIFT to 0x35
        '<' -> HidModifiers.LEFT_SHIFT to 0x36
        '>' -> HidModifiers.LEFT_SHIFT to 0x37
        '?' -> HidModifiers.LEFT_SHIFT to 0x38
        else -> null
    }

    private fun esEsCharToHidSequence(ch: Char): List<Pair<Int, Int>> = when (ch) {
        // Dead keys followed by Space to emit standalone ASCII symbol
        '`' -> listOf(HidModifiers.NONE to 0x2F, HidModifiers.NONE to SpecialKeyCode.SPACE.usageId)
        '^' -> listOf(HidModifiers.LEFT_SHIFT to 0x2F, HidModifiers.NONE to SpecialKeyCode.SPACE.usageId)

        '!' -> listOf(HidModifiers.LEFT_SHIFT to 0x1E)
        '|' -> listOf(HidModifiers.RIGHT_ALT to 0x1E)
        '"' -> listOf(HidModifiers.LEFT_SHIFT to 0x1F)
        '@' -> listOf(HidModifiers.RIGHT_ALT to 0x1F)
        '#' -> listOf(HidModifiers.RIGHT_ALT to 0x20)
        '$' -> listOf(HidModifiers.LEFT_SHIFT to 0x21)
        '~' -> listOf(HidModifiers.RIGHT_ALT to 0x21)
        '%' -> listOf(HidModifiers.LEFT_SHIFT to 0x22)
        '&' -> listOf(HidModifiers.LEFT_SHIFT to 0x23)
        '/' -> listOf(HidModifiers.LEFT_SHIFT to 0x24)
        '(' -> listOf(HidModifiers.LEFT_SHIFT to 0x25)
        ')' -> listOf(HidModifiers.LEFT_SHIFT to 0x26)
        '=' -> listOf(HidModifiers.LEFT_SHIFT to 0x27)
        '\'' -> listOf(HidModifiers.NONE to 0x2D)
        '?' -> listOf(HidModifiers.LEFT_SHIFT to 0x2D)
        '¡' -> listOf(HidModifiers.NONE to 0x2E)
        '¿' -> listOf(HidModifiers.LEFT_SHIFT to 0x2E)
        '[' -> listOf(HidModifiers.RIGHT_ALT to 0x2F)
        '+' -> listOf(HidModifiers.NONE to 0x30)
        '*' -> listOf(HidModifiers.LEFT_SHIFT to 0x30)
        ']' -> listOf(HidModifiers.RIGHT_ALT to 0x30)
        'ñ' -> listOf(HidModifiers.NONE to 0x33)
        'Ñ' -> listOf(HidModifiers.LEFT_SHIFT to 0x33)
        '{' -> listOf(HidModifiers.RIGHT_ALT to 0x34)
        'ç' -> listOf(HidModifiers.NONE to 0x32)
        'Ç' -> listOf(HidModifiers.LEFT_SHIFT to 0x32)
        '}' -> listOf(HidModifiers.RIGHT_ALT to 0x32)
        '\\' -> listOf(HidModifiers.RIGHT_ALT to 0x35)
        '<' -> listOf(HidModifiers.NONE to 0x64)
        '>' -> listOf(HidModifiers.LEFT_SHIFT to 0x64)
        ',' -> listOf(HidModifiers.NONE to 0x36)
        ';' -> listOf(HidModifiers.LEFT_SHIFT to 0x36)
        '.' -> listOf(HidModifiers.NONE to 0x37)
        ':' -> listOf(HidModifiers.LEFT_SHIFT to 0x37)
        '-' -> listOf(HidModifiers.NONE to 0x38)
        '_' -> listOf(HidModifiers.LEFT_SHIFT to 0x38)
        else -> emptyList()
    }

    private fun esLaCharToHidSequence(ch: Char): List<Pair<Int, Int>> = when (ch) {
        '^' -> listOf(HidModifiers.RIGHT_ALT to 0x34, HidModifiers.NONE to SpecialKeyCode.SPACE.usageId)
        '`' -> listOf(HidModifiers.RIGHT_ALT to 0x32, HidModifiers.NONE to SpecialKeyCode.SPACE.usageId)

        '@' -> listOf(HidModifiers.RIGHT_ALT to 0x14)
        '!' -> listOf(HidModifiers.LEFT_SHIFT to 0x1E)
        '"' -> listOf(HidModifiers.LEFT_SHIFT to 0x1F)
        '#' -> listOf(HidModifiers.LEFT_SHIFT to 0x20)
        '$' -> listOf(HidModifiers.LEFT_SHIFT to 0x21)
        '%' -> listOf(HidModifiers.LEFT_SHIFT to 0x22)
        '&' -> listOf(HidModifiers.LEFT_SHIFT to 0x23)
        '/' -> listOf(HidModifiers.LEFT_SHIFT to 0x24)
        '(' -> listOf(HidModifiers.LEFT_SHIFT to 0x25)
        ')' -> listOf(HidModifiers.LEFT_SHIFT to 0x26)
        '=' -> listOf(HidModifiers.LEFT_SHIFT to 0x27)
        '\'' -> listOf(HidModifiers.NONE to 0x2D)
        '?' -> listOf(HidModifiers.LEFT_SHIFT to 0x2D)
        '\\' -> listOf(HidModifiers.RIGHT_ALT to 0x2D)
        '¿' -> listOf(HidModifiers.NONE to 0x2E)
        '¡' -> listOf(HidModifiers.LEFT_SHIFT to 0x2E)
        '+' -> listOf(HidModifiers.NONE to 0x30)
        '*' -> listOf(HidModifiers.LEFT_SHIFT to 0x30)
        '~' -> listOf(HidModifiers.RIGHT_ALT to 0x30)
        'ñ' -> listOf(HidModifiers.NONE to 0x33)
        'Ñ' -> listOf(HidModifiers.LEFT_SHIFT to 0x33)
        '{' -> listOf(HidModifiers.NONE to 0x34)
        '[' -> listOf(HidModifiers.LEFT_SHIFT to 0x34)
        '}' -> listOf(HidModifiers.NONE to 0x32)
        ']' -> listOf(HidModifiers.LEFT_SHIFT to 0x32)
        '|' -> listOf(HidModifiers.NONE to 0x35)
        '<' -> listOf(HidModifiers.NONE to 0x64)
        '>' -> listOf(HidModifiers.LEFT_SHIFT to 0x64)
        ',' -> listOf(HidModifiers.NONE to 0x36)
        ';' -> listOf(HidModifiers.LEFT_SHIFT to 0x36)
        '.' -> listOf(HidModifiers.NONE to 0x37)
        ':' -> listOf(HidModifiers.LEFT_SHIFT to 0x37)
        '-' -> listOf(HidModifiers.NONE to 0x38)
        '_' -> listOf(HidModifiers.LEFT_SHIFT to 0x38)
        else -> emptyList()
    }

    private fun enGbCharToHid(ch: Char): Pair<Int, Int>? = when (ch) {
        '!' -> HidModifiers.LEFT_SHIFT to 0x1E
        '"' -> HidModifiers.LEFT_SHIFT to 0x1F
        '$' -> HidModifiers.LEFT_SHIFT to 0x21
        '%' -> HidModifiers.LEFT_SHIFT to 0x22
        '^' -> HidModifiers.LEFT_SHIFT to 0x23
        '&' -> HidModifiers.LEFT_SHIFT to 0x24
        '*' -> HidModifiers.LEFT_SHIFT to 0x25
        '(' -> HidModifiers.LEFT_SHIFT to 0x26
        ')' -> HidModifiers.LEFT_SHIFT to 0x27
        '-' -> HidModifiers.NONE to 0x2D
        '_' -> HidModifiers.LEFT_SHIFT to 0x2D
        '=' -> HidModifiers.NONE to 0x2E
        '+' -> HidModifiers.LEFT_SHIFT to 0x2E
        '[' -> HidModifiers.NONE to 0x2F
        '{' -> HidModifiers.LEFT_SHIFT to 0x2F
        ']' -> HidModifiers.NONE to 0x30
        '}' -> HidModifiers.LEFT_SHIFT to 0x30
        '#' -> HidModifiers.NONE to 0x32
        '~' -> HidModifiers.LEFT_SHIFT to 0x32
        ';' -> HidModifiers.NONE to 0x33
        ':' -> HidModifiers.LEFT_SHIFT to 0x33
        '\'' -> HidModifiers.NONE to 0x34
        '@' -> HidModifiers.LEFT_SHIFT to 0x34
        '`' -> HidModifiers.NONE to 0x35
        ',' -> HidModifiers.NONE to 0x36
        '<' -> HidModifiers.LEFT_SHIFT to 0x36
        '.' -> HidModifiers.NONE to 0x37
        '>' -> HidModifiers.LEFT_SHIFT to 0x37
        '/' -> HidModifiers.NONE to 0x38
        '?' -> HidModifiers.LEFT_SHIFT to 0x38
        '\\' -> HidModifiers.NONE to 0x64
        '|' -> HidModifiers.LEFT_SHIFT to 0x64
        else -> null
    }

    fun buildPayload(modifiers: Int, keyUsage: Int): ByteArray = byteArrayOf(
        modifiers.toByte(),
        0x00,
        keyUsage.toByte(),
        0x00, 0x00, 0x00, 0x00, 0x00
    )

    fun emptyPayload(): ByteArray = ByteArray(8)
}

sealed class AutoTypeStep {
    data class TypeText(val text: String, val maskedLabel: String) : AutoTypeStep()
    data class PressSpecialKey(val key: SpecialKeyCode) : AutoTypeStep()
    data class Delay(val millis: Long) : AutoTypeStep()
}

object AutoTypeParser {
    fun parse(sequence: String, entry: Entry): List<AutoTypeStep> {
        val steps = mutableListOf<AutoTypeStep>()
        var remaining = sequence
        while (remaining.isNotEmpty()) {
            val start = remaining.indexOf('{')
            if (start == -1) {
                steps += AutoTypeStep.TypeText(remaining, remaining)
                break
            }
            if (start > 0) {
                val literal = remaining.substring(0, start)
                steps += AutoTypeStep.TypeText(literal, literal)
            }
            val end = remaining.indexOf('}', start)
            if (end == -1) {
                steps += AutoTypeStep.TypeText(remaining, remaining)
                break
            }
            val token = remaining.substring(start + 1, end).uppercase()
            remaining = remaining.substring(end + 1)

            when {
                token == "USERNAME" || token == "USER" -> {
                    val user = entry.username.orEmpty()
                    if (user.isNotEmpty()) steps += AutoTypeStep.TypeText(user, "USUARIO(${user.length})")
                }
                token == "PASSWORD" || token == "PASS" -> {
                    val pwd = entry.password.orEmpty()
                    if (pwd.isNotEmpty()) steps += AutoTypeStep.TypeText(pwd, "CONTRASEÑA(${pwd.length})")
                }
                token == "TOTP" -> {
                    val code = entry.generateTotp()?.code.orEmpty()
                    if (code.isNotEmpty()) steps += AutoTypeStep.TypeText(code, "TOTP($code)")
                }
                token == "TAB" -> steps += AutoTypeStep.PressSpecialKey(SpecialKeyCode.TAB)
                token == "ENTER" || token == "RETURN" -> steps += AutoTypeStep.PressSpecialKey(SpecialKeyCode.ENTER)
                token == "ESC" || token == "ESCAPE" -> steps += AutoTypeStep.PressSpecialKey(SpecialKeyCode.ESCAPE)
                token == "SPACE" -> steps += AutoTypeStep.PressSpecialKey(SpecialKeyCode.SPACE)
                token == "BACKSPACE" -> steps += AutoTypeStep.PressSpecialKey(SpecialKeyCode.BACKSPACE)
                token == "DELAY" -> steps += AutoTypeStep.Delay(150L)
                token.startsWith("DELAY:") -> {
                    val ms = token.substringAfter("DELAY:").toLongOrNull()?.coerceIn(10L, 5000L) ?: 150L
                    steps += AutoTypeStep.Delay(ms)
                }
                else -> steps += AutoTypeStep.TypeText("{$token}", "{$token}")
            }
        }
        return steps
    }
}
