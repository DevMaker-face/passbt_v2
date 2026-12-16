package com.passvault.bt.vault

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

object VaultImporters {
    private val json = Json { ignoreUnknownKeys = true }

    fun importData(
        format: ImportFormat,
        rawBytes: ByteArray,
        existingVault: Vault
    ): Pair<Vault, ImportResult> {
        val text = rawBytes.toString(Charsets.UTF_8).trim()
        return when (format) {
            ImportFormat.PASS_VAULT_JSON -> importPassVaultJson(text, existingVault)
            ImportFormat.BITWARDEN -> importBitwardenJson(text, existingVault)
            ImportFormat.ONE_PASSWORD -> importOnePassword(text, existingVault)
            ImportFormat.CSV -> importCsv(text, existingVault)
        }
    }

    private fun importPassVaultJson(text: String, vault: Vault): Pair<Vault, ImportResult> {
        val imported = json.decodeFromString(Vault.serializer(), text)
        val existingIds = vault.entries.map { it.id }.toSet()
        val newEntries = imported.entries.filter { it.id !in existingIds }
        val existingGroupIds = vault.groups.map { it.id }.toSet()
        val newGroups = imported.groups.filter { it.id !in existingGroupIds }

        val updated = vault.copy(
            entries = vault.entries + newEntries,
            groups = vault.groups + newGroups,
            updatedAt = System.currentTimeMillis()
        )
        return updated to ImportResult(
            entriesImported = newEntries.size,
            entriesSkipped = imported.entries.size - newEntries.size,
            groupsCreated = newGroups.size
        )
    }

    private fun importBitwardenJson(text: String, vault: Vault): Pair<Vault, ImportResult> {
        val root = json.parseToJsonElement(text).jsonObject
        val folders = root["folders"]?.jsonArray ?: JsonArray(emptyList())
        val items = root["items"]?.jsonArray
            ?: return vault to ImportResult(errors = listOf("No se encontró el campo 'items' de Bitwarden"))

        val folderMap = mutableMapOf<String, String>()
        val createdGroups = mutableListOf<Group>()
        for (folderEl in folders) {
            val obj = folderEl.jsonObject
            val bwId = obj["id"]?.jsonPrimitive?.contentOrNull
            val name = obj["name"]?.jsonPrimitive?.contentOrNull
            if (bwId != null && !name.isNullOrBlank()) {
                val existing = vault.groups.find { it.name.equals(name, ignoreCase = true) }
                if (existing != null) {
                    folderMap[bwId] = existing.id
                } else {
                    val g = Group(name = name)
                    folderMap[bwId] = g.id
                    createdGroups += g
                }
            }
        }

        val importedEntries = mutableListOf<Entry>()
        var skipped = 0
        for (itemEl in items) {
            val obj = itemEl.jsonObject
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (title == null) {
                skipped++
                continue
            }
            val typeInt = obj["type"]?.jsonPrimitive?.intOrNull ?: 1
            val entryType = when (typeInt) {
                1 -> EntryType.LOGIN
                2 -> EntryType.SECURE_NOTE
                3 -> EntryType.CREDIT_CARD
                4 -> EntryType.IDENTITY
                else -> EntryType.LOGIN
            }

            val login = obj["login"] as? JsonObject
            val card = obj["card"] as? JsonObject
            val identity = obj["identity"] as? JsonObject
            val uris = (login?.get("uris") as? JsonArray)
            val firstUri = (uris?.firstOrNull() as? JsonObject)?.get("uri")?.jsonPrimitive?.contentOrNull

            val tags = (obj["tags"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?: emptyList()
            val folderId = obj["folderId"]?.jsonPrimitive?.contentOrNull

            importedEntries += Entry(
                entryType = entryType,
                title = title,
                username = login?.get("username")?.jsonPrimitive?.contentOrNull,
                password = login?.get("password")?.jsonPrimitive?.contentOrNull,
                totpSecret = login?.get("totp")?.jsonPrimitive?.contentOrNull,
                url = firstUri,
                notes = obj["notes"]?.jsonPrimitive?.contentOrNull,
                groupId = folderId?.let { folderMap[it] },
                tags = tags,
                favorite = obj["favorite"]?.jsonPrimitive?.contentOrNull == "true",
                autoTypeSequence = Entry.defaultSequenceFor(entryType),
                autoTypeEnabled = entryType == EntryType.LOGIN || entryType == EntryType.TOTP,
                cardNumber = card?.get("number")?.jsonPrimitive?.contentOrNull,
                cardHolder = card?.get("cardholderName")?.jsonPrimitive?.contentOrNull,
                cardExpiry = listOfNotNull(
                    card?.get("expMonth")?.jsonPrimitive?.contentOrNull,
                    card?.get("expYear")?.jsonPrimitive?.contentOrNull
                ).takeIf { it.isNotEmpty() }?.joinToString("/"),
                cardCvv = card?.get("code")?.jsonPrimitive?.contentOrNull,
                cardBrand = card?.get("brand")?.jsonPrimitive?.contentOrNull,
                identityFirstName = identity?.get("firstName")?.jsonPrimitive?.contentOrNull,
                identityLastName = identity?.get("lastName")?.jsonPrimitive?.contentOrNull,
                identityEmail = identity?.get("email")?.jsonPrimitive?.contentOrNull,
                identityPhone = identity?.get("phone")?.jsonPrimitive?.contentOrNull,
                identityAddress = identity?.get("address1")?.jsonPrimitive?.contentOrNull
            )
        }

        val updated = vault.copy(
            entries = vault.entries + importedEntries,
            groups = vault.groups + createdGroups,
            updatedAt = System.currentTimeMillis()
        )
        return updated to ImportResult(
            entriesImported = importedEntries.size,
            entriesSkipped = skipped,
            groupsCreated = createdGroups.size
        )
    }

    private fun importOnePassword(text: String, vault: Vault): Pair<Vault, ImportResult> {
        val items = mutableListOf<JsonObject>()
        if (text.startsWith("{")) {
            val parsed = json.parseToJsonElement(text).jsonObject
            val arr = parsed["items"] as? JsonArray
            if (arr != null) {
                arr.mapNotNullTo(items) { it as? JsonObject }
            } else {
                // Single item JSON or .1pif line format
                items += parsed
            }
        } else {
            // 1PIF newline-delimited JSON objects separated by *** lines
            for (line in text.lines()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("{")) {
                    runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()?.let {
                        items += it
                    }
                }
            }
        }

        val imported = mutableListOf<Entry>()
        var skipped = 0
        for (item in items) {
            val title = item["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (title == null) {
                skipped++
                continue
            }
            val category = (item["category"]?.jsonPrimitive?.contentOrNull
                ?: item["typeName"]?.jsonPrimitive?.contentOrNull
                ?: "login").lowercase(Locale.US)

            val entryType = when {
                category.contains("note") -> EntryType.SECURE_NOTE
                category.contains("card") -> EntryType.CREDIT_CARD
                category.contains("identity") -> EntryType.IDENTITY
                else -> EntryType.LOGIN
            }

            var username: String? = null
            var password: String? = null
            var url: String? = null
            var totp: String? = null
            val customFields = mutableListOf<CustomField>()

            val details = (item["details"] as? JsonObject) ?: (item["secureContents"] as? JsonObject)
            val fields = details?.get("fields") as? JsonArray
            if (fields != null) {
                for (fEl in fields) {
                    val f = fEl as? JsonObject ?: continue
                    val name = f["name"]?.jsonPrimitive?.contentOrNull ?: ""
                    val value = f["value"]?.jsonPrimitive?.contentOrNull ?: ""
                    val designation = (f["designation"]?.jsonPrimitive?.contentOrNull ?: "").lowercase(Locale.US)
                    if (value.isEmpty()) continue
                    when {
                        designation == "username" || name.equals("username", true) -> username = value
                        designation == "password" || name.equals("password", true) -> password = value
                        designation == "url" || designation == "website" -> url = value
                        designation == "totp" || name.contains("totp", true) -> totp = value
                        else -> customFields += CustomField(name = name.ifEmpty { "Campo" }, value = value)
                    }
                }
            }
            val notes = details?.get("notesPlain")?.jsonPrimitive?.contentOrNull
            val tags = (item["tags"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

            imported += Entry(
                entryType = entryType,
                title = title,
                username = username,
                password = password,
                url = url,
                notes = notes,
                totpSecret = totp,
                fields = customFields,
                tags = tags,
                autoTypeSequence = Entry.defaultSequenceFor(entryType),
                autoTypeEnabled = entryType == EntryType.LOGIN
            )
        }

        val updated = vault.copy(
            entries = vault.entries + imported,
            updatedAt = System.currentTimeMillis()
        )
        return updated to ImportResult(
            entriesImported = imported.size,
            entriesSkipped = skipped
        )
    }

    private fun importCsv(text: String, vault: Vault): Pair<Vault, ImportResult> {
        val rows = parseCsvRows(text)
        if (rows.size < 2) {
            return vault to ImportResult(errors = listOf("El archivo CSV no contiene filas de datos"))
        }

        val headers = rows.first().map { it.trim().lowercase(Locale.US) }
        val imported = mutableListOf<Entry>()
        val createdGroups = mutableListOf<Group>()
        val groupNameToId = vault.groups.associate { it.name.lowercase(Locale.US) to it.id }.toMutableMap()
        var skipped = 0

        for (row in rows.drop(1)) {
            if (row.all { it.isBlank() }) {
                skipped++
                continue
            }
            var title: String? = null
            var username: String? = null
            var password: String? = null
            var url: String? = null
            var notes: String? = null
            var totp: String? = null
            var tags: List<String> = emptyList()
            var groupId: String? = null
            var entryType = EntryType.LOGIN
            val customFields = mutableListOf<CustomField>()

            for (i in headers.indices) {
                val header = headers[i]
                val value = row.getOrNull(i)?.trim() ?: ""
                if (value.isEmpty()) continue
                when (header) {
                    "title", "name", "account", "service" -> title = value
                    "username", "user", "login", "login_username", "email" -> username = value
                    "password", "pass", "login_password" -> password = value
                    "url", "website", "uri", "login_uri" -> url = value
                    "notes", "note", "description", "comments" -> notes = value
                    "totp", "totp_secret", "login_totp", "2fa" -> totp = value
                    "tags", "tag" -> tags = value.split(';', ',').map { it.trim() }.filter { it.isNotEmpty() }
                    "group", "folder", "category" -> {
                        val key = value.lowercase(Locale.US)
                        groupId = groupNameToId[key] ?: Group(name = value).also { g ->
                            groupNameToId[key] = g.id
                            createdGroups += g
                        }.id
                    }
                    "type" -> {
                        entryType = runCatching { EntryType.valueOf(value.uppercase(Locale.US)) }
                            .getOrDefault(EntryType.LOGIN)
                    }
                    else -> customFields += CustomField(name = header, value = value)
                }
            }

            val resolvedTitle = title ?: url ?: username
            if (resolvedTitle.isNullOrBlank()) {
                skipped++
                continue
            }

            imported += Entry(
                entryType = entryType,
                title = resolvedTitle,
                username = username,
                password = password,
                url = url,
                notes = notes,
                totpSecret = totp,
                tags = tags,
                groupId = groupId,
                fields = customFields,
                autoTypeSequence = Entry.defaultSequenceFor(entryType),
                autoTypeEnabled = entryType == EntryType.LOGIN || entryType == EntryType.TOTP
            )
        }

        val updated = vault.copy(
            entries = vault.entries + imported,
            groups = vault.groups + createdGroups,
            updatedAt = System.currentTimeMillis()
        )
        return updated to ImportResult(
            entriesImported = imported.size,
            entriesSkipped = skipped,
            groupsCreated = createdGroups.size
        )
    }

    fun exportToCsv(vault: Vault): String {
        val sb = StringBuilder()
        sb.appendLine("title,username,password,url,notes,totp,tags,type")
        for (entry in vault.entries) {
            val cols = listOf(
                entry.title,
                entry.username.orEmpty(),
                entry.password.orEmpty(),
                entry.url.orEmpty(),
                entry.notes.orEmpty(),
                entry.totpSecret.orEmpty(),
                entry.tags.joinToString(";"),
                entry.entryType.name
            ).map { "\"${it.replace("\"", "\"\"")}\"" }
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    fun exportToJson(vault: Vault): String = VaultCrypto.json.encodeToString(Vault.serializer(), vault)

    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow += field.toString()
                    field.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow += field.toString()
                    field.clear()
                    rows += currentRow.toList()
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow += field.toString()
                    field.clear()
                    rows += currentRow.toList()
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            rows += currentRow.toList()
        }
        return rows
    }
}
