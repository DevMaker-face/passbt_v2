package com.passvault.bt.vault

import java.net.URI
import java.net.URLDecoder
import java.util.Base64
import java.util.Locale

data class ParsedOtpAccount(
    val title: String,
    val username: String?,
    val secretBase32: String,
    val algorithm: String = "SHA1",
    val digits: Int = 6,
    val period: Int = 30,
    val isHotp: Boolean = false
)

data class OtpImportPreview(
    val accounts: List<ParsedOtpAccount>,
    val batchIndex: Int = 0,
    val batchSize: Int = 1,
    val batchId: Int = 0,
    val skippedHotpCount: Int = 0
)

object OtpAuthMigrationDecoder {

    fun parseQrContent(rawContent: String): Result<OtpImportPreview> = runCatching {
        val trimmed = rawContent.trim()
        when {
            trimmed.startsWith("otpauth-migration://", ignoreCase = true) -> parseGoogleMigrationUri(trimmed)
            trimmed.startsWith("otpauth://totp/", ignoreCase = true) -> parseStandardTotpUri(trimmed)
            trimmed.startsWith("otpauth://hotp/", ignoreCase = true) ->
                throw IllegalArgumentException("Las cuentas HOTP por contador no son compatibles; solo se admiten códigos TOTP.")
            else -> throw IllegalArgumentException(
                "El QR no contiene un enlace válido de Google Authenticator (otpauth-migration:// o otpauth://totp/)."
            )
        }
    }

    private fun parseGoogleMigrationUri(uriString: String): OtpImportPreview {
        val rawData = extractQueryParam(uriString, "data")
            ?: throw IllegalArgumentException("El QR de Google Authenticator no contiene el parámetro 'data'.")

        val decodedParam = decodePercentPreservingPlus(rawData).trim()
        val normalizedB64 = decodedParam
            .replace('-', '+')
            .replace('_', '/')
            .replace(" ", "")
        val paddedB64 = when (normalizedB64.length % 4) {
            2 -> "$normalizedB64=="
            3 -> "$normalizedB64="
            else -> normalizedB64
        }
        val payloadBytes = Base64.getDecoder().decode(paddedB64)
        return decodeMigrationPayload(payloadBytes)
    }

    internal fun decodeMigrationPayload(bytes: ByteArray): OtpImportPreview {
        val accounts = mutableListOf<ParsedOtpAccount>()
        var batchSize = 1
        var batchIndex = 0
        var batchId = 0
        var skippedHotp = 0

        var pos = 0
        while (pos < bytes.size) {
            val (tag, nextPos) = readVarint(bytes, pos)
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            when (fieldNumber) {
                1 -> {
                    require(wireType == 2) { "Wire type inválido para otp_parameters" }
                    val (len, dataStart) = readVarint(bytes, pos)
                    val dataEnd = checkedEnd(dataStart, len, bytes.size)
                    val parsed = decodeOtpParameters(bytes.copyOfRange(dataStart, dataEnd))
                    if (parsed != null) {
                        if (parsed.isHotp) {
                            skippedHotp++
                        } else if (parsed.secretBase32.isNotEmpty()) {
                            accounts += parsed
                        }
                    }
                    pos = dataEnd
                }
                3 -> {
                    require(wireType == 0) { "Wire type inválido para batch_size" }
                    val (v, np) = readVarint(bytes, pos)
                    batchSize = v.toInt().coerceAtLeast(1)
                    pos = np
                }
                4 -> {
                    require(wireType == 0) { "Wire type inválido para batch_index" }
                    val (v, np) = readVarint(bytes, pos)
                    batchIndex = v.toInt().coerceAtLeast(0)
                    pos = np
                }
                5 -> {
                    require(wireType == 0) { "Wire type inválido para batch_id" }
                    val (v, np) = readVarint(bytes, pos)
                    batchId = v.toInt()
                    pos = np
                }
                else -> pos = skipField(bytes, pos, wireType)
            }
        }

        if (accounts.isEmpty() && skippedHotp == 0) {
            throw IllegalArgumentException("No se encontraron cuentas 2FA en el código QR.")
        }

        return OtpImportPreview(
            accounts = accounts,
            batchIndex = batchIndex,
            batchSize = batchSize,
            batchId = batchId,
            skippedHotpCount = skippedHotp
        )
    }

    private fun decodeOtpParameters(bytes: ByteArray): ParsedOtpAccount? {
        var secretBytes = ByteArray(0)
        var rawName = ""
        var rawIssuer = ""
        var algorithm = "SHA1"
        var digits = 6
        var isHotp = false

        var pos = 0
        while (pos < bytes.size) {
            val (tag, nextPos) = readVarint(bytes, pos)
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            when (fieldNumber) {
                1 -> {
                    require(wireType == 2) { "Wire type inválido para secret" }
                    val (len, start) = readVarint(bytes, pos)
                    val end = checkedEnd(start, len, bytes.size)
                    secretBytes = bytes.copyOfRange(start, end)
                    pos = end
                }
                2 -> {
                    require(wireType == 2) { "Wire type inválido para name" }
                    val (len, start) = readVarint(bytes, pos)
                    val end = checkedEnd(start, len, bytes.size)
                    rawName = bytes.copyOfRange(start, end).toString(Charsets.UTF_8)
                    pos = end
                }
                3 -> {
                    require(wireType == 2) { "Wire type inválido para issuer" }
                    val (len, start) = readVarint(bytes, pos)
                    val end = checkedEnd(start, len, bytes.size)
                    rawIssuer = bytes.copyOfRange(start, end).toString(Charsets.UTF_8)
                    pos = end
                }
                4 -> {
                    require(wireType == 0) { "Wire type inválido para algorithm" }
                    val (v, np) = readVarint(bytes, pos)
                    algorithm = when (v.toInt()) {
                        2 -> "SHA256"
                        3 -> "SHA512"
                        else -> "SHA1"
                    }
                    pos = np
                }
                5 -> {
                    require(wireType == 0) { "Wire type inválido para digits" }
                    val (v, np) = readVarint(bytes, pos)
                    digits = if (v.toInt() == 2) 8 else 6
                    pos = np
                }
                6 -> {
                    require(wireType == 0) { "Wire type inválido para type" }
                    val (v, np) = readVarint(bytes, pos)
                    isHotp = v.toInt() == 1
                    pos = np
                }
                else -> pos = skipField(bytes, pos, wireType)
            }
        }

        val secretBase32 = Base32Decoder.encode(secretBytes)
        if (secretBase32.isEmpty()) return null
        val (title, username) = resolveTitleAndUsername(rawIssuer, rawName)
        return ParsedOtpAccount(
            title = title,
            username = username,
            secretBase32 = secretBase32,
            algorithm = algorithm,
            digits = digits,
            period = 30,
            isHotp = isHotp
        )
    }

    private fun parseStandardTotpUri(uriString: String): OtpImportPreview {
        val parsed = URI(uriString)
        val rawPath = parsed.rawPath?.removePrefix("/").orEmpty()
        val decodedLabel = decodePercentPreservingPlus(rawPath)
        val secretRaw = extractQueryParam(uriString, "secret")
            ?.let { decodePercentPreservingPlus(it) }
            ?.uppercase(Locale.US)
            ?.replace("=", "")
            ?.replace(" ", "")
            ?: throw IllegalArgumentException("El QR otpauth:// no contiene el parámetro 'secret'.")

        if (Base32Decoder.decode(secretRaw) == null) {
            throw IllegalArgumentException("El secreto Base32 del QR no es válido.")
        }

        val issuerParam = extractQueryParam(uriString, "issuer")?.let { decodePercentPreservingPlus(it) }.orEmpty()
        val algoParam = extractQueryParam(uriString, "algorithm")?.uppercase(Locale.US) ?: "SHA1"
        val algorithm = if (algoParam in setOf("SHA1", "SHA256", "SHA512")) algoParam else "SHA1"
        val digits = extractQueryParam(uriString, "digits")?.toIntOrNull()?.coerceIn(6, 8) ?: 6
        val period = extractQueryParam(uriString, "period")?.toIntOrNull()?.coerceIn(10, 120) ?: 30

        val (title, username) = resolveTitleAndUsername(issuerParam, decodedLabel)
        return OtpImportPreview(
            accounts = listOf(
                ParsedOtpAccount(
                    title = title,
                    username = username,
                    secretBase32 = secretRaw,
                    algorithm = algorithm,
                    digits = digits,
                    period = period
                )
            )
        )
    }

    fun mergeIntoVault(accounts: List<ParsedOtpAccount>, existingVault: Vault): Pair<Vault, ImportResult> {
        val existingSecrets = existingVault.entries
            .mapNotNull { it.totpSecret?.let(::normalizeSecret) }
            .toMutableSet()

        val newEntries = mutableListOf<Entry>()
        var skipped = 0
        for (acc in accounts) {
            if (acc.isHotp) {
                skipped++
                continue
            }
            val norm = normalizeSecret(acc.secretBase32)
            if (norm.isEmpty() || norm in existingSecrets) {
                skipped++
                continue
            }
            existingSecrets += norm
            newEntries += Entry(
                entryType = EntryType.TOTP,
                title = acc.title,
                username = acc.username,
                totpSecret = acc.secretBase32,
                totpAlgorithm = acc.algorithm,
                totpDigits = acc.digits,
                totpPeriod = acc.period,
                autoTypeSequence = "{TOTP}{ENTER}",
                autoTypeEnabled = true
            )
        }

        val updated = if (newEntries.isEmpty()) {
            existingVault
        } else {
            existingVault.copy(
                entries = newEntries + existingVault.entries,
                updatedAt = System.currentTimeMillis()
            )
        }

        return updated to ImportResult(
            entriesImported = newEntries.size,
            entriesSkipped = skipped
        )
    }

    private fun normalizeSecret(secret: String): String =
        secret.uppercase(Locale.US).replace("=", "").replace(" ", "").replace("-", "").trim()

    private fun resolveTitleAndUsername(rawIssuer: String, rawName: String): Pair<String, String?> {
        val issuer = rawIssuer.trim()
        val name = rawName.trim()
        if (issuer.isNotEmpty()) {
            val prefix = "$issuer:"
            val user = if (name.startsWith(prefix, ignoreCase = true)) {
                name.substring(prefix.length).trim()
            } else {
                name
            }
            return issuer to user.takeIf { it.isNotEmpty() }
        }
        val colonIdx = name.indexOf(':')
        if (colonIdx > 0) {
            val left = name.substring(0, colonIdx).trim()
            val right = name.substring(colonIdx + 1).trim()
            return left.ifEmpty { "Cuenta 2FA" } to right.takeIf { it.isNotEmpty() }
        }
        return name.ifEmpty { "Cuenta 2FA" } to null
    }

    private fun extractQueryParam(uriString: String, key: String): String? {
        val qIdx = uriString.indexOf('?')
        if (qIdx == -1) return null
        val query = uriString.substring(qIdx + 1).substringBefore('#')
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0 && pair.substring(0, eqIdx).equals(key, ignoreCase = true)) {
                return pair.substring(eqIdx + 1)
            }
        }
        return null
    }

    private fun decodePercentPreservingPlus(raw: String): String =
        URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < bytes.size && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        throw IllegalArgumentException("Payload Protobuf truncado o inválido")
    }

    private fun skipField(bytes: ByteArray, start: Int, wireType: Int): Int = when (wireType) {
        0 -> readVarint(bytes, start).second
        1 -> checkedEnd(start, 8L, bytes.size)
        2 -> {
            val (len, dataStart) = readVarint(bytes, start)
            checkedEnd(dataStart, len, bytes.size)
        }
        5 -> checkedEnd(start, 4L, bytes.size)
        else -> throw IllegalArgumentException("Wire type Protobuf no soportado: $wireType")
    }

    private fun checkedEnd(start: Int, length: Long, totalSize: Int): Int {
        require(length >= 0 && start + length <= totalSize) { "Longitud Protobuf fuera de rango" }
        return (start + length).toInt()
    }
}
