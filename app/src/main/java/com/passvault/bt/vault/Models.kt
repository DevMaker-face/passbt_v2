package com.passvault.bt.vault

import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

@Serializable
enum class EntryType(val labelEs: String) {
    LOGIN("Login"),
    CREDIT_CARD("Tarjeta"),
    IDENTITY("Identidad"),
    SECURE_NOTE("Nota segura"),
    SSH_KEY("Clave SSH"),
    TOTP("2FA TOTP"),
    PASSKEY("Passkey"),
    CUSTOM("Personalizado")
}

@Serializable
enum class FieldType {
    TEXT, PASSWORD, EMAIL, URL, TOTP, HIDDEN
}

@Serializable
data class CustomField(
    val name: String,
    val value: String,
    val fieldType: FieldType = FieldType.TEXT
)

data class TotpCode(
    val code: String,
    val remainingSeconds: Int,
    val period: Int,
    val progress: Float
)

@Serializable
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val entryType: EntryType = EntryType.LOGIN,
    val title: String,
    val username: String? = null,
    val password: String? = null,
    val url: String? = null,
    val notes: String? = null,
    val fields: List<CustomField> = emptyList(),
    val tags: List<String> = emptyList(),
    val groupId: String? = null,
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val accessedAt: Long? = null,
    val autoTypeSequence: String? = "{USERNAME}{TAB}{PASSWORD}{ENTER}",
    val autoTypeEnabled: Boolean = true,
    val totpSecret: String? = null,
    val totpAlgorithm: String = "SHA1",
    val totpDigits: Int = 6,
    val totpPeriod: Int = 30,
    val passkeyCredentialId: String? = null,
    val passkeyRelyingPartyId: String? = null,
    val sshPrivateKey: String? = null,
    val sshPublicKey: String? = null,
    val cardNumber: String? = null,
    val cardHolder: String? = null,
    val cardExpiry: String? = null,
    val cardCvv: String? = null,
    val cardBrand: String? = null,
    val identityFirstName: String? = null,
    val identityLastName: String? = null,
    val identityEmail: String? = null,
    val identityPhone: String? = null,
    val identityAddress: String? = null
) {
    fun generateTotp(nowMillis: Long = System.currentTimeMillis()): TotpCode? {
        val rawSecret = totpSecret?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val cleanSecret = extractSecretFromOtpAuthOrBase32(rawSecret)
        val keyBytes = Base32Decoder.decode(cleanSecret) ?: return null
        if (keyBytes.isEmpty()) return null

        val safePeriod = totpPeriod.coerceIn(10, 120)
        val safeDigits = totpDigits.coerceIn(6, 8)
        val algo = when (totpAlgorithm.uppercase(Locale.US)) {
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }

        return try {
            val epochSeconds = nowMillis / 1000L
            val counter = epochSeconds / safePeriod
            val remaining = (safePeriod - (epochSeconds % safePeriod)).toInt()
            val progress = remaining.toFloat() / safePeriod.toFloat()

            val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance(algo)
            mac.init(SecretKeySpec(keyBytes, algo))
            val hash = mac.doFinal(counterBytes)

            val offset = hash[hash.lastIndex].toInt() and 0x0F
            val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)

            val divisor = 10.0.pow(safeDigits).toInt()
            val otp = binary % divisor
            val formatted = String.format(Locale.US, "%0${safeDigits}d", otp)
            TotpCode(
                code = formatted,
                remainingSeconds = remaining,
                period = safePeriod,
                progress = progress
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun extractSecretFromOtpAuthOrBase32(input: String): String {
        if (input.startsWith("otpauth://", ignoreCase = true)) {
            val queryStart = input.indexOf('?')
            if (queryStart != -1) {
                val params = input.substring(queryStart + 1).split('&')
                for (param in params) {
                    val parts = param.split('=', limit = 2)
                    if (parts.size == 2 && parts[0].equals("secret", ignoreCase = true)) {
                        return parts[1]
                    }
                }
            }
        }
        return input
    }

    companion object {
        fun defaultSequenceFor(type: EntryType): String? = when (type) {
            EntryType.LOGIN -> "{USERNAME}{TAB}{PASSWORD}{ENTER}"
            EntryType.TOTP -> "{TOTP}{ENTER}"
            EntryType.CREDIT_CARD -> "{USERNAME}"
            EntryType.SECURE_NOTE -> null
            else -> "{USERNAME}{TAB}{PASSWORD}{ENTER}"
        }
    }
}

object Base32Decoder {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun decode(input: String): ByteArray? {
        val clean = input
            .uppercase(Locale.US)
            .replace("=", "")
            .replace(" ", "")
            .replace("-", "")
            .trim()
        if (clean.isEmpty()) return null

        val output = ArrayList<Byte>((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0

        for (ch in clean) {
            val value = ALPHABET.indexOf(ch)
            if (value == -1) return null
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                output.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return output.toByteArray()
    }

    fun encode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(((bytes.size * 8) + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer shr (bitsLeft - 5)) and 0x1F
                sb.append(ALPHABET[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            sb.append(ALPHABET[index])
        }
        return sb.toString()
    }
}

@Serializable
data class Group(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class AuditLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val action: String,
    val entryTitle: String,
    val targetDevice: String,
    val success: Boolean,
    val detail: String? = null
)

@Serializable
data class PasswordGeneratorConfig(
    val length: Int = 20,
    val useUppercase: Boolean = true,
    val useLowercase: Boolean = true,
    val useNumbers: Boolean = true,
    val useSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = true,
    val passphraseWords: Int = 6,
    val passphraseSeparator: String = "-",
    val passphraseCapitalize: Boolean = true,
    val passphraseIncludeNumbers: Boolean = true
)

@Serializable
enum class KeyboardLayout(val label: String, val shortLabel: String) {
    ES_ES("Español (España)", "ES-ES"),
    ES_LA("Español (Latam)", "ES-LA"),
    US("Inglés (US)", "US"),
    EN_GB("Inglés (UK)", "UK")
}

@Serializable
data class VaultSettings(
    val autoLockTimeoutSecs: Int = 300,
    val autoLockOnBackground: Boolean = true,
    val clipboardTimeoutSecs: Int = 30,
    val passwordGeneratorConfig: PasswordGeneratorConfig = PasswordGeneratorConfig(),
    val breachCheckEnabled: Boolean = true,
    val autoTypeDefaultDelayMs: Int = 35,
    val keyboardLayout: KeyboardLayout = KeyboardLayout.ES_ES,
    val confirmBeforeAutoType: Boolean = false,
    val biometricEnabled: Boolean = false,
    val duressEnabled: Boolean = false,
    val preferredSyncTransport: String = "RFCOMM",
    val websocketBridgeUrl: String = "ws://192.168.1.100:8765"
)

@Serializable
data class Vault(
    val version: Int = 1,
    val name: String,
    val description: String? = null,
    val entries: List<Entry> = emptyList(),
    val groups: List<Group> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val settings: VaultSettings = VaultSettings(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun search(query: String): List<Entry> {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) return entries
        return entries.filter { entry ->
            entry.title.lowercase(Locale.getDefault()).contains(q) ||
                entry.username?.lowercase(Locale.getDefault())?.contains(q) == true ||
                entry.url?.lowercase(Locale.getDefault())?.contains(q) == true ||
                entry.notes?.lowercase(Locale.getDefault())?.contains(q) == true ||
                entry.tags.any { it.lowercase(Locale.getDefault()).contains(q) }
        }
    }
}

enum class ImportFormat(val displayName: String, val extensionsHint: String) {
    PASS_VAULT_JSON("PassVault JSON", ".json"),
    BITWARDEN("Bitwarden JSON", ".json"),
    ONE_PASSWORD("1Password JSON / 1PIF", ".json, .1pif"),
    CSV("CSV (KeePass / Genérico)", ".csv")
}

enum class ExportFormat(val displayName: String, val extension: String, val mimeType: String) {
    PASS_VAULT_ENCRYPTED("Backup Cifrado PassVault", ".pvbak", "application/octet-stream"),
    PASS_VAULT_JSON("PassVault JSON (Sin cifrar)", ".json", "application/json"),
    CSV("CSV (Sin cifrar)", ".csv", "text/csv")
}

data class ImportResult(
    val entriesImported: Int = 0,
    val entriesSkipped: Int = 0,
    val groupsCreated: Int = 0,
    val errors: List<String> = emptyList()
)
