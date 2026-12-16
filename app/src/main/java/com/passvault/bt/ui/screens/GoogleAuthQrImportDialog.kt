package com.passvault.bt.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.theme.PvWarning
import com.passvault.bt.vault.OtpAuthMigrationDecoder
import com.passvault.bt.vault.ParsedOtpAccount
import java.util.Locale

@Composable
fun GoogleAuthQrImportDialog(
    existingSecrets: Set<String>,
    onDismiss: () -> Unit,
    onConfirmImport: (List<ParsedOtpAccount>) -> Unit
) {
    val context = LocalContext.current

    var showCameraScanner by remember { mutableStateOf(false) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusInfo by remember { mutableStateOf<String?>(null) }
    var manualUri by remember { mutableStateOf("") }

    val accumulatedAccounts = remember { mutableStateListOf<ParsedOtpAccount>() }
    val selectedSecrets = remember { mutableStateListOf<String>() }
    var scannedBatchIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var expectedBatchSize by remember { mutableStateOf(1) }

    fun normalizeSecret(secret: String): String =
        secret.uppercase(Locale.US).replace("=", "").replace(" ", "").replace("-", "").trim()

    fun processDecodedQrText(rawText: String) {
        OtpAuthMigrationDecoder.parseQrContent(rawText)
            .onSuccess { preview ->
                errorMessage = null
                var addedToQueue = 0
                for (acc in preview.accounts) {
                    val norm = normalizeSecret(acc.secretBase32)
                    if (accumulatedAccounts.none { normalizeSecret(it.secretBase32) == norm }) {
                        accumulatedAccounts += acc
                        if (norm !in existingSecrets) {
                            selectedSecrets += norm
                        }
                        addedToQueue++
                    }
                }
                expectedBatchSize = maxOf(expectedBatchSize, preview.batchSize)
                scannedBatchIndices = scannedBatchIndices + (preview.batchIndex + 1)

                val batchMsg = if (preview.batchSize > 1) {
                    "Lote ${preview.batchIndex + 1} de ${preview.batchSize} escaneado. "
                } else {
                    ""
                }
                val hotpMsg = if (preview.skippedHotpCount > 0) {
                    "(${preview.skippedHotpCount} cuenta HOTP omitida). "
                } else {
                    ""
                }
                statusInfo = "${batchMsg}${hotpMsg}Detectadas ${accumulatedAccounts.size} cuentas (${addedToQueue} nuevas en esta lectura)."
                showCameraScanner = false
            }
            .onFailure { err ->
                errorMessage = err.localizedMessage ?: "QR no compatible con Google Authenticator"
                showCameraScanner = false
            }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            errorMessage = null
            showCameraScanner = true
        } else {
            errorMessage = "Permiso de cámara denegado. Puedes concederlo en Ajustes o usar 'Elegir captura/imagen'."
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProcessingImage = true
        errorMessage = null
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            val scanner = BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                    .build()
            )
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    isProcessingImage = false
                    val candidate = barcodes
                        .mapNotNull { it.rawValue }
                        .firstOrNull {
                            it.startsWith("otpauth-migration://", ignoreCase = true) ||
                                it.startsWith("otpauth://", ignoreCase = true)
                        } ?: barcodes.firstOrNull()?.rawValue

                    if (candidate.isNullOrBlank()) {
                        errorMessage = "No se detectó ningún código QR válido en la imagen seleccionada."
                    } else {
                        processDecodedQrText(candidate)
                    }
                }
                .addOnFailureListener { err ->
                    isProcessingImage = false
                    errorMessage = "No se pudo leer el QR de la imagen: ${err.localizedMessage}"
                }
                .addOnCompleteListener {
                    runCatching { scanner.close() }
                }
        }.onFailure { err ->
            isProcessingImage = false
            errorMessage = "Error abriendo imagen: ${err.localizedMessage}"
        }
    }

    if (showCameraScanner) {
        QrCameraScannerDialog(
            onDismiss = { showCameraScanner = false },
            onQrScanned = { raw -> processDecodedQrText(raw) },
            onError = { err ->
                showCameraScanner = false
                errorMessage = err
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar desde Google Authenticator") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "En Google Authenticator ve a Menú → Transferir cuentas → Exportar cuentas. Escanea el QR con la cámara o elige una captura.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                errorMessage = null
                                showCameraScanner = true
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_scan_camera_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Cámara")
                    }

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessingImage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_pick_image_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Imagen")
                    }
                }

                if (isProcessingImage) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Analizando QR de la imagen…", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (accumulatedAccounts.isEmpty()) {
                    OutlinedTextField(
                        value = manualUri,
                        onValueChange = { manualUri = it },
                        label = { Text("O pega enlace otpauth-migration://") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_manual_uri_input")
                    )
                    if (manualUri.isNotBlank()) {
                        OutlinedButton(
                            onClick = { processDecodedQrText(manualUri) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_parse_manual_button")
                        ) {
                            Text("Analizar enlace")
                        }
                    }
                }

                statusInfo?.let { info ->
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = PvSuccess
                    )
                }

                if (expectedBatchSize > 1 && scannedBatchIndices.size < expectedBatchSize) {
                    Text(
                        text = "Faltan QR por escanear (${scannedBatchIndices.size}/$expectedBatchSize lotes). Pulsa Cámara o Imagen para sumar el siguiente QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PvWarning
                    )
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (accumulatedAccounts.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Cuentas detectadas (${accumulatedAccounts.size})",
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(accumulatedAccounts, key = { it.secretBase32 }) { acc ->
                            val norm = normalizeSecret(acc.secretBase32)
                            val alreadyExists = norm in existingSecrets
                            val checked = norm in selectedSecrets
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !alreadyExists,
                                        onCheckedChange = { isChecked ->
                                            if (isChecked) {
                                                if (norm !in selectedSecrets) selectedSecrets += norm
                                            } else {
                                                selectedSecrets.remove(norm)
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = acc.title,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        val detail = buildString {
                                            acc.username?.let { append(it).append(" · ") }
                                            append("${acc.digits} dígitos · ${acc.algorithm}")
                                            if (alreadyExists) append(" · Ya en bóveda")
                                        }
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (alreadyExists) PvWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!alreadyExists && checked) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = PvSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val toImport = accumulatedAccounts.filter { normalizeSecret(it.secretBase32) in selectedSecrets }
            Button(
                onClick = { onConfirmImport(toImport) },
                enabled = toImport.isNotEmpty(),
                modifier = Modifier.testTag("qr_confirm_import_button")
            ) {
                Text(
                    if (toImport.isEmpty()) "Importar"
                    else "Importar (${toImport.size})"
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("qr_cancel_import_button")
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun QrCameraScannerDialog(
    onDismiss: () -> Unit,
    onQrScanned: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var torchEnabled by remember { mutableStateOf(false) }
    var consumed by remember { mutableStateOf(false) }

    val barcodeScanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    DisposableEffect(lifecycleOwner, cameraController) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        cameraController.setImageAnalysisAnalyzer(
            mainExecutor,
            MlKitAnalyzer(
                listOf(barcodeScanner),
                CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                mainExecutor
            ) { result ->
                if (consumed) return@MlKitAnalyzer
                val throwable = result.getThrowable(barcodeScanner)
                if (throwable != null) {
                    consumed = true
                    onError("Error de cámara/ML Kit: ${throwable.localizedMessage}")
                    return@MlKitAnalyzer
                }
                val qr = result.getValue(barcodeScanner)
                    ?.firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (!qr.isNullOrBlank()) {
                    consumed = true
                    onQrScanned(qr)
                }
            }
        )
        runCatching {
            cameraController.bindToLifecycle(lifecycleOwner)
        }.onFailure { err ->
            onError("No se pudo iniciar la cámara: ${err.localizedMessage}")
        }

        onDispose {
            runCatching {
                cameraController.clearImageAnalysisAnalyzer()
                cameraController.unbind()
                barcodeScanner.close()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Apunta al QR de exportación", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = {
                                torchEnabled = !torchEnabled
                                runCatching { cameraController.enableTorch(torchEnabled) }
                            }
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                contentDescription = "Alternar linterna"
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar escáner")
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                controller = cameraController
                            }
                        },
                        modifier = Modifier
                            .matchParentSize()
                            .testTag("qr_camera_preview")
                    )

                    Surface(
                        color = androidx.compose.ui.graphics.Color.Transparent,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(210.dp)
                    ) {}
                }

                Text(
                    text = "Compatible con QR de Google Authenticator (otpauth-migration://) y códigos QR TOTP estándar (otpauth://).",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
