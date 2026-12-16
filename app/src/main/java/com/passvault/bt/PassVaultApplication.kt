package com.passvault.bt

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.security.crypto.MasterKey
import java.io.File

class PassVaultApplication : Application() {

    companion object {
        const val HID_NOTIFICATION_CHANNEL_ID = "passvault_hid_channel"

        @Volatile
        private var instance: PassVaultApplication? = null

        fun getInstance(): PassVaultApplication =
            instance ?: throw IllegalStateException("PassVaultApplication not initialized")
    }

    @Volatile
    private var storageMasterKey: MasterKey? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                HID_NOTIFICATION_CHANNEL_ID,
                getString(R.string.hid_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.hid_notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun getStorageMasterKey(): MasterKey {
        return storageMasterKey ?: synchronized(this) {
            storageMasterKey ?: MasterKey.Builder(this)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
                .also { storageMasterKey = it }
        }
    }

    fun isBiometricAvailable(): Boolean {
        val biometricManager = BiometricManager.from(this)
        val result = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun getVaultFile(vaultId: String): File = File(filesDir, "vault_$vaultId.enc")
    fun getDuressVaultFile(): File = File(filesDir, "duress_vault.enc")
}
