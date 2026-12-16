package com.passvault.bt.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PvError
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.theme.PvWarning
import com.passvault.bt.vault.ExportFormat
import com.passvault.bt.vault.ImportFormat
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultHealthReport
import com.passvault.bt.vault.VaultSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecurityAndSettingsScreen(
    vault: Vault,
    isDuressMode: Boolean,
    biometricSupported: Boolean,
    biometricEnabled: Boolean,
    healthReport: VaultHealthReport?,
    isBusy: Boolean,
    onRunHealthAudit: (checkHibpOnline: Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onUpdateSettings: ((VaultSettings) -> VaultSettings) -> Unit,
    onChangeMasterPassword: (oldPass: String, newPass: String) -> Unit,
    onConfigureDuress: (String) -> Unit,
    onDisableDuress: () -> Unit,
    onLaunchImport: (ImportFormat) -> Unit,
    onLaunchExport: (ExportFormat, String?) -> Unit,
    onLockNow: () -> Unit
) {
    var showChangePassDialog by remember { mutableStateOf(false) }
    var showDuressDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var checkHibpOnline by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Breach Monitor & Vault Health
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Monitor de Brechas y Salud", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Analiza contraseñas débiles o reutilizadas localmente y verifica filtraciones en HaveIBeenPwned mediante k-anonymity (solo envía los primeros 5 caracteres del hash SHA-1).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Consultar HIBP (k-anonymity)", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = checkHibpOnline, onCheckedChange = { checkHibpOnline = it })
                }
                Button(
                    onClick = { onRunHealthAudit(checkHibpOnline) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_health_audit_button")
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Auditar bóveda ahora")
                }

                healthReport?.let { report ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = report.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (report.findings.isEmpty()) PvSuccess else PvWarning
                            )
                            Text(
                                text = "Revisadas: ${report.totalPasswordsChecked} · Débiles: ${report.weakCount} · Reutilizadas: ${report.reusedCount} · Filtradas: ${report.pwnedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            report.findings.take(6).forEach { f ->
                                val reasons = buildList {
                                    if (f.pwnedCount > 0) add("Filtrada (${f.pwnedCount}x)")
                                    if (f.isWeak) add("Débil")
                                    if (f.isReused) add("Reutilizada")
                                }.joinToString(" · ")
                                Text(
                                    text = "• ${f.entryTitle}: $reasons",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (f.pwnedCount > 0) PvError else PvWarning
                                )
                            }
                        }
                    }
                }
            }
        }

        // Security & Lock Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Seguridad y Acceso", style = MaterialTheme.typography.titleMedium)
                }

                if (biometricSupported && !isDuressMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text("Desbloqueo biométrico", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = onToggleBiometric,
                            modifier = Modifier.testTag("biometric_toggle")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Confirmar antes de Auto-Tipo", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = vault.settings.confirmBeforeAutoType,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(confirmBeforeAutoType = checked) }
                        }
                    )
                }

                Text("Auto-bloqueo por inactividad", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(60 to "1m", 300 to "5m", 900 to "15m", 0 to "Nunca").forEach { (secs, label) ->
                        OutlinedButton(
                            onClick = { onUpdateSettings { it.copy(autoLockTimeoutSecs = secs) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (vault.settings.autoLockTimeoutSecs == secs) "✓ $label" else label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showChangePassDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("change_master_password_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Cambiar clave")
                    }
                    if (!isDuressMode) {
                        OutlinedButton(
                            onClick = { showDuressDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("duress_mode_button")
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (vault.settings.duressEnabled) "Coacción: ON" else "Modo Coacción")
                        }
                    }
                }

                Button(
                    onClick = onLockNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_lock_vault_button")
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Bloquear bóveda ahora")
                }
            }
        }

        // Import & Export (SAF)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Importar y Exportar (Storage Access Framework)", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_vault_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Importar")
                    }
                    OutlinedButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_vault_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar")
                    }
                }
            }
        }

        // Sync Transport Config
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Text("Protocolo de Sincronización (OpenHID)", style = MaterialTheme.typography.titleMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("RFCOMM", "BLE_GATT", "WEBSOCKET").forEach { transport ->
                        OutlinedButton(
                            onClick = { onUpdateSettings { it.copy(preferredSyncTransport = transport) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (vault.settings.preferredSyncTransport == transport) "✓ $transport" else transport,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                if (vault.settings.preferredSyncTransport == "WEBSOCKET") {
                    var wsUrl by remember(vault.settings.websocketBridgeUrl) {
                        mutableStateOf(vault.settings.websocketBridgeUrl)
                    }
                    OutlinedTextField(
                        value = wsUrl,
                        onValueChange = {
                            wsUrl = it
                            onUpdateSettings { s -> s.copy(websocketBridgeUrl = it) }
                        },
                        label = { Text("Endpoint WebSocket LAN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Encrypted Auto-Type Audit Log
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Registro Cifrado de Auto-Tipo (${vault.auditLogs.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (vault.auditLogs.isEmpty()) {
                    Text(
                        "Aún no se han registrado operaciones de auto-tipo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
                    vault.auditLogs.take(10).forEach { log ->
                        HorizontalDivider()
                        Text(
                            text = "${fmt.format(Date(log.timestamp))} · ${log.entryTitle}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${log.action} → ${log.targetDevice}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }

    if (showChangePassDialog) {
        var oldPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePassDialog = false },
            title = { Text("Cambiar contraseña maestra") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = oldPass,
                        onValueChange = { oldPass = it },
                        label = { Text("Contraseña actual") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Nueva contraseña (mín. 8)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Confirmar nueva contraseña") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = oldPass.isNotEmpty() && newPass.length >= 8 && newPass == confirmPass,
                    onClick = {
                        onChangeMasterPassword(oldPass, newPass)
                        showChangePassDialog = false
                    }
                ) { Text("Actualizar") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePassDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showDuressDialog) {
        var duressPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDuressDialog = false },
            title = { Text("Modo Coacción (Bóveda Señuelo)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Si te obligan a desbloquear tu teléfono, al ingresar este PIN/clave alternativa se abrirá una bóveda señuelo separada.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = duressPin,
                        onValueChange = { duressPin = it },
                        label = { Text("PIN o clave de coacción (mín. 4)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row {
                    if (vault.settings.duressEnabled) {
                        TextButton(onClick = {
                            onDisableDuress()
                            showDuressDialog = false
                        }) {
                            Text("Desactivar", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(
                        enabled = duressPin.length >= 4,
                        onClick = {
                            onConfigureDuress(duressPin)
                            showDuressDialog = false
                        }
                    ) { Text("Guardar PIN") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDuressDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showImportDialog) {
        var selectedFormat by remember { mutableStateOf(ImportFormat.BITWARDEN) }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Importar contraseñas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImportFormat.entries.forEach { fmt ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt }
                            )
                            Column {
                                Text(fmt.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text(fmt.extensionsHint, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    onLaunchImport(selectedFormat)
                }) { Text("Seleccionar archivo") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showExportDialog) {
        var selectedFormat by remember { mutableStateOf(ExportFormat.PASS_VAULT_ENCRYPTED) }
        var exportPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exportar bóveda") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt }
                            )
                            Text(fmt.displayName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if (selectedFormat == ExportFormat.PASS_VAULT_ENCRYPTED) {
                        OutlinedTextField(
                            value = exportPass,
                            onValueChange = { exportPass = it },
                            label = { Text("Contraseña para cifrar backup") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedFormat != ExportFormat.PASS_VAULT_ENCRYPTED || exportPass.length >= 6,
                    onClick = {
                        showExportDialog = false
                        onLaunchExport(
                            selectedFormat,
                            if (selectedFormat == ExportFormat.PASS_VAULT_ENCRYPTED) exportPass else null
                        )
                    }
                ) { Text("Guardar archivo") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
