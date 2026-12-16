package com.passvault.bt.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.ParsedOtpAccount
import com.passvault.bt.vault.PasswordGeneratorConfig
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultCrypto
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AuthenticatorScreen(
    vault: Vault,
    onCopyCode: (String, String) -> Unit,
    onAutoTypeTotp: (Entry) -> Unit,
    onImportOtpAccounts: (List<ParsedOtpAccount>) -> Unit
) {
    var showGoogleAuthImport by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val totpEntries = remember(vault.entries) {
        vault.entries.filter { !it.totpSecret.isNullOrBlank() }
    }

    val existingSecrets = remember(vault.entries) {
        vault.entries
            .mapNotNull { it.totpSecret?.uppercase(Locale.US)?.replace("=", "")?.replace(" ", "")?.replace("-", "")?.trim() }
            .toSet()
    }

    if (showGoogleAuthImport) {
        GoogleAuthQrImportDialog(
            existingSecrets = existingSecrets,
            onDismiss = { showGoogleAuthImport = false },
            onConfirmImport = { accounts ->
                showGoogleAuthImport = false
                onImportOtpAccounts(accounts)
            }
        )
    }

    if (totpEntries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Text("Sin códigos 2FA configurados", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Añade un secreto TOTP (Base32 u otpauth://) o importa tus cuentas directamente desde un código QR de Google Authenticator.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { showGoogleAuthImport = true },
                    modifier = Modifier.testTag("import_google_auth_qr_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Importar QR de Google Auth")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedButton(
                onClick = { showGoogleAuthImport = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_google_auth_qr_button")
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Importar cuentas desde QR (Google Auth)")
            }
        }
        items(totpEntries, key = { it.id }) { entry ->
            val totp = entry.generateTotp(nowMillis)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("totp_card_${entry.id}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleMedium)
                            entry.username?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (totp != null) {
                            Text(
                                text = "${totp.remainingSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (totp.remainingSeconds <= 5) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = totp?.code?.chunked(3)?.joinToString(" ") ?: "Secreto inválido",
                            style = MaterialTheme.typography.headlineLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (totp != null) {
                                IconButton(
                                    onClick = { onCopyCode("Código 2FA (${entry.title})", totp.code) },
                                    modifier = Modifier.testTag("copy_totp_${entry.id}")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar código 2FA")
                                }
                            }
                            FilledTonalIconButton(
                                onClick = { onAutoTypeTotp(entry) },
                                modifier = Modifier.testTag("autotype_totp_${entry.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Keyboard,
                                    contentDescription = "Enviar TOTP por Bluetooth",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (totp != null) {
                        LinearProgressIndicator(
                            progress = { totp.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (totp.remainingSeconds <= 5) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GeneratorScreen(
    initialConfig: PasswordGeneratorConfig,
    onConfigChanged: (PasswordGeneratorConfig) -> Unit,
    onCopyPassword: (String, String) -> Unit,
    onCreateEntryWithPassword: (String) -> Unit
) {
    val context = LocalContext.current
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Password, 1 = EFF Passphrase
    var config by remember { mutableStateOf(initialConfig) }
    var generated by remember {
        mutableStateOf(VaultCrypto.generatePassword(initialConfig))
    }

    fun regenerate(newConfig: PasswordGeneratorConfig = config, mode: Int = modeIndex) {
        config = newConfig
        onConfigChanged(newConfig)
        generated = if (mode == 0) {
            VaultCrypto.generatePassword(newConfig)
        } else {
            VaultCrypto.generatePassphrase(context, newConfig)
        }
    }

    val strength = remember(generated) { VaultCrypto.evaluatePasswordStrength(generated) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = modeIndex == 0,
                onClick = {
                    modeIndex = 0
                    regenerate(config, 0)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("generator_mode_password")
            ) {
                Text("Contraseña")
            }
            SegmentedButton(
                selected = modeIndex == 1,
                onClick = {
                    modeIndex = 1
                    regenerate(config, 1)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("generator_mode_passphrase")
            ) {
                Text("Passphrase EFF")
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = generated,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("generated_password_text")
                )
                PasswordStrengthIndicator(
                    score = strength.score,
                    label = "${strength.label} · ${strength.entropyBits} bits de entropía"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { regenerate() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("regenerate_password_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Generar")
                    }
                    OutlinedButton(
                        onClick = { onCopyPassword("Contraseña generada", generated) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_generated_password_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar")
                    }
                }
                OutlinedButton(
                    onClick = { onCreateEntryWithPassword(generated) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("use_generated_in_entry_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar en nueva entrada")
                }
            }
        }

        if (modeIndex == 0) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Longitud: ${config.length} caracteres",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = config.length.toFloat(),
                        onValueChange = { regenerate(config.copy(length = it.roundToInt())) },
                        valueRange = 8f..48f
                    )
                    ToggleOptionRow("Mayúsculas (A-Z)", config.useUppercase) {
                        regenerate(config.copy(useUppercase = it))
                    }
                    ToggleOptionRow("Minúsculas (a-z)", config.useLowercase) {
                        regenerate(config.copy(useLowercase = it))
                    }
                    ToggleOptionRow("Números (0-9)", config.useNumbers) {
                        regenerate(config.copy(useNumbers = it))
                    }
                    ToggleOptionRow("Símbolos (!@#$…)", config.useSymbols) {
                        regenerate(config.copy(useSymbols = it))
                    }
                    ToggleOptionRow("Excluir caracteres ambiguos (0O1lI)", config.excludeAmbiguous) {
                        regenerate(config.copy(excludeAmbiguous = it))
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Palabras Diceware (EFF Large Wordlist): ${config.passphraseWords}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = config.passphraseWords.toFloat(),
                        onValueChange = { regenerate(config.copy(passphraseWords = it.roundToInt())) },
                        valueRange = 3f..10f,
                        steps = 6
                    )
                    ToggleOptionRow("Capitalizar palabras", config.passphraseCapitalize) {
                        regenerate(config.copy(passphraseCapitalize = it))
                    }
                    ToggleOptionRow("Incluir número aleatorio", config.passphraseIncludeNumbers) {
                        regenerate(config.copy(passphraseIncludeNumbers = it))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("-", "_", ".", " ").forEach { sep ->
                            OutlinedButton(
                                onClick = { regenerate(config.copy(passphraseSeparator = sep)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (sep == " ") "Esp" else sep)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
