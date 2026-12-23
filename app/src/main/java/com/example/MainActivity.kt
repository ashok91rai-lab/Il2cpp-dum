package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.DumpExplorerItem
import com.example.engine.DumpFilterKind
import com.example.engine.DumpSortOrder
import com.example.engine.ExportFormat
import com.example.engine.ExportedFileRecord
import com.example.ui.PrimaryDestination
import com.example.ui.ToolkitUiState
import com.example.ui.ToolkitViewModel
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.DumpExplorerScreen
import com.example.ui.screens.MetadataDumperScreen
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.Il2CppToolkitTheme
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.IrisVioletBright
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Il2CppToolkitTheme {
                ToolkitApp()
            }
        }
    }
}

@Composable
fun ToolkitApp(viewModel: ToolkitViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = uiState.activeDestination == PrimaryDestination.DUMP_EXPLORER) {
        viewModel.selectDestination(PrimaryDestination.METADATA_DUMPER)
    }

    val binaryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBinary(it) } }

    val metadataPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importMetadata(it) } }

    val dumpFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.openDumpFile(it) } }

    val outputFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let { viewModel.setOutputFolder(it) } }

    val exportTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { viewModel.writePendingExport(it) } }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.writePendingExport(it) } }

    ToolkitAppScaffold(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSelectDestination = viewModel::selectDestination,
        onOpenSettings = { viewModel.toggleSettingsDialog(true) },
        onPickBinary = { binaryPicker.launch(arrayOf("*/*")) },
        onPickMetadata = { metadataPicker.launch(arrayOf("*/*")) },
        onRemoveBinary = viewModel::removeBinary,
        onRemoveMetadata = viewModel::removeMetadata,
        onChooseOutputFolder = { outputFolderPicker.launch(null) },
        onOpenOutputFolder = viewModel::openOutputFolder,
        onStartDump = viewModel::startAnalysis,
        onCancelDump = viewModel::cancelAnalysis,
        onDismissError = viewModel::clearError,
        onSaveAllToFolder = viewModel::saveOutputsToSelectedFolder,
        onPreviewFormat = viewModel::togglePreviewFormat,
        onSaveSingleFormat = { format ->
            val prepared = viewModel.prepareSingleExport(format)
            if (prepared != null) {
                if (prepared.second == "application/json") exportJsonLauncher.launch(prepared.first)
                else exportTextLauncher.launch(prepared.first)
            }
        },
        onReopenExported = viewModel::openExportedFile,
        onShareExported = viewModel::shareExportedFile,
        onExploreGeneratedDump = viewModel::openGeneratedDumpInExplorer,
        onOpenDumpFile = { dumpFilePicker.launch(arrayOf("*/*")) },
        onCancelIndexing = viewModel::cancelDumpIndexing,
        onDismissExplorerError = viewModel::clearExplorerError,
        onExplorerQueryChange = viewModel::updateExplorerQuery,
        onExplorerFilterChange = viewModel::updateExplorerFilter,
        onExplorerSortChange = viewModel::updateExplorerSort,
        onExplorerNamespaceChange = viewModel::updateExplorerNamespace,
        onExplorerLoadMore = viewModel::loadMoreExplorerItems,
        onToggleExplorerSelect = viewModel::toggleExplorerSelection,
        onSelectAllFiltered = viewModel::selectAllFilteredExplorerItems,
        onClearSelection = viewModel::clearExplorerSelection,
        onInspectItem = viewModel::inspectExplorerItem,
        onCopyDeclaration = viewModel::copyDeclaration,
        onExportSelectedCs = {
            viewModel.prepareSelectedExport(asJson = false)?.let { exportTextLauncher.launch(it.first) }
        },
        onExportSelectedJson = {
            viewModel.prepareSelectedExport(asJson = true)?.let { exportJsonLauncher.launch(it.first) }
        }
    )

    if (uiState.showSettingsDialog) {
        SettingsDialog(
            backend = uiState.activeBackend,
            nativeUnavailableReason = uiState.nativeUnavailableReason,
            settings = uiState.settings,
            onUpdateSettings = viewModel::updateSettings,
            onDismiss = { viewModel.toggleSettingsDialog(false) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolkitAppScaffold(
    uiState: ToolkitUiState,
    snackbarHostState: SnackbarHostState,
    onSelectDestination: (PrimaryDestination) -> Unit,
    onOpenSettings: () -> Unit,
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
    onOpenDumpFile: () -> Unit,
    onCancelIndexing: () -> Unit,
    onDismissExplorerError: () -> Unit,
    onExplorerQueryChange: (String) -> Unit,
    onExplorerFilterChange: (DumpFilterKind) -> Unit,
    onExplorerSortChange: (DumpSortOrder) -> Unit,
    onExplorerNamespaceChange: (String?) -> Unit,
    onExplorerLoadMore: () -> Unit,
    onToggleExplorerSelect: (String) -> Unit,
    onSelectAllFiltered: () -> Unit,
    onClearSelection: () -> Unit,
    onInspectItem: (DumpExplorerItem?) -> Unit,
    onCopyDeclaration: (String, String) -> Unit,
    onExportSelectedCs: () -> Unit,
    onExportSelectedJson: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = InkPrimary
                        ),
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = InkPrimary
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.settings_content_desc),
                                    tint = InkSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    )
                    HorizontalDivider(
                        color = HairlineBorder,
                        thickness = 1.dp,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            NavigationBarItem(
                                selected = uiState.activeDestination == PrimaryDestination.METADATA_DUMPER,
                                onClick = { onSelectDestination(PrimaryDestination.METADATA_DUMPER) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeDestination == PrimaryDestination.METADATA_DUMPER)
                                            Icons.Rounded.Code else Icons.Outlined.Code,
                                        contentDescription = stringResource(R.string.nav_dumper)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_dumper)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary
                                ),
                                modifier = Modifier.testTag("nav_dumper")
                            )
                            NavigationBarItem(
                                selected = uiState.activeDestination == PrimaryDestination.DUMP_EXPLORER,
                                onClick = { onSelectDestination(PrimaryDestination.DUMP_EXPLORER) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeDestination == PrimaryDestination.DUMP_EXPLORER)
                                            Icons.AutoMirrored.Rounded.ManageSearch else Icons.AutoMirrored.Outlined.ManageSearch,
                                        contentDescription = stringResource(R.string.nav_explorer)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_explorer)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = IrisVioletBright,
                                    selectedTextColor = IrisVioletBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary
                                ),
                                modifier = Modifier.testTag("nav_explorer")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        NavigationRailItem(
                            selected = uiState.activeDestination == PrimaryDestination.METADATA_DUMPER,
                            onClick = { onSelectDestination(PrimaryDestination.METADATA_DUMPER) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeDestination == PrimaryDestination.METADATA_DUMPER)
                                        Icons.Rounded.Code else Icons.Outlined.Code,
                                    contentDescription = stringResource(R.string.nav_dumper)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_dumper_short)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ElectricBlueBright,
                                selectedTextColor = ElectricBlueBright,
                                indicatorColor = ElectricBlueContainer,
                                unselectedIconColor = InkSecondary,
                                unselectedTextColor = InkSecondary
                            ),
                            modifier = Modifier.testTag("nav_dumper")
                        )
                        NavigationRailItem(
                            selected = uiState.activeDestination == PrimaryDestination.DUMP_EXPLORER,
                            onClick = { onSelectDestination(PrimaryDestination.DUMP_EXPLORER) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeDestination == PrimaryDestination.DUMP_EXPLORER)
                                        Icons.AutoMirrored.Rounded.ManageSearch else Icons.AutoMirrored.Outlined.ManageSearch,
                                    contentDescription = stringResource(R.string.nav_explorer)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_explorer_short)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = IrisVioletBright,
                                selectedTextColor = IrisVioletBright,
                                indicatorColor = ElectricBlueContainer,
                                unselectedIconColor = InkSecondary,
                                unselectedTextColor = InkSecondary
                            ),
                            modifier = Modifier.testTag("nav_explorer")
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    VerticalDivider(color = HairlineBorder, thickness = 1.dp)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = uiState.activeDestination,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "destination_transition"
                    ) { dest ->
                        when (dest) {
                            PrimaryDestination.METADATA_DUMPER -> {
                                MetadataDumperScreen(
                                    uiState = uiState,
                                    onPickBinary = onPickBinary,
                                    onPickMetadata = onPickMetadata,
                                    onRemoveBinary = onRemoveBinary,
                                    onRemoveMetadata = onRemoveMetadata,
                                    onChooseOutputFolder = onChooseOutputFolder,
                                    onOpenOutputFolder = onOpenOutputFolder,
                                    onStartDump = onStartDump,
                                    onCancelDump = onCancelDump,
                                    onDismissError = onDismissError,
                                    onSaveAllToFolder = onSaveAllToFolder,
                                    onPreviewFormat = onPreviewFormat,
                                    onSaveSingleFormat = onSaveSingleFormat,
                                    onReopenExported = onReopenExported,
                                    onShareExported = onShareExported,
                                    onExploreGeneratedDump = onExploreGeneratedDump
                                )
                            }

                            PrimaryDestination.DUMP_EXPLORER -> {
                                DumpExplorerScreen(
                                    uiState = uiState,
                                    onOpenDumpFile = onOpenDumpFile,
                                    onCancelIndexing = onCancelIndexing,
                                    onDismissError = onDismissExplorerError,
                                    onQueryChange = onExplorerQueryChange,
                                    onFilterChange = onExplorerFilterChange,
                                    onSortChange = onExplorerSortChange,
                                    onNamespaceChange = onExplorerNamespaceChange,
                                    onLoadMore = onExplorerLoadMore,
                                    onToggleSelect = onToggleExplorerSelect,
                                    onSelectAllFiltered = onSelectAllFiltered,
                                    onClearSelection = onClearSelection,
                                    onInspectItem = onInspectItem,
                                    onCopyDeclaration = onCopyDeclaration,
                                    onExportSelectedCs = onExportSelectedCs,
                                    onExportSelectedJson = onExportSelectedJson
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
