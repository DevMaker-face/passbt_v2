package com.passvault.bt.hid

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.passvault.bt.MainActivity
import com.passvault.bt.PassVaultApplication
import com.passvault.bt.R
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.KeyboardLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

data class PairedDeviceInfo(
    val name: String,
    val address: String,
    val bondState: Int
)

data class HidConnectionStatus(
    val bluetoothSupported: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val isRegistered: Boolean = false,
    val connectionState: Int = BluetoothProfile.STATE_DISCONNECTED,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val pairedDevices: List<PairedDeviceInfo> = emptyList(),
    val isAutoTyping: Boolean = false,
    val lastReportTrace: List<String> = emptyList(),
    val statusMessage: String = "Desconectado"
)

class HidKeyboardService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 4101
        private const val MIN_AUTOTYPE_INTERVAL_MS = 500L

        fun requiredBluetoothPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE
                )
            } else {
                arrayOf(
                    Manifest.permission.BLUETOOTH,
                    Manifest.permission.BLUETOOTH_ADMIN,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            }

        fun hasAllBluetoothPermissions(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }

    inner class HidKeyboardBinder : Binder() {
        fun getService(): HidKeyboardService = this@HidKeyboardService
    }

    private val binder = HidKeyboardBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = Executors.newSingleThreadExecutor()

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var activeDevice: BluetoothDevice? = null
    private var autoTypeDelayMs: Long = 35L
    private var keyboardLayout: KeyboardLayout = KeyboardLayout.ES_ES
    private var lastAutoTypeTimestamp: Long = 0L

    private val _status = MutableStateFlow(HidConnectionStatus())
    val status: StateFlow<HidConnectionStatus> = _status.asStateFlow()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = proxy as? BluetoothHidDevice
                registerHidProfile()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                activeDevice = null
                _status.value = _status.value.copy(
                    isRegistered = false,
                    connectionState = BluetoothProfile.STATE_DISCONNECTED,
                    connectedDeviceName = null,
                    connectedDeviceAddress = null,
                    statusMessage = "Perfil HID desconectado"
                )
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            super.onAppStatusChanged(pluggedDevice, registered)
            _status.value = _status.value.copy(
                isRegistered = registered,
                statusMessage = if (registered) {
                    "Registrado como PassVault-HID"
                } else {
                    "Perfil HID no registrado"
                }
            )
            refreshBluetoothSnapshot()
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            super.onConnectionStateChanged(device, state)
            val hasPerm = hasAllBluetoothPermissions(this@HidKeyboardService)
            val devName = if (hasPerm) runCatching { device.name }.getOrNull() else null
            activeDevice = if (state == BluetoothProfile.STATE_CONNECTED) device else null

            if (state == BluetoothProfile.STATE_CONNECTED) {
                promoteToForeground()
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            }

            _status.value = _status.value.copy(
                connectionState = state,
                connectedDeviceName = if (state == BluetoothProfile.STATE_CONNECTED) devName ?: device.address else null,
                connectedDeviceAddress = if (state == BluetoothProfile.STATE_CONNECTED) device.address else null,
                statusMessage = when (state) {
                    BluetoothProfile.STATE_CONNECTED -> "Conectado a ${devName ?: device.address}"
                    BluetoothProfile.STATE_CONNECTING -> "Conectando con ${devName ?: device.address}…"
                    BluetoothProfile.STATE_DISCONNECTING -> "Desconectando…"
                    else -> "Listo para emparejar o conectar"
                }
            )
            refreshBluetoothSnapshot()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = manager?.adapter
        refreshBluetoothSnapshot()
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onDestroy() {
        unregisterHidProfile()
        serviceScope.cancel()
        executor.shutdown()
        super.onDestroy()
    }

    fun setAutoTypeDelayMs(delayMs: Long) {
        autoTypeDelayMs = delayMs.coerceIn(10L, 250L)
    }

    fun setKeyboardLayout(layout: KeyboardLayout) {
        keyboardLayout = layout
    }

    @SuppressLint("MissingPermission")
    fun refreshBluetoothSnapshot() {
        val adapter = bluetoothAdapter
        val hasPerm = hasAllBluetoothPermissions(this)
        val enabled = adapter?.isEnabled == true
        val paired = if (adapter != null && enabled && hasPerm) {
            runCatching {
                adapter.bondedDevices.map { dev ->
                    PairedDeviceInfo(
                        name = dev.name ?: "Dispositivo Bluetooth",
                        address = dev.address,
                        bondState = dev.bondState
                    )
                }.sortedBy { it.name }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        _status.value = _status.value.copy(
            bluetoothSupported = adapter != null,
            bluetoothEnabled = enabled,
            hasPermissions = hasPerm,
            pairedDevices = paired,
            statusMessage = when {
                adapter == null -> "Bluetooth no disponible en este dispositivo"
                !hasPerm -> "Permisos Bluetooth requeridos para teclado HID"
                !enabled -> "Bluetooth desactivado"
                _status.value.connectionState == BluetoothProfile.STATE_CONNECTED ->
                    "Conectado a ${_status.value.connectedDeviceName ?: "PC"}"
                _status.value.isRegistered -> "Teclado PassVault-HID listo"
                else -> "Bluetooth activo • Toca para registrar HID"
            }
        )
    }

    fun initializeHidProfile() {
        refreshBluetoothSnapshot()
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !hasAllBluetoothPermissions(this)) return

        if (hidDevice == null) {
            adapter.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
        } else if (!_status.value.isRegistered) {
            registerHidProfile()
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerHidProfile() {
        val hid = hidDevice ?: return
        if (!hasAllBluetoothPermissions(this)) return

        val sdp = BluetoothHidDeviceAppSdpSettings(
            "PassVault-HID",
            "PassVault Bluetooth Keyboard",
            "PassVault-BT",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptors.COMPOSITE_REPORT_DESCRIPTOR
        )

        runCatching {
            hid.registerApp(sdp, null, null, executor, hidCallback)
        }.onFailure { err ->
            _status.value = _status.value.copy(
                statusMessage = "Error registrando HID: ${err.localizedMessage}"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun unregisterHidProfile() {
        val hid = hidDevice ?: return
        if (hasAllBluetoothPermissions(this) && _status.value.isRegistered) {
            runCatching { hid.unregisterApp() }
        }
        bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        hidDevice = null
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String): Boolean {
        val hid = hidDevice ?: return false
        val adapter = bluetoothAdapter ?: return false
        if (!hasAllBluetoothPermissions(this)) return false
        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return false
        return runCatching { hid.connect(device) }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun disconnect(): Boolean {
        val hid = hidDevice ?: return false
        val device = activeDevice ?: return false
        if (!hasAllBluetoothPermissions(this)) return false
        return runCatching { hid.disconnect(device) }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun makeDiscoverable(): Boolean {
        if (!hasAllBluetoothPermissions(this)) return false
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendAutoType(
        entry: Entry,
        sequenceOverride: String? = null,
        allowDryRunPreview: Boolean = true,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val now = System.currentTimeMillis()
        if (now - lastAutoTypeTimestamp < MIN_AUTOTYPE_INTERVAL_MS) {
            onComplete(false, "Espera 500ms entre envíos de auto-tipo")
            return
        }
        lastAutoTypeTimestamp = now

        val seq = sequenceOverride
            ?: entry.autoTypeSequence
            ?: Entry.defaultSequenceFor(entry.entryType)
            ?: "{USERNAME}{TAB}{PASSWORD}{ENTER}"

        val steps = AutoTypeParser.parse(seq, entry)
        val isBtConnected = _status.value.connectionState == BluetoothProfile.STATE_CONNECTED &&
            activeDevice != null && hidDevice != null

        if (!isBtConnected && !allowDryRunPreview) {
            onComplete(false, "No hay PC conectada por Bluetooth HID")
            return
        }

        serviceScope.launch {
            _status.value = _status.value.copy(isAutoTyping = true)
            val activeLayout = keyboardLayout
            val trace = mutableListOf("LAYOUT: ${activeLayout.label}")
            var sentFrames = 0

            for (step in steps) {
                when (step) {
                    is AutoTypeStep.TypeText -> {
                        trace += "TXT: ${step.maskedLabel}"
                        for (ch in step.text) {
                            val keyEvents = HidKeyboardMapper.charToHidSequence(ch, activeLayout)
                            if (keyEvents.isEmpty()) continue
                            for ((mods, usage) in keyEvents) {
                                val down = HidKeyboardMapper.buildPayload(mods, usage)
                                val up = HidKeyboardMapper.emptyPayload()
                                if (isBtConnected) {
                                    sendKeyboardPayload(down)
                                    delay(autoTypeDelayMs)
                                    sendKeyboardPayload(up)
                                    delay(autoTypeDelayMs)
                                } else {
                                    sentFrames++
                                }
                                if (trace.size < 24) {
                                    trace += "HID [01 %02X 00 %02X 00 00 00 00 00]".format(mods, usage)
                                }
                            }
                        }
                    }
                    is AutoTypeStep.PressSpecialKey -> {
                        trace += "KEY: {${step.key.name}}"
                        val down = HidKeyboardMapper.buildPayload(HidModifiers.NONE, step.key.usageId)
                        val up = HidKeyboardMapper.emptyPayload()
                        if (isBtConnected) {
                            sendKeyboardPayload(down)
                            delay(autoTypeDelayMs)
                            sendKeyboardPayload(up)
                            delay(autoTypeDelayMs)
                        } else {
                            sentFrames++
                        }
                        if (trace.size < 24) {
                            trace += "HID [01 00 00 %02X 00 00 00 00 00]".format(step.key.usageId)
                        }
                    }
                    is AutoTypeStep.Delay -> {
                        trace += "WAIT: ${step.millis}ms"
                        delay(step.millis)
                    }
                }
            }

            val summary = if (isBtConnected) {
                "Auto-tipo enviado por Bluetooth HID (${entry.title})"
            } else {
                "Vista previa HID generada (${steps.size} pasos) — conecta un PC por Bluetooth para escribir en vivo"
            }

            _status.value = _status.value.copy(
                isAutoTyping = false,
                lastReportTrace = trace
            )
            onComplete(isBtConnected, summary)
        }
    }

    fun sendCustomTextOrKey(text: String) {
        val dummy = Entry(title = "Manual", username = text)
        sendAutoType(dummy, sequenceOverride = text, allowDryRunPreview = true)
    }

    fun sendConsumerMediaKey(usageCode: Int) {
        val hid = hidDevice ?: return
        val device = activeDevice ?: return
        if (!hasAllBluetoothPermissions(this)) return

        serviceScope.launch {
            val press = byteArrayOf((usageCode and 0xFF).toByte(), ((usageCode shr 8) and 0xFF).toByte())
            val release = byteArrayOf(0x00, 0x00)
            sendReportSafely(hid, device, HidDescriptors.REPORT_ID_CONSUMER, press)
            delay(40L)
            sendReportSafely(hid, device, HidDescriptors.REPORT_ID_CONSUMER, release)
        }
    }

    private fun sendKeyboardPayload(payload: ByteArray) {
        val hid = hidDevice ?: return
        val device = activeDevice ?: return
        sendReportSafely(hid, device, HidDescriptors.REPORT_ID_KEYBOARD, payload)
    }

    @SuppressLint("MissingPermission")
    private fun sendReportSafely(
        hid: BluetoothHidDevice,
        device: BluetoothDevice,
        reportId: Int,
        payload: ByteArray
    ) {
        if (!hasAllBluetoothPermissions(this)) return
        runCatching { hid.sendReport(device, reportId, payload) }
    }

    private fun promoteToForeground() {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(
            this,
            PassVaultApplication.HID_NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.hid_notification_title))
            .setContentText(getString(R.string.hid_notification_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
