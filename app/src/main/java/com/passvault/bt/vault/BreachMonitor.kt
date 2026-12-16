package com.passvault.bt.vault

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class BreachFinding(
    val entryId: String,
    val entryTitle: String,
    val isWeak: Boolean,
    val isReused: Boolean,
    val pwnedCount: Int = 0
)

data class VaultHealthReport(
    val totalPasswordsChecked: Int = 0,
    val weakCount: Int = 0,
    val reusedCount: Int = 0,
    val pwnedCount: Int = 0,
    val networkChecked: Boolean = false,
    val findings: List<BreachFinding> = emptyList(),
    val statusMessage: String = ""
)

object BreachMonitor {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun auditVault(vault: Vault, checkHibpOnline: Boolean): VaultHealthReport =
        withContext(Dispatchers.IO) {
            val entriesWithPass = vault.entries.filter { !it.password.isNullOrEmpty() }
            if (entriesWithPass.isEmpty()) {
                return@withContext VaultHealthReport(
                    statusMessage = "No hay contraseñas almacenadas para auditar."
                )
            }

            val passwordCounts = entriesWithPass.groupingBy { it.password!! }.eachCount()
            val hibpCache = mutableMapOf<String, Int>()
            var networkSuccess = checkHibpOnline

            val findings = mutableListOf<BreachFinding>()
            for (entry in entriesWithPass) {
                val pwd = entry.password!!
                val strength = VaultCrypto.evaluatePasswordStrength(pwd)
                val isWeak = strength.score <= 2
                val isReused = (passwordCounts[pwd] ?: 0) > 1

                var pwned = 0
                if (checkHibpOnline && networkSuccess) {
                    val sha1 = VaultCrypto.sha1HexUpper(pwd)
                    val prefix = sha1.substring(0, 5)
                    val suffix = sha1.substring(5)
                    pwned = hibpCache.getOrPut(sha1) {
                        queryHibpRange(prefix, suffix) ?: run {
                            networkSuccess = false
                            0
                        }
                    }
                }

                if (isWeak || isReused || pwned > 0) {
                    findings += BreachFinding(
                        entryId = entry.id,
                        entryTitle = entry.title,
                        isWeak = isWeak,
                        isReused = isReused,
                        pwnedCount = pwned
                    )
                }
            }

            VaultHealthReport(
                totalPasswordsChecked = entriesWithPass.size,
                weakCount = findings.count { it.isWeak },
                reusedCount = findings.count { it.isReused },
                pwnedCount = findings.count { it.pwnedCount > 0 },
                networkChecked = checkHibpOnline && networkSuccess,
                findings = findings,
                statusMessage = when {
                    checkHibpOnline && !networkSuccess ->
                        "Auditoría local completada (sin red para k-anonymity HIBP)."
                    findings.isEmpty() ->
                        "Todas las contraseñas auditadas están saludables."
                    else ->
                        "Se detectaron ${findings.size} entradas que requieren atención."
                }
            )
        }

    private fun queryHibpRange(prefix: String, suffix: String): Int? {
        return try {
            val request = Request.Builder()
                .url("https://api.pwnedpasswords.com/range/$prefix")
                .header("Add-Padding", "true")
                .header("User-Agent", "PassVault-BT-Android")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                for (line in body.lineSequence()) {
                    val parts = line.trim().split(':')
                    if (parts.size == 2 && parts[0].equals(suffix, ignoreCase = true)) {
                        return parts[1].toIntOrNull() ?: 1
                    }
                }
                0
            }
        } catch (_: Exception) {
            null
        }
    }
}
