package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

import android.provider.DocumentsContract
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Handles safe Android Storage Access Framework (SAF) streaming file import into an isolated
 * temp cache directory, streaming SHA-256 hashing, strict size guards, OutOfMemoryError recovery,
 * automatic temp-file cleanup, SAF folder writing, and streaming dump opening.
 * Requires zero broad storage permissions.
 */
class AnalysisRepository(private val context: Context) {

    companion object {
        // Hard safety cap to protect heap memory on mobile devices (192 MB)
        const val MAX_IMPORT_BYTES = 192L * 1024L * 1024L
        private const val HEADER_PEEK_BYTES = 64
        private const val TEMP_DIR_NAME = "analysis_tmp"
    }

    init {
        cleanupTempFiles()
    }

    private fun tempDir(): File = File(context.cacheDir, TEMP_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    fun cleanupTempFiles() {
        runCatching {
            val dir = File(context.cacheDir, TEMP_DIR_NAME)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    suspend fun importFile(
        uri: Uri,
        expectedRole: FileRole
    ): Pair<ImportedFileInfo, ByteArray> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (displayName, reportedSize) = queryDisplayNameAndSize(uri)
        if (reportedSize > MAX_IMPORT_BYTES) {
            throw BinaryParseException(
                ParseErrorCode.FILE_TOO_LARGE,
                "File exceeds the ${formatFileSize(MAX_IMPORT_BYTES)} in-memory safety limit.",
                "$displayName is ${formatFileSize(reportedSize)}."
            )
        }

        val inputStream = resolver.openInputStream(uri)
            ?: throw BinaryParseException(
                ParseErrorCode.IO_ERROR,
                "Unable to open selected file stream.",
                "The document provider did not grant read access to $displayName."
            )

        // Stream safely to isolated temp file first to compute SHA-256 and inspect header
        // without double-buffering on the Java heap during download/read.
        val tempFile = File.createTempFile("import_", ".bin", tempDir())
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var totalRead = 0L
            val headerPeek = ByteArray(HEADER_PEEK_BYTES)
            var peekFilled = 0

            inputStream.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalRead += read
                        if (totalRead > MAX_IMPORT_BYTES) {
                            throw BinaryParseException(
                                ParseErrorCode.FILE_TOO_LARGE,
                                "File exceeds the ${formatFileSize(MAX_IMPORT_BYTES)} in-memory safety limit.",
                                "Read stopped safely at ${formatFileSize(totalRead)}."
                            )
                        }
                        if (peekFilled < HEADER_PEEK_BYTES) {
                            val toCopy = minOf(read, HEADER_PEEK_BYTES - peekFilled)
                            System.arraycopy(buffer, 0, headerPeek, peekFilled, toCopy)
                            peekFilled += toCopy
                        }
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            val peekSlice = if (peekFilled == HEADER_PEEK_BYTES) headerPeek else headerPeek.copyOf(peekFilled)

            // Detect wrong file placed in the wrong slot honestly
            val (elfFormat, isElf) = ElfParser.inspectQuickFormat(peekSlice)
            val (metaFormat, isMeta) = Il2CppMetadataParser.inspectQuickFormat(peekSlice)

            val (formatLabel, isValid, note) = when (expectedRole) {
                FileRole.ELF_BINARY -> when {
                    isElf -> Triple(elfFormat, true, "Valid ELF header detected.")
                    isMeta -> Triple("Wrong file: looks like global-metadata.dat ($metaFormat)", false, "Select libil2cpp.so here, not global-metadata.dat.")
                    else -> Triple(elfFormat, false, elfFormat)
                }
                FileRole.METADATA -> when {
                    isMeta -> Triple(metaFormat, true, "Valid IL2CPP metadata magic detected.")
                    isElf -> Triple("Wrong file: looks like ELF binary ($elfFormat)", false, "Select global-metadata.dat here, not libil2cpp.so.")
                    else -> Triple(metaFormat, false, metaFormat)
                }
            }

            val bytes = try {
                tempFile.readBytes()
            } catch (_: OutOfMemoryError) {
                throw BinaryParseException(
                    ParseErrorCode.FILE_TOO_LARGE,
                    "Insufficient device heap memory to load $displayName.",
                    "File size is ${formatFileSize(totalRead)}. Free memory or test with a smaller binary."
                )
            }

            val finalNote = if (bytes.isEmpty()) "File is empty (0 bytes)." else note

            val info = ImportedFileInfo(
                displayName = displayName,
                sizeBytes = bytes.size.toLong(),
                sha256 = sha256,
                detectedFormat = formatLabel,
                isValid = isValid && bytes.isNotEmpty(),
                validationNote = finalNote
            )
            info to bytes
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    /**
     * Queries display name & size and opens a streaming InputStream for the Dump Explorer
     * without loading the entire dump.cs file into memory.
     */
    suspend fun inspectDumpSource(uri: Uri): Pair<String, Long> = withContext(Dispatchers.IO) {
        queryDisplayNameAndSize(uri)
    }

    fun openInputStream(uri: Uri): InputStream? = context.contentResolver.openInputStream(uri)

    fun resolveFolderDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val cleaned = docId.substringAfter(':').trim('/')
            if (cleaned.isNotEmpty()) return cleaned
            if (docId.startsWith("primary")) return "Internal storage"
        }
        return treeUri.lastPathSegment?.substringAfterLast('/')?.substringAfter(':') ?: "Selected folder"
    }

    /**
     * Saves all generated export artifacts into a user-chosen SAF folder tree URI.
     * Uses pure Android SDK DocumentsContract (zero extra dependencies, zero storage permissions).
     */
    suspend fun saveArtifactsToTreeUri(
        treeUri: Uri,
        artifacts: Map<ExportFormat, ExportArtifact>
    ): List<ExportedFileRecord> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

        artifacts.values.map { artifact ->
            val format = artifact.format
            val bytes = artifact.content.toByteArray(StandardCharsets.UTF_8)
            try {
                val createdUri = DocumentsContract.createDocument(
                    resolver,
                    parentDocUri,
                    format.mimeType,
                    format.fileName
                ) ?: return@map ExportedFileRecord(
                    format = format,
                    fileName = format.fileName,
                    mimeType = format.mimeType,
                    byteSize = bytes.size,
                    status = ExportSaveStatus.FAILED,
                    errorMessage = "Document provider refused to create ${format.fileName}."
                )

                val out = resolver.openOutputStream(createdUri, "wt")
                    ?: return@map ExportedFileRecord(
                        format = format,
                        fileName = format.fileName,
                        mimeType = format.mimeType,
                        byteSize = bytes.size,
                        status = ExportSaveStatus.FAILED,
                        errorMessage = "Could not open output stream for ${format.fileName}."
                    )

                out.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }

                // Attempt to query the actual saved display name in case provider deduplicated it (e.g. dump (1).cs)
                val (actualName, _) = queryDisplayNameAndSize(createdUri)

                ExportedFileRecord(
                    format = format,
                    fileName = actualName.ifBlank { format.fileName },
                    mimeType = format.mimeType,
                    byteSize = bytes.size,
                    status = ExportSaveStatus.SAVED,
                    documentUriString = createdUri.toString()
                )
            } catch (e: Exception) {
                ExportedFileRecord(
                    format = format,
                    fileName = format.fileName,
                    mimeType = format.mimeType,
                    byteSize = bytes.size,
                    status = ExportSaveStatus.FAILED,
                    errorMessage = e.message ?: "Write failed."
                )
            }
        }
    }

    suspend fun writeBytesToUri(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw BinaryParseException(
                ParseErrorCode.IO_ERROR,
                "Unable to open destination file for writing."
            )
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    }
                }
        }
        return name to size
    }
}

enum class FileRole {
    ELF_BINARY,
    METADATA
}
