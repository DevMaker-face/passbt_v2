# PassVault-BT (Android)

Gestor de contraseñas **offline-first** en Kotlin y Jetpack Compose que convierte tu dispositivo Android en un teclado **Bluetooth HID** (`BluetoothHidDevice`, API 28+) para enviar credenciales mediante auto-tipo directo en cualquier PC (Windows, Linux, macOS, BIOS/UEFI o VMs) sin instalar software adicional.

## Características Implementadas

- **Bóveda cifrada localmente**: Derivación de clave con `PBKDF2WithHmacSHA256` (600,000 iteraciones) + cifrado autenticado `AES-256-GCM` y verificación SHA-256 almacenada mediante `EncryptedFile` y `Android Keystore`.
- **Teclado Bluetooth HID (`HidKeyboardService`)**: Implementa el descriptor compuesto OpenHID de 161 bytes (Teclado, Ratón y Control Multimedia Consumer) con parser de secuencias de auto-tipo (`{USERNAME}`, `{PASSWORD}`, `{TOTP}`, `{TAB}`, `{ENTER}`, `{ESC}`, `{DELAY:N}`), limitación de tasa (500 ms) y traza de paquetes HID en vivo.
- **Autenticador 2FA (TOTP RFC 6238)**: Decodificador Base32 RFC 4648 integrado con soporte `otpauth://`, contador regresivo en tiempo real, copia segura y auto-tipo directo de códigos TOTP.
- **Generador de Contraseñas y Passphrases EFF**: Generación criptográfica (`SecureRandom`) de contraseñas aleatorias y passphrases Diceware usando `eff_large_wordlist.txt` (2,060 palabras), con medidor de entropía en bits.
- **Modo Coacción (Duress Mode) y Biometría**: Desbloqueo con `BiometricPrompt`, auto-bloqueo por inactividad, limpieza automática del portapapeles y bóveda señuelo separada mediante PIN de coacción.
- **Importación y Exportación (Storage Access Framework)**: Importación de PassVault JSON, Bitwarden JSON, 1Password JSON/1PIF y CSV (KeePass/genérico) y exportación cifrada (`.pvbak`), JSON o CSV sin permisos amplios de almacenamiento.
- **Monitor de Brechas y Auditoría**: Auditoría local de contraseñas débiles/reutilizadas, verificación opcional de filtraciones vía HaveIBeenPwned k-Anonymity (solo prefijo SHA-1 de 5 caracteres) y registro local cifrado de operaciones de auto-tipo.

## Stack Técnico

- **Lenguaje / UI**: Kotlin 2.2 + Jetpack Compose + Material Design 3
- **Build**: Android Gradle Plugin 9.1.1, Gradle 9.3.1, Compile/Target SDK 36, Min SDK 28
- **Seguridad**: `androidx.security:security-crypto`, `androidx.biometric:biometric`, `OkHttp` (k-anonymity HIBP)

## Compilación y Pruebas

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```