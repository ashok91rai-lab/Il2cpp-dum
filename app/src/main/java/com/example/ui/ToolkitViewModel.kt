package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.AnalysisCancelledException
import com.example.engine.AnalysisEngine
import com.example.engine.AnalysisProgress
import com.example.engine.AnalysisRepository
import com.example.engine.AppSettings
import com.example.engine.BinaryParseException
import com.example.engine.CombinedAnalysisSession
import com.example.engine.DumpExplorerEngine
import com.example.engine.DumpExplorerItem
import com.example.engine.DumpFilterKind
import com.example.engine.DumpIndex
import com.example.engine.DumpSortOrder
import com.example.engine.EngineBackend
import com.example.engine.ExportFormat
import com.example.engine.ExportFormatter
import com.example.engine.ExportSaveStatus
import com.example.engine.ExportedFileRecord
import com.example.engine.FileRole
import com.example.engine.ImportedFileInfo
import com.example.engine.NativeEngineBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

enum class PrimaryDestination {
    METADATA_DUMPER,
    DUMP_EXPLORER
}

data class ToolkitUiState(
    val activeDestination: PrimaryDestination = PrimaryDestination.METADATA_DUMPER,
    val activeBackend: EngineBackend = NativeEngineBridge.activeBackend(),
    val nativeUnavailableReason: String? = NativeEngineBridge.unavailableReason,

    // --- Feature 1: Metadata Dumper ---
    val binaryInfo: ImportedFileInfo? = null,
    val metadataInfo: ImportedFileInfo? = null,
    val isImportingBinary: Boolean = false,
    val isImportingMetadata: Boolean = false,
    val isAnalyzing: Boolean = false,
    val progress: AnalysisProgress? = null,
    val errorTitle: String? = null,
    val errorDetail: String? = null,
    val session: CombinedAnalysisSession? = null,
    val previewFormat: ExportFormat? = null,
    val outputFolderUriString: String? = null,
    val outputFolderDisplayName: String? = null,
    val isSavingToFolder: Boolean = false,
    val exportedFiles: List<ExportedFileRecord> = emptyList(),

    // --- Feature 2: Dump Explorer ---
    val isIndexingDump: Boolean = false,
    val explorerProgress: AnalysisProgress? = null,
    val explorerErrorTitle: String? = null,
    val explorerErrorDetail: String? = null,
    val dumpIndex: DumpIndex? = null,
    val explorerQuery: String = "",
    val explorerFilter: DumpFilterKind = DumpFilterKind.ALL,
    val explorerSort: DumpSortOrder = DumpSortOrder.FILE_ORDER,
    val explorerNamespaceFilter: String? = null,
    val explorerResults: List<DumpExplorerItem> = emptyList(),
    val explorerVisibleCount: Int = 60,
    val selectedExplorerIds: Set<String> = emptySet(),
    val inspectedItem: DumpExplorerItem? = null,

    // --- Settings ---
    val settings: AppSettings = AppSettings(),
    val showSettingsDialog: Boolean = false
)

class ToolkitViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val EXPLORER_PAGE_SIZE = 60
    }

    private val repository = AnalysisRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(ToolkitUiState())
    val uiState: StateFlow<ToolkitUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var binaryBytes: ByteArray? = null
    private var metadataBytes: ByteArray? = null
    private var activeDumpJob: Job? = null
    private var activeExplorerJob: Job? = null
    private val cancelDumpFlag = AtomicBoolean(false)
    private val cancelExplorerFlag = AtomicBoolean(false)

    private var pendingExportBytes: ByteArray? = null
    private var pendingExportName: String? = null

    fun selectDestination(dest: PrimaryDestination) {
        _uiState.update { it.copy(activeDestination = dest) }
    }

    fun toggleSettingsDialog(show: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = show) }
    }

    fun updateSettings(newSettings: AppSettings) {
        _uiState.update { it.copy(settings = newSettings) }
        val existing = _uiState.value.session
        if (existing != null) {
            val refreshedExports = ExportFormatter.generateAll(
                metadata = existing.metadataAnalysis,
                elf = existing.elfAnalysis,
                settings = newSettings,
                backend = existing.backend,
                issues = existing.compatibilityIssues,
                verifiedMethodMatches = existing.verifiedMethodAddressCount,
                durationMillis = existing.durationMillis
            )
            _uiState.update { current ->
                current.copy(
                    session = existing.copy(exportArtifacts = refreshedExports),
                    exportedFiles = buildReadyRecords(refreshedExports)
                )
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorTitle = null, errorDetail = null) }
    }

    fun clearExplorerError() {
        _uiState.update { it.copy(explorerErrorTitle = null, explorerErrorDetail = null) }
    }

    fun togglePreviewFormat(format: ExportFormat?) {
        _uiState.update { current ->
            val next = if (current.previewFormat == format) null else format
            current.copy(previewFormat = next)
        }
    }

    // ==================== FEATURE 1: METADATA DUMPER ====================

    fun importBinary(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingBinary = true, errorTitle = null, errorDetail = null) }
            try {
                val (info, bytes) = repository.importFile(uri, FileRole.ELF_BINARY)
                binaryBytes = bytes
                _uiState.update { it.copy(binaryInfo = info, isImportingBinary = false) }
                _snackbarEvents.tryEmit(
                    if (info.isValid) "Loaded ${info.displayName}"
                    else info.validationNote
                )
            } catch (e: BinaryParseException) {
                _uiState.update {
                    it.copy(
                        isImportingBinary = false,
                        errorTitle = e.message,
                        errorDetail = e.detail
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isImportingBinary = false,
                        errorTitle = "Failed to read libil2cpp.so",
                        errorDetail = e.message ?: "Unexpected read error."
                    )
                }
            }
        }
    }

    fun importMetadata(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMetadata = true, errorTitle = null, errorDetail = null) }
            try {
                val (info, bytes) = repository.importFile(uri, FileRole.METADATA)
                metadataBytes = bytes
                _uiState.update { it.copy(metadataInfo = info, isImportingMetadata = false) }
                _snackbarEvents.tryEmit(
                    if (info.isValid) "Loaded ${info.displayName}"
                    else info.validationNote
                )
            } catch (e: BinaryParseException) {
                _uiState.update {
                    it.copy(
                        isImportingMetadata = false,
                        errorTitle = e.message,
                        errorDetail = e.detail
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isImportingMetadata = false,
                        errorTitle = "Failed to read global-metadata.dat",
                        errorDetail = e.message ?: "Unexpected read error."
                    )
                }
            }
        }
    }

    fun removeBinary() {
        binaryBytes = null
        _uiState.update { it.copy(binaryInfo = null, errorTitle = null, errorDetail = null) }
    }

    fun removeMetadata() {
        metadataBytes = null
        _uiState.update { it.copy(metadataInfo = null, errorTitle = null, errorDetail = null) }
    }

    fun setOutputFolder(uri: Uri) {
        val ctx = getApplication<Application>()
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val name = repository.resolveFolderDisplayName(uri)
        _uiState.update {
            it.copy(
                outputFolderUriString = uri.toString(),
                outputFolderDisplayName = name
            )
        }
        _snackbarEvents.tryEmit("Output folder: $name")
    }

    fun startAnalysis() {
        val current = _uiState.value
        if (binaryBytes == null && metadataBytes == null) {
            _uiState.update {
                it.copy(
                    errorTitle = "No input files selected",
                    errorDetail = "Select libil2cpp.so, global-metadata.dat, or both to generate a metadata dump."
                )
            }
            return
        }

        activeDumpJob?.cancel()
        cancelDumpFlag.set(false)
        val binCopy = binaryBytes
        val metaCopy = metadataBytes
        val binInfo = current.binaryInfo
        val metaInfo = current.metadataInfo
        val settings = current.settings

        activeDumpJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    errorTitle = null,
                    errorDetail = null,
                    progress = AnalysisProgress("Validating inputs", "Checking file headers and format signatures", 0.04f)
                )
            }
            try {
                val result = withContext(Dispatchers.Default) {
                    AnalysisEngine.runCombinedAnalysis(
                        binaryBytes = binCopy,
                        binaryInfo = binInfo,
                        metadataBytes = metaCopy,
                        metadataInfo = metaInfo,
                        settings = settings,
                        isCancelled = { cancelDumpFlag.get() },
                        onProgress = { p ->
                            _uiState.update { it.copy(progress = p) }
                        }
                    )
                }
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        progress = null,
                        session = result,
                        exportedFiles = buildReadyRecords(result.exportArtifacts),
                        previewFormat = null
                    )
                }
                val folderUriStr = _uiState.value.outputFolderUriString
                if (folderUriStr != null && result.exportArtifacts.isNotEmpty()) {
                    saveOutputsToSelectedFolder()
                } else {
                    _snackbarEvents.tryEmit("Generated ${result.exportArtifacts.size} file(s) in ${result.durationMillis} ms")
                }
            } catch (e: AnalysisCancelledException) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        progress = null,
                        errorTitle = "Processing cancelled",
                        errorDetail = e.message
                    )
                }
            } catch (e: BinaryParseException) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        progress = null,
                        errorTitle = e.message,
                        errorDetail = e.detail
                    )
                }
            } catch (_: OutOfMemoryError) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        progress = null,
                        errorTitle = "Out of memory while parsing input",
                        errorDetail = "Try processing one file at a time or lowering limits in Settings."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        progress = null,
                        errorTitle = "Dump generation failed",
                        errorDetail = e.message ?: "Unexpected error while parsing input."
                    )
                }
            }
        }
    }

    fun cancelAnalysis() {
        cancelDumpFlag.set(true)
        if (NativeEngineBridge.isAvailable) {
            runCatching { NativeEngineBridge.nativeCancel() }
        }
        activeDumpJob?.cancel()
        _uiState.update { it.copy(isAnalyzing = false, progress = null) }
        _snackbarEvents.tryEmit("Processing cancelled")
    }

    fun saveOutputsToSelectedFolder() {
        val state = _uiState.value
        val artifacts = state.session?.exportArtifacts ?: return
        val folderUriStr = state.outputFolderUriString ?: run {
            _snackbarEvents.tryEmit("Choose an output folder first")
            return
        }
        if (artifacts.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingToFolder = true, errorTitle = null, errorDetail = null) }
            try {
                val records = repository.saveArtifactsToTreeUri(Uri.parse(folderUriStr), artifacts)
                val savedCount = records.count { it.status == ExportSaveStatus.SAVED }
                val failedCount = records.count { it.status == ExportSaveStatus.FAILED }
                _uiState.update { it.copy(isSavingToFolder = false, exportedFiles = records) }
                if (failedCount == 0) {
                    _snackbarEvents.tryEmit("Saved $savedCount file(s) to ${state.outputFolderDisplayName ?: "folder"}")
                } else {
                    _uiState.update {
                        it.copy(
                            errorTitle = "Some exports failed ($failedCount of ${records.size})",
                            errorDetail = records.firstOrNull { r -> r.status == ExportSaveStatus.FAILED }?.errorMessage
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSavingToFolder = false,
                        errorTitle = "Failed to save outputs to folder",
                        errorDetail = e.message ?: "Document provider denied write permission."
                    )
                }
            }
        }
    }

    fun openExportedFile(record: ExportedFileRecord) {
        val uriStr = record.documentUriString ?: run {
            _snackbarEvents.tryEmit("Save the file to a folder first")
            return
        }
        val uri = Uri.parse(uriStr)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, record.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            getApplication<Application>().startActivity(Intent.createChooser(intent, "Open ${record.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            _snackbarEvents.tryEmit("No app available to open ${record.fileName}")
        }
    }

    fun shareExportedFile(record: ExportedFileRecord) {
        val uriStr = record.documentUriString ?: run {
            _snackbarEvents.tryEmit("Save the file to a folder first")
            return
        }
        val uri = Uri.parse(uriStr)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = record.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, record.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            getApplication<Application>().startActivity(
                Intent.createChooser(intent, "Share ${record.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            _snackbarEvents.tryEmit("Unable to share ${record.fileName}")
        }
    }

    fun openOutputFolder() {
        val uriStr = _uiState.value.outputFolderUriString ?: run {
            _snackbarEvents.tryEmit("No output folder selected")
            return
        }
        val treeUri = Uri.parse(uriStr)
        val docUri = runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }.getOrDefault(treeUri)

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            getApplication<Application>().startActivity(intent)
        }.onFailure {
            // Fallback to opening tree URI directly if provider rejects MIME_TYPE_DIR
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    data = treeUri
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                getApplication<Application>().startActivity(fallback)
            }.onFailure {
                _snackbarEvents.tryEmit("No file manager available to open folder directly")
            }
        }
    }

    fun prepareSingleExport(format: ExportFormat): Pair<String, String>? {
        val artifact = _uiState.value.session?.exportArtifacts?.get(format) ?: return null
        pendingExportBytes = artifact.content.toByteArray(StandardCharsets.UTF_8)
        pendingExportName = format.fileName
        return format.fileName to format.mimeType
    }

    fun writePendingExport(uri: Uri) {
        val bytes = pendingExportBytes ?: return
        val name = pendingExportName ?: "export"
        viewModelScope.launch {
            try {
                repository.writeBytesToUri(uri, bytes)
                _snackbarEvents.tryEmit("Saved $name")
            } catch (e: Exception) {
                _uiState.update {
                    val isExplorer = it.activeDestination == PrimaryDestination.DUMP_EXPLORER
                    if (isExplorer) {
                        it.copy(
                            explorerErrorTitle = "Failed to export $name",
                            explorerErrorDetail = e.message ?: "Document provider denied write access."
                        )
                    } else {
                        it.copy(
                            errorTitle = "Failed to export $name",
                            errorDetail = e.message ?: "Document provider denied write access."
                        )
                    }
                }
            } finally {
                pendingExportBytes = null
                pendingExportName = null
            }
        }
    }

    // ==================== FEATURE 2: DUMP EXPLORER ====================

    fun openDumpFile(uri: Uri) {
        activeExplorerJob?.cancel()
        cancelExplorerFlag.set(false)
        activeExplorerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isIndexingDump = true,
                    explorerErrorTitle = null,
                    explorerErrorDetail = null,
                    explorerProgress = AnalysisProgress("Opening dump file", "Reading document stream", 0.05f),
                    selectedExplorerIds = emptySet(),
                    inspectedItem = null
                )
            }
            try {
                val (displayName, sizeBytes) = repository.inspectDumpSource(uri)
                val index = withContext(Dispatchers.IO) {
                    val stream = repository.openInputStream(uri)
                        ?: throw BinaryParseException(
                            com.example.engine.ParseErrorCode.IO_ERROR,
                            "Unable to open $displayName",
                            "The document provider did not grant read access."
                        )
                    DumpExplorerEngine.parseStream(
                        inputStream = stream,
                        sourceName = displayName,
                        sourceSizeBytes = sizeBytes,
                        isCancelled = { cancelExplorerFlag.get() },
                        onProgress = { stage, detail, frac ->
                            _uiState.update { it.copy(explorerProgress = AnalysisProgress(stage, detail, frac)) }
                        }
                    )
                }
                applyNewDumpIndex(index)
            } catch (e: AnalysisCancelledException) {
                _uiState.update { it.copy(isIndexingDump = false, explorerProgress = null) }
                _snackbarEvents.tryEmit("Dump indexing cancelled")
            } catch (e: OutOfMemoryError) {
                _uiState.update {
                    it.copy(
                        isIndexingDump = false,
                        explorerProgress = null,
                        explorerErrorTitle = "Out of memory indexing dump file",
                        explorerErrorDetail = "The selected dump file exceeded available heap memory."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isIndexingDump = false,
                        explorerProgress = null,
                        explorerErrorTitle = "Failed to open dump file",
                        explorerErrorDetail = e.message ?: "Unsupported or unreadable file format."
                    )
                }
            }
        }
    }

    fun openGeneratedDumpInExplorer() {
        val artifact = _uiState.value.session?.exportArtifacts?.get(ExportFormat.DUMP_CS) ?: run {
            _snackbarEvents.tryEmit("Generate a dump.cs first")
            return
        }
        val bytes = artifact.content.toByteArray(StandardCharsets.UTF_8)
        activeExplorerJob?.cancel()
        cancelExplorerFlag.set(false)
        _uiState.update {
            it.copy(
                activeDestination = PrimaryDestination.DUMP_EXPLORER,
                isIndexingDump = true,
                explorerErrorTitle = null,
                explorerErrorDetail = null,
                explorerProgress = AnalysisProgress("Indexing generated dump.cs", "Building fast search index", 0.1f),
                selectedExplorerIds = emptySet(),
                inspectedItem = null
            )
        }
        activeExplorerJob = viewModelScope.launch {
            try {
                val index = withContext(Dispatchers.Default) {
                    DumpExplorerEngine.parseStream(
                        inputStream = ByteArrayInputStream(bytes),
                        sourceName = ExportFormat.DUMP_CS.fileName,
                        sourceSizeBytes = bytes.size.toLong(),
                        isCancelled = { cancelExplorerFlag.get() },
                        onProgress = { stage, detail, frac ->
                            _uiState.update { it.copy(explorerProgress = AnalysisProgress(stage, detail, frac)) }
                        }
                    )
                }
                applyNewDumpIndex(index)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isIndexingDump = false,
                        explorerProgress = null,
                        explorerErrorTitle = "Failed to index dump.cs",
                        explorerErrorDetail = e.message
                    )
                }
            }
        }
    }

    fun cancelDumpIndexing() {
        cancelExplorerFlag.set(true)
        activeExplorerJob?.cancel()
        _uiState.update { it.copy(isIndexingDump = false, explorerProgress = null) }
    }

    private fun applyNewDumpIndex(index: DumpIndex) {
        val state = _uiState.value
        val results = DumpExplorerEngine.queryItems(
            index = index,
            query = "",
            filter = state.explorerFilter,
            sort = state.explorerSort,
            namespaceFilter = null
        )
        _uiState.update {
            it.copy(
                isIndexingDump = false,
                explorerProgress = null,
                dumpIndex = index,
                explorerQuery = "",
                explorerNamespaceFilter = null,
                explorerResults = results,
                explorerVisibleCount = EXPLORER_PAGE_SIZE,
                selectedExplorerIds = emptySet(),
                inspectedItem = null
            )
        }
        _snackbarEvents.tryEmit("Indexed ${index.types.size} types, ${index.methods.size} methods in ${index.parseDurationMillis} ms")
    }

    fun updateExplorerQuery(query: String) {
        _uiState.update { it.copy(explorerQuery = query, explorerVisibleCount = EXPLORER_PAGE_SIZE) }
        recomputeExplorerResults()
    }

    fun updateExplorerFilter(filter: DumpFilterKind) {
        _uiState.update { it.copy(explorerFilter = filter, explorerVisibleCount = EXPLORER_PAGE_SIZE) }
        recomputeExplorerResults()
    }

    fun updateExplorerSort(sort: DumpSortOrder) {
        _uiState.update { it.copy(explorerSort = sort, explorerVisibleCount = EXPLORER_PAGE_SIZE) }
        recomputeExplorerResults()
    }

    fun updateExplorerNamespace(ns: String?) {
        _uiState.update { it.copy(explorerNamespaceFilter = ns, explorerVisibleCount = EXPLORER_PAGE_SIZE) }
        recomputeExplorerResults()
    }

    private fun recomputeExplorerResults() {
        val state = _uiState.value
        val index = state.dumpIndex ?: return
        viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                DumpExplorerEngine.queryItems(
                    index = index,
                    query = state.explorerQuery,
                    filter = state.explorerFilter,
                    sort = state.explorerSort,
                    namespaceFilter = state.explorerNamespaceFilter
                )
            }
            _uiState.update { it.copy(explorerResults = filtered) }
        }
    }

    fun loadMoreExplorerItems() {
        _uiState.update { it.copy(explorerVisibleCount = it.explorerVisibleCount + EXPLORER_PAGE_SIZE) }
    }

    fun toggleExplorerSelection(id: String) {
        _uiState.update { current ->
            val next = if (id in current.selectedExplorerIds) current.selectedExplorerIds - id else current.selectedExplorerIds + id
            current.copy(selectedExplorerIds = next)
        }
    }

    fun selectAllFilteredExplorerItems() {
        _uiState.update { current ->
            current.copy(selectedExplorerIds = current.explorerResults.mapTo(LinkedHashSet()) { it.id })
        }
    }

    fun clearExplorerSelection() {
        _uiState.update { it.copy(selectedExplorerIds = emptySet()) }
    }

    fun inspectExplorerItem(item: DumpExplorerItem?) {
        _uiState.update { it.copy(inspectedItem = item) }
    }

    fun copyDeclaration(label: String, text: String) {
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        _snackbarEvents.tryEmit("Copied $label")
    }

    fun prepareSelectedExport(asJson: Boolean): Pair<String, String>? {
        val state = _uiState.value
        val index = state.dumpIndex ?: return null
        val selectedIds = state.selectedExplorerIds
        if (selectedIds.isEmpty()) return null

        val allSelected = buildList {
            index.allTypeItems.filterTo(this) { it.id in selectedIds }
            index.allMethodItems.filterTo(this) { it.id in selectedIds }
            index.allFieldItems.filterTo(this) { it.id in selectedIds }
            index.allNamespaceItems.filterTo(this) { it.id in selectedIds }
        }
        if (allSelected.isEmpty()) return null

        val content = if (asJson) {
            DumpExplorerEngine.exportSelectedAsJson(index.sourceName, allSelected)
        } else {
            DumpExplorerEngine.exportSelectedAsCs(index.sourceName, allSelected)
        }
        val fileName = if (asJson) "selected_metadata.json" else "selected_metadata.cs"
        val mime = if (asJson) "application/json" else "text/plain"
        pendingExportBytes = content.toByteArray(StandardCharsets.UTF_8)
        pendingExportName = fileName
        return fileName to mime
    }

    private fun buildReadyRecords(artifacts: Map<ExportFormat, com.example.engine.ExportArtifact>): List<ExportedFileRecord> =
        artifacts.values.map { art ->
            ExportedFileRecord(
                format = art.format,
                fileName = art.format.fileName,
                mimeType = art.format.mimeType,
                byteSize = art.byteSize,
                status = ExportSaveStatus.READY
            )
        }

    override fun onCleared() {
        super.onCleared()
        cancelDumpFlag.set(true)
        cancelExplorerFlag.set(true)
        activeDumpJob?.cancel()
        activeExplorerJob?.cancel()
        repository.cleanupTempFiles()
    }
}
