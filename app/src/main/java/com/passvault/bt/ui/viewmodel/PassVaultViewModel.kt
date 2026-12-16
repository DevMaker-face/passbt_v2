package com.passvault.bt.ui.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.passvault.bt.hid.HidKeyboardService
import com.passvault.bt.vault.AuditLogEntry
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.EntryType
import com.passvault.bt.vault.ExportFormat
import com.passvault.bt.vault.ImportFormat
import com.passvault.bt.vault.KeyboardLayout
import com.passvault.bt.vault.ParsedOtpAccount
import com.passvault.bt.vault.VaultHealthReport
import com.passvault.bt.vault.VaultLockState
import com.passvault.bt.vault.VaultRepository
import com.passvault.bt.vault.VaultSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    VAULT("Bóveda"),
    AUTHENTICATOR("2FA"),
    BLUETOOTH_HID("Bluetooth HID"),
    GENERATOR("Generador"),
    SECURITY("Seguridad")
}

enum class VaultFilter(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
    LOGINS("Logins"),
    TOTP("2FA"),
    CARDS("Tarjetas"),
    NOTES("Notas"),
    KEYS("SSH / Passkeys")
}

class PassVaultViewModel(application: Application) : AndroidViewModel(application) {

    val repository = VaultRepository(application)
    val lockState: StateFlow<VaultLockState> = repository.lockState
    val healthReport: StateFlow<VaultHealthReport?> = repository.healthReport

    private val _selectedTab = MutableStateFlow(AppTab.VAULT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(VaultFilter.ALL)
    val selectedFilter: StateFlow<VaultFilter> = _selectedFilter.asStateFlow()

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _clipboardCountdown = MutableStateFlow(0)
    val clipboardCountdown: StateFlow<Int> = _clipboardCountdown.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var clipboardJob: Job? = null

    fun selectTab(tab: AppTab) {
        repository.touchActivity()
        _selectedTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        repository.touchActivity()
        _searchQuery.value = query
    }

    fun selectFilter(filter: VaultFilter) {
        repository.touchActivity()
        _selectedFilter.value = filter
    }

    fun selectGroup(groupId: String?) {
        repository.touchActivity()
        _selectedGroupId.value = groupId
    }

    fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun createVault(name: String, masterPassword: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createVault(name, masterPassword)
                .onSuccess { emitMessage("Bóveda '${it.name}' creada y cifrada") }
                .onFailure { emitMessage("Error al crear bóveda: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun unlockVault(masterPassword: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.unlockVault(masterPassword)
                .onSuccess {
                    _selectedTab.value = AppTab.VAULT
                }
                .onFailure {
                    emitMessage("Contraseña maestra incorrecta")
                }
            _isBusy.value = false
        }
    }

    fun unlockWithBiometrics() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.unlockWithBiometrics()
                .onSuccess { _selectedTab.value = AppTab.VAULT }
                .onFailure { emitMessage("Error biométrico: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun lockVault() {
        clearClipboardNow()
        repository.lockVault()
        _searchQuery.value = ""
        _selectedFilter.value = VaultFilter.ALL
        _selectedGroupId.value = null
    }

    fun saveEntry(entry: Entry) {
        repository.saveEntry(entry)
            .onSuccess { emitMessage("Entrada '${it.title}' guardada") }
            .onFailure { emitMessage("Error al guardar: ${it.localizedMessage}") }
    }

    fun deleteEntry(entry: Entry) {
        repository.deleteEntry(entry.id)
            .onSuccess { emitMessage("Entrada '${entry.title}' eliminada") }
            .onFailure { emitMessage("Error al eliminar: ${it.localizedMessage}") }
    }

    fun toggleFavorite(entryId: String) {
        repository.toggleFavorite(entryId)
    }

    fun addGroup(name: String) {
        repository.addGroup(name)
            .onSuccess { emitMessage("Carpeta '${it.name}' creada") }
            .onFailure { emitMessage(it.localizedMessage ?: "Error al crear carpeta") }
    }

    fun updateSettings(transform: (VaultSettings) -> VaultSettings) {
        repository.updateSettings(transform)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        repository.setBiometricUnlockEnabled(enabled)
        emitMessage(if (enabled) "Desbloqueo biométrico activado" else "Desbloqueo biométrico desactivado")
    }

    fun configureDuressPassword(duressPassword: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.configureDuressPassword(duressPassword)
                .onSuccess { emitMessage("Modo coacción configurado correctamente") }
                .onFailure { emitMessage("Error: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun disableDuressMode() {
        viewModelScope.launch {
            repository.disableDuressMode()
                .onSuccess { emitMessage("Modo coacción desactivado") }
                .onFailure { emitMessage("Error: ${it.localizedMessage}") }
        }
    }

    fun changeMasterPassword(oldPassword: String, newPassword: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.changeMasterPassword(oldPassword, newPassword)
                .onSuccess { emitMessage("Contraseña maestra actualizada") }
                .onFailure { emitMessage("La contraseña actual es incorrecta") }
            _isBusy.value = false
        }
    }

    fun triggerAutoType(
        hidService: HidKeyboardService?,
        entry: Entry,
        sequenceOverride: String? = null
    ) {
        repository.touchActivity()
        if (hidService == null) {
            emitMessage("Servicio HID no disponible")
            return
        }
        val status = hidService.status.value
        val settings = (lockState.value as? VaultLockState.Unlocked)?.vault?.settings
        hidService.setAutoTypeDelayMs(settings?.autoTypeDefaultDelayMs?.toLong() ?: 35L)
        hidService.setKeyboardLayout(settings?.keyboardLayout ?: KeyboardLayout.ES_ES)

        hidService.sendAutoType(
            entry = entry,
            sequenceOverride = sequenceOverride,
            allowDryRunPreview = true
        ) { sentOverBt, message ->
            repository.recordAuditLog(
                AuditLogEntry(
                    action = if (sentOverBt) "HID_AUTOTYPE" else "HID_PREVIEW",
                    entryTitle = entry.title,
                    targetDevice = status.connectedDeviceName ?: "Vista previa local",
                    success = true,
                    detail = sequenceOverride ?: entry.autoTypeSequence
                )
            )
            emitMessage(message)
        }
    }

    fun copySensitive(label: String, value: String) {
        val context = getApplication<Application>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText(label, value).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
            }
        }
        clipboard.setPrimaryClip(clip)

        val timeout = (lockState.value as? VaultLockState.Unlocked)
            ?.vault?.settings?.clipboardTimeoutSecs ?: 30

        emitMessage("$label copiado (se limpiará en ${timeout}s)")
        clipboardJob?.cancel()
        if (timeout > 0) {
            clipboardJob = viewModelScope.launch {
                for (sec in timeout downTo 1) {
                    _clipboardCountdown.value = sec
                    delay(1000L)
                }
                clearClipboardNow()
            }
        }
    }

    private fun clearClipboardNow() {
        clipboardJob?.cancel()
        _clipboardCountdown.value = 0
        val context = getApplication<Application>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { clipboard.clearPrimaryClip() }
        } else {
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }

    fun importFromUri(uri: Uri, format: ImportFormat, newVaultName: String? = null, newVaultPass: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("No se pudo leer el archivo seleccionado")
                }
                val result = if (newVaultName != null && newVaultPass != null) {
                    repository.importAsNewVault(newVaultName, newVaultPass, format, bytes)
                } else {
                    repository.importData(format, bytes)
                }
                result.onSuccess { res ->
                    if (res.errors.isNotEmpty()) {
                        emitMessage(res.errors.first())
                    } else {
                        emitMessage("Importadas ${res.entriesImported} entradas (${res.entriesSkipped} omitidas)")
                    }
                }.onFailure { err ->
                    emitMessage("Error al importar: ${err.localizedMessage}")
                }
            } catch (e: Exception) {
                emitMessage("Error leyendo archivo: ${e.localizedMessage}")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importOtpAccounts(accounts: List<ParsedOtpAccount>) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.importOtpAccounts(accounts)
                .onSuccess { res ->
                    val msg = when {
                        res.entriesImported > 0 && res.entriesSkipped > 0 ->
                            "Importadas ${res.entriesImported} cuentas 2FA (${res.entriesSkipped} duplicadas omitidas)"
                        res.entriesImported > 0 ->
                            "Importadas ${res.entriesImported} cuentas 2FA a tu bóveda"
                        else ->
                            "Todas las cuentas escaneadas ya existían en tu bóveda"
                    }
                    emitMessage(msg)
                }
                .onFailure { err ->
                    emitMessage("Error al importar 2FA: ${err.localizedMessage}")
                }
            _isBusy.value = false
        }
    }

    fun exportToUri(uri: Uri, format: ExportFormat, password: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.exportVault(format, password)
                .onSuccess { bytes ->
                    runCatching {
                        withContext(Dispatchers.IO) {
                            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                            } ?: throw IllegalStateException("No se pudo escribir el archivo")
                        }
                    }.onSuccess {
                        emitMessage("Bóveda exportada (${format.displayName})")
                    }.onFailure { err ->
                        emitMessage("Error al guardar exportación: ${err.localizedMessage}")
                    }
                }
                .onFailure { err ->
                    emitMessage("Error al exportar: ${err.localizedMessage}")
                }
            _isBusy.value = false
        }
    }

    fun runHealthAudit(checkOnlineHibp: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val report = repository.runHealthAudit(checkOnlineHibp)
            emitMessage(report.statusMessage)
            _isBusy.value = false
        }
    }
}
