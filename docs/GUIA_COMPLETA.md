# Guía Completa de PassVault-BT

> Gestor de contraseñas **offline-first** y autenticador 2FA para Android que convierte tu teléfono en un teclado **Bluetooth HID** (`BluetoothHidDevice`, Android 9+) capaz de escribir usuarios, contraseñas y códigos TOTP en cualquier PC (Windows, Linux, macOS, BIOS/UEFI o máquinas virtuales) **sin instalar ningún programa en el ordenador**.

---

## Tabla de Contenidos

1. [Arquitectura y Seguridad](#1-arquitectura-y-seguridad)
2. [Creación, Desbloqueo e Importación Inicial](#2-creación-desbloqueo-e-importación-inicial)
3. [Gestión de la Bóveda y Tipos de Entrada](#3-gestión-de-la-bóveda-y-tipos-de-entrada)
4. [Configuración y Emparejamiento Bluetooth HID](#4-configuración-y-emparejamiento-bluetooth-hid)
5. [Distribución de Teclado del PC (Símbolos como `@`, `/`, `"`)](#5-distribución-de-teclado-del-pc)
6. [Auto-Tipo y Tiempos con `{DELAY:ms}` (Ejemplo Gmail y Avanzados)](#6-auto-tipo-y-tiempos-con-delayms)
7. [Autenticador 2FA e Importación QR desde Google Authenticator](#7-autenticador-2fa-e-importación-qr-desde-google-authenticator)
8. [Generador de Contraseñas y Passphrases EFF](#8-generador-de-contraseñas-y-passphrases-eff)
9. [Monitor de Brechas, Modo Coacción, Backups SAF, Sync y Auditoría](#9-monitor-de-brechas-modo-coacción-backups-saf-sync-y-auditoría)
10. [Solución de Problemas Frecuentes](#10-solución-de-problemas-frecuentes)

---

## 1. Arquitectura y Seguridad

PassVault-BT almacena toda tu bóveda localmente de forma cifrada, sin servidores ni cuentas en la nube:

- **Derivación de clave**: `PBKDF2WithHmacSHA256` con **600,000 iteraciones** y *salt* aleatorio de 256 bits por bóveda.
- **Cifrado autenticado**: `AES-256-GCM` (`NoPadding`, IV único de 96 bits en cada guardado) almacenado en almacenamiento privado mediante `EncryptedFile` (`Android Keystore`).
- **Protección en pantalla y memoria**:
  - `FLAG_SECURE` habilitado para bloquear capturas de pantalla y ocultamiento en el selector de apps recientes.
  - Limpieza explícita de claves en memoria (`VaultCrypto.wipe`) al bloquear la bóveda.
  - Portapapeles marcado como sensible en Android 13+ (`android.content.extra.IS_SENSITIVE`) con borrado automático configurable.
- **Emulación física de teclado**: Implementa un descriptor compuesto **OpenHID de 161 bytes** con tres canales:
  - `Report ID 1`: Teclado estándar de 8 bytes (modificadores + hasta 6 teclas simultáneas).
  - `Report ID 2`: Ratón HID.
  - `Report ID 3`: Control multimedia Consumer (volumen, silencio, reproducción/pausa).

---

## 2. Creación, Desbloqueo e Importación Inicial

Al abrir la app por primera vez aparecerá la pantalla de creación de bóveda:

<p align="center">
  <img src="images/01_onboarding_crear_boveda.png" width="320" alt="Pantalla inicial de creación de bóveda en PassVault-BT" />
</p>

### Cómo crear tu bóveda paso a paso

1. **Nombre de la bóveda**: Asigna un identificador (por ejemplo `Mi Bóveda` o `Bóveda Principal`).
2. **Contraseña maestra (mínimo 8 caracteres)**:
   - Puedes escribir tu propia clave o pulsar el botón de **varita mágica (✨)** para generar automáticamente una frase maestra **Diceware (EFF)** fácil de memorizar y de alta entropía.
   - Verifica el indicador visual de **Fortaleza** y los bits de entropía debajo del campo.
3. **Confirmar contraseña maestra**: Repite la misma clave.
4. **Elige una opción**:
   - **Crear bóveda cifrada**: Crea una bóveda vacía lista para añadir entradas.
   - **Crear e importar (1Password, Bitwarden, CSV)**: Permite crear la bóveda e importar tus cuentas inmediatamente desde:
     - **PassVault JSON** (`.json`)
     - **Bitwarden JSON** (`.json`, conserva carpetas, favoritos, etiquetas, tarjetas, identidades y TOTP)
     - **1Password JSON / 1PIF** (`.json`, `.1pif`)
     - **CSV (KeePass / Genérico)** (`.csv`, soporta columnas `title`, `username`, `password`, `url`, `notes`, `totp`, `tags`, `group`, `type`)

### Desbloqueo

- Una vez creada, podrás desbloquearla con tu **contraseña maestra** o mediante **desbloqueo biométrico** (huella/rostro vía `BiometricPrompt`, activable en *Ajustes*).
- Si configuraste un **PIN de Coacción**, al introducir ese PIN alternativo se abrirá una **bóveda señuelo independiente**, manteniendo oculta tu bóveda real.

---

## 3. Gestión de la Bóveda y Tipos de Entrada

<p align="center">
  <img src="images/02_boveda_principal.png" width="320" alt="Pantalla principal de la bóveda con filtros, carpetas y accesos rápidos" />
</p>

### Controles principales

- **Barra superior**: Muestra el nombre de la bóveda, cuenta regresiva de limpieza de portapapeles (cuando copias un secreto), el indicador de estado **BT / Listo / HID** (acceso directo a la pestaña HID) y el botón de **bloqueo inmediato (🔒)**.
- **Búsqueda instantánea**: Filtra en tiempo real por título, usuario/email, URL, notas o etiquetas.
- **Filtros por categoría**: `Todas`, `Favoritas`, `Logins`, `2FA`, `Tarjetas`, `Notas` y `SSH / Passkeys`.
- **Carpetas / Grupos**: Organiza entradas tocando `+ Carpeta` o filtrando por carpeta existente.
- **Tarjeta de entrada**:
  - Toca la tarjeta para abrir la **hoja de detalle** (copiar campos, ver TOTP en vivo, editar o eliminar).
  - Toca la **estrella (★)** para marcar o desmarcar como favorita.
  - Toca el **botón amarillo de teclado (⌨️)** para lanzar el **Auto-Tipo Bluetooth** directo hacia el PC conectado.

### Tipos de entrada soportados (8 tipos)

| Tipo | Campos especializados | Secuencia Auto-Tipo por defecto |
| :--- | :--- | :--- |
| **Login** | Usuario, contraseña, URL, secreto TOTP, secuencia HID | `{USERNAME}{TAB}{PASSWORD}{ENTER}` |
| **2FA TOTP** | Usuario, secreto TOTP (Base32 u `otpauth://`) | `{TOTP}{ENTER}` |
| **Tarjeta** | Titular, número, vencimiento (`MM/AA`), CVV, marca | `{USERNAME}` |
| **Identidad** | Nombre, apellidos, email, teléfono, dirección | `{USERNAME}{TAB}{PASSWORD}{ENTER}` |
| **Nota segura** | Título, carpeta, etiquetas, notas cifradas | Desactivado (opcional) |
| **Clave SSH** | Usuario, contraseña, clave pública/privada SSH | `{USERNAME}{TAB}{PASSWORD}{ENTER}` |
| **Passkey** | Relying Party ID (ej. `github.com`), Credential ID | `{USERNAME}{TAB}{PASSWORD}{ENTER}` |
| **Personalizado** | Campos libres y secuencia personalizada | `{USERNAME}{TAB}{PASSWORD}{ENTER}` |

---

## 4. Configuración y Emparejamiento Bluetooth HID

<p align="center">
  <img src="images/04_bluetooth_hid_consola.png" width="320" alt="Control de perfil Bluetooth HID y lista de equipos emparejados" />
</p>

### Requisitos previos

- **Android 9 (API 28) o superior** con adaptador Bluetooth compatible con el perfil `BluetoothHidDevice`.
- Permisos Bluetooth en Android 12+: `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` y `BLUETOOTH_ADVERTISE`. (En Android 9–11: `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_COARSE_LOCATION`).

### Paso 1: Activar y registrar el perfil HID en el teléfono

1. Abre la pestaña **HID** en la barra inferior.
2. Si aparece **Conceder permisos Bluetooth HID**, tócalo y acepta los permisos.
3. Si Bluetooth está apagado, pulsa **Activar Bluetooth**.
4. Pulsa **Registrar HID**: verás que el botón cambia a **HID Activo** y el encabezado muestra `Teclado PassVault-HID listo`.

### Paso 2: Emparejar por primera vez con tu PC

1. Pulsa **Visible (2m)** para hacer tu teléfono detectable durante 120 segundos.
2. En tu ordenador:
   - **Windows 10/11**: *Configuración → Bluetooth y dispositivos → Agregar dispositivo → Bluetooth* → selecciona **`PassVault-HID`**.
   - **Linux (GNOME / KDE / `bluetoothctl`)**: abre configuración Bluetooth, busca dispositivos nuevos y empareja **`PassVault-HID`**.
   - **macOS**: *Ajustes del Sistema → Bluetooth* → conecta con **`PassVault-HID`**.
   - **BIOS / UEFI / Dongle Bluetooth independiente**: algunos receptores o adaptadores USB emparejados previamente a nivel de hardware también funcionan al arranque.
3. Acepta el código de emparejamiento en ambos dispositivos si lo solicita.

> **Nota sobre uso en segundo plano**: Mientras haya un PC conectado, `HidKeyboardService` se promueve automáticamente a **servicio en primer plano** (`connectedDevice`) mostrando una notificación persistente para que Android no corte la conexión Bluetooth.

### Paso 3: Conectar en sesiones futuras

Una vez emparejado, tu ordenador aparecerá en **Equipos emparejados**:
1. Toca el botón de actualizar (**↻**) si acabas de encender el Bluetooth.
2. Pulsa **Conectar** junto a tu equipo (por ejemplo `Workstation-Linux` o `Laptop-Win11`).
3. El chip superior cambiará a verde (**`HID`**) indicando que ya puedes enviar pulsaciones desde cualquier entrada de la bóveda.

---

## 5. Distribución de Teclado del PC

<p align="center">
  <img src="images/04b_bluetooth_hid_distribucion_traza.png" width="320" alt="Selector de distribución de teclado, retardo entre teclas y traza de paquetes OpenHID" />
</p>

### ¿Por qué es fundamental configurar la distribución?

Un teclado Bluetooth HID **no envía texto Unicode**, sino **códigos de posición física de tecla** (*USB HID Usage IDs* + modificadores `Shift` / `AltGr`). Si el teléfono envía los códigos de un teclado US a un PC configurado en español:
- `@` (`Shift + 2` en US) se escribirá como `"` en Windows/Linux en español.
- `/`, `-`, `_`, `?`, `(`, `)`, `=`, `<`, `>` saldrán intercambiados.

### Distribuciones disponibles en la pestaña HID

En **Consola de Auto-Tipo y Teclado HID → Distribución de teclado del PC**, selecciona la misma distribución que tenga activa tu ordenador:

| Opción | Uso recomendado | Ejemplo `@` enviado |
| :--- | :--- | :--- |
| **Español (España)** *(por defecto)* | Windows / Linux con teclado ES-ES | `AltGr + 2` (`0x40`, `0x1F`) |
| **Español (Latam)** | Windows / Linux con teclado ES-LA | `AltGr + Q` (`0x40`, `0x14`) |
| **Inglés (US)** | Teclado ANSI estándar de EE. UU. | `Shift + 2` (`0x02`, `0x1F`) |
| **Inglés (UK)** | Teclado ISO de Reino Unido | `Shift + '` (`0x02`, `0x34`) |

> **Teclas muertas soportadas**: Símbolos como `^` y `` ` `` en distribuciones españolas se envían automáticamente seguidos de `Espacio` para imprimir el carácter literal sin alterar la letra siguiente de tu contraseña.

### Consola de pruebas, teclas multimedia y traza HID

En la misma tarjeta puedes:
- Ajustar el **Retardo entre teclas** (`15 ms` – `120 ms`).
- Probar cualquier texto o secuencia en el campo de prueba (`PassVault-BT HID OK{ENTER}`) antes de conectar un PC (en **modo vista previa**, sin enviar nada por radio).
- Enviar teclas **Multimedia Consumer HID (`Report ID 3`)**: bajar volumen, subir volumen, silenciar y reproducir/pausar.
- Inspeccionar la **Traza de paquetes HID (OpenHID 9-byte wire)** en vivo para depurar qué distribución, pasos y bytes exactos se generaron (sin exponer tus contraseñas en texto claro: muestra `USUARIO(N)` y `CONTRASEÑA(N)`).

---

## 6. Auto-Tipo y Tiempos con `{DELAY:ms}`

<p align="center">
  <img src="images/03_editor_gmail_delay.png" width="320" alt="Editor de entrada configurado para Gmail con pausa DELAY de 3000 ms" />
</p>

Muchos inicios de sesión modernos (como **Gmail / Google**, Microsoft 365, bancos o paneles SSO) **no muestran el usuario y la contraseña en la misma pantalla**: primero piden el correo, pulsas `Enter`, la página tarda 1–3 segundos en animarse y cargar, y recién entonces aparece el campo de contraseña.

Para esos casos se combinan las **secuencias de auto-tipo** con la etiqueta `{DELAY:ms}`.

### Sintaxis completa de tokens soportados

| Token | Acción ejecutada por `AutoTypeParser` |
| :--- | :--- |
| `{USERNAME}` o `{USER}` | Escribe el campo **Usuario / Email** de la entrada |
| `{PASSWORD}` o `{PASS}` | Escribe la **Contraseña** de la entrada |
| `{TOTP}` | Calcula en ese instante el código 2FA RFC 6238 actual y lo escribe |
| `{TAB}` | Pulsa la tecla `Tab` (`0x2B`) |
| `{ENTER}` o `{RETURN}` | Pulsa `Enter` (`0x28`) |
| `{ESC}` o `{ESCAPE}` | Pulsa `Escape` (`0x29`) |
| `{SPACE}` | Pulsa `Espacio` (`0x2C`) |
| `{BACKSPACE}` | Pulsa `Retroceso` (`0x2A`) |
| `{DELAY}` | Espera **150 ms** por defecto |
| `{DELAY:N}` | Espera **`N` milisegundos** (rango válido: **`10` a `5000` ms**; ej. `{DELAY:3000}` = 3 segundos) |
| *Cualquier texto literal* | Se escribe tal cual carácter por carácter según la distribución elegida |

### Caso práctico: Configurar Gmail paso a paso

1. En la pestaña **Bóveda**, crea o edita la entrada de **Gmail** (toca la entrada → icono de editar **✏️**).
2. Rellena:
   - **Usuario / Email**: `tu_correo@gmail.com`
   - **Contraseña**: tu contraseña de Google
   - *(Opcional)* **Secreto TOTP**: si usas 2FA TOTP en Google.
3. Activa **Habilitar Auto-Tipo Bluetooth**.
4. En **Secuencia de auto-tipo**, introduce:
   ```text
   {USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}
   ```
   *(Puedes tocar los chips de acceso rápido `{USERNAME}`, `{TAB}`, `{PASSWORD}`, `{TOTP}`, `{ENTER}`, `{DELAY:500}` debajo del campo y editar el número a `3000`).*
5. Pulsa **Guardar**.

#### Qué ocurre exactamente al pulsar el botón de Auto-Tipo (⌨️) en Gmail:
1. Envía `tu_correo@gmail.com` carácter a carácter usando tu distribución de teclado (con `@` correcto).
2. Envía `{ENTER}` para pasar a la siguiente pantalla de Google.
3. Pausa **`3000 ms` (3 segundos)** mientras el navegador carga el campo de contraseña y le da foco automático (`WAIT: 3000ms` en la traza HID).
4. Envía tu contraseña y pulsa `{ENTER}` para iniciar sesión.

### Ejemplos de secuencias para otros escenarios

- **Login clásico en 1 pantalla** (usuario y contraseña visibles a la vez):
  ```text
  {USERNAME}{TAB}{PASSWORD}{ENTER}
  ```
- **Gmail / Google con conexión lenta** (pausa de 4 segundos):
  ```text
  {USERNAME}{ENTER}{DELAY:4000}{PASSWORD}{ENTER}
  ```
- **Login en 2 pasos + 2FA automático (GitHub / SSO / Cloudflare)**:
  ```text
  {USERNAME}{TAB}{PASSWORD}{ENTER}{DELAY:2500}{TOTP}{ENTER}
  ```
- **Formulario complejo con 3 pantallas (Correo → Contraseña → Código 2FA)**:
  ```text
  {USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}{DELAY:3000}{TOTP}{ENTER}
  ```
- **Escritorios remotos (RDP / VNC) o BIOS**:
  Si la máquina destino pierde caracteres al cambiar de campo:
  1. Añade `{DELAY:300}` o `{DELAY:500}` después de cada `{TAB}`.
  2. En la pestaña **HID**, sube el slider **Retardo entre teclas** de `35 ms` a **`55–80 ms`** (controla la pausa entre cada pulsación individual).
- **Solo código 2FA**:
  ```text
  {TOTP}{ENTER}
  ```

### Seguridad del Auto-Tipo

- **Protección anti-ráfaga**: El servicio impone un mínimo de **500 ms** entre envíos consecutivos.
- **Confirmación opcional**: En *Ajustes → Seguridad y Acceso*, activa **Confirmar antes de Auto-Tipo** para mostrar un diálogo de confirmación antes de enviar pulsaciones al PC.

---

## 7. Autenticador 2FA e Importación QR desde Google Authenticator

<p align="center">
  <img src="images/05_autenticador_2fa.png" width="320" alt="Pantalla del Autenticador 2FA con códigos TOTP en vivo" />
  &nbsp;&nbsp;
  <img src="images/06_importar_qr_google_auth.png" width="320" alt="Diálogo para importar cuentas 2FA desde QR de Google Authenticator" />
</p>

### Generación de códigos TOTP (RFC 6238)

Cualquier entrada de tipo **Login** o **2FA TOTP** que tenga un secreto TOTP aparece automáticamente en la pestaña **2FA**:
- Soporta algoritmos `SHA1`, `SHA256` y `SHA512`, 6 u 8 dígitos y períodos de 10 a 120 segundos.
- Cada tarjeta muestra el código formateado, segundos restantes, barra de progreso, botón de **copiado rápido** y botón de **envío directo por Bluetooth (`{TOTP}{ENTER}`)**.

### Cómo migrar tus cuentas desde Google Authenticator por QR

1. Abre **Google Authenticator** en tu teléfono y ve a **Menú (≡) → Transferir cuentas → Exportar cuentas**.
2. Selecciona las cuentas a exportar; Google Authenticator mostrará uno o varios códigos QR de exportación (`otpauth-migration://`).
3. En PassVault-BT, entra a la pestaña **2FA** y pulsa **Importar cuentas desde QR (Google Auth)**.
4. Elige cualquiera de los **3 métodos disponibles**:
   - **Cámara**: Concede el permiso de cámara y apunta al QR en la pantalla de otro dispositivo (incluye control de **linterna**).
   - **Imagen**: Si exportas en el **mismo teléfono**, haz una captura de pantalla del QR en Google Authenticator y selecciónala usando el **Selector de fotos de Android** (*Photo Picker*, sin pedir permisos amplios de almacenamiento).
   - **Enlace manual**: Pega directamente un enlace `otpauth-migration://offline?data=...` o `otpauth://totp/...` y pulsa **Analizar enlace**.
5. **Soporte multi-lote**: Si Google Authenticator generó varios QR consecutivos (ej. *Lote 1 de 2*), puedes escanear o elegir imágenes adicionales para acumular todas las cuentas en la lista previa antes de confirmar.
6. Revisa las casillas de las cuentas detectadas (las que ya existan en tu bóveda se marcan automáticamente como *Ya en bóveda* para evitar duplicados) y pulsa **Importar**.

---

## 8. Generador de Contraseñas y Passphrases EFF

<p align="center">
  <img src="images/07_generador_contrasenas.png" width="320" alt="Generador criptográfico de contraseñas y passphrases EFF" />
</p>

La pestaña **Generar** utiliza `SecureRandom` del sistema e incluye dos modos:

1. **Contraseña**:
   - Longitud ajustable entre **8 y 48 caracteres**.
   - Interruptores independientes: Mayúsculas (`A-Z`), Minúsculas (`a-z`), Números (`0-9`), Símbolos (`!@#$…`) y **Excluir caracteres ambiguos (`0O1lI`)**.
   - Cálculo de fortaleza y **bits de entropía reales**.
2. **Passphrase EFF (Diceware)**:
   - Genera frases de **3 a 10 palabras** sobre la lista oficial `eff_large_wordlist.txt` incluida offline en la app.
   - Permite capitalizar cada palabra, incluir un número aleatorio y elegir separador (`-`, `_`, `.` o espacio).

Desde cualquier modo puedes **Generar**, **Copiar** (con limpieza automática del portapapeles) o pulsar **Guardar en nueva entrada** para abrir el editor con la contraseña ya rellenada.

---

## 9. Monitor de Brechas, Modo Coacción, Backups SAF, Sync y Auditoría

<p align="center">
  <img src="images/08_seguridad_y_ajustes.png" width="320" alt="Monitor de brechas HIBP, biometría, auto-bloqueo y modo coacción" />
  &nbsp;&nbsp;
  <img src="images/08b_seguridad_sync_auditoria.png" width="320" alt="Importación/exportación SAF, sincronización OpenHID y registro de auditoría" />
</p>

### Monitor de Brechas y Salud

- **Análisis 100% local**: Detecta contraseñas débiles o reutilizadas entre múltiples entradas de tu bóveda.
- **Verificación opcional HaveIBeenPwned (k-Anonymity)**: Si activas *Consultar HIBP*, la app calcula el hash SHA-1 localmente y solo envía a la API los **primeros 5 caracteres del hash**, por lo que ni tu contraseña ni su hash completo salen nunca del dispositivo.

### Seguridad y Acceso

- **Desbloqueo biométrico**: Protege el acceso rápido mediante huella o reconocimiento facial usando `BiometricPrompt`.
- **Confirmar antes de Auto-Tipo**: Pide confirmación explícita antes de empezar a escribir en el PC.
- **Auto-bloqueo por inactividad**: Configurable en `1m`, `5m`, `15m` o `Nunca`.
- **Cambiar clave**: Re-cifra toda la bóveda con un nuevo *salt* y nueva contraseña maestra (actualizando también el wrapper biométrico si está activo).
- **Modo Coacción (Bóveda Señuelo)**: Configura un PIN alternativo (mínimo 4 caracteres). Si alguien te obliga a abrir PassVault-BT, al usar ese PIN se abrirá una bóveda señuelo separada sin exponer tus contraseñas reales.

### Importar y Exportar (Storage Access Framework)

Opera mediante el selector nativo de archivos de Android sin requerir permisos de acceso total al almacenamiento:
- **Importar**: PassVault JSON, Bitwarden JSON, 1Password JSON/1PIF y CSV.
- **Exportar**:
  - **Backup Cifrado PassVault (`.pvbak`)**: Archivo portable cifrado con su propia contraseña de respaldo (`PBKDF2` + `AES-256-GCM`).
  - **PassVault JSON (`.json`)** y **CSV (`.csv`)**.

### Protocolo de Sincronización (OpenHID) y Auditoría

- **Transporte preferido**: Permite seleccionar `RFCOMM`, `BLE_GATT` o `WEBSOCKET` (con URL configurable para puente WebSocket en red local LAN, por ejemplo `ws://192.168.1.100:8765`).
- **Registro Cifrado de Auto-Tipo**: Guarda cifrado dentro de la bóveda el historial de las últimas **200 ejecuciones** (fecha/hora, entrada, acción `HID_AUTOTYPE`/`HID_PREVIEW` y equipo de destino).

---

## 10. Solución de Problemas Frecuentes

| Síntoma | Causa | Solución |
| :--- | :--- | :--- |
| **`@` se escribe como `"` (o símbolos cambiados)** | La distribución configurada en la app no coincide con la del PC | Ve a **HID → Distribución de teclado del PC** y selecciona **Español (España)**, **Español (Latam)**, **Inglés (US)** o **Inglés (UK)** según tu ordenador. |
| **En Gmail escribe la contraseña en la pantalla del usuario o no la escribe** | La página tarda en cargar tras pulsar Enter | Configura la secuencia de Gmail como `{USERNAME}{ENTER}{DELAY:3000}{PASSWORD}{ENTER}`. Si tu PC o red son lentos, súbelo a `{DELAY:4000}` o `{DELAY:5000}`. |
| **El PC no encuentra `PassVault-HID` al buscar Bluetooth** | El perfil HID no está registrado o el teléfono no es visible | En la pestaña **HID**, pulsa primero **Registrar HID** y luego **Visible (2m)** mientras buscas desde el PC. |
| **Se pierden letras en BIOS, VM o escritorio remoto** | El equipo destino procesa las teclas más lento que el envío por defecto | Aumenta **Retardo entre teclas** en la pestaña **HID** a `55–80 ms` y añade `{DELAY:300}` después de `{TAB}`. |
| **Google Authenticator muestra varios códigos QR al exportar** | Exportar muchas cuentas divide el payload en lotes | Escanea o selecciona la imagen del primer QR, luego vuelve a pulsar **Cámara** o **Imagen** para sumar el resto antes de pulsar **Importar**. |
