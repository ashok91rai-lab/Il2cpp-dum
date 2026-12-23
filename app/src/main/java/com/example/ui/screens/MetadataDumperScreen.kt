package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Launch
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.ExportArtifact
import com.example.engine.ExportFormat
import com.example.engine.ExportSaveStatus
import com.example.engine.ExportedFileRecord
import com.example.engine.formatFileSize
import com.example.ui.ToolkitUiState
import com.example.ui.components.CompatibilityIssueRow
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FileImportCard
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GraphiteBackground
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.IrisVioletBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.RoseError

@Composable
fun MetadataDumperScreen(
    uiState: ToolkitUiState,
    onPickBinary: () -> Unit,
    onPickMetadata: () -> Unit,
    onRemoveBinary: () -> Unit,
    onRemoveMetadata: () -> Unit,
    onChooseOutputFolder: () -> Unit,
    onOpenOutputFolder: () -> Unit,
    onStartDump: () -> Unit,
    onCancelDump: () -> Unit,
    onDismissError: () -> Unit,
    onSaveAllToFolder: () -> Unit,
    onPreviewFormat: (ExportFormat?) -> Unit,
    onSaveSingleFormat: (ExportFormat) -> Unit,
    onReopenExported: (ExportedFileRecord) -> Unit,
    onShareExported: (ExportedFileRecord) -> Unit,
    onExploreGeneratedDump: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .testTag("dumper_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Minimal section header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Metadata Dumper",
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Select libil2cpp.so and global-metadata.dat to validate and export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (uiState.activeBackend.isNativeRust)
                            EmeraldOk.copy(alpha = 0.14f) else ElectricBlue.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.activeBackend.isNativeRust)
                                EmeraldOk.copy(alpha = 0.45f) else ElectricBlue.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = if (uiState.activeBackend.isNativeRust) "RUST JNI" else "KOTLIN",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (uiState.activeBackend.isNativeRust) EmeraldOk else ElectricBlueBright,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (uiState.errorTitle != null) {
                item {
                    ErrorBanner(
                        title = uiState.errorTitle,
                        detail = uiState.errorDetail,
                        onDismiss = onDismissError
                    )
                }
            }

            // Input 1: libil2cpp.so
            item {
                FileImportCard(
                    title = "Native Binary",
                    expectedFileName = "libil2cpp.so",
                    description = "ELF32/ELF64 shared library for architecture check and symbol verification.",
                    icon = Icons.Outlined.Memory,
                    accentColor = ElectricBlueBright,
                    fileInfo = uiState.binaryInfo,
                    isImporting = uiState.isImportingBinary,
                    onPickFile = onPickBinary,
                    onRemoveFile = onRemoveBinary,
                    pickButtonTag = "pick_binary_button",
                    removeButtonTag = "remove_binary_button"
                )
            }

            // Input 2: global-metadata.dat
            item {
                FileImportCard(
                    title = "Metadata File",
                    expectedFileName = "global-metadata.dat",
                    description = "IL2CPP metadata table (magic 0xFAB11BAF, versions v24 / v27 / v29 / v31).",
                    icon = Icons.Outlined.DataObject,
                    accentColor = IrisVioletBright,
                    fileInfo = uiState.metadataInfo,
                    isImporting = uiState.isImportingMetadata,
                    onPickFile = onPickMetadata,
                    onRemoveFile = onRemoveMetadata,
                    pickButtonTag = "pick_metadata_button",
                    removeButtonTag = "remove_metadata_button"
                )
            }

            // Export Location (SAF OpenDocumentTree)
            item {
                OutputFolderCard(
                    folderName = uiState.outputFolderDisplayName,
                    hasFolder = uiState.outputFolderUriString != null,
                    onChooseFolder = onChooseOutputFolder,
                    onOpenFolder = onOpenOutputFolder
                )
            }

            // Generate Dump button + real progress
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val canRun = (uiState.binaryInfo != null || uiState.metadataInfo != null) && !uiState.isAnalyzing
                    if (uiState.isAnalyzing) {
                        Button(
                            onClick = onCancelDump,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("cancel_dump_button")
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cancel Processing", style = MaterialTheme.typography.titleSmall)
                        }
                    } else {
                        Button(
                            onClick = onStartDump,
                            enabled = canRun,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricBlue,
                                disabledContainerColor = NavyElevated,
                                disabledContentColor = InkTertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("run_dump_button")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    uiState.binaryInfo != null && uiState.metadataInfo != null -> "Generate Dump"
                                    uiState.metadataInfo != null -> "Generate Dump (Metadata Only)"
                                    uiState.binaryInfo != null -> "Validate Binary & Generate Report"
                                    else -> "Generate Dump"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.isAnalyzing && uiState.progress != null) {
                        uiState.progress?.let { prog ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = prog.stage,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "${(prog.fraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ElectricBlueBright
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { prog.fraction.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = ElectricBlueBright,
                                        trackColor = NavyElevated
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = prog.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Output files list (only when real processing finished)
            val session = uiState.session
            if (session != null && uiState.exportedFiles.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Output Files",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = "Processed in ${session.durationMillis} ms • ${session.backend.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                        if (uiState.outputFolderUriString != null) {
                            OutlinedButton(
                                onClick = onSaveAllToFolder,
                                enabled = !uiState.isSavingToFolder,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricBlueBright),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("save_all_to_folder_button")
                            ) {
                                if (uiState.isSavingToFolder) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricBlueBright
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Saving…", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save All", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                items(items = uiState.exportedFiles, key = { it.format.name }) { record ->
                    val artifact = session.exportArtifacts[record.format]
                    ExportedOutputRow(
                        record = record,
                        artifact = artifact,
                        isPreviewOpen = uiState.previewFormat == record.format,
                        maxPreviewLines = uiState.settings.maxPreviewLines,
                        onTogglePreview = { onPreviewFormat(record.format) },
                        onSaveSingle = { onSaveSingleFormat(record.format) },
                        onReopen = { onReopenExported(record) },
                        onShare = { onShareExported(record) },
                        onExplore = if (record.format == ExportFormat.DUMP_CS) onExploreGeneratedDump else null
                    )
                }

                // Validation findings (only real warnings/errors/confirmations from parsing)
                if (uiState.settings.includeCompatibilityWarnings && session.compatibilityIssues.isNotEmpty()) {
                    item {
                        Text(
                            text = "Validation Status",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(session.compatibilityIssues.size) { idx ->
                        CompatibilityIssueRow(issue = session.compatibilityIssues[idx])
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun OutputFolderCard(
    folderName: String?,
    hasFolder: Boolean,
    onChooseFolder: () -> Unit,
    onOpenFolder: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (hasFolder) EmeraldOk.copy(alpha = 0.45f) else HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (hasFolder) EmeraldOk.copy(alpha = 0.14f) else NavyElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = if (hasFolder) EmeraldOk else InkSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export Location",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary
                    )
                    Text(
                        text = folderName ?: "No output folder selected (choose via Android SAF)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (hasFolder) MonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily
                        ),
                        color = if (hasFolder) EmeraldOk else InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onChooseFolder,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("choose_output_folder_button")
                ) {
                    Text(
                        text = if (hasFolder) "Change Folder" else "Choose Folder",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                OutlinedButton(
                    onClick = onOpenFolder,
                    enabled = hasFolder,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (hasFolder) ElectricBlue.copy(alpha = 0.55f) else HairlineBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = ElectricBlueBright,
                        disabledContentColor = InkTertiary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_output_folder_button")
                ) {
                    Icon(Icons.Outlined.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Folder", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ExportedOutputRow(
    record: ExportedFileRecord,
    artifact: ExportArtifact?,
    isPreviewOpen: Boolean,
    maxPreviewLines: Int,
    onTogglePreview: () -> Unit,
    onSaveSingle: () -> Unit,
    onReopen: () -> Unit,
    onShare: () -> Unit,
    onExplore: (() -> Unit)?
) {
    val (statusText, statusColor) = when (record.status) {
        ExportSaveStatus.SAVED -> "SAVED" to EmeraldOk
        ExportSaveStatus.FAILED -> "FAILED" to RoseError
        ExportSaveStatus.READY -> "READY" to ElectricBlueBright
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                isPreviewOpen -> ElectricBlue.copy(alpha = 0.65f)
                record.status == ExportSaveStatus.SAVED -> EmeraldOk.copy(alpha = 0.45f)
                record.status == ExportSaveStatus.FAILED -> RoseError.copy(alpha = 0.5f)
                else -> HairlineBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElectricBlueContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = record.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(formatFileSize(record.byteSize.toLong()))
                            if (artifact != null) append(" • ${artifact.lineCount} lines")
                            record.errorMessage?.let { append(" • $it") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (record.status == ExportSaveStatus.FAILED) RoseError else InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onTogglePreview,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("preview_${record.format.name.lowercase()}")
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPreviewOpen) "Hide" else "View", style = MaterialTheme.typography.labelLarge)
                }

                if (onExplore != null) {
                    OutlinedButton(
                        onClick = onExplore,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = IrisVioletBright),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("explore_generated_dump_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ManageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Explore", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (record.status == ExportSaveStatus.SAVED && record.documentUriString != null) {
                    IconButton(onClick = onReopen, modifier = Modifier.testTag("reopen_${record.format.name.lowercase()}")) {
                        Icon(
                            imageVector = Icons.Outlined.Launch,
                            contentDescription = "Reopen ${record.fileName}",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onShare, modifier = Modifier.testTag("share_${record.format.name.lowercase()}")) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share ${record.fileName}",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = onSaveSingle,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_${record.format.name.lowercase()}")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            AnimatedVisibility(visible = isPreviewOpen && artifact != null) {
                artifact?.let { art ->
                    val snippet = remember(art.content, maxPreviewLines) {
                        val lines = art.content.lineSequence().take(maxPreviewLines).toList()
                        val joined = lines.joinToString("\n")
                        if (art.lineCount > maxPreviewLines) {
                            "$joined\n\n// … showing first $maxPreviewLines of ${art.lineCount} lines."
                        } else joined
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphiteBackground)
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = snippet,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = InkPrimary
                        )
                    }
                }
            }
        }
    }
}
