# PassVault-BT (Android)

Gestor de contraseñas **offline-first** en Kotlin y Jetpack Compose que convierte tu dispositivo Android en un teclado **Bluetooth HID** (`BluetoothHidDevice`, API 28+) para enviar credenciales mediante auto-tipo directo en cualquier PC (Windows, Linux, macOS, BIOS/UEFI o máquinas virtuales) sin instalar software adicional.

📖 **[Leer la Guía Completa con capturas reales de la interfaz →](docs/GUIA_COMPLETA.md)**

<p align="center">
  <img src="docs/images/02_boveda_principal.png" width="220" alt="Bóveda Principal" />
  <img src="docs/images/04b_bluetooth_hid_distribucion_traza.png" width="220" alt="Consola Bluetooth HID y distribuciones de teclado" />
  <img src="docs/images/05_autenticador_2fa.png" width="220" alt="Autenticador 2FA e importación QR" />
</p>

## Características Principales

- **Bóveda cifrada localmente**: Derivación de clave con `PBKDF2WithHmacSHA256` (600,000 iteraciones) + cifrado autenticado `AES-256-GCM` mediante `EncryptedFile` y `Android Keystore`.
- **Teclado Bluetooth HID (`HidKeyboardService`)**: Descriptor compuesto OpenHID de 161 bytes (Teclado, Ratón y Multimedia Consumer `Report ID 3`), selección de distribución de teclado del PC (**Español España**, **Español Latam**, **Inglés US**, **Inglés UK**), parser de secuencias (`{USERNAME}`, `{PASSWORD}`, `{TOTP}`, `{TAB}`, `{ENTER}`, `{ESC}`, `{DELAY:N}`), limitación de tasa (500 ms) y traza OpenHID en vivo.
- **Auto-Tipo con pausas programables**: Soporte de `{DELAY:ms}` (por ejemplo `{USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}` para inicios en dos pasos como **Gmail**) y retardo configurable por tecla (`15–120 ms`).
- **Autenticador 2FA (TOTP RFC 6238) + Importación QR de Google Authenticator**: Escaneo por cámara (`CameraX` + `ML Kit`), lectura desde galería (*Photo Picker*) o enlace `otpauth-migration://` / `otpauth://totp/` con soporte multi-lote y auto-tipo `{TOTP}{ENTER}`.
- **Generador de Contraseñas y Passphrases EFF**: Generación criptográfica (`SecureRandom`) de contraseñas aleatorias y passphrases Diceware usando `eff_large_wordlist.txt` (2,060 palabras), con medidor de entropía en bits.
- **Modo Coacción (Duress Mode) y Biometría**: Desbloqueo con `BiometricPrompt`, auto-bloqueo por inactividad, limpieza automática del portapapeles y bóveda señuelo separada mediante PIN alternativo.
- **Importación y Exportación (Storage Access Framework)**: Importación de PassVault JSON, Bitwarden JSON, 1Password JSON/1PIF y CSV (KeePass/genérico) y exportación cifrada (`.pvbak`), JSON o CSV sin permisos amplios de almacenamiento.
- **Monitor de Brechas y Auditoría**: Auditoría local de contraseñas débiles/reutilizadas, verificación opcional de filtraciones vía HaveIBeenPwned k-Anonymity (solo prefijo SHA-1 de 5 caracteres) y registro local cifrado de operaciones de auto-tipo.

## Documentación

- **[Guía de Usuario Completa (con capturas reales)](docs/GUIA_COMPLETA.md)**: Configuración, emparejamiento Bluetooth HID, distribución de teclado, ejemplo Gmail con `{DELAY:3000}`, importación QR de Google Authenticator y solución de problemas.
- **[Especificación del Protocolo OpenHID](specs/PROTOCOL.md)**
- **[Modelo de Amenazas](specs/THREAT_MODEL.md)**

## Stack Técnico

- **Lenguaje / UI**: Kotlin 2.2 + Jetpack Compose + Material Design 3
- **Build**: Android Gradle Plugin 9.1.1, Gradle 9.3.1, Compile/Target SDK 36, Min SDK 28
- **Seguridad / Visión**: `androidx.security:security-crypto`, `androidx.biometric:biometric`, `CameraX`, `ML Kit Barcode Scanning`, `OkHttp` (k-anonymity HIBP)

## Compilación y Pruebas

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```