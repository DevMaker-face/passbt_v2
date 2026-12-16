package com.passvault.bt.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.passvault.bt.ui.theme.JetBrainsMonoFontFamily
import com.passvault.bt.ui.theme.PvSuccess
import com.passvault.bt.ui.viewmodel.VaultFilter
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.EntryType
import com.passvault.bt.vault.Group
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultCrypto
import kotlinx.coroutines.delay

@Composable
fun VaultBrowserScreen(
    vault: Vault,
    searchQuery: String,
    selectedFilter: VaultFilter,
    selectedGroupId: String?,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (VaultFilter) -> Unit,
    onSelectGroup: (String?) -> Unit,
    onAddGroup: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAutoType: (Entry) -> Unit,
    onSaveEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onCopySensitive: (label: String, value: String) -> Unit,
    onOpenNewEntryFromOutside: Boolean,
    onConsumedExternalNewEntry: () -> Unit
) {
    var detailEntry by remember { mutableStateOf<Entry?>(null) }
    var editingEntry by remember { mutableStateOf<Entry?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(onOpenNewEntryFromOutside) {
        if (onOpenNewEntryFromOutside) {
            editingEntry = null
            showEditor = true
            onConsumedExternalNewEntry()
        }
    }

    val filteredEntries = remember(vault.entries, searchQuery, selectedFilter, selectedGroupId) {
        val base = if (searchQuery.isBlank()) vault.entries else vault.search(searchQuery)
        val byGroup = if (selectedGroupId == null) base else base.filter { it.groupId == selectedGroupId }
        when (selectedFilter) {
            VaultFilter.ALL -> byGroup
            VaultFilter.FAVORITES -> byGroup.filter { it.favorite }
            VaultFilter.LOGINS -> byGroup.filter { it.entryType == EntryType.LOGIN }
            VaultFilter.TOTP -> byGroup.filter { !it.totpSecret.isNullOrBlank() || it.entryType == EntryType.TOTP }
            VaultFilter.CARDS -> byGroup.filter { it.entryType == EntryType.CREDIT_CARD }
            VaultFilter.NOTES -> byGroup.filter { it.entryType == EntryType.SECURE_NOTE }
            VaultFilter.KEYS -> byGroup.filter { it.entryType == EntryType.SSH_KEY || it.entryType == EntryType.PASSKEY }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar título, usuario, URL o etiqueta…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.testTag("clear_search_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("vault_search_input")
        )

        // Category Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VaultFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        // Groups Row
        if (vault.groups.isNotEmpty() || true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (vault.groups.isNotEmpty()) {
                    FilterChip(
                        selected = selectedGroupId == null,
                        onClick = { onSelectGroup(null) },
                        label = { Text("Todas las carpetas") },
                        leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    vault.groups.forEach { group ->
                        FilterChip(
                            selected = selectedGroupId == group.id,
                            onClick = { onSelectGroup(if (selectedGroupId == group.id) null else group.id) },
                            label = { Text(group.name) },
                            modifier = Modifier.testTag("group_chip_${group.id}")
                        )
                    }
                }
                AssistChip(
                    onClick = { showNewGroupDialog = true },
                    label = { Text("+ Carpeta") },
                    modifier = Modifier.testTag("add_group_chip")
                )
            }
        }

        if (filteredEntries.isEmpty()) {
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
                        imageVector = Icons.Filled.VpnKey,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                    )
                    Text(
                        text = if (vault.entries.isEmpty()) "Tu bóveda está vacía" else "Sin resultados",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (vault.entries.isEmpty()) {
                            "Añade tu primera contraseña, tarjeta o clave 2FA para escribirla en tu PC con 1 toque vía Bluetooth HID."
                        } else {
                            "Prueba ajustando los filtros o el término de búsqueda."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            editingEntry = null
                            showEditor = true
                        },
                        modifier = Modifier.testTag("empty_state_add_entry_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Añadir entrada")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredEntries, key = { it.id }) { entry ->
                    VaultEntryCard(
                        entry = entry,
                        groupName = vault.groups.find { it.id == entry.groupId }?.name,
                        onClick = { detailEntry = entry },
                        onToggleFavorite = { onToggleFavorite(entry.id) },
                        onAutoType = { onAutoType(entry) }
                    )
                }
            }
        }
    }

    detailEntry?.let { current ->
        val latest = vault.entries.find { it.id == current.id } ?: current
        EntryDetailSheet(
            entry = latest,
            groupName = vault.groups.find { it.id == latest.groupId }?.name,
            onDismiss = { detailEntry = null },
            onEdit = {
                detailEntry = null
                editingEntry = latest
                showEditor = true
            },
            onDelete = {
                detailEntry = null
                onDeleteEntry(latest)
            },
            onAutoType = { onAutoType(latest) },
            onCopy = onCopySensitive
        )
    }

    if (showEditor) {
        EntryEditorDialog(
            existingEntry = editingEntry,
            groups = vault.groups,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                onSaveEntry(saved)
                showEditor = false
            }
        )
    }

    if (showNewGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("Nueva carpeta") },
            text = {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Nombre de carpeta") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_group_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (groupName.isNotBlank()) {
                            onAddGroup(groupName)
                            showNewGroupDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_group_button")
                ) {
                    Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun VaultEntryCard(
    entry: Entry,
    groupName: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAutoType: () -> Unit
) {
    val icon = entryTypeIcon(entry.entryType)
    val subtitle = when (entry.entryType) {
        EntryType.CREDIT_CARD -> {
            val last4 = entry.cardNumber?.filter { it.isDigit() }?.takeLast(4)
            listOfNotNull(entry.cardBrand, last4?.let { "•••• $it" }).joinToString(" · ")
        }
        EntryType.IDENTITY -> listOfNotNull(entry.identityFirstName, entry.identityLastName, entry.identityEmail)
            .joinToString(" ")
        EntryType.TOTP -> "Código 2FA activo (${entry.totpDigits} dígitos)"
        else -> entry.username?.takeIf { it.isNotBlank() } ?: entry.url?.takeIf { it.isNotBlank() } ?: entry.entryType.labelEs
    }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_card_${entry.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!entry.totpSecret.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "2FA",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (groupName != null || entry.tags.isNotEmpty()) {
                    Text(
                        text = buildList {
                            if (groupName != null) add("[$groupName]")
                            addAll(entry.tags.take(2).map { "#$it" })
                        }.joinToString(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("favorite_button_${entry.id}")
            ) {
                Icon(
                    imageVector = if (entry.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "Alternar favorito",
                    tint = if (entry.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (entry.autoTypeEnabled) {
                FilledTonalIconButton(
                    onClick = onAutoType,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("autotype_button_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = "Auto-tipo Bluetooth",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDetailSheet(
    entry: Entry,
    groupName: String?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAutoType: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    var revealSecret by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(entry.totpSecret) {
        if (!entry.totpSecret.isNullOrBlank()) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val totp = remember(entry.totpSecret, nowMillis) { entry.generateTotp(nowMillis) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = entryTypeIcon(entry.entryType),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = listOfNotNull(entry.entryType.labelEs, groupName).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("detail_edit_button")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Editar entrada")
                }
                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.testTag("detail_delete_button")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Eliminar entrada", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (entry.autoTypeEnabled) {
                Button(
                    onClick = onAutoType,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("detail_autotype_button")
                ) {
                    Icon(Icons.Filled.Keyboard, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Enviar Auto-Tipo Bluetooth")
                }
            }

            if (totp != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text("Código 2FA (TOTP)", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = totp.code.chunked(3).joinToString(" "),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${totp.remainingSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { onCopy("Código TOTP", totp.code) },
                                    modifier = Modifier.testTag("detail_copy_totp")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar TOTP")
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { totp.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            entry.username?.takeIf { it.isNotEmpty() }?.let { user ->
                CopyableFieldRow(
                    label = "Usuario / Email",
                    value = user,
                    onCopy = { onCopy("Usuario", user) }
                )
            }

            entry.password?.takeIf { it.isNotEmpty() }?.let { pwd ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Contraseña", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (revealSecret) pwd else "••••••••••••",
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        IconButton(onClick = { revealSecret = !revealSecret }) {
                            Icon(
                                imageVector = if (revealSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Mostrar u ocultar"
                            )
                        }
                        IconButton(onClick = { onCopy("Contraseña", pwd) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar contraseña")
                        }
                    }
                }
            }

            entry.url?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("URL", it) { onCopy("URL", it) }
            }
            entry.cardNumber?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Número de tarjeta", it) { onCopy("Tarjeta", it) }
            }
            entry.cardHolder?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Titular", it) { onCopy("Titular", it) }
            }
            entry.cardExpiry?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Vencimiento", it) { onCopy("Vencimiento", it) }
            }
            entry.cardCvv?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("CVV", if (revealSecret) it else "•••") { onCopy("CVV", it) }
            }
            entry.sshPublicKey?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("SSH Public Key", it) { onCopy("SSH Public Key", it) }
            }
            entry.passkeyRelyingPartyId?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Passkey RP ID", it) { onCopy("Passkey RP ID", it) }
            }
            entry.autoTypeSequence?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Secuencia Auto-Tipo", it) { onCopy("Secuencia", it) }
            }
            entry.notes?.takeIf { it.isNotEmpty() }?.let {
                CopyableFieldRow("Notas", it) { onCopy("Notas", it) }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar entrada") },
            text = { Text("¿Seguro que quieres eliminar '${entry.title}'? Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete_entry_button")
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun CopyableFieldRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge, fontFamily = JetBrainsMonoFontFamily)
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar $label")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorDialog(
    existingEntry: Entry?,
    groups: List<Group>,
    onDismiss: () -> Unit,
    onSave: (Entry) -> Unit
) {
    var entryType by remember { mutableStateOf(existingEntry?.entryType ?: EntryType.LOGIN) }
    var typeExpanded by remember { mutableStateOf(false) }
    var groupExpanded by remember { mutableStateOf(false) }
    var selectedGroupId by remember { mutableStateOf(existingEntry?.groupId) }

    var title by remember { mutableStateOf(existingEntry?.title.orEmpty()) }
    var username by remember { mutableStateOf(existingEntry?.username.orEmpty()) }
    var password by remember { mutableStateOf(existingEntry?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf(existingEntry?.url.orEmpty()) }
    var totpSecret by remember { mutableStateOf(existingEntry?.totpSecret.orEmpty()) }
    var autoTypeEnabled by remember { mutableStateOf(existingEntry?.autoTypeEnabled ?: true) }
    var autoTypeSequence by remember {
        mutableStateOf(existingEntry?.autoTypeSequence ?: "{USERNAME}{TAB}{PASSWORD}{ENTER}")
    }
    var tagsText by remember { mutableStateOf(existingEntry?.tags?.joinToString(", ").orEmpty()) }
    var notes by remember { mutableStateOf(existingEntry?.notes.orEmpty()) }

    // Extra type fields
    var cardNumber by remember { mutableStateOf(existingEntry?.cardNumber.orEmpty()) }
    var cardHolder by remember { mutableStateOf(existingEntry?.cardHolder.orEmpty()) }
    var cardExpiry by remember { mutableStateOf(existingEntry?.cardExpiry.orEmpty()) }
    var cardCvv by remember { mutableStateOf(existingEntry?.cardCvv.orEmpty()) }
    var cardBrand by remember { mutableStateOf(existingEntry?.cardBrand.orEmpty()) }
    var sshPublicKey by remember { mutableStateOf(existingEntry?.sshPublicKey.orEmpty()) }
    var passkeyRpId by remember { mutableStateOf(existingEntry?.passkeyRelyingPartyId.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingEntry == null) "Nueva entrada" else "Editar entrada") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = typeExpanded,
                    onExpandedChange = { typeExpanded = it }
                ) {
                    OutlinedTextField(
                        value = entryType.labelEs,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tipo de entrada") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("editor_type_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false }
                    ) {
                        EntryType.entries.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.labelEs) },
                                onClick = {
                                    entryType = t
                                    if (existingEntry == null) {
                                        autoTypeSequence = Entry.defaultSequenceFor(t).orEmpty()
                                        autoTypeEnabled = t != EntryType.SECURE_NOTE
                                    }
                                    typeExpanded = false
                                }
                            )
                        }
                    }
                }

                if (groups.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = groupExpanded,
                        onExpandedChange = { groupExpanded = it }
                    ) {
                        val currentGroupName = groups.find { it.id == selectedGroupId }?.name ?: "Sin carpeta"
                        OutlinedTextField(
                            value = currentGroupName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Carpeta") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = groupExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = groupExpanded,
                            onDismissRequest = { groupExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sin carpeta") },
                                onClick = {
                                    selectedGroupId = null
                                    groupExpanded = false
                                }
                            )
                            groups.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g.name) },
                                    onClick = {
                                        selectedGroupId = g.id
                                        groupExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                if (entryType != EntryType.SECURE_NOTE && entryType != EntryType.CREDIT_CARD) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario / Email") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_username_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(onClick = {
                                    password = VaultCrypto.generatePassword(com.passvault.bt.vault.PasswordGeneratorConfig())
                                    showPassword = true
                                }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Generar contraseña")
                                }
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Mostrar u ocultar"
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_password_input")
                    )
                }

                if (entryType == EntryType.LOGIN || entryType == EntryType.PASSKEY) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL del sitio") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (entryType == EntryType.LOGIN || entryType == EntryType.TOTP) {
                    OutlinedTextField(
                        value = totpSecret,
                        onValueChange = { totpSecret = it },
                        label = { Text("Secreto TOTP (Base32 o otpauth://)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_totp_input")
                    )
                }

                if (entryType == EntryType.CREDIT_CARD) {
                    OutlinedTextField(value = cardHolder, onValueChange = { cardHolder = it }, label = { Text("Titular") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cardNumber, onValueChange = { cardNumber = it }, label = { Text("Número de tarjeta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = cardExpiry, onValueChange = { cardExpiry = it }, label = { Text("MM/AA") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = cardCvv, onValueChange = { cardCvv = it }, label = { Text("CVV") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = cardBrand, onValueChange = { cardBrand = it }, label = { Text("Marca (Visa/Mastercard)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                if (entryType == EntryType.SSH_KEY) {
                    OutlinedTextField(value = sshPublicKey, onValueChange = { sshPublicKey = it }, label = { Text("Clave Pública SSH") }, modifier = Modifier.fillMaxWidth())
                }
                if (entryType == EntryType.PASSKEY) {
                    OutlinedTextField(value = passkeyRpId, onValueChange = { passkeyRpId = it }, label = { Text("Relying Party ID (ej. github.com)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Habilitar Auto-Tipo Bluetooth", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = autoTypeEnabled, onCheckedChange = { autoTypeEnabled = it })
                }

                if (autoTypeEnabled) {
                    OutlinedTextField(
                        value = autoTypeSequence,
                        onValueChange = { autoTypeSequence = it },
                        label = { Text("Secuencia de auto-tipo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("{USERNAME}", "{TAB}", "{PASSWORD}", "{TOTP}", "{ENTER}", "{DELAY:500}").forEach { token ->
                            AssistChip(
                                onClick = { autoTypeSequence += token },
                                label = { Text(token, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Etiquetas (separadas por coma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    val tags = tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val updated = (existingEntry ?: Entry(title = title.trim())).copy(
                        entryType = entryType,
                        title = title.trim(),
                        username = username.trim().ifEmpty { null },
                        password = password.ifEmpty { null },
                        url = url.trim().ifEmpty { null },
                        totpSecret = totpSecret.trim().ifEmpty { null },
                        autoTypeEnabled = autoTypeEnabled,
                        autoTypeSequence = autoTypeSequence.trim().ifEmpty { null },
                        groupId = selectedGroupId,
                        tags = tags,
                        notes = notes.trim().ifEmpty { null },
                        cardNumber = cardNumber.trim().ifEmpty { null },
                        cardHolder = cardHolder.trim().ifEmpty { null },
                        cardExpiry = cardExpiry.trim().ifEmpty { null },
                        cardCvv = cardCvv.trim().ifEmpty { null },
                        cardBrand = cardBrand.trim().ifEmpty { null },
                        sshPublicKey = sshPublicKey.trim().ifEmpty { null },
                        passkeyRelyingPartyId = passkeyRpId.trim().ifEmpty { null }
                    )
                    onSave(updated)
                },
                modifier = Modifier.testTag("editor_save_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

fun entryTypeIcon(type: EntryType): ImageVector = when (type) {
    EntryType.LOGIN -> Icons.Filled.Login
    EntryType.CREDIT_CARD -> Icons.Filled.CreditCard
    EntryType.IDENTITY -> Icons.Filled.Badge
    EntryType.SECURE_NOTE -> Icons.Filled.Description
    EntryType.SSH_KEY -> Icons.Filled.Key
    EntryType.TOTP -> Icons.Filled.Security
    EntryType.PASSKEY -> Icons.Filled.Fingerprint
    EntryType.CUSTOM -> Icons.Filled.Lock
}
