package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.DumpExplorerItem
import com.example.engine.DumpFilterKind
import com.example.engine.DumpSortOrder
import com.example.engine.formatFileSize
import com.example.ui.ToolkitUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.SearchBarField
import com.example.ui.theme.CyanToken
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
import com.example.ui.theme.IrisVioletContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.RoseError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DumpExplorerScreen(
    uiState: ToolkitUiState,
    onOpenDumpFile: () -> Unit,
    onCancelIndexing: () -> Unit,
    onDismissError: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (DumpFilterKind) -> Unit,
    onSortChange: (DumpSortOrder) -> Unit,
    onNamespaceChange: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAllFiltered: () -> Unit,
    onClearSelection: () -> Unit,
    onInspectItem: (DumpExplorerItem?) -> Unit,
    onCopyDeclaration: (String, String) -> Unit,
    onExportSelectedCs: () -> Unit,
    onExportSelectedJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val index = uiState.dumpIndex
    val visibleItems = remember(uiState.explorerResults, uiState.explorerVisibleCount) {
        uiState.explorerResults.take(uiState.explorerVisibleCount)
    }
    val remainingCount = (uiState.explorerResults.size - visibleItems.size).coerceAtLeast(0)

    var sortMenuOpen by remember { mutableStateOf(false) }
    var namespaceMenuOpen by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .testTag("explorer_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Open Dump button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dump Explorer",
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary
                        )
                        Text(
                            text = index?.let {
                                "${it.sourceName} • ${formatFileSize(it.sourceSizeBytes)} • ${it.types.size} types, ${it.methods.size} methods, ${it.fields.size} fields"
                            } ?: "Read-only static metadata inspector for dump.cs files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenDumpFile,
                        enabled = !uiState.isIndexingDump,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IrisViolet),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_dump_button")
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Dump", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (uiState.explorerErrorTitle != null) {
                item {
                    ErrorBanner(
                        title = uiState.explorerErrorTitle,
                        detail = uiState.explorerErrorDetail,
                        onDismiss = onDismissError
                    )
                }
            }

            // Indexing progress
            if (uiState.isIndexingDump && uiState.explorerProgress != null) {
                item {
                    val prog = uiState.explorerProgress
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(prog.stage, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                TextButton(onClick = onCancelIndexing, modifier = Modifier.testTag("cancel_indexing_button")) {
                                    Icon(Icons.Outlined.Stop, contentDescription = null, tint = RoseError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel", color = RoseError)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { prog.fraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = IrisVioletBright,
                                trackColor = NavyElevated
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(prog.detail, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                    }
                }
            }

            // Search + filter + sort controls (always accessible once ready or empty)
            item {
                SearchBarField(
                    query = uiState.explorerQuery,
                    placeholder = "Search classes, methods, fields, namespaces…",
                    onQueryChange = onQueryChange,
                    testTag = "explorer_search_input"
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DumpFilterKind.entries.forEach { kind ->
                        val selected = uiState.explorerFilter == kind
                        FilterChip(
                            selected = selected,
                            onClick = { onFilterChange(kind) },
                            label = { Text(kind.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IrisVioletContainer,
                                selectedLabelColor = IrisVioletBright,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = InkSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HairlineBorder,
                                selectedBorderColor = IrisViolet.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("filter_${kind.name.lowercase()}")
                        )
                    }
                }
            }

            if (index != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.explorerResults.size} result(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (index.namespaces.isNotEmpty() && uiState.explorerFilter != DumpFilterKind.NAMESPACES) {
                                Box {
                                    TextButton(
                                        onClick = { namespaceMenuOpen = true },
                                        modifier = Modifier.testTag("namespace_filter_button")
                                    ) {
                                        Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricBlueBright)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = uiState.explorerNamespaceFilter?.ifEmpty { "<global>" } ?: "Namespace",
                                            color = if (uiState.explorerNamespaceFilter != null) ElectricBlueBright else InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = namespaceMenuOpen,
                                        onDismissRequest = { namespaceMenuOpen = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("All namespaces") },
                                            onClick = {
                                                namespaceMenuOpen = false
                                                onNamespaceChange(null)
                                            }
                                        )
                                        index.namespaces.take(80).forEach { ns ->
                                            DropdownMenuItem(
                                                text = { Text("${ns.name.ifEmpty { "<global>" }} (${ns.typeCount})") },
                                                onClick = {
                                                    namespaceMenuOpen = false
                                                    onNamespaceChange(ns.name)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Box {
                                TextButton(
                                    onClick = { sortMenuOpen = true },
                                    modifier = Modifier.testTag("sort_button")
                                ) {
                                    Icon(Icons.Outlined.Sort, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkSecondary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(uiState.explorerSort.label, color = InkSecondary)
                                }
                                DropdownMenu(
                                    expanded = sortMenuOpen,
                                    onDismissRequest = { sortMenuOpen = false }
                                ) {
                                    DumpSortOrder.entries.forEach { order ->
                                        DropdownMenuItem(
                                            text = { Text(order.label) },
                                            onClick = {
                                                sortMenuOpen = false
                                                onSortChange(order)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-select export bar
                item {
                    AnimatedVisibility(visible = uiState.selectedExplorerIds.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElectricBlueContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selection_action_bar")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${uiState.selectedExplorerIds.size} selected",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = InkPrimary
                                    )
                                    Row {
                                        TextButton(onClick = onSelectAllFiltered) {
                                            Text("Select All", color = ElectricBlueBright)
                                        }
                                        TextButton(onClick = onClearSelection) {
                                            Text("Clear", color = InkSecondary)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onExportSelectedCs,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("export_selected_cs_button")
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export .cs", style = MaterialTheme.typography.labelLarge)
                                    }
                                    OutlinedButton(
                                        onClick = onExportSelectedJson,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricBlueBright),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("export_selected_json_button")
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export .json", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Empty / Warnings / Results
            if (index == null && !uiState.isIndexingDump) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Code,
                        title = "No dump.cs loaded",
                        subtitle = "Open a previously generated dump.cs file to search classes, methods, fields, and namespaces offline.",
                        action = {
                            OutlinedButton(
                                onClick = onOpenDumpFile,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IrisVioletBright),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Choose dump.cs", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    )
                }
            } else if (index != null && visibleItems.isEmpty() && !uiState.isIndexingDump) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Tag,
                        title = "No matching declarations",
                        subtitle = if (index.warnings.isNotEmpty()) {
                            index.warnings.first()
                        } else {
                            "Try a shorter search term, clear the namespace filter, or switch to All."
                        }
                    )
                }
            } else {
                items(items = visibleItems, key = { it.id }) { item ->
                    val isSelected = item.id in uiState.selectedExplorerIds
                    ExplorerResultRow(
                        item = item,
                        isSelected = isSelected,
                        onToggleSelect = { onToggleSelect(item.id) },
                        onClick = { onInspectItem(item) }
                    )
                }

                if (remainingCount > 0) {
                    item {
                        OutlinedButton(
                            onClick = onLoadMore,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricBlueBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_more_button")
                        ) {
                            Text(
                                text = "Load More ($remainingCount remaining)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    // Detail inspection sheet
    val inspected = uiState.inspectedItem
    if (inspected != null) {
        ModalBottomSheet(
            onDismissRequest = { onInspectItem(null) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ExplorerItemDetailSheet(
                item = inspected,
                isSelected = inspected.id in uiState.selectedExplorerIds,
                onToggleSelect = { onToggleSelect(inspected.id) },
                onCopy = { onCopyDeclaration(inspected.displayName, inspected.copyableText) },
                onFilterByNamespace = if (inspected.namespace.isNotEmpty() && inspected is DumpExplorerItem.NamespaceItem) {
                    {
                        onNamespaceChange(inspected.namespace)
                        onFilterChange(DumpFilterKind.CLASSES)
                        onInspectItem(null)
                    }
                } else null
            )
        }
    }
}

@Composable
private fun ExplorerResultRow(
    item: DumpExplorerItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit
) {
    val (badgeLabel, badgeColor, icon) = when (item) {
        is DumpExplorerItem.TypeItem -> Triple(item.entry.keyword.uppercase(), IrisVioletBright, Icons.Outlined.DataObject)
        is DumpExplorerItem.MethodItem -> Triple("METHOD", ElectricBlueBright, Icons.Outlined.Functions)
        is DumpExplorerItem.FieldItem -> Triple("FIELD", EmeraldOk, Icons.Outlined.Tag)
        is DumpExplorerItem.NamespaceItem -> Triple("NS", CyanToken, Icons.Outlined.Layers)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isSelected) ElectricBlue.copy(alpha = 0.7f) else HairlineBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("explorer_item_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleSelect) {
                Icon(
                    imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = if (isSelected) "Deselect ${item.displayName}" else "Select ${item.displayName}",
                    tint = if (isSelected) ElectricBlueBright else InkTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(badgeColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.lineNumber > 0) {
                    Text(
                        text = "Line ${item.lineNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerItemDetailSheet(
    item: DumpExplorerItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onCopy: () -> Unit,
    onFilterByNamespace: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = item.displayName,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
            color = InkPrimary
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = InkSecondary
        )

        HorizontalDivider(color = HairlineBorder)

        // Declaration code block
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(GraphiteBackground)
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                text = item.copyableText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = InkPrimary
            )
        }

        // Structured details
        when (item) {
            is DumpExplorerItem.TypeItem -> {
                DetailRow("Kind", item.entry.keyword)
                if (item.entry.namespace.isNotEmpty()) DetailRow("Namespace", item.entry.namespace)
                if (item.entry.imageName.isNotEmpty()) DetailRow("Assembly", item.entry.imageName)
                item.entry.typeDefIndex?.let { DetailRow("TypeDefIndex", it.toString()) }
                item.entry.metadataToken?.let { DetailRow("Metadata Token", it, CyanToken) }
                DetailRow("Members", "${item.entry.methodCount} methods, ${item.entry.fieldCount} fields, ${item.entry.propertyCount} properties")
                DetailRow("Source Line", item.entry.lineNumber.toString())
            }
            is DumpExplorerItem.MethodItem -> {
                DetailRow("Declaring Type", item.entry.declaringType)
                DetailRow("Return Type", item.entry.returnType)
                DetailRow("Parameters", item.entry.signature)
                item.entry.rva?.let { DetailRow("RVA (from dump)", it, IrisVioletBright) }
                item.entry.va?.let { DetailRow("VA (from dump)", it, ElectricBlueBright) }
                item.entry.fileOffset?.let { DetailRow("File Offset", it) }
                item.entry.metadataToken?.let { DetailRow("Metadata Token", it, CyanToken) }
                item.entry.slot?.let { DetailRow("VTable Slot", it) }
                DetailRow("Source Line", item.entry.lineNumber.toString())
            }
            is DumpExplorerItem.FieldItem -> {
                DetailRow("Declaring Type", item.entry.declaringType)
                DetailRow("Field Type", item.entry.fieldType)
                item.entry.fieldOffset?.let { DetailRow("Offset (from dump)", it, EmeraldOk) }
                item.entry.fieldIndex?.let { DetailRow("Field Index", it.toString()) }
                item.entry.metadataToken?.let { DetailRow("Metadata Token", it, CyanToken) }
                DetailRow("Source Line", item.entry.lineNumber.toString())
            }
            is DumpExplorerItem.NamespaceItem -> {
                DetailRow("Types", item.entry.typeCount.toString())
                DetailRow("Methods", item.entry.methodCount.toString())
                DetailRow("Fields", item.entry.fieldCount.toString())
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onCopy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("copy_declaration_button")
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onToggleSelect,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("toggle_select_detail_button")
            ) {
                Text(if (isSelected) "Deselect" else "Select for Export", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (onFilterByNamespace != null) {
            OutlinedButton(
                onClick = onFilterByNamespace,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = IrisVioletBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Browse Classes in Namespace", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = InkPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = InkTertiary)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            color = valueColor
        )
    }
}
