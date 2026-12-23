package com.example.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Read-only static metadata Dump Explorer engine.
 *
 * Parses previously generated `dump.cs` files incrementally via a streaming BufferedReader
 * (avoiding loading huge text dumps into a single heap String) and builds fast indexed
 * structures for searching, filtering, sorting, inspecting, copying, and exporting selected
 * declarations.
 */

enum class DumpFilterKind(val label: String) {
    ALL("All"),
    CLASSES("Classes"),
    METHODS("Methods"),
    FIELDS("Fields"),
    NAMESPACES("Namespaces")
}

enum class DumpSortOrder(val label: String) {
    FILE_ORDER("File Order"),
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
    MEMBER_COUNT_DESC("Most Members")
}

data class DumpTypeEntry(
    val id: String,
    val namespace: String,
    val imageName: String,
    val keyword: String, // class, struct, interface, enum, delegate
    val name: String,
    val fullName: String,
    val baseDeclaration: String,
    val typeDefIndex: Int?,
    val metadataToken: String?,
    val rawDeclaration: String,
    val lineNumber: Int,
    val fieldCount: Int,
    val methodCount: Int,
    val propertyCount: Int,
    val eventCount: Int,
    val searchKey: String
)

data class DumpMethodEntry(
    val id: String,
    val declaringType: String,
    val namespace: String,
    val returnType: String,
    val name: String,
    val signature: String,
    val rawDeclaration: String,
    val rva: String?,
    val va: String?,
    val fileOffset: String?,
    val metadataToken: String?,
    val slot: String?,
    val lineNumber: Int,
    val searchKey: String
)

data class DumpFieldEntry(
    val id: String,
    val declaringType: String,
    val namespace: String,
    val fieldType: String,
    val name: String,
    val rawDeclaration: String,
    val fieldOffset: String?,
    val fieldIndex: Int?,
    val metadataToken: String?,
    val lineNumber: Int,
    val searchKey: String
)

data class DumpNamespaceEntry(
    val id: String,
    val name: String,
    val typeCount: Int,
    val methodCount: Int,
    val fieldCount: Int,
    val searchKey: String
)

sealed interface DumpExplorerItem {
    val id: String
    val displayName: String
    val subtitle: String
    val namespace: String
    val lineNumber: Int
    val copyableText: String
    val memberCount: Int
    val searchKey: String

    data class TypeItem(val entry: DumpTypeEntry) : DumpExplorerItem {
        override val id: String = entry.id
        override val displayName: String = entry.name
        override val subtitle: String = buildString {
            append(entry.keyword)
            if (entry.namespace.isNotEmpty()) append(" • ${entry.namespace}")
            if (entry.imageName.isNotEmpty()) append(" • ${entry.imageName}")
        }
        override val namespace: String = entry.namespace
        override val lineNumber: Int = entry.lineNumber
        override val copyableText: String = buildString {
            if (entry.namespace.isNotEmpty()) appendLine("// Namespace: ${entry.namespace}")
            if (entry.metadataToken != null || entry.typeDefIndex != null) {
                append("//")
                entry.typeDefIndex?.let { append(" TypeDefIndex: $it") }
                entry.metadataToken?.let { append(" Token: $it") }
                appendLine()
            }
            append(entry.rawDeclaration)
        }
        override val memberCount: Int = entry.fieldCount + entry.methodCount + entry.propertyCount + entry.eventCount
        override val searchKey: String = entry.searchKey
    }

    data class MethodItem(val entry: DumpMethodEntry) : DumpExplorerItem {
        override val id: String = entry.id
        override val displayName: String = entry.name
        override val subtitle: String = "${entry.declaringType} • ${entry.returnType}"
        override val namespace: String = entry.namespace
        override val lineNumber: Int = entry.lineNumber
        override val copyableText: String = buildString {
            val metaParts = buildList {
                entry.rva?.let { add("RVA: $it") }
                entry.va?.let { add("VA: $it") }
                entry.fileOffset?.let { add("Offset: $it") }
                entry.metadataToken?.let { add("Token: $it") }
                entry.slot?.let { add("Slot: $it") }
            }
            if (metaParts.isNotEmpty()) {
                appendLine("// ${metaParts.joinToString(" | ")}")
            }
            append(entry.rawDeclaration)
        }
        override val memberCount: Int = 0
        override val searchKey: String = entry.searchKey
    }

    data class FieldItem(val entry: DumpFieldEntry) : DumpExplorerItem {
        override val id: String = entry.id
        override val displayName: String = entry.name
        override val subtitle: String = "${entry.declaringType} • ${entry.fieldType}"
        override val namespace: String = entry.namespace
        override val lineNumber: Int = entry.lineNumber
        override val copyableText: String = buildString {
            val metaParts = buildList {
                entry.fieldOffset?.let { add("Offset: $it") }
                entry.fieldIndex?.let { add("FieldIndex: $it") }
                entry.metadataToken?.let { add("Token: $it") }
            }
            if (metaParts.isNotEmpty()) {
                appendLine("// ${metaParts.joinToString(" | ")}")
            }
            append(entry.rawDeclaration)
        }
        override val memberCount: Int = 0
        override val searchKey: String = entry.searchKey
    }

    data class NamespaceItem(val entry: DumpNamespaceEntry) : DumpExplorerItem {
        override val id: String = entry.id
        override val displayName: String = entry.name.ifEmpty { "<global namespace>" }
        override val subtitle: String = "${entry.typeCount} types • ${entry.methodCount} methods • ${entry.fieldCount} fields"
        override val namespace: String = entry.name
        override val lineNumber: Int = 0
        override val copyableText: String = "// Namespace: ${entry.name.ifEmpty { "<global>" }} (${entry.typeCount} types, ${entry.methodCount} methods, ${entry.fieldCount} fields)"
        override val memberCount: Int = entry.typeCount + entry.methodCount + entry.fieldCount
        override val searchKey: String = entry.searchKey
    }
}

data class DumpIndex(
    val sourceName: String,
    val sourceSizeBytes: Long,
    val metadataVersionHint: String?,
    val totalLines: Int,
    val types: List<DumpTypeEntry>,
    val methods: List<DumpMethodEntry>,
    val fields: List<DumpFieldEntry>,
    val namespaces: List<DumpNamespaceEntry>,
    val parseDurationMillis: Long,
    val warnings: List<String>
) {
    val allTypeItems: List<DumpExplorerItem.TypeItem> by lazy { types.map { DumpExplorerItem.TypeItem(it) } }
    val allMethodItems: List<DumpExplorerItem.MethodItem> by lazy { methods.map { DumpExplorerItem.MethodItem(it) } }
    val allFieldItems: List<DumpExplorerItem.FieldItem> by lazy { fields.map { DumpExplorerItem.FieldItem(it) } }
    val allNamespaceItems: List<DumpExplorerItem.NamespaceItem> by lazy { namespaces.map { DumpExplorerItem.NamespaceItem(it) } }

    fun itemsForFilter(filter: DumpFilterKind): List<DumpExplorerItem> = when (filter) {
        DumpFilterKind.ALL -> buildList(types.size + methods.size + fields.size) {
            addAll(allTypeItems)
            addAll(allMethodItems)
            addAll(allFieldItems)
        }
        DumpFilterKind.CLASSES -> allTypeItems
        DumpFilterKind.METHODS -> allMethodItems
        DumpFilterKind.FIELDS -> allFieldItems
        DumpFilterKind.NAMESPACES -> allNamespaceItems
    }
}

object DumpExplorerEngine {

    private const val PROGRESS_INTERVAL_LINES = 2000

    // Precompiled regexes for speed on large dumps
    private val TYPE_DECL_REGEX = Regex(
        """^(?:public|private|internal|protected|static|abstract|sealed|partial|\s)*\b(class|struct|interface|enum|delegate)\s+([A-Za-z0-9_`<>.,\[\]]+)(.*)$"""
    )
    private val METHOD_DECL_REGEX = Regex(
        """^(?:public|private|internal|protected|static|virtual|override|abstract|sealed|extern|async|new|unsafe|\s)+([A-Za-z0-9_`<>.,\[\]*?&]+)\s+([A-Za-z0-9_`<>.\[\]]+)\s*(\([^)]*\))(?:\s*\{.*\}|\s*;)?$"""
    )
    private val FIELD_DECL_REGEX = Regex(
        """^(?:(?:public|private|internal|protected|static|readonly|const|volatile|new|unsafe)\s+)*([A-Za-z0-9_`<>.,\[\]*?]+)\s+([A-Za-z0-9_`<>]+)(?:\s*=\s*[^;]+)?;\s*(?://\s*(.+))?$"""
    )
    private val TOKEN_REGEX = Regex("""(?:MetadataToken|Token):\s*(0x[0-9A-Fa-f]+)""")
    private val TYPEDEF_REGEX = Regex("""TypeDefIndex:\s*(\d+)""")
    private val RVA_REGEX = Regex("""RVA:\s*(0x[0-9A-Fa-f]+|<unavailable>)""")
    private val VA_REGEX = Regex("""VA:\s*(0x[0-9A-Fa-f]+|<unavailable>)""")
    private val FILE_OFF_REGEX = Regex("""(?:FileOffset|Offset):\s*(0x[0-9A-Fa-f]+|<unavailable>)""")
    private val SLOT_REGEX = Regex("""Slot:\s*(\d+)""")
    private val FIELD_INDEX_REGEX = Regex("""FieldIndex:\s*(\d+)""")
    private val FIELD_OFFSET_REGEX = Regex("""(?:FieldOffset|Offset):\s*(0x[0-9A-Fa-f]+|<unavailable>)""")
    private val META_VERSION_REGEX = Regex("""version\s+(\d+)""", RegexOption.IGNORE_CASE)

    /**
     * Parses a dump.cs stream line-by-line into a compact searchable [DumpIndex].
     * Never loads the whole file into a single string.
     */
    fun parseStream(
        inputStream: InputStream,
        sourceName: String,
        sourceSizeBytes: Long,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, detail: String, fraction: Float) -> Unit = { _, _, _ -> }
    ): DumpIndex {
        val startedAt = System.currentTimeMillis()
        val warnings = mutableListOf<String>()

        val types = mutableListOf<DumpTypeEntry>()
        val methods = mutableListOf<DumpMethodEntry>()
        val fields = mutableListOf<DumpFieldEntry>()

        // Namespace accumulators (name -> [typeCount, methodCount, fieldCount])
        val nsCounts = linkedMapOf<String, IntArray>()

        // Current parsing context
        var pendingNamespace = ""
        var pendingImage = ""
        var pendingTypeDefIndex: Int? = null
        var pendingTypeToken: String? = null
        var pendingVersionHint: String? = null

        var pendingMethodRva: String? = null
        var pendingMethodVa: String? = null
        var pendingMethodFileOff: String? = null
        var pendingMethodToken: String? = null
        var pendingMethodSlot: String? = null

        var pendingFieldOffset: String? = null
        var pendingFieldIndex: Int? = null
        var pendingFieldToken: String? = null

        var currentTypeIdx = -1
        var currentTypeFullName = ""
        var currentTypeNamespace = ""
        var currentTypeFields = 0
        var currentTypeMethods = 0
        var currentTypeProps = 0
        var currentTypeEvents = 0
        var braceDepth = 0
        var sectionMode = 0 // 0=unknown, 1=fields, 2=props, 3=events, 4=methods

        var lineNumber = 0
        var approxBytesRead = 0L

        fun finalizeCurrentType() {
            if (currentTypeIdx in types.indices) {
                val existing = types[currentTypeIdx]
                types[currentTypeIdx] = existing.copy(
                    fieldCount = currentTypeFields,
                    methodCount = currentTypeMethods,
                    propertyCount = currentTypeProps,
                    eventCount = currentTypeEvents
                )
                val ns = existing.namespace
                val counts = nsCounts.getOrPut(ns) { IntArray(3) }
                counts[0] += 1
                counts[1] += currentTypeMethods
                counts[2] += currentTypeFields
            }
            currentTypeIdx = -1
            currentTypeFullName = ""
            currentTypeNamespace = ""
            currentTypeFields = 0
            currentTypeMethods = 0
            currentTypeProps = 0
            currentTypeEvents = 0
            sectionMode = 0
        }

        fun clearPendingMemberComments() {
            pendingMethodRva = null
            pendingMethodVa = null
            pendingMethodFileOff = null
            pendingMethodToken = null
            pendingMethodSlot = null
            pendingFieldOffset = null
            pendingFieldIndex = null
            pendingFieldToken = null
        }

        BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8), 64 * 1024).use { reader ->
            while (true) {
                val rawLine = reader.readLine() ?: break
                lineNumber++
                approxBytesRead += rawLine.length + 1

                if (lineNumber % PROGRESS_INTERVAL_LINES == 0) {
                    if (isCancelled()) {
                        throw AnalysisCancelledException("Dump indexing cancelled by user.")
                    }
                    val frac = if (sourceSizeBytes > 0L) {
                        (approxBytesRead.toFloat() / sourceSizeBytes.toFloat()).coerceIn(0.05f, 0.96f)
                    } else {
                        0.5f
                    }
                    onProgress(
                        "Indexing dump.cs",
                        "Line $lineNumber • ${types.size} types, ${methods.size} methods",
                        frac
                    )
                }

                val line = rawLine.trim()
                if (line.isEmpty()) continue

                // Header metadata version hint
                if (lineNumber <= 12 && pendingVersionHint == null && line.startsWith("//")) {
                    META_VERSION_REGEX.find(line)?.let { m ->
                        pendingVersionHint = "v${m.groupValues[1]}"
                    }
                }

                // Comment metadata lines
                if (line.startsWith("//")) {
                    when {
                        line.startsWith("// Namespace:") -> {
                            pendingNamespace = line.removePrefix("// Namespace:").trim()
                        }
                        line.startsWith("// Image") -> {
                            val afterColon = line.substringAfter(':', "").trim()
                            pendingImage = afterColon.substringBefore(" -").substringBefore('|').trim()
                        }
                        line.startsWith("// Fields") -> sectionMode = 1
                        line.startsWith("// Properties") -> sectionMode = 2
                        line.startsWith("// Events") -> sectionMode = 3
                        line.startsWith("// Methods") -> sectionMode = 4
                    }

                    if (line.contains("TypeDefIndex:")) {
                        pendingTypeDefIndex = TYPEDEF_REGEX.find(line)?.groupValues?.get(1)?.toIntOrNull()
                    }
                    if (line.contains("Image:") && line.contains('|')) {
                        pendingImage = line.substringAfter("Image:").substringBefore('|').trim()
                    }
                    if (currentTypeIdx == -1 && line.contains("Token:")) {
                        pendingTypeToken = TOKEN_REGEX.find(line)?.groupValues?.get(1)
                    }
                    if (currentTypeIdx != -1) {
                        if (line.contains("RVA:") || line.contains("MethodIndex:")) {
                            pendingMethodRva = RVA_REGEX.find(line)?.groupValues?.get(1)?.takeIf { it != "<unavailable>" }
                            pendingMethodVa = VA_REGEX.find(line)?.groupValues?.get(1)?.takeIf { it != "<unavailable>" }
                            pendingMethodFileOff = FILE_OFF_REGEX.find(line)?.groupValues?.get(1)?.takeIf { it != "<unavailable>" }
                            pendingMethodToken = TOKEN_REGEX.find(line)?.groupValues?.get(1)
                            pendingMethodSlot = SLOT_REGEX.find(line)?.groupValues?.get(1)
                        }
                    }
                    continue
                }

                // Block comment member metadata (IL2CPP Toolkit dump.cs style)
                if (line.startsWith("/*")) {
                    if (currentTypeIdx != -1) {
                        if (line.contains("FieldIndex:") || line.contains("FieldOffset:")) {
                            pendingFieldIndex = FIELD_INDEX_REGEX.find(line)?.groupValues?.get(1)?.toIntOrNull()
                            pendingFieldOffset = FIELD_OFFSET_REGEX.find(line)?.groupValues?.get(1)?.takeIf { it != "<unavailable>" }
                            pendingFieldToken = TOKEN_REGEX.find(line)?.groupValues?.get(1)
                        } else if (line.contains("PropIndex:")) {
                            currentTypeProps++
                        } else if (line.contains("EventIndex:")) {
                            currentTypeEvents++
                        }
                    }
                    continue
                }

                // Brace tracking for type scopes
                if (line == "{") {
                    braceDepth++
                    continue
                }
                if (line == "}") {
                    if (braceDepth > 0) braceDepth--
                    if (braceDepth == 0 && currentTypeIdx != -1) {
                        finalizeCurrentType()
                        clearPendingMemberComments()
                    }
                    continue
                }

                // Type declaration (at root scope)
                if (braceDepth == 0) {
                    val typeMatch = TYPE_DECL_REGEX.matchEntire(line)
                    if (typeMatch != null) {
                        finalizeCurrentType()
                        clearPendingMemberComments()

                        val keyword = typeMatch.groupValues[1]
                        val typeName = typeMatch.groupValues[2]
                        val baseDecl = typeMatch.groupValues[3].trim()
                        val fullName = if (pendingNamespace.isNotEmpty()) "$pendingNamespace.$typeName" else typeName
                        val id = "t_${types.size}"
                        val searchKey = "$fullName $keyword $pendingImage $baseDecl".lowercase()

                        types.add(
                            DumpTypeEntry(
                                id = id,
                                namespace = pendingNamespace,
                                imageName = pendingImage,
                                keyword = keyword,
                                name = typeName,
                                fullName = fullName,
                                baseDeclaration = baseDecl,
                                typeDefIndex = pendingTypeDefIndex,
                                metadataToken = pendingTypeToken,
                                rawDeclaration = line,
                                lineNumber = lineNumber,
                                fieldCount = 0,
                                methodCount = 0,
                                propertyCount = 0,
                                eventCount = 0,
                                searchKey = searchKey
                            )
                        )
                        currentTypeIdx = types.lastIndex
                        currentTypeFullName = fullName
                        currentTypeNamespace = pendingNamespace
                        pendingNamespace = ""
                        pendingTypeDefIndex = null
                        pendingTypeToken = null
                        if (line.contains('{')) braceDepth++
                        if (line.contains('}')) {
                            braceDepth = (braceDepth - 1).coerceAtLeast(0)
                            if (braceDepth == 0) finalizeCurrentType()
                        }
                        continue
                    }
                }

                // Member declarations inside a type
                if (currentTypeIdx != -1 && braceDepth >= 1) {
                    // Check method first
                    val methodMatch = METHOD_DECL_REGEX.matchEntire(line)
                    if (methodMatch != null && !line.startsWith("property ") && !line.startsWith("public event ")) {
                        val returnType = methodMatch.groupValues[1]
                        val methodName = methodMatch.groupValues[2]
                        val signature = methodMatch.groupValues[3]
                        val id = "m_${methods.size}"
                        val searchKey = "$currentTypeFullName $methodName $returnType $signature".lowercase()

                        methods.add(
                            DumpMethodEntry(
                                id = id,
                                declaringType = currentTypeFullName,
                                namespace = currentTypeNamespace,
                                returnType = returnType,
                                name = methodName,
                                signature = signature,
                                rawDeclaration = line,
                                rva = pendingMethodRva,
                                va = pendingMethodVa,
                                fileOffset = pendingMethodFileOff,
                                metadataToken = pendingMethodToken,
                                slot = pendingMethodSlot,
                                lineNumber = lineNumber,
                                searchKey = searchKey
                            )
                        )
                        currentTypeMethods++
                        clearPendingMemberComments()
                        continue
                    }

                    // Check field (excluding property/event stubs)
                    if (line.startsWith("property ")) {
                        currentTypeProps++
                        clearPendingMemberComments()
                        continue
                    }
                    if (line.startsWith("public event ") || line.startsWith("event ")) {
                        currentTypeEvents++
                        clearPendingMemberComments()
                        continue
                    }

                    val fieldMatch = FIELD_DECL_REGEX.matchEntire(line)
                    if (fieldMatch != null && (sectionMode != 4)) {
                        val fieldType = fieldMatch.groupValues[1]
                        val fieldName = fieldMatch.groupValues[2]
                        val trailingComment = fieldMatch.groupValues[3].takeIf { it.isNotBlank() }
                        val resolvedOffset = pendingFieldOffset
                            ?: trailingComment?.let { Regex("""^(0x[0-9A-Fa-f]+)$""").find(it.trim())?.groupValues?.get(1) }
                        val id = "f_${fields.size}"
                        val searchKey = "$currentTypeFullName $fieldName $fieldType".lowercase()

                        fields.add(
                            DumpFieldEntry(
                                id = id,
                                declaringType = currentTypeFullName,
                                namespace = currentTypeNamespace,
                                fieldType = fieldType,
                                name = fieldName,
                                rawDeclaration = line.substringBefore("//").trim(),
                                fieldOffset = resolvedOffset,
                                fieldIndex = pendingFieldIndex,
                                metadataToken = pendingFieldToken,
                                lineNumber = lineNumber,
                                searchKey = searchKey
                            )
                        )
                        currentTypeFields++
                        clearPendingMemberComments()
                        continue
                    }
                }
            }
        }

        // Flush final type if file ended without closing brace
        if (currentTypeIdx != -1) {
            finalizeCurrentType()
            warnings.add("File ended before closing brace of '$currentTypeFullName'.")
        }

        if (lineNumber == 0) {
            warnings.add("The selected dump file is empty (0 lines).")
        } else if (types.isEmpty() && methods.isEmpty() && fields.isEmpty()) {
            warnings.add("No C# type, method, or field declarations were recognized. Verify that this is a valid dump.cs file.")
        }

        val namespaces = nsCounts.entries.mapIndexed { idx, (nsName, counts) ->
            DumpNamespaceEntry(
                id = "n_$idx",
                name = nsName,
                typeCount = counts[0],
                methodCount = counts[1],
                fieldCount = counts[2],
                searchKey = nsName.ifEmpty { "<global>" }.lowercase()
            )
        }

        val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        onProgress("Complete", "Indexed ${types.size} types, ${methods.size} methods, ${fields.size} fields", 1f)

        return DumpIndex(
            sourceName = sourceName,
            sourceSizeBytes = sourceSizeBytes,
            metadataVersionHint = pendingVersionHint,
            totalLines = lineNumber,
            types = types,
            methods = methods,
            fields = fields,
            namespaces = namespaces,
            parseDurationMillis = duration,
            warnings = warnings
        )
    }

    /**
     * Filters and sorts items quickly against pre-lowercased search keys.
     */
    fun queryItems(
        index: DumpIndex,
        query: String,
        filter: DumpFilterKind,
        sort: DumpSortOrder,
        namespaceFilter: String? = null
    ): List<DumpExplorerItem> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val base = index.itemsForFilter(filter)

        val filtered = if (tokens.isEmpty() && namespaceFilter == null) {
            base
        } else {
            base.filter { item ->
                if (namespaceFilter != null && item.namespace != namespaceFilter) return@filter false
                tokens.all { tok -> item.searchKey.contains(tok) }
            }
        }

        return when (sort) {
            DumpSortOrder.FILE_ORDER -> filtered
            DumpSortOrder.NAME_ASC -> filtered.sortedBy { it.displayName.lowercase() }
            DumpSortOrder.NAME_DESC -> filtered.sortedByDescending { it.displayName.lowercase() }
            DumpSortOrder.MEMBER_COUNT_DESC -> filtered.sortedWith(
                compareByDescending<DumpExplorerItem> { it.memberCount }.thenBy { it.displayName.lowercase() }
            )
        }
    }

    fun exportSelectedAsCs(sourceName: String, items: List<DumpExplorerItem>): String = buildString {
        appendLine("// Exported selected metadata from $sourceName")
        appendLine("// Tool: IL2CPP Toolkit (Dump Explorer — read-only static inspection)")
        appendLine("// Selected items: ${items.size}")
        appendLine()
        for (item in items) {
            appendLine(item.copyableText)
            appendLine()
        }
    }

    fun exportSelectedAsJson(sourceName: String, items: List<DumpExplorerItem>): String = buildString {
        appendLine("{")
        appendLine("  \"sourceFile\": \"${escapeJson(sourceName)}\",")
        appendLine("  \"selectedCount\": ${items.size},")
        appendLine("  \"items\": [")
        items.forEachIndexed { idx, item ->
            val comma = if (idx + 1 < items.size) "," else ""
            val kind = when (item) {
                is DumpExplorerItem.TypeItem -> "class"
                is DumpExplorerItem.MethodItem -> "method"
                is DumpExplorerItem.FieldItem -> "field"
                is DumpExplorerItem.NamespaceItem -> "namespace"
            }
            val token = when (item) {
                is DumpExplorerItem.TypeItem -> item.entry.metadataToken
                is DumpExplorerItem.MethodItem -> item.entry.metadataToken
                is DumpExplorerItem.FieldItem -> item.entry.metadataToken
                is DumpExplorerItem.NamespaceItem -> null
            }
            val rva = (item as? DumpExplorerItem.MethodItem)?.entry?.rva
            appendLine("    {")
            appendLine("      \"kind\": \"$kind\",")
            appendLine("      \"name\": \"${escapeJson(item.displayName)}\",")
            appendLine("      \"namespace\": \"${escapeJson(item.namespace)}\",")
            appendLine("      \"line\": ${item.lineNumber},")
            appendLine("      \"token\": ${token?.let { "\"${escapeJson(it)}\"" } ?: "null"},")
            appendLine("      \"rva\": ${rva?.let { "\"${escapeJson(it)}\"" } ?: "null"},")
            appendLine("      \"declaration\": \"${escapeJson(item.copyableText.trim())}\"")
            appendLine("    }$comma")
        }
        appendLine("  ]")
        appendLine("}")
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }
}
