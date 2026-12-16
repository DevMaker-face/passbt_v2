package com.passvault.bt

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.passvault.bt.hid.HidConnectionStatus
import com.passvault.bt.hid.PairedDeviceInfo
import com.passvault.bt.ui.screens.AuthenticatorScreen
import com.passvault.bt.ui.screens.BluetoothHidScreen
import com.passvault.bt.ui.screens.CreateVaultScreen
import com.passvault.bt.ui.screens.EntryEditorDialog
import com.passvault.bt.ui.screens.GeneratorScreen
import com.passvault.bt.ui.screens.GoogleAuthQrImportDialog
import com.passvault.bt.ui.screens.SecurityAndSettingsScreen
import com.passvault.bt.ui.screens.VaultBrowserScreen
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PassVaultTheme
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.viewmodel.AppTab
import com.passvault.bt.ui.viewmodel.VaultFilter
import com.passvault.bt.vault.AuditLogEntry
import com.passvault.bt.vault.BreachFinding
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.EntryType
import com.passvault.bt.vault.Group
import com.passvault.bt.vault.KeyboardLayout
import com.passvault.bt.vault.PasswordGeneratorConfig
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultHealthReport
import com.passvault.bt.vault.VaultSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xxhdpi")
class UiScreenshotGeneratorTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun docsImagesDir(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) {
                return File(dir, "docs/images").apply { mkdirs() }
            }
            dir = dir.parentFile ?: dir
        }
        return File("docs/images").apply { mkdirs() }
    }

    private fun pumpFramesAndCapture(fileName: String) {
        repeat(4) {
            composeTestRule.mainClock.advanceTimeByFrame()
            ShadowLooper.idleMainLooper()
        }
        composeTestRule.mainClock.advanceTimeBy(120)
        ShadowLooper.idleMainLooper()

        composeTestRule.runOnUiThread {
            val decor = composeTestRule.activity.window.decorView
            val width = decor.width.coerceAtLeast(1080)
            val height = decor.height.coerceAtLeast(2200)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val windows = runCatching { WindowInspector.getGlobalWindowViews() }
                .getOrDefault(listOf(decor))
                .ifEmpty { listOf(decor) }

            for (winView in windows) {
                if (winView.width > 0 && winView.height > 0) {
                    val loc = IntArray(2)
                    winView.getLocationOnScreen(loc)
                    canvas.save()
                    if (winView !== decor) {
                        canvas.drawColor(0x88000000.toInt())
                        canvas.translate(loc[0].toFloat(), loc[1].toFloat())
                    }
                    winView.draw(canvas)
                    canvas.restore()
                }
            }

            val outFile = File(docsImagesDir(), fileName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        }
    }

    private fun sampleVault(): Vault {
        val gWork = Group(id = "g1", name = "Trabajo")
        val gPersonal = Group(id = "g2", name = "Personal")
        val now = System.currentTimeMillis()
        val entries = listOf(
            Entry(
                id = "e1",
                entryType = EntryType.LOGIN,
                title = "Gmail",
                username = "usuario@gmail.com",
                password = "G7!mA#9xLp2@qR",
                url = "https://accounts.google.com",
                totpSecret = "JBSWY3DPEHPK3PXP",
                groupId = "g2",
                favorite = true,
                tags = listOf("correo", "google"),
                autoTypeSequence = "{USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}"
            ),
            Entry(
                id = "e2",
                entryType = EntryType.LOGIN,
                title = "GitHub",
                username = "dev-maintainer",
                password = "Gh$88zPq!wX2",
                url = "https://github.com/login",
                totpSecret = "GEZDGNBVGY3TQOJQ",
                groupId = "g1",
                favorite = true,
                tags = listOf("dev", "ssh"),
                autoTypeSequence = "{USERNAME}{TAB}{PASSWORD}{ENTER}"
            ),
            Entry(
                id = "e3",
                entryType = EntryType.TOTP,
                title = "Cloudflare Dashboard",
                username = "admin@midominio.es",
                totpSecret = "MFRGGZDFMZTWQ2LK",
                groupId = "g1",
                autoTypeSequence = "{TOTP}{ENTER}"
            ),
            Entry(
                id = "e4",
                entryType = EntryType.CREDIT_CARD,
                title = "Visa Corporativa",
                cardHolder = "ELENA MARTINEZ",
                cardNumber = "4532 •••• •••• 8841",
                cardExpiry = "09/28",
                cardBrand = "Visa",
                groupId = "g1",
                autoTypeEnabled = false
            )
        )
        val logs = listOf(
            AuditLogEntry(
                timestamp = now - 45_000L,
                action = "HID_AUTOTYPE",
                entryTitle = "Gmail",
                targetDevice = "Workstation-Linux",
                success = true,
                detail = "{USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}"
            ),
            AuditLogEntry(
                timestamp = now - 180_000L,
                action = "HID_AUTOTYPE",
                entryTitle = "GitHub",
                targetDevice = "Laptop-Win11",
                success = true,
                detail = "{USERNAME}{TAB}{PASSWORD}{ENTER}"
            )
        )
        return Vault(
            name = "Bóveda Principal",
            entries = entries,
            groups = listOf(gWork, gPersonal),
            auditLogs = logs,
            settings = VaultSettings(
                autoTypeDefaultDelayMs = 35,
                keyboardLayout = KeyboardLayout.ES_ES,
                biometricEnabled = true,
                duressEnabled = true
            )
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun PreviewShell(
        vault: Vault,
        selectedTab: AppTab,
        btConnected: Boolean = true,
        content: @Composable () -> Unit
    ) {
        val navItems = listOf(
            Triple(AppTab.VAULT, Icons.Filled.VpnKey, "Bóveda"),
            Triple(AppTab.AUTHENTICATOR, Icons.Filled.Security, "2FA"),
            Triple(AppTab.BLUETOOTH_HID, Icons.Filled.Bluetooth, "HID"),
            Triple(AppTab.GENERATOR, Icons.Filled.AutoAwesome, "Generar"),
            Triple(AppTab.SECURITY, Icons.Filled.Shield, "Ajustes")
        )
        PassVaultTheme {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = { Text(vault.name) },
                        actions = {
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        if (btConnected) "HID" else "Listo",
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.BluetoothConnected,
                                        contentDescription = null,
                                        tint = PvSuccess
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                            IconButton(onClick = {}) {
                                Icon(Icons.Filled.Lock, contentDescription = null)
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
                            onClick = {},
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                        }
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (tab, icon, label) ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = {},
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            ) { inner ->
                Box(modifier = Modifier.fillMaxSize().padding(inner)) {
                    content()
                }
            }
        }
    }

    @Test
    fun generateAllRealUiScreenshots() {
        composeTestRule.mainClock.autoAdvance = false
        val vault = sampleVault()
        var screenIndex by mutableIntStateOf(1)

        val hidStatus = HidConnectionStatus(
            bluetoothSupported = true,
            bluetoothEnabled = true,
            hasPermissions = true,
            isRegistered = true,
            connectionState = BluetoothProfile.STATE_CONNECTED,
            connectedDeviceName = "Workstation-Linux",
            connectedDeviceAddress = "AC:67:B2:41:9E:10",
            pairedDevices = listOf(
                PairedDeviceInfo("Workstation-Linux", "AC:67:B2:41:9E:10", BluetoothDevice.BOND_BONDED),
                PairedDeviceInfo("Laptop-Win11", "D4:3B:04:77:12:8A", BluetoothDevice.BOND_BONDED)
            ),
            lastReportTrace = listOf(
                "LAYOUT: Español (España)",
                "TXT: USUARIO(17)",
                "HID [01 40 00 1F 00 00 00 00 00]",
                "KEY: {ENTER}",
                "WAIT: 3000ms",
                "TXT: CONTRASEÑA(14)",
                "KEY: {ENTER}"
            ),
            statusMessage = "Conectado a Workstation-Linux"
        )

        val health = VaultHealthReport(
            totalPasswordsChecked = 2,
            weakCount = 0,
            reusedCount = 0,
            pwnedCount = 0,
            networkChecked = true,
            findings = emptyList<BreachFinding>(),
            statusMessage = "Auditoría completada: todas las contraseñas son fuertes y únicas."
        )

        composeTestRule.setContent {
            when (screenIndex) {
                1 -> PassVaultTheme {
                    CreateVaultScreen(
                        isBusy = false,
                        onCreateVault = { _, _ -> },
                        onLaunchImport = { _, _, _ -> }
                    )
                }

                2 -> PreviewShell(vault = vault, selectedTab = AppTab.VAULT) {
                    VaultBrowserScreen(
                        vault = vault,
                        searchQuery = "",
                        selectedFilter = VaultFilter.ALL,
                        selectedGroupId = null,
                        onSearchChange = {},
                        onSelectFilter = {},
                        onSelectGroup = {},
                        onAddGroup = {},
                        onToggleFavorite = {},
                        onAutoType = {},
                        onSaveEntry = {},
                        onDeleteEntry = {},
                        onCopySensitive = { _, _ -> },
                        onOpenNewEntryFromOutside = false,
                        onConsumedExternalNewEntry = {}
                    )
                }

                3 -> {
                    PreviewShell(vault = vault, selectedTab = AppTab.VAULT) {
                        VaultBrowserScreen(
                            vault = vault,
                            searchQuery = "",
                            selectedFilter = VaultFilter.ALL,
                            selectedGroupId = null,
                            onSearchChange = {},
                            onSelectFilter = {},
                            onSelectGroup = {},
                            onAddGroup = {},
                            onToggleFavorite = {},
                            onAutoType = {},
                            onSaveEntry = {},
                            onDeleteEntry = {},
                            onCopySensitive = { _, _ -> },
                            onOpenNewEntryFromOutside = false,
                            onConsumedExternalNewEntry = {}
                        )
                    }
                    PassVaultTheme {
                        EntryEditorDialog(
                            existingEntry = vault.entries.first(),
                            groups = vault.groups,
                            onDismiss = {},
                            onSave = {}
                        )
                    }
                }

                4 -> PreviewShell(vault = vault, selectedTab = AppTab.BLUETOOTH_HID) {
                    BluetoothHidScreen(
                        hidStatus = hidStatus,
                        autoTypeDelayMs = 35,
                        keyboardLayout = KeyboardLayout.ES_ES,
                        onRequestPermissions = {},
                        onEnableBluetooth = {},
                        onInitializeHid = {},
                        onMakeDiscoverable = {},
                        onRefreshDevices = {},
                        onConnectDevice = {},
                        onDisconnect = {},
                        onDelayChange = {},
                        onKeyboardLayoutChange = {},
                        onSendTestText = {},
                        onSendMediaUsage = {}
                    )
                }

                5 -> PreviewShell(vault = vault, selectedTab = AppTab.AUTHENTICATOR) {
                    AuthenticatorScreen(
                        vault = vault,
                        onCopyCode = { _, _ -> },
                        onAutoTypeTotp = {},
                        onImportOtpAccounts = {}
                    )
                }

                6 -> {
                    PreviewShell(vault = vault, selectedTab = AppTab.AUTHENTICATOR) {
                        AuthenticatorScreen(
                            vault = vault,
                            onCopyCode = { _, _ -> },
                            onAutoTypeTotp = {},
                            onImportOtpAccounts = {}
                        )
                    }
                    PassVaultTheme {
                        GoogleAuthQrImportDialog(
                            existingSecrets = emptySet(),
                            onDismiss = {},
                            onConfirmImport = {}
                        )
                    }
                }

                7 -> PreviewShell(vault = vault, selectedTab = AppTab.GENERATOR) {
                    GeneratorScreen(
                        initialConfig = PasswordGeneratorConfig(),
                        onConfigChanged = {},
                        onCopyPassword = { _, _ -> },
                        onCreateEntryWithPassword = {}
                    )
                }

                8 -> PreviewShell(vault = vault, selectedTab = AppTab.SECURITY) {
                    SecurityAndSettingsScreen(
                        vault = vault,
                        isDuressMode = false,
                        biometricSupported = true,
                        biometricEnabled = true,
                        healthReport = health,
                        isBusy = false,
                        onRunHealthAudit = {},
                        onToggleBiometric = {},
                        onUpdateSettings = {},
                        onChangeMasterPassword = { _, _ -> },
                        onConfigureDuress = {},
                        onDisableDuress = {},
                        onLaunchImport = {},
                        onLaunchExport = { _, _ -> },
                        onLockNow = {}
                    )
                }
            }
        }

        val names = listOf(
            1 to "01_onboarding_crear_boveda.png",
            2 to "02_boveda_principal.png",
            3 to "03_editor_gmail_delay.png",
            4 to "04_bluetooth_hid_consola.png",
            5 to "05_autenticador_2fa.png",
            6 to "06_importar_qr_google_auth.png",
            7 to "07_generador_contrasenas.png",
            8 to "08_seguridad_y_ajustes.png"
        )
        for ((idx, fileName) in names) {
            screenIndex = idx
            repeat(3) {
                composeTestRule.mainClock.advanceTimeByFrame()
                ShadowLooper.idleMainLooper()
            }
            if (idx == 3) {
                runCatching {
                    composeTestRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
                }
            }
            pumpFramesAndCapture(fileName)

            if (idx == 4) {
                runCatching {
                    composeTestRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput {
                        swipeUp()
                        swipeUp()
                    }
                }
                pumpFramesAndCapture("04b_bluetooth_hid_distribucion_traza.png")
            }
            if (idx == 8) {
                runCatching {
                    composeTestRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput {
                        swipeUp()
                        swipeUp()
                    }
                }
                pumpFramesAndCapture("08b_seguridad_sync_auditoria.png")
            }
        }
    }
}
