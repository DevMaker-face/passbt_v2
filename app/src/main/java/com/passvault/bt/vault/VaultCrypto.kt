package com.passvault.bt.vault

import android.content.Context
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.log2

@Serializable
data class KdfConfigSerde(
    val algorithm: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 600_000,
    val keyLengthBits: Int = 256
)

@Serializable
data class EncryptedVaultEnvelope(
    val version: Int = 1,
    val kdfConfig: KdfConfigSerde = KdfConfigSerde(),
    val salt: String,
    val nonce: String,
    val ciphertext: String,
    val plaintextHash: String
)

data class PasswordStrength(
    val score: Int, // 0..4
    val label: String,
    val entropyBits: Int
)

object VaultCrypto {
    private const val SALT_BYTES = 16
    private const val GCM_NONCE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KDF_ITERATIONS = 600_000
    private const val KEY_BITS = 256

    private val secureRandom = SecureRandom()
    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return salt
    }

    fun deriveMasterKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = KDF_ITERATIONS
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun deriveSubkey(masterKey: ByteArray, info: ByteArray, salt: ByteArray? = null): ByteArray {
        val actualSalt = salt ?: ByteArray(32)
        val extractMac = Mac.getInstance("HmacSHA256")
        extractMac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = extractMac.doFinal(masterKey)

        val expandMac = Mac.getInstance("HmacSHA256")
        expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
        expandMac.update(info)
        expandMac.update(0x01.toByte())
        val okm = expandMac.doFinal()
        wipe(prk)
        return okm
    }

    fun encryptVault(
        vault: Vault,
        masterKey: ByteArray,
        salt: ByteArray,
        iterations: Int = KDF_ITERATIONS
    ): EncryptedVaultEnvelope {
        val plaintext = json.encodeToString(vault).toByteArray(Charsets.UTF_8)
        val nonce = ByteArray(GCM_NONCE_BYTES).also { secureRandom.nextBytes(it) }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(masterKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, nonce)
        )
        val ciphertext = cipher.doFinal(plaintext)
        val hash = sha256(plaintext)
        wipe(plaintext)

        return EncryptedVaultEnvelope(
            version = 1,
            kdfConfig = KdfConfigSerde(iterations = iterations),
            salt = Base64.encodeToString(salt, Base64.NO_WRAP),
            nonce = Base64.encodeToString(nonce, Base64.NO_WRAP),
            ciphertext = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            plaintextHash = Base64.encodeToString(hash, Base64.NO_WRAP)
        )
    }

    fun decryptVault(envelope: EncryptedVaultEnvelope, password: CharArray): Pair<Vault, ByteArray> {
        val salt = Base64.decode(envelope.salt, Base64.NO_WRAP)
        val key = deriveMasterKey(password, salt, envelope.kdfConfig.iterations)
        return try {
            val vault = decryptVaultWithKey(envelope, key)
            vault to key
        } catch (e: Exception) {
            wipe(key)
            throw e
        }
    }

    fun decryptVaultWithKey(envelope: EncryptedVaultEnvelope, masterKey: ByteArray): Vault {
        val nonce = Base64.decode(envelope.nonce, Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.ciphertext, Base64.NO_WRAP)
        val expectedHash = Base64.decode(envelope.plaintextHash, Base64.NO_WRAP)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(masterKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, nonce)
        )
        val plaintext = cipher.doFinal(ciphertext)
        return try {
            val actualHash = sha256(plaintext)
            if (!MessageDigest.isEqual(expectedHash, actualHash)) {
                throw SecurityException("Error de integridad al descifrar la bóveda")
            }
            json.decodeFromString(Vault.serializer(), plaintext.toString(Charsets.UTF_8))
        } finally {
            wipe(plaintext)
        }
    }

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    fun sha1HexUpper(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02X".format(it) }
    }

    fun wipe(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    fun evaluatePasswordStrength(password: String): PasswordStrength {
        if (password.isEmpty()) {
            return PasswordStrength(0, "Vacía", 0)
        }
        var pool = 0
        if (password.any { it.isLowerCase() }) pool += 26
        if (password.any { it.isUpperCase() }) pool += 26
        if (password.any { it.isDigit() }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        val entropy = if (pool > 0) (password.length * log2(pool.toDouble())).toInt() else 0

        val (score, label) = when {
            entropy < 36 || password.length < 8 -> 1 to "Débil"
            entropy < 56 || password.length < 12 -> 2 to "Regular"
            entropy < 80 -> 3 to "Buena"
            else -> 4 to "Fuerte"
        }
        return PasswordStrength(score, label, entropy)
    }

    fun generatePassword(config: PasswordGeneratorConfig): String {
        val lower = if (config.excludeAmbiguous) "abcdefghijkmnopqrstuvwxyz" else "abcdefghijklmnopqrstuvwxyz"
        val upper = if (config.excludeAmbiguous) "ABCDEFGHJKLMNPQRSTUVWXYZ" else "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val digits = if (config.excludeAmbiguous) "23456789" else "0123456789"
        val symbols = "!@#$%^&*()-_=+[]{}|;:,.<>?"

        val pools = mutableListOf<String>()
        if (config.useLowercase) pools += lower
        if (config.useUppercase) pools += upper
        if (config.useNumbers) pools += digits
        if (config.useSymbols) pools += symbols
        if (pools.isEmpty()) pools += lower

        val allChars = pools.joinToString("")
        val length = config.length.coerceIn(6, 64)
        val chars = CharArray(length)

        // Ensure at least one character from each enabled pool
        pools.forEachIndexed { idx, pool ->
            if (idx < length) {
                chars[idx] = pool[secureRandom.nextInt(pool.length)]
            }
        }
        for (i in pools.size until length) {
            chars[i] = allChars[secureRandom.nextInt(allChars.length)]
        }
        // Fisher-Yates shuffle
        for (i in length - 1 downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    @Volatile
    private var cachedWordlist: List<String>? = null

    fun loadWordlist(context: Context): List<String> {
        cachedWordlist?.let { return it }
        return synchronized(this) {
            cachedWordlist ?: run {
                val words = try {
                    context.assets.open("eff_large_wordlist.txt").bufferedReader().useLines { lines ->
                        lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
                    }
                } catch (_: Exception) {
                    listOf("correct", "horse", "battery", "staple", "cipher", "beacon", "vault", "signal")
                }
                cachedWordlist = words
                words
            }
        }
    }

    fun generatePassphrase(context: Context, config: PasswordGeneratorConfig): String {
        val words = loadWordlist(context)
        val count = config.passphraseWords.coerceIn(3, 12)
        val sep = config.passphraseSeparator
        val selected = (0 until count).map {
            var word = words[secureRandom.nextInt(words.size)]
            if (config.passphraseCapitalize && word.isNotEmpty()) {
                word = word.replaceFirstChar { it.uppercaseChar() }
            }
            word
        }.toMutableList()

        if (config.passphraseIncludeNumbers && selected.isNotEmpty()) {
            val idx = secureRandom.nextInt(selected.size)
            selected[idx] = "${selected[idx]}${10 + secureRandom.nextInt(90)}"
        }
        return selected.joinToString(sep)
    }
}
