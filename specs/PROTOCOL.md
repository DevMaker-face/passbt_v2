# PassVault-BT Protocol Specification

Version: 1.0
Based on: OpenHID Protocol Spec v1.0

---

## 1. Composite HID Report Descriptor (161 bytes)

Identical to OpenHID spec for maximum compatibility.

### Report ID 1: Keyboard (8-byte IN)
```
[modifiers, reserved, k0, k1, k2, k3, k4, k5]
```
- Modifier bits: LCtrl=0x01, LShift=0x02, LAlt=0x04, LGUI=0x08, RCtrl=0x10, RShift=0x20, RAlt=0x40, RGUI=0x80
- 6KRO (6-key rollover)

### Report ID 2: Mouse (5-byte IN)
```
[buttons, dx, dy, vwheel, hwheel]
```
- Relative motion: signed 8-bit (-127 to 127)
- Buttons: Left=0x01, Right=0x02, Middle=0x04, Back=0x08, Forward=0x10

### Report ID 3: Consumer Control (2-byte IN)
```
[usage_low, usage_high]  // little-endian uint16
```
- Volume Up=0x00E9, Volume Down=0x00EA, Mute=0x00E2, Play/Pause=0x00CD

---

## 2. Wire Framing

### Bluetooth Classic (RFCOMM) / BLE GATT / WebSocket

#### Phone → Host (PC/Receiver)
| Frame Type | Prefix | Payload | Total |
|------------|--------|---------|-------|
| Keyboard   | 0x01   | 8 bytes | 9     |
| Mouse      | 0x02   | 5 bytes | 6     |
| Consumer   | 0x03   | 2 bytes | 3     |
| Release All| 0xFF   | —       | 1     |

#### Host → Phone
| Frame Type | Prefix | Payload | Total |
|------------|--------|---------|-------|
| Keyboard LED| 0x81  | 1 byte (LED bitmask) | 2 |

---

## 3. BLE GATT Service (for BLE sync fallback)

Custom 128-bit UUIDs (iOS compatible without MFi):

```
Service:        7a500001-c4b2-4e8a-9f1d-0e4268696401
TX Characteristic (Write):  7a500002-c4b2-4e8a-9f1d-0e4268696401
RX Characteristic (Notify): 7a500003-c4b2-4e8a-9f1d-0e4268696401
```

---

## 4. Sync Protocol (Vault Synchronization)

### Transport Options (in priority order)
1. **RFCOMM** (Bluetooth Classic) — bulk vault sync, ~100 KB/s
2. **BLE GATT** (Bluetooth LE) — bulk vault sync, ~20 KB/s
3. **WebSocket** (Wi-Fi LAN) — host receiver fallback, ~1 MB/s

### Message Types (JSON over transport)

#### Handshake
```json
// Hello (Client → Server)
{
  "type": "hello",
  "device_id": "uuid-v4",
  "device_name": "PassVault-Phone",
  "protocol_version": 1,
  "vault_hash": "blake3-base64",
  "vault_version": 5
}

// HelloAck (Server → Client)
{
  "type": "hello_ack",
  "accepted": true,
  "session_key": "base64-xchacha20-key",
  "reason": null
}
```

#### Vault Sync (Push)
```json
// VaultInfo
{
  "type": "vault_info",
  "version": 1,
  "entry_count": 150,
  "size_bytes": 45000,
  "hash": "blake3-base64"
}

// VaultChunk (16KB chunks)
{
  "type": "vault_chunk",
  "chunk_index": 0,
  "total_chunks": 3,
  "data": "base64-encrypted-chunk",
  "hash": "blake3-base64"
}

// VaultChunkAck
{
  "type": "vault_chunk_ack",
  "chunk_index": 0,
  "success": true
}

// VaultComplete
{
  "type": "vault_complete",
  "success": true,
  "final_hash": "blake3-base64"
}
```

#### Incremental Sync (Delta)
```json
// DeltaRequest
{
  "type": "delta_request",
  "since_version": 5
}

// DeltaResponse
{
  "type": "delta_response",
  "added": [{"entry": {...}, "version": 6}],
  "modified": [{"entry": {...}, "version": 7}],
  "deleted": ["uuid-1", "uuid-2"],
  "new_version": 7
}
```

#### Real-time HID Injection
```json
// HidKeyboard (sent immediately on auto-type)
{
  "type": "hid_keyboard",
  "report": [0x01, 0x00, 0x00, 0x06, 0x00, 0x00, 0x00, 0x00, 0x00]
}

// HidMouse
{
  "type": "hid_mouse",
  "report": [0x02, 0x01, 0x0A, 0xFB, 0x00, 0x00]
}

// HidConsumer
{
  "type": "hid_consumer",
  "report": [0x03, 0xE9, 0x00]
}
```

#### Control
```json
{"type": "ping"}
{"type": "pong"}
{"type": "disconnect", "reason": "user_logout"}
{"type": "error", "code": 4001, "message": "invalid_session"}
```

---

## 5. Session Crypto

### Key Derivation
```
master_key = Argon2id(password, salt, m=64MiB, t=3, p=4)
session_key = HKDF-SHA256(master_key, "passvault-sync-v1", device_id)
```

### Encryption (per message/chunk)
```
nonce = random(24 bytes)
ciphertext = XChaCha20-Poly1305(session_key, nonce, plaintext)
wire = nonce || ciphertext
```

### Integrity
```
plaintext_hash = BLAKE3(plaintext)
stored with encrypted vault for verification on decrypt
```

---

## 6. Auto-Type Sequence Protocol

### Placeholders
| Placeholder | Expands To |
|-------------|------------|
| `{USERNAME}` / `{USER}` | Entry username |
| `{PASSWORD}` / `{PASS}` | Entry password |
| `{TOTP}` | Current TOTP code (RFC 6238) |
| `{TAB}` | Tab key (0x2B) |
| `{ENTER}` / `{RETURN}` | Enter key (0x28) |
| `{ESC}` / `{ESCAPE}` | Escape (0x29) |
| `{SPACE}` | Space (0x2C) |
| `{DELAY}` | 100ms delay |
| `{DELAY:N}` | N ms delay |

### Default Sequence
```
{USERNAME}{TAB}{PASSWORD}{ENTER}
```

### TOTP Generation (RFC 6238)
```
algorithm: HMAC-SHA1 (default), HMAC-SHA256, HMAC-SHA512
digits: 6 (default) or 8
period: 30 seconds (default)
secret: base32-encoded (stored in entry.totp_secret)
```

---

## 7. Test Vectors

### Keyboard: Ctrl+C
- Modifiers: 0x01 (LCtrl)
- Key: 0x06 (C)
- Wire: `01 01 00 06 00 00 00 00 00`

### Keyboard: Release All
- Wire: `FF`

### Mouse: Move dx=+10, dy=-5, Left button
- Buttons: 0x01
- dx: 0x0A, dy: 0xFB
- Wire: `02 01 0A FB 00 00`

### Consumer: Volume Up (0x00E9)
- Wire: `03 E9 00`

---

## 8. Compatibility Matrix

| Platform | HID Transport | Status |
|----------|---------------|--------|
| Windows 10/11 | Bluetooth Classic HID | ✅ Native |
| Linux (BlueZ) | Bluetooth Classic HID | ✅ Native |
| macOS | Bluetooth Classic HID | ✅ Native |
| iOS | N/A (blocked) | ⚠️ Host Receiver / ESP32 |
| Android (source) | BluetoothHidDevice API | ✅ API 28+ |
| BIOS/UEFI | Bluetooth Classic HID | ✅ Pre-OS |
| VMs (VirtualBox/VMware) | Bluetooth passthrough | ✅ With USB BT adapter |
| KVM switches | Bluetooth Classic HID | ✅ Native |

---

## 9. Security Considerations

1. **Pairing**: Only pre-bonded devices accepted; user confirmation required
2. **Rate Limiting**: Max 1 auto-type per 500ms
3. **Session Timeout**: Auto-disconnect after 30s inactivity
4. **Replay Protection**: Sequence numbers in sync protocol
5. **Forward Secrecy**: Session keys derived per-connection
6. **Audit Log**: Local encrypted log of all auto-type operations

---

*Spec version 1.0 — Compatible with OpenHID v1.0*