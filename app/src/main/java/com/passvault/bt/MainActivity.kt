package com.passvault.bt

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.passvault.bt.hid.HidConnectionStatus
import com.passvault.bt.hid.HidKeyboardService
import com.passvault.bt.ui.screens.AuthenticatorScreen
import com.passvault.bt.ui.screens.BluetoothHidScreen
import com.passvault.bt.ui.screens.CreateVaultScreen
import com.passvault.bt.ui.screens.EntryEditorDialog
import com.passvault.bt.ui.screens.GeneratorScreen
import com.passvault.bt.ui.screens.SecurityAndSettingsScreen
import com.passvault.bt.ui.screens.UnlockVaultScreen
import com.passvault.bt.ui.screens.VaultBrowserScreen
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PassVaultTheme
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.viewmodel.AppTab
import com.passvault.bt.ui.viewmodel.PassVaultViewModel
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.ExportFormat
import com.passvault.bt.vault.ImportFormat
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultLockState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val viewModel: PassVaultViewModel by viewModels()
    private val boundHidService = MutableStateFlow<HidKeyboardService?>(null)
    private var serviceBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val hidBinder = binder as? HidKeyboardService.HidKeyboardBinder
            val svc = hidBinder?.getService()
            boundHidService.value = svc
            svc?.initializeHidProfile()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            boundHidService.value = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val intent = Intent(this, HidKeyboardService::class.java)
        startService(intent)
        serviceBound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)

        setContent {
            PassVaultTheme {
                PassVaultRoot(
                    viewModel = viewModel,
                    hidServiceFlow = boundHidService,
                    onAuthenticateBiometric = { title, subtitle, onSuccess ->
                        launchBiometricPrompt(title, subtitle, onSuccess)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.repository.checkAutoLock()
        boundHidService.value?.refreshBluetoothSnapshot()
    }

    override fun onStop() {
        super.onStop()
        val state = viewModel.lockState.value
        if (state is VaultLockState.Unlocked && state.vault.settings.autoLockOnBackground) {
            viewModel.repository.touchActivity()
        }
    }

    override fun onDestroy() {
        if (serviceBound) {
            runCatching { unbindService(serviceConnection) }
            serviceBound = false
        }
        super.onDestroy()
    }

    private fun launchBiometricPrompt(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        viewModel.emitMessage("Biometría: $errString")
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        prompt.authenticate(promptInfo)
    }
}

@Composable
private fun PassVaultRoot(
    viewModel: PassVaultViewModel,
    hidServiceFlow: MutableStateFlow<HidKeyboardService?>,
    onAuthenticateBiometric: (title: String, subtitle: String, onSuccess: () -> Unit) -> Unit
) {
    val lockState by viewModel.lockState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val hidService by hidServiceFlow.collectAsStateWithLifecycle()
    val hidStatus by (hidService?.status ?: remember { MutableStateFlow(HidConnectionStatus()) })
        .collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // SAF Import/Export pending params
    var pendingImportFormat by remember { mutableStateOf<ImportFormat?>(null) }
    var pendingOnboardingName by remember { mutableStateOf<String?>(null) }
    var pendingOnboardingPass by remember { mutableStateOf<String?>(null) }
    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val fmt = pendingImportFormat
        if (uri != null && fmt != null) {
            viewModel.importFromUri(uri, fmt, pendingOnboardingName, pendingOnboardingPass)
        }
        pendingImportFormat = null
        pendingOnboardingName = null
        pendingOnboardingPass = null
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val fmt = pendingExportFormat
        if (uri != null && fmt != null) {
            viewModel.exportToUri(uri, fmt, pendingExportPassword)
        }
        pendingExportFormat = null
        pendingExportPassword = null
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hidService?.initializeHidProfile()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hidService?.initializeHidProfile()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = lockState) {
            is VaultLockState.NeedsCreation -> {
                CreateVaultScreen(
                    isBusy = isBusy,
                    onCreateVault = { name, pass -> viewModel.createVault(name, pass) },
                    onLaunchImport = { name, pass, format ->
                        pendingOnboardingName = name
                        pendingOnboardingPass = pass
                        pendingImportFormat = format
                        importDocumentLauncher.launch(arrayOf("*/*"))
                    }
                )
            }

            is VaultLockState.Locked -> {
                val app = PassVaultApplication.getInstance()
                val bioEnabled = app.isBiometricAvailable() && viewModel.repository.isBiometricEnabled()
                UnlockVaultScreen(
                    vaultName = viewModel.repository.getStoredVaultName(),
                    biometricAvailable = bioEnabled,
                    isBusy = isBusy,
                    onUnlockWithPassword = { pass -> viewModel.unlockVault(pass) },
                    onUnlockWithBiometrics = {
                        onAuthenticateBiometric(
                            "Desbloquear PassVault-BT",
                            "Verifica tu identidad para abrir la bóveda"
                        ) {
                            viewModel.unlockWithBiometrics()
                        }
                    }
                )
            }

            is VaultLockState.Unlocked -> {
                UnlockedShell(
                    vault = state.vault,
                    isDuressMode = state.isDuressMode,
                    viewModel = viewModel,
                    hidService = hidService,
                    hidStatus = hidStatus,
                    snackbarHostState = snackbarHostState,
                    onRequestBtPermissions = {
                        btPermissionLauncher.launch(HidKeyboardService.requiredBluetoothPermissions())
                    },
                    onEnableBluetooth = {
                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    },
                    onAuthenticateBiometric = onAuthenticateBiometric,
                    onLaunchImport = { format ->
                        pendingOnboardingName = null
                        pendingOnboardingPass = null
                        pendingImportFormat = format
                        importDocumentLauncher.launch(arrayOf("*/*"))
                    },
                    onLaunchExport = { format, exportPass ->
                        pendingExportFormat = format
                        pendingExportPassword = exportPass
                        exportDocumentLauncher.launch("passvault_backup${format.extension}")
                    }
                )
            }
        }

        if (lockState !is VaultLockState.Unlocked) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnlockedShell(
    vault: Vault,
    isDuressMode: Boolean,
    viewModel: PassVaultViewModel,
    hidService: HidKeyboardService?,
    hidStatus: HidConnectionStatus,
    snackbarHostState: SnackbarHostState,
    onRequestBtPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onAuthenticateBiometric: (String, String, () -> Unit) -> Unit,
    onLaunchImport: (ImportFormat) -> Unit,
    onLaunchExport: (ExportFormat, String?) -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val clipboardCountdown by viewModel.clipboardCountdown.collectAsStateWithLifecycle()
    val healthReport by viewModel.healthReport.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var openNewEntryRequested by remember { mutableStateOf(false) }
    var prefilledPasswordEntry by remember { mutableStateOf<Entry?>(null) }
    var pendingAutoTypeConfirmEntry by remember { mutableStateOf<Entry?>(null) }

    BackHandler(enabled = selectedTab != AppTab.VAULT) {
        viewModel.selectTab(AppTab.VAULT)
    }

    LaunchedEffect(hidService, vault.settings.keyboardLayout, vault.settings.autoTypeDefaultDelayMs) {
        hidService?.setKeyboardLayout(vault.settings.keyboardLayout)
        hidService?.setAutoTypeDelayMs(vault.settings.autoTypeDefaultDelayMs.toLong())
    }

    fun requestAutoType(entry: Entry, sequenceOverride: String? = null) {
        if (vault.settings.confirmBeforeAutoType && sequenceOverride == null) {
            pendingAutoTypeConfirmEntry = entry
        } else {
            viewModel.triggerAutoType(hidService, entry, sequenceOverride)
        }
    }

    val navItems = listOf(
        Triple(AppTab.VAULT, Icons.Filled.VpnKey, "Bóveda"),
        Triple(AppTab.AUTHENTICATOR, Icons.Filled.Security, "2FA"),
        Triple(AppTab.BLUETOOTH_HID, Icons.Filled.Bluetooth, "HID"),
        Triple(AppTab.GENERATOR, Icons.Filled.AutoAwesome, "Generar"),
        Triple(AppTab.SECURITY, Icons.Filled.Shield, "Ajustes")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(Modifier.weight(0.2f))
                    navItems.forEach { (tab, icon, label) ->
                        NavigationRailItem(
                            selected = selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = vault.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (clipboardCountdown > 0) {
                                    Text(
                                        text = "Portapapeles se limpiará en ${clipboardCountdown}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        },
                        actions = {
                            val isBtConnected = hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED
                            AssistChip(
                                onClick = { viewModel.selectTab(AppTab.BLUETOOTH_HID) },
                                label = {
                                    Text(
                                        text = when {
                                            isBtConnected -> "HID"
                                            hidStatus.isRegistered -> "Listo"
                                            else -> "BT"
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when {
                                            isBtConnected -> Icons.Filled.BluetoothConnected
                                            !hidStatus.bluetoothEnabled -> Icons.Filled.BluetoothDisabled
                                            else -> Icons.Filled.Bluetooth
                                        },
                                        contentDescription = "Estado Bluetooth HID",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isBtConnected) PvSuccess else MaterialTheme.colorScheme.primary
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                modifier = Modifier.testTag("topbar_hid_chip")
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { viewModel.lockVault() },
                                modifier = Modifier.testTag("topbar_lock_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = "Bloquear bóveda")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                floatingActionButton = {
                    if (selectedTab == AppTab.VAULT) {
                        FloatingActionButton(
                            onClick = { openNewEntryRequested = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_entry")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Añadir entrada")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { (tab, icon, label) ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_bar_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize()
                    ) {
                        when (selectedTab) {
                            AppTab.VAULT -> VaultBrowserScreen(
                                vault = vault,
                                searchQuery = searchQuery,
                                selectedFilter = selectedFilter,
                                selectedGroupId = selectedGroupId,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectFilter = viewModel::selectFilter,
                                onSelectGroup = viewModel::selectGroup,
                                onAddGroup = viewModel::addGroup,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAutoType = { requestAutoType(it) },
                                onSaveEntry = viewModel::saveEntry,
                                onDeleteEntry = viewModel::deleteEntry,
                                onCopySensitive = viewModel::copySensitive,
                                onOpenNewEntryFromOutside = openNewEntryRequested,
                                onConsumedExternalNewEntry = { openNewEntryRequested = false }
                            )

                            AppTab.AUTHENTICATOR -> AuthenticatorScreen(
                                vault = vault,
                                onCopyCode = viewModel::copySensitive,
                                onAutoTypeTotp = { entry ->
                                    requestAutoType(entry, "{TOTP}{ENTER}")
                                },
                                onImportOtpAccounts = viewModel::importOtpAccounts
                            )

                            AppTab.BLUETOOTH_HID -> BluetoothHidScreen(
                                hidStatus = hidStatus,
                                autoTypeDelayMs = vault.settings.autoTypeDefaultDelayMs,
                                keyboardLayout = vault.settings.keyboardLayout,
                                onRequestPermissions = onRequestBtPermissions,
                                onEnableBluetooth = onEnableBluetooth,
                                onInitializeHid = { hidService?.initializeHidProfile() },
                                onMakeDiscoverable = { hidService?.makeDiscoverable() },
                                onRefreshDevices = { hidService?.refreshBluetoothSnapshot() },
                                onConnectDevice = { address -> hidService?.connectToDevice(address) },
                                onDisconnect = { hidService?.disconnect() },
                                onDelayChange = { ms ->
                                    viewModel.updateSettings { it.copy(autoTypeDefaultDelayMs = ms) }
                                    hidService?.setAutoTypeDelayMs(ms.toLong())
                                },
                                onKeyboardLayoutChange = { layout ->
                                    viewModel.updateSettings { it.copy(keyboardLayout = layout) }
                                    hidService?.setKeyboardLayout(layout)
                                },
                                onSendTestText = { text -> hidService?.sendCustomTextOrKey(text) },
                                onSendMediaUsage = { usage -> hidService?.sendConsumerMediaKey(usage) }
                            )

                            AppTab.GENERATOR -> GeneratorScreen(
                                initialConfig = vault.settings.passwordGeneratorConfig,
                                onConfigChanged = { cfg ->
                                    viewModel.updateSettings { it.copy(passwordGeneratorConfig = cfg) }
                                },
                                onCopyPassword = viewModel::copySensitive,
                                onCreateEntryWithPassword = { pwd ->
                                    prefilledPasswordEntry = Entry(title = "", password = pwd)
                                }
                            )

                            AppTab.SECURITY -> SecurityAndSettingsScreen(
                                vault = vault,
                                isDuressMode = isDuressMode,
                                biometricSupported = PassVaultApplication.getInstance().isBiometricAvailable(),
                                biometricEnabled = viewModel.repository.isBiometricEnabled(),
                                healthReport = healthReport,
                                isBusy = isBusy,
                                onRunHealthAudit = viewModel::runHealthAudit,
                                onToggleBiometric = { enable ->
                                    if (enable) {
                                        onAuthenticateBiometric(
                                            "Activar desbloqueo biométrico",
                                            "Confirma tu huella o rostro para activar"
                                        ) {
                                            viewModel.setBiometricEnabled(true)
                                        }
                                    } else {
                                        viewModel.setBiometricEnabled(false)
                                    }
                                },
                                onUpdateSettings = viewModel::updateSettings,
                                onChangeMasterPassword = viewModel::changeMasterPassword,
                                onConfigureDuress = viewModel::configureDuressPassword,
                                onDisableDuress = viewModel::disableDuressMode,
                                onLaunchImport = onLaunchImport,
                                onLaunchExport = onLaunchExport,
                                onLockNow = viewModel::lockVault
                            )
                        }
                    }
                }
            }
        }
    }

    prefilledPasswordEntry?.let { draft ->
        EntryEditorDialog(
            existingEntry = draft,
            groups = vault.groups,
            onDismiss = { prefilledPasswordEntry = null },
            onSave = { saved ->
                viewModel.saveEntry(saved)
                prefilledPasswordEntry = null
                viewModel.selectTab(AppTab.VAULT)
            }
        )
    }

    pendingAutoTypeConfirmEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingAutoTypeConfirmEntry = null },
            title = { Text("Confirmar Auto-Tipo Bluetooth") },
            text = {
                Text(
                    "¿Enviar secuencia '${entry.autoTypeSequence ?: "{USERNAME}{TAB}{PASSWORD}{ENTER}"}' para '${entry.title}' hacia ${hidStatus.connectedDeviceName ?: "vista previa"}?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = entry
                        pendingAutoTypeConfirmEntry = null
                        viewModel.triggerAutoType(hidService, target)
                    },
                    modifier = Modifier.testTag("confirm_autotype_dialog_button")
                ) {
                    Text("Enviar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAutoTypeConfirmEntry = null }) { Text("Cancelar") }
            }
        )
    }
}
