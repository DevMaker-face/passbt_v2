package com.passvault.bt.ui.screens

import android.bluetooth.BluetoothProfile
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.passvault.bt.R
import com.passvault.bt.hid.HidConnectionStatus
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.theme.PvWarning
import com.passvault.bt.vault.KeyboardLayout
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BluetoothHidScreen(
    hidStatus: HidConnectionStatus,
    autoTypeDelayMs: Int,
    keyboardLayout: KeyboardLayout,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onInitializeHid: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onDelayChange: (Int) -> Unit,
    onKeyboardLayoutChange: (KeyboardLayout) -> Unit,
    onSendTestText: (String) -> Unit,
    onSendMediaUsage: (Int) -> Unit
) {
    var testInput by remember { mutableStateOf("PassVault-BT HID OK{ENTER}") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        Card(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_bt_hid_guide),
                    contentDescription = "Diagrama de teclado Bluetooth HID hacia PC",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val statusIcon = when {
                        !hidStatus.bluetoothEnabled -> Icons.Filled.BluetoothDisabled
                        hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED -> Icons.Filled.BluetoothConnected
                        hidStatus.isRegistered -> Icons.Filled.BluetoothSearching
                        else -> Icons.Filled.Bluetooth
                    }
                    val statusColor = when {
                        !hidStatus.bluetoothEnabled -> MaterialTheme.colorScheme.error
                        hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED -> PvSuccess
                        hidStatus.isRegistered -> MaterialTheme.colorScheme.primary
                        else -> PvWarning
                    }
                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hidStatus.statusMessage,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Windows · Linux · macOS · BIOS · Sin instalar software en PC",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Setup & Permission Actions
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Control de Perfil Bluetooth HID", style = MaterialTheme.typography.titleMedium)

                if (!hidStatus.bluetoothSupported) {
                    Text(
                        text = "Este dispositivo o emulador no expone adaptador Bluetooth físico. Puedes probar secuencias en modo vista previa HID abajo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PvWarning
                    )
                } else if (!hidStatus.hasPermissions) {
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bt_request_permissions_button")
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Conceder permisos Bluetooth HID")
                    }
                } else if (!hidStatus.bluetoothEnabled) {
                    Button(
                        onClick = onEnableBluetooth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bt_enable_button")
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Activar Bluetooth")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onInitializeHid,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bt_register_hid_button")
                        ) {
                            Icon(Icons.Filled.Keyboard, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (hidStatus.isRegistered) "HID Activo" else "Registrar HID")
                        }
                        OutlinedButton(
                            onClick = onMakeDiscoverable,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bt_discoverable_button")
                        ) {
                            Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Visible (2m)")
                        }
                    }

                    if (hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bt_disconnect_button")
                        ) {
                            Text("Desconectar de ${hidStatus.connectedDeviceName ?: "PC"}")
                        }
                    }
                }
            }
        }

        // Paired Devices List
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Equipos emparejados", style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = onRefreshDevices,
                        modifier = Modifier.testTag("bt_refresh_devices_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualizar dispositivos")
                    }
                }

                if (hidStatus.pairedDevices.isEmpty()) {
                    Text(
                        text = "No hay equipos emparejados. Pulsa 'Visible (2m)' y busca 'PassVault-HID' en tu PC.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    hidStatus.pairedDevices.forEach { dev ->
                        val isThisConnected = hidStatus.connectedDeviceAddress == dev.address &&
                            hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Computer,
                                    contentDescription = null,
                                    tint = if (isThisConnected) PvSuccess else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        dev.address,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (isThisConnected) onDisconnect() else onConnectDevice(dev.address)
                                    },
                                    modifier = Modifier.testTag("bt_connect_${dev.address}")
                                ) {
                                    Text(if (isThisConnected) "Desconectar" else "Conectar")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live HID Test Pad & Timing
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Consola de Auto-Tipo y Teclado HID", style = MaterialTheme.typography.titleMedium)

                Text(
                    text = "Distribución de teclado del PC",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "Bluetooth HID envía códigos físicos de tecla, no texto Unicode. Debe coincidir con el idioma del teclado configurado en tu PC (ej. ES-ES usa AltGr+2 para @).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeyboardLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = keyboardLayout == layout,
                            onClick = { onKeyboardLayoutChange(layout) },
                            label = { Text(layout.label) },
                            modifier = Modifier.testTag("hid_layout_${layout.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = "Retardo entre teclas: ${autoTypeDelayMs} ms",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = autoTypeDelayMs.toFloat(),
                    onValueChange = { onDelayChange(it.roundToInt()) },
                    valueRange = 15f..120f
                )

                OutlinedTextField(
                    value = testInput,
                    onValueChange = { testInput = it },
                    label = { Text("Texto o secuencia ({TAB}, {ENTER}, {DELAY:200})") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hid_test_input")
                )

                Button(
                    onClick = { onSendTestText(testInput) },
                    enabled = testInput.isNotEmpty() && !hidStatus.isAutoTyping,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hid_send_test_button")
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (hidStatus.connectionState == BluetoothProfile.STATE_CONNECTED)
                            "Enviar pulsaciones por Bluetooth"
                        else
                            "Simular secuencia HID (Vista previa)"
                    )
                }

                HorizontalDivider()
                Text("Teclas multimedia Consumer HID (Report ID 3)", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { onSendMediaUsage(0x00EA) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Bajar volumen")
                    }
                    IconButton(onClick = { onSendMediaUsage(0x00E9) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Subir volumen")
                    }
                    IconButton(onClick = { onSendMediaUsage(0x00E2) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Silenciar")
                    }
                    IconButton(onClick = { onSendMediaUsage(0x00CD) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Reproducir o pausar")
                    }
                }

                if (hidStatus.lastReportTrace.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Traza de paquetes HID (OpenHID 9-byte wire)", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            hidStatus.lastReportTrace.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
