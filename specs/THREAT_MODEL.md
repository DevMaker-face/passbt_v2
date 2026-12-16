# PassVault-BT Threat Model (STRIDE + AI-Specific)

Version: 1.0
Based on: BadBluetooth paper (NDSS 2019), PassGAN research, NIST SP 800-63B

---

## Sistema Overview

```
┌─────────────────┐     Bluetooth HID      ┌──────────────────┐
│  Android Phone  │ ◄─────────────────────► │  Target Device   │
│  (PassVault)    │   Keystrokes / Mouse    │  (PC/BIOS/VM)    │
│                 │                         │                  │
│ • Vault enc.    │                         │ • Zero software  │
│ • Argon2id KDF  │                         │ • Native HID     │
│ • XChaCha20 AEAD│                         │ • BIOS/GRUB/OS   │
│ • Biometric auth│                         │                  │
└─────────────────┘                         └──────────────────┘
        ▲
        │ Optional: RFCOMM/BLE GATT/WebSocket
        ▼
┌─────────────────┐
│  Second Phone   │
│  (Sync peer)    │
└─────────────────┘
```

---

## STRIDE Analysis

### S - Spoofing (Suplantación de Identidad)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| S1 | Dispositivo malicioso se hace pasar por PassVault (MAC spoofing) | Alto | Media | Pairing requiere confirmación usuario; solo bonded devices |
| S2 | App maliciosa en Android inyecta HID reports | Alto | Media | `BLUETOOTH_PRIVILEGED` solo para system apps; PassVault registra HID |
| S3 | Ataque "Evil Maid" - dispositivo físico sustituido | Medio | Baja | Verificar fingerprint/dispositivo en app antes de auto-type |
| S4 | WebSocket host receiver suplantado (MITM) | Medio | Media | mDNS + PIN 6 dígitos + constant-time comparison |

### T - Tampering (Manipulación)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| T1 | Modificación vault en reposo (archivo .enc) | Crítico | Baja | XChaCha20-Poly1305 AEAD + BLAKE3 hash verificación |
| T2 | Inyección HID maliciosa durante auto-type | Alto | Media | Rate limit 500ms; user confirmation por operación sensible |
| T3 | Modificación vault en tránsito (sync) | Crítico | Baja | XChaCha20-Poly1305 + sequence numbers + replay protection |
| T4 | Rollback attack (vault version anterior) | Alto | Media | Version number monotónico + hash encadenado |
| T5 | Evil Maid: hardware keylogger en PC objetivo | Crítico | Baja | Auto-tipo = keystrokes directos; no clipboard; fuera de control OS |

### R - Repudiation (Repudio)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| R1 | Usuario niega haber hecho auto-type | Medio | Media | Log local encriptado (timestamp, entry ID, device MAC) |
| R2 | Atacante borra logs de auto-type | Medio | Baja | Logs en vault encriptado; append-only; WAL |

### I - Information Disclosure (Fuga de Información)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| I1 | Extracción master key de memoria (cold boot, DMA) | Crítico | Media | `mlock`/`VirtualLock`; `zeroize` on drop; Secure Enclave/Keystore |
| I2 | Side-channel timing en Argon2id | Medio | Media | Parámetros constantes; memoria-hard; constant-time compare |
| I3 | Fuga via clipboard (malware lee portapapeles) | Alto | Alta | **Nunca usar clipboard**; auto-tipo = keystrokes directos |
| I4 | Brecha HaveIBeenPwned revela passwords | Alto | Alta | Monitor local k-anonymity (solo primeros 5 chars SHA-1) |
| I5 | Exfiltración vault via backup Android (ADB) | Crítico | Media | `allowBackup=false`; `fullBackupContent` excluye vaults |
| I6 | Keylogger en PC captura auto-tipo | Alto | Media | Auto-tipo = keystrokes a nivel OS; fuera de user-space; BIOS/GRUB safe |
| I7 | Bluetooth sniffing (MITM en pairing) | Alto | Baja | SSP (Secure Simple Pairing) + numeric comparison |

### D - Denial of Service (Denegación de Servicio)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| D1 | Jamming Bluetooth (bloquea auto-type) | Medio | Media | Fallback: WebSocket Wi-Fi / cable USB / entry manual |
| D2 | Flood HID reports (crashea PC objetivo) | Alto | Baja | Rate limit 500ms; max 6KRO; OS maneja HID queue |
| D3 | Battery drain (Bluetooth siempre on) | Bajo | Alta | Auto-off después de 30s inactividad; low-energy mode |
| D4 | Corrupt vault file (ransomware) | Crítico | Media | Vault inmutable en backup; versionado; export manual |

### E - Elevation of Privilege (Escalada de Privilegios)

| ID | Threat | Impact | Likelihood | Mitigation |
|----|--------|--------|------------|------------|
| E1 | App maliciosa obtiene `BLUETOOTH_PRIVILEGED` | Crítico | Baja | Solo system apps; Play Store no lo permite |
| E2 | Exploit en `BluetoothHidDevice` API (kernel) | Crítico | Baja | Android 9+ hardening; SELinux enforcing |
| E3 | Biometric bypass (fake fingerprint) | Alto | Media | `BIOMETRIC_STRONG` + device credential fallback |
| E4 | Root en Android (magisk) + memory dump | Crítico | Media | Detectar root (SafetyNet/Play Integrity); warn user |

---

## AI-Specific Threats (2024-2025)

### PassGAN / GAN Password Cracking
| Vector | Research | Mitigation PassVault |
|--------|----------|---------------------|
| PassGAN aprende patrones humanos (0→o, ! al final) | Home Security Heroes 2024: 51% < 1 min, 71% < 1 día | **Argon2id memory-hard** (GPU resistente) + **passphrases 12+ palabras** (entropía real) |
| IA genera passwords probables vs brute force | PassGAN enfoca en "sweet spots" psicológicos | **Generador passphrase Diceware/EFF** (12+ palabras = siglos) |
| Credential stuffing automatizado IA | IA prueba leaks en miles de sitios | **Breach monitor local** (HIBP k-anonymity) + alertas inmediatas |
| Phishing IA (clones perfectos, evade 2FA básico) | IA replica sitios pixel-perfect | **Passkeys (FIDO2)** + **URL matching estricto** + **alias email únicos** |

### AI-Assisted Pentesting
| Herramienta | Capacidad | Defensa |
|-------------|-----------|---------|
| **LLM para fuzzing** | Genera inputs maliciosos para parsers | Input validation estricta; fuzzing CI/CD |
| **IA para reverse engineering** | Analiza binarios, encuentra vulns | Reproducible builds; strip symbols; Rust (memory safe) |
| **IA para social engineering** | Personaliza phishing con datos leaks | Alias email únicos; breach monitor; zero-knowledge |
| **IA para side-channel analysis** | Timing, power, EM analysis | Constant-time crypto; memory-hard KDF; hardware isolation |

---

## Mitigaciones por Capa

### Capa 1: Crypto (Core Rust)
- ✅ Argon2id (m=64MiB, t=3, p=4) — GPU resistente
- ✅ XChaCha20-Poly1305 — nonce misuse resistant, AEAD
- ✅ HKDF-SHA256 — key derivation
- ✅ BLAKE3 — integrity hashing
- ✅ `zeroize` + `mlock` — memory protection
- ✅ Rust — memory safety, no UB

### Capa 2: Almacenamiento (Android)
- ✅ EncryptedFile (AES-256-GCM-HKDF) — file encryption
- ✅ Android Keystore (Hardware-backed) — master key protection
- ✅ `allowBackup=false` — no cloud backup
- ✅ BiometricPrompt (STRONG) — unlock auth
- ✅ SafetyNet/Play Integrity — device attestation

### Capa 3: Bluetooth HID
- ✅ Solo bonded devices + user confirmation
- ✅ Rate limit 500ms/auto-type
- ✅ Session timeout 30s
- ✅ `BLUETOOTH_PRIVILEGED` solo system (PassVault registra HID)
- ✅ Pairing: SSP + numeric comparison

### Capa 4: Sync Protocol
- ✅ XChaCha20-Poly1305 per message
- ✅ HKDF session keys
- ✅ Sequence numbers + replay protection
- ✅ Forward secrecy (ephemeral session keys)

### Capa 5: UX Security
- ✅ Auto-lock 5 min + suspend + screen off
- ✅ Clipboard timeout 30s (nunca usado por auto-tipo)
- ✅ Modo coacción (PIN decoy → vault señuelo)
- ✅ Breach monitor local (HIBP k-anonymity)
- ✅ Alias email integrados (detección tracking/phishing)

---

## Superficies de Ataque Residuales

| Superficie | Riesgo Residual | Aceptación |
|------------|-----------------|------------|
| **Bluetooth stack kernel** | 0-day en BlueZ/Fluoride | Aceptado — mitigado por SELinux + pairing auth |
| **Biometric spoofing** | Fingerprint/face bypass | Aceptado — device credential fallback |
| **Hardware keylogger PC** | Keystrokes capturados en hardware | **No mitigable** — fuera de threat model |
| **Supply chain (Rust crates)** | Malicious dependency | `cargo audit` + `cargo deny` en CI |
| **JNI bridge (Rust→Kotlin)** | Memory corruption | Mínimo JNI; preferir FFI simple |
| **User error (weak master pass)** | Dictionary attack offline | Argon2id + passphrase generator + strength meter |

---

## Plan de Respuesta a Incidentes

| Evento | Detección | Respuesta |
|--------|-----------|-----------|
| Vault hash mismatch on decrypt | App startup | Lock vault; require re-auth; offer restore from backup |
| Breach monitor alert | Background check | Push notification; force password change on next unlock |
| Biometric auth failed 5x | BiometricPrompt | Fallback to device credential; lock 30 min |
| Root detected | SafetyNet/Play Integrity | Warn user; disable auto-type; require re-auth |
| Bluetooth MITM suspected | Connection anomalies | Disconnect; require re-pairing; log event |

---

## Testing de Seguridad (CI/CD)

```yaml
# .github/workflows/security.yml
- cargo audit          # Vulnerabilities in deps
- cargo deny check     # License, bans, sources
- cargo fuzz           # Fuzzing parsers (import, sync)
- cargo clippy -D warnings
- ktlint + detekt      # Kotlin static analysis
- dependency-check     # OWASP (Android)
- mobsfscan            # Mobile security (APK)
- trivy                # Container/base image scan
```

---

## Referencias

1. **BadBluetooth** — Xu et al., NDSS 2019 — Bluetooth profile switching attacks
2. **PassGAN** — Hitaj et al., 2019 / Home Security Heroes 2024 — GAN password cracking
3. **NIST SP 800-63B** — Digital Identity Guidelines (passphrases, Argon2id)
4. **OWASP MASVS** — Mobile App Security Verification Standard
5. **Android BluetoothHidDevice** — API 28+ reference
6. **OpenHID Protocol Spec** — mirza-src/openhid (HID report descriptor)
7. **Authorizer** — tejado/Authorizer (Android HID implementation reference)

---

*Threat model version 1.0 — Revisar cada release mayor*