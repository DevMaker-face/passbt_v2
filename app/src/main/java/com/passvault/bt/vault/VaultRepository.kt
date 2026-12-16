package com.passvault.bt.vault

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedFile
import com.passvault.bt.PassVaultApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class VaultLockState {
    data object NeedsCreation : VaultLockState()
    data object Locked : VaultLockState()
    data class Unlocked(val vault: Vault, val isDuressMode: Boolean = false) : VaultLockState()
}

class VaultRepository(private val context: Context) {

    private val app = context.applicationContext as PassVaultApplication
    private val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)

    private val _lockState = MutableStateFlow<VaultLockState>(determineInitialState())
    val lockState: StateFlow<VaultLockState> = _lockState.asStateFlow()

    private val _healthReport = MutableStateFlow<VaultHealthReport?>(null)
    val healthReport: StateFlow<VaultHealthReport?> = _healthReport.asStateFlow()

    private var activeVaultId: String? = null
    private var activeMasterKey: ByteArray? = null
    private var activeSalt: ByteArray? = null
    private var isDuressActive: Boolean = false
    private var lastActivityMillis: Long = System.currentTimeMillis()

    private fun determineInitialState(): VaultLockState {
        val vaultId = prefs.getString("current_vault_id", null)
        return if (vaultId != null && app.getVaultFile(vaultId).exists()) {
            VaultLockState.Locked
        } else {
            VaultLockState.NeedsCreation
        }
    }

    fun getStoredVaultName(): String = prefs.getString("vault_name", "PassVault") ?: "PassVault"

    fun isBiometricEnabled(): Boolean = prefs.getBoolean("biometric_enabled", false) &&
        prefs.contains("biometric_wrapped_key")

    fun hasDuressVault(): Boolean = app.getDuressVaultFile().exists()

    fun touchActivity() {
        lastActivityMillis = System.currentTimeMillis()
    }

    fun checkAutoLock() {
        val current = _lockState.value
        if (current is VaultLockState.Unlocked) {
            val timeoutSecs = current.vault.settings.autoLockTimeoutSecs
            if (timeoutSecs > 0) {
                val elapsed = (System.currentTimeMillis() - lastActivityMillis) / 1000L
                if (elapsed >= timeoutSecs) {
                    lockVault()
                }
            }
        }
    }

    suspend fun createVault(vaultName: String, masterPassword: String): Result<Vault> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanName = vaultName.trim().ifEmpty { "Mi Bóveda" }
                val vaultId = UUID.randomUUID().toString()
                val salt = VaultCrypto.generateSalt()
                val passwordChars = masterPassword.toCharArray()
                val masterKey = VaultCrypto.deriveMasterKey(passwordChars, salt)

                val vault = Vault(name = cleanName)
                val envelope = VaultCrypto.encryptVault(vault, masterKey, salt)
                writeEncryptedEnvelope(app.getVaultFile(vaultId), envelope)

                prefs.edit()
                    .putString("current_vault_id", vaultId)
                    .putString("vault_name", cleanName)
                    .putBoolean("biometric_enabled", false)
                    .remove("biometric_wrapped_key")
                    .apply()

                activeVaultId = vaultId
                activeMasterKey = masterKey
                activeSalt = salt
                isDuressActive = false
                touchActivity()
                _lockState.value = VaultLockState.Unlocked(vault, isDuressMode = false)
                vault
            }
        }

    suspend fun unlockVault(masterPassword: String): Result<Vault> =
        withContext(Dispatchers.IO) {
            runCatching {
                val passwordChars = masterPassword.toCharArray()

                // Check primary vault first
                val vaultId = prefs.getString("current_vault_id", null)
                    ?: throw IllegalStateException("No existe ninguna bóveda guardada")
                val primaryFile = app.getVaultFile(vaultId)
                if (!primaryFile.exists()) {
                    throw IllegalStateException("Archivo de bóveda no encontrado")
                }

                try {
                    val envelope = readEncryptedEnvelope(primaryFile)
                    val (vault, key) = VaultCrypto.decryptVault(envelope, passwordChars)
                    activeVaultId = vaultId
                    activeMasterKey = key
                    activeSalt = Base64.decode(envelope.salt, Base64.NO_WRAP)
                    isDuressActive = false
                    touchActivity()
                    _lockState.value = VaultLockState.Unlocked(vault, isDuressMode = false)
                    return@runCatching vault
                } catch (primaryErr: Exception) {
                    // Fallback: check duress decoy vault if configured
                    val duressFile = app.getDuressVaultFile()
                    if (duressFile.exists()) {
                        val duressEnvelope = readEncryptedEnvelope(duressFile)
                        val (decoyVault, decoyKey) = VaultCrypto.decryptVault(duressEnvelope, passwordChars)
                        activeVaultId = "duress"
                        activeMasterKey = decoyKey
                        activeSalt = Base64.decode(duressEnvelope.salt, Base64.NO_WRAP)
                        isDuressActive = true
                        touchActivity()
                        _lockState.value = VaultLockState.Unlocked(decoyVault, isDuressMode = true)
                        return@runCatching decoyVault
                    }
                    throw primaryErr
                }
            }
        }

    suspend fun unlockWithBiometrics(): Result<Vault> = withContext(Dispatchers.IO) {
        runCatching {
            val vaultId = prefs.getString("current_vault_id", null)
                ?: throw IllegalStateException("No hay bóveda")
            val wrappedKeyB64 = prefs.getString("biometric_wrapped_key", null)
                ?: throw IllegalStateException("Desbloqueo biométrico no configurado")
            val key = Base64.decode(wrappedKeyB64, Base64.NO_WRAP)
            val envelope = readEncryptedEnvelope(app.getVaultFile(vaultId))
            val vault = VaultCrypto.decryptVaultWithKey(envelope, key)

            activeVaultId = vaultId
            activeMasterKey = key
            activeSalt = Base64.decode(envelope.salt, Base64.NO_WRAP)
            isDuressActive = false
            touchActivity()
            _lockState.value = VaultLockState.Unlocked(vault, isDuressMode = false)
            vault
        }
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        val current = (_lockState.value as? VaultLockState.Unlocked) ?: return
        if (isDuressActive) return

        val key = activeMasterKey
        if (enabled && key != null) {
            prefs.edit()
                .putBoolean("biometric_enabled", true)
                .putString("biometric_wrapped_key", Base64.encodeToString(key, Base64.NO_WRAP))
                .apply()
        } else {
            prefs.edit()
                .putBoolean("biometric_enabled", false)
                .remove("biometric_wrapped_key")
                .apply()
        }
        val updated = current.vault.copy(
            settings = current.vault.settings.copy(biometricEnabled = enabled)
        )
        persistUpdatedVault(updated)
    }

    suspend fun configureDuressPassword(duressPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                    ?: throw IllegalStateException("Bóveda bloqueada")
                if (isDuressActive) throw IllegalStateException("No permitido en modo coacción")

                val salt = VaultCrypto.generateSalt()
                val key = VaultCrypto.deriveMasterKey(duressPassword.toCharArray(), salt)
                val decoyVault = Vault(
                    name = current.name,
                    description = "Bóveda personal",
                    entries = listOf(
                        Entry(
                            entryType = EntryType.LOGIN,
                            title = "Correo Personal",
                            username = "usuario.demo@proton.me",
                            password = VaultCrypto.generatePassword(PasswordGeneratorConfig(length = 16)),
                            url = "https://mail.proton.me",
                            tags = listOf("personal")
                        ),
                        Entry(
                            entryType = EntryType.SECURE_NOTE,
                            title = "Notas de viaje",
                            notes = "Lista de equipaje y reservas confirmadas."
                        )
                    )
                )
                val envelope = VaultCrypto.encryptVault(decoyVault, key, salt)
                writeEncryptedEnvelope(app.getDuressVaultFile(), envelope)
                VaultCrypto.wipe(key)

                val updated = current.copy(
                    settings = current.settings.copy(duressEnabled = true),
                    updatedAt = System.currentTimeMillis()
                )
                persistUpdatedVault(updated)
                Unit
            }
        }

    suspend fun disableDuressMode(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                ?: throw IllegalStateException("Bóveda bloqueada")
            app.getDuressVaultFile().delete()
            val updated = current.copy(
                settings = current.settings.copy(duressEnabled = false),
                updatedAt = System.currentTimeMillis()
            )
            persistUpdatedVault(updated)
            Unit
        }
    }

    suspend fun changeMasterPassword(oldPassword: String, newPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                    ?: throw IllegalStateException("Bóveda bloqueada")
                val vaultId = activeVaultId ?: throw IllegalStateException("Sin ID de bóveda")
                val file = if (isDuressActive) app.getDuressVaultFile() else app.getVaultFile(vaultId)
                val envelope = readEncryptedEnvelope(file)

                // Verify old password
                val (_, verifiedKey) = VaultCrypto.decryptVault(envelope, oldPassword.toCharArray())
                VaultCrypto.wipe(verifiedKey)

                val newSalt = VaultCrypto.generateSalt()
                val newKey = VaultCrypto.deriveMasterKey(newPassword.toCharArray(), newSalt)
                val newEnvelope = VaultCrypto.encryptVault(current, newKey, newSalt)
                writeEncryptedEnvelope(file, newEnvelope)

                VaultCrypto.wipe(activeMasterKey)
                activeMasterKey = newKey
                activeSalt = newSalt

                if (!isDuressActive && isBiometricEnabled()) {
                    prefs.edit()
                        .putString("biometric_wrapped_key", Base64.encodeToString(newKey, Base64.NO_WRAP))
                        .apply()
                }
                Unit
            }
        }

    fun lockVault() {
        VaultCrypto.wipe(activeMasterKey)
        activeMasterKey = null
        activeSalt = null
        activeVaultId = null
        isDuressActive = false
        _healthReport.value = null
        _lockState.value = determineInitialState()
    }

    fun saveEntry(entry: Entry): Result<Entry> {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
            ?: return Result.failure(IllegalStateException("Bóveda bloqueada"))
        touchActivity()
        val now = System.currentTimeMillis()
        val stamped = entry.copy(updatedAt = now)
        val exists = current.entries.any { it.id == stamped.id }
        val newEntries = if (exists) {
            current.entries.map { if (it.id == stamped.id) stamped else it }
        } else {
            listOf(stamped) + current.entries
        }
        val updated = current.copy(entries = newEntries, updatedAt = now)
        return runCatching {
            persistUpdatedVault(updated)
            stamped
        }
    }

    fun toggleFavorite(entryId: String) {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault ?: return
        val newEntries = current.entries.map {
            if (it.id == entryId) it.copy(favorite = !it.favorite, updatedAt = System.currentTimeMillis())
            else it
        }
        persistUpdatedVault(current.copy(entries = newEntries, updatedAt = System.currentTimeMillis()))
    }

    fun deleteEntry(entryId: String): Result<Unit> {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
            ?: return Result.failure(IllegalStateException("Bóveda bloqueada"))
        touchActivity()
        val updated = current.copy(
            entries = current.entries.filterNot { it.id == entryId },
            updatedAt = System.currentTimeMillis()
        )
        return runCatching {
            persistUpdatedVault(updated)
        }
    }

    fun addGroup(name: String): Result<Group> {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
            ?: return Result.failure(IllegalStateException("Bóveda bloqueada"))
        val clean = name.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Nombre de grupo vacío"))
        val group = Group(name = clean)
        val updated = current.copy(
            groups = current.groups + group,
            updatedAt = System.currentTimeMillis()
        )
        return runCatching {
            persistUpdatedVault(updated)
            group
        }
    }

    fun recordAuditLog(log: AuditLogEntry) {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault ?: return
        val trimmedLogs = (listOf(log) + current.auditLogs).take(200)
        val updated = current.copy(auditLogs = trimmedLogs, updatedAt = System.currentTimeMillis())
        runCatching { persistUpdatedVault(updated) }
    }

    fun updateSettings(transform: (VaultSettings) -> VaultSettings) {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault ?: return
        val updated = current.copy(
            settings = transform(current.settings),
            updatedAt = System.currentTimeMillis()
        )
        runCatching { persistUpdatedVault(updated) }
    }

    suspend fun importData(format: ImportFormat, rawBytes: ByteArray): Result<ImportResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                    ?: throw IllegalStateException("Desbloquea la bóveda antes de importar")
                val (updatedVault, result) = VaultImporters.importData(format, rawBytes, current)
                if (result.entriesImported > 0 || result.groupsCreated > 0) {
                    persistUpdatedVault(updatedVault)
                }
                result
            }
        }

    suspend fun importAsNewVault(
        vaultName: String,
        masterPassword: String,
        format: ImportFormat,
        rawBytes: ByteArray
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            createVault(vaultName, masterPassword).getOrThrow()
            importData(format, rawBytes).getOrThrow()
        }
    }

    suspend fun importOtpAccounts(accounts: List<ParsedOtpAccount>): Result<ImportResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                    ?: throw IllegalStateException("Desbloquea la bóveda antes de importar")
                val (updatedVault, result) = OtpAuthMigrationDecoder.mergeIntoVault(accounts, current)
                if (result.entriesImported > 0) {
                    persistUpdatedVault(updatedVault)
                }
                result
            }
        }

    suspend fun exportVault(format: ExportFormat, exportPassword: String? = null): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
                    ?: throw IllegalStateException("Bóveda bloqueada")
                when (format) {
                    ExportFormat.CSV -> VaultImporters.exportToCsv(current).toByteArray(Charsets.UTF_8)
                    ExportFormat.PASS_VAULT_JSON -> VaultImporters.exportToJson(current).toByteArray(Charsets.UTF_8)
                    ExportFormat.PASS_VAULT_ENCRYPTED -> {
                        val pwd = exportPassword?.takeIf { it.isNotEmpty() }?.toCharArray()
                            ?: throw IllegalArgumentException("Se requiere contraseña para backup cifrado")
                        val salt = VaultCrypto.generateSalt()
                        val key = VaultCrypto.deriveMasterKey(pwd, salt)
                        try {
                            val env = VaultCrypto.encryptVault(current, key, salt)
                            VaultCrypto.json.encodeToString(EncryptedVaultEnvelope.serializer(), env)
                                .toByteArray(Charsets.UTF_8)
                        } finally {
                            VaultCrypto.wipe(key)
                        }
                    }
                }
            }
        }

    suspend fun runHealthAudit(checkHibpOnline: Boolean): VaultHealthReport {
        val current = (_lockState.value as? VaultLockState.Unlocked)?.vault
            ?: return VaultHealthReport(statusMessage = "Bóveda bloqueada")
        val report = BreachMonitor.auditVault(current, checkHibpOnline)
        _healthReport.value = report
        return report
    }

    private fun persistUpdatedVault(updatedVault: Vault) {
        val key = activeMasterKey ?: throw IllegalStateException("Clave maestra no disponible")
        val salt = activeSalt ?: throw IllegalStateException("Salt no disponible")
        val file = if (isDuressActive) {
            app.getDuressVaultFile()
        } else {
            val id = activeVaultId ?: throw IllegalStateException("Sin ID de bóveda")
            app.getVaultFile(id)
        }
        val envelope = VaultCrypto.encryptVault(updatedVault, key, salt)
        writeEncryptedEnvelope(file, envelope)
        _lockState.value = VaultLockState.Unlocked(updatedVault, isDuressMode = isDuressActive)
    }

    private fun writeEncryptedEnvelope(file: File, envelope: EncryptedVaultEnvelope) {
        if (file.exists()) {
            file.delete()
        }
        val jsonStr = VaultCrypto.json.encodeToString(EncryptedVaultEnvelope.serializer(), envelope)
        val encryptedFile = EncryptedFile.Builder(
            context,
            file,
            app.getStorageMasterKey(),
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
        encryptedFile.openFileOutput().use { out ->
            out.write(jsonStr.toByteArray(Charsets.UTF_8))
        }
    }

    private fun readEncryptedEnvelope(file: File): EncryptedVaultEnvelope {
        val encryptedFile = EncryptedFile.Builder(
            context,
            file,
            app.getStorageMasterKey(),
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
        val raw = encryptedFile.openFileInput().use { input ->
            input.readBytes()
        }
        return VaultCrypto.json.decodeFromString(
            EncryptedVaultEnvelope.serializer(),
            raw.toString(Charsets.UTF_8)
        )
    }
}
