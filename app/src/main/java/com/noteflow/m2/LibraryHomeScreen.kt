package com.noteflow.m2

import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch

/**
 * Main Outer Menu (Student Notes Library):
 * - Create nested Folders, Blank Notebooks, or Import PDFs inside any folder
 * - 3-dots menu beside every folder with "Color Folder" using the exact SharedGridSpectrumColorPicker
 * - Direct "Sync All" button mirroring all Main Menu folders & PDFs into Drive/Student Notes/Exports/
 */
@Composable
fun LibraryHomeScreen(
    libraryManifest: LibraryManifest,
    libraryStore: LibraryStore,
    onLibraryChanged: (LibraryManifest) -> Unit,
    onOpenNotebook: (LibraryNotebookEntry) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val driveSyncManager = remember(context) { DriveSyncManager(context) }

    var currentFolderId by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncStatusText by remember { mutableStateOf("Last sync: ${driveSyncManager.formatLastSyncTime()}") }
    var pendingSyncAction by remember { mutableStateOf<String?>(null) } // "sync_all", "restore_all", "sync_one:<id>"

    // Dialog states
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewNotebookDialog by remember { mutableStateOf(false) }
    var coloringFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var renamingFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var renamingNotebook by remember { mutableStateOf<LibraryNotebookEntry?>(null) }
    var movingNotebook by remember { mutableStateOf<LibraryNotebookEntry?>(null) }

    fun executeDriveAction(token: String, action: String) {
        scope.launch {
            isSyncing = true
            runCatching {
                when {
                    action == "sync_all" -> {
                        val updated = driveSyncManager.syncWholeLibraryToDrive(
                            accessToken = token,
                            libraryStore = libraryStore,
                            libraryManifest = libraryManifest,
                            onProgress = { msg -> syncStatusText = msg },
                        )
                        onLibraryChanged(updated)
                        "Synced ${updated.folders.size} folder(s) & ${updated.notebooks.size} PDF(s) to Drive/Student Notes/Exports"
                    }
                    action == "restore_all" -> {
                        val restored = driveSyncManager.restoreWholeLibraryFromDrive(
                            accessToken = token,
                            libraryStore = libraryStore,
                            onProgress = { msg -> syncStatusText = msg },
                        )
                        onLibraryChanged(restored)
                        "Restored ${restored.folders.size} folder(s) & ${restored.notebooks.size} notebook(s) from Drive"
                    }
                    action.startsWith("sync_one:") -> {
                        val nbId = action.removePrefix("sync_one:")
                        val entry = libraryManifest.notebooks.firstOrNull { it.id == nbId }
                            ?: error("Notebook not found")
                        val nbStore = NotebookStore(context, entry.id)
                        val nbCache = PageBitmapCache(nbStore)
                        try {
                            val nbManifest = nbStore.loadManifest().copy(title = entry.title)
                            val segments = libraryStore.folderPathSegments(libraryManifest, entry.folderId)
                            val msg = driveSyncManager.syncNotebookAndPdfToDrive(
                                accessToken = token,
                                manifest = nbManifest,
                                store = nbStore,
                                bitmapCache = nbCache,
                                alsoExportPdf = true,
                                folderPathSegments = segments,
                                notebookTitleOverride = entry.title,
                            )
                            val now = System.currentTimeMillis()
                            val updated = libraryManifest.copy(
                                notebooks = libraryManifest.notebooks.map {
                                    if (it.id == entry.id) it.copy(lastSyncedAtMs = now) else it
                                },
                            )
                            libraryStore.saveLibrary(updated)
                            onLibraryChanged(updated)
                            msg
                        } finally {
                            nbCache.closeAll()
                        }
                    }
                    else -> "Sync complete"
                }
            }.onSuccess { msg ->
                isSyncing = false
                syncStatusText = "Last sync: ${driveSyncManager.formatLastSyncTime()}"
                snackbarHostState.showSnackbar(msg)
            }.onFailure { err ->
                isSyncing = false
                syncStatusText = "Sync error"
                snackbarHostState.showSnackbar("Drive sync failed: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        val action = pendingSyncAction ?: "sync_all"
        pendingSyncAction = null
        if (res.resultCode == Activity.RESULT_OK) {
            driveSyncManager.extractTokenFromConsentResult(res.data)
                .onSuccess { token -> executeDriveAction(token, action) }
                .onFailure { err ->
                    scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Drive consent failed") }
                }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Google Drive sign-in cancelled") }
        }
    }

    fun triggerDriveAction(action: String) {
        if (isSyncing) return
        scope.launch {
            when (val outcome = driveSyncManager.requestDriveAuthorization()) {
                is DriveSyncManager.AuthOutcome.Token -> executeDriveAction(outcome.accessToken, action)
                is DriveSyncManager.AuthOutcome.NeedsConsent -> {
                    pendingSyncAction = action
                    driveConsentLauncher.launch(IntentSenderRequest.Builder(outcome.pendingIntent).build())
                }
                is DriveSyncManager.AuthOutcome.Failure -> {
                    snackbarHostState.showSnackbar(outcome.message)
                }
            }
        }
    }

    // Import PDF directly into the current folder as a writable PDF notebook!
    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val displayName = queryDisplayName(context, uri)
                    .removeSuffix(".pdf")
                    .removeSuffix(".PDF")
                    .ifBlank { "Imported PDF" }
                val newEntry = LibraryNotebookEntry(
                    title = displayName,
                    folderId = currentFolderId,
                    isPdfNotebook = true,
                    coverColorArgb = 0xFF00E5FF.toInt(),
                )
                val nbStore = NotebookStore(context, newEntry.id)
                val importer = ImportConverter(context, nbStore)
                val importedPages = importer.importPdf(uri)
                if (importedPages.isEmpty()) error("PDF has no readable pages")
                val nbManifest = NotebookManifest(
                    title = displayName,
                    activePageIndex = 0,
                    pages = importedPages,
                )
                nbStore.saveManifest(nbManifest)
                val nextLib = libraryManifest.copy(notebooks = libraryManifest.notebooks + newEntry)
                libraryStore.saveLibrary(nextLib)
                onLibraryChanged(nextLib)
                newEntry
            }.onSuccess { entry ->
                snackbarHostState.showSnackbar("Imported PDF '${entry.title}' — ready to write & sync!")
                onOpenNotebook(entry)
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Could not import PDF: ${err.localizedMessage ?: "Unsupported PDF"}")
            }
        }
    }

    val childFolders = remember(libraryManifest, currentFolderId) {
        libraryManifest.folders.filter { it.parentFolderId == currentFolderId }.sortedBy { it.name.lowercase() }
    }
    val childNotebooks = remember(libraryManifest, currentFolderId) {
        libraryManifest.notebooks.filter { it.folderId == currentFolderId }.sortedByDescending { it.updatedAtMs }
    }
    val breadcrumbs = remember(libraryManifest, currentFolderId) {
        libraryStore.breadcrumbFolders(libraryManifest, currentFolderId)
    }

    val scheme = darkColorScheme(
        background = Color(0xFF0B0F17),
        surface = Color(0xFF131926),
        surfaceVariant = Color(0xFF1E2738),
        primary = Color(0xFF39FF14),
        onPrimary = Color.Black,
    )

    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = scheme.background,
            topBar = {
                Surface(
                    color = scheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            if (currentFolderId != null) {
                                IconButton(
                                    onClick = {
                                        val parent = libraryManifest.folders.firstOrNull { it.id == currentFolderId }?.parentFolderId
                                        currentFolderId = parent
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                                }
                            }
                            Column(modifier = Modifier.padding(end = 12.dp)) {
                                Text(
                                    text = "Student Notes",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Text(
                                    text = syncStatusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                )
                            }

                            FilledTonalButton(onClick = { showNewFolderDialog = true }) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Folder")
                            }
                            FilledTonalButton(onClick = { showNewNotebookDialog = true }) {
                                Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Note")
                            }
                            FilledTonalButton(onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) }) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import PDF")
                            }
                            Button(
                                enabled = !isSyncing,
                                onClick = { triggerDriveAction("sync_all") },
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.Black,
                                    )
                                } else {
                                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isSyncing) "Syncing..." else "Sync All to Drive")
                            }
                            OutlinedButton(
                                enabled = !isSyncing,
                                onClick = { triggerDriveAction("restore_all") },
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }

                        // Breadcrumb trail
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = "All Notes",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (currentFolderId == null) scheme.primary else Color(0xFFCBD5E1),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentFolderId = null }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            breadcrumbs.forEach { crumb ->
                                Text(">", color = Color(0xFF64748B))
                                Text(
                                    text = crumb.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (crumb.id == currentFolderId) scheme.primary else Color(0xFFCBD5E1),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { currentFolderId = crumb.id }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (childFolders.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "Folders (${childFolders.size}) — mirrored inside Drive/Student Notes/Exports",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    items(childFolders, key = { "folder_${it.id}" }) { folder ->
                        val subCount = libraryManifest.folders.count { it.parentFolderId == folder.id } +
                            libraryManifest.notebooks.count { it.folderId == folder.id }
                        FolderGridCard(
                            folder = folder,
                            itemCount = subCount,
                            onClick = { currentFolderId = folder.id },
                            onColorClick = { coloringFolder = folder },
                            onRenameClick = { renamingFolder = folder },
                            onDeleteClick = {
                                scope.launch {
                                    // Move children up to parent folder so nothing is accidentally lost
                                    val nextFolders = libraryManifest.folders
                                        .filterNot { it.id == folder.id }
                                        .map { if (it.parentFolderId == folder.id) it.copy(parentFolderId = folder.parentFolderId) else it }
                                    val nextNotebooks = libraryManifest.notebooks.map {
                                        if (it.folderId == folder.id) it.copy(folderId = folder.parentFolderId) else it
                                    }
                                    val next = libraryManifest.copy(folders = nextFolders, notebooks = nextNotebooks)
                                    libraryStore.saveLibrary(next)
                                    onLibraryChanged(next)
                                    snackbarHostState.showSnackbar("Deleted folder '${folder.name}' (items moved up)")
                                }
                            },
                        )
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Notebooks & PDFs (${childNotebooks.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.padding(top = if (childFolders.isNotEmpty()) 8.dp else 0.dp),
                    )
                }

                if (childNotebooks.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = scheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "This folder is empty. Tap 'New Note' or 'Import PDF' above — everything you write here syncs straight into Drive/Student Notes/Exports/${breadcrumbs.joinToString("/") { it.name }}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(childNotebooks, key = { "nb_${it.id}" }) { nb ->
                        NotebookGridCard(
                            entry = nb,
                            onOpen = { onOpenNotebook(nb) },
                            onSyncNow = { triggerDriveAction("sync_one:${nb.id}") },
                            onRename = { renamingNotebook = nb },
                            onMove = { movingNotebook = nb },
                            onDelete = {
                                if (nb.id == NotebookStore.DEFAULT_NOTEBOOK_ID && libraryManifest.notebooks.size <= 1) {
                                    scope.launch { snackbarHostState.showSnackbar("Keep at least one notebook in your library") }
                                } else {
                                    scope.launch {
                                        libraryStore.deleteNotebookFiles(nb.id)
                                        val next = libraryManifest.copy(
                                            notebooks = libraryManifest.notebooks.filterNot { it.id == nb.id },
                                        )
                                        libraryStore.saveLibrary(next)
                                        onLibraryChanged(next)
                                        snackbarHostState.showSnackbar("Deleted '${nb.title}'")
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        // --- Dialog: Create Folder ---
        if (showNewFolderDialog) {
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNewFolderDialog = false },
                title = { Text("Create Folder") },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Folder name (e.g., Electrical Machines)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            scope.launch {
                                val folder = LibraryFolder(
                                    name = name.trim(),
                                    parentFolderId = currentFolderId,
                                )
                                val next = libraryManifest.copy(folders = libraryManifest.folders + folder)
                                libraryStore.saveLibrary(next)
                                onLibraryChanged(next)
                                showNewFolderDialog = false
                            }
                        },
                    ) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } },
            )
        }

        // --- Dialog: Create Notebook with Default Page Template Picker ---
        if (showNewNotebookDialog) {
            var title by remember { mutableStateOf("") }
            var chosenTemplateId by remember { mutableStateOf(PageTemplateCatalog.DEFAULT_RULED_ID) }
            Dialog(onDismissRequest = { showNewNotebookDialog = false }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .widthIn(max = 580.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Create New Notebook",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Notebook title (e.g., Unit 1 Transformers)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Choose Default Page Template (used every time you tap '+'):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TemplatePickerGrid(
                            selectedTemplateId = chosenTemplateId,
                            onSelectTemplate = { chosenTemplateId = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        )
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(onClick = { showNewNotebookDialog = false }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        val finalTitle = title.trim().ifBlank {
                                            "Note ${libraryManifest.notebooks.size + 1}"
                                        }
                                        val entry = LibraryNotebookEntry(
                                            title = finalTitle,
                                            folderId = currentFolderId,
                                            isPdfNotebook = false,
                                        )
                                        val nbStore = NotebookStore(context, entry.id)
                                        val firstPage = PageTemplateCatalog.createPageForTemplate(chosenTemplateId)
                                        nbStore.saveManifest(
                                            NotebookManifest(
                                                title = entry.title,
                                                pages = listOf(firstPage),
                                                defaultTemplateId = chosenTemplateId,
                                            ),
                                        )
                                        val next = libraryManifest.copy(notebooks = libraryManifest.notebooks + entry)
                                        libraryStore.saveLibrary(next)
                                        onLibraryChanged(next)
                                        showNewNotebookDialog = false
                                        onOpenNotebook(entry)
                                    }
                                },
                            ) { Text("Create & Open") }
                        }
                    }
                }
            }
        }

        // --- Dialog: Color Folder (Uses exact SharedGridSpectrumColorPicker!) ---
        coloringFolder?.let { target ->
            var pickedColor by remember(target.id) { mutableStateOf(target.colorArgb) }
            Dialog(onDismissRequest = { coloringFolder = null }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 440.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.Folder,
                                contentDescription = null,
                                tint = Color(pickedColor),
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = "Color Folder: ${target.name}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        SharedGridSpectrumColorPicker(
                            selectedColorArgb = pickedColor,
                            onColorSelected = { pickedColor = it },
                        )

                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(onClick = { coloringFolder = null }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        val next = libraryManifest.copy(
                                            folders = libraryManifest.folders.map {
                                                if (it.id == target.id) it.copy(colorArgb = pickedColor) else it
                                            },
                                        )
                                        libraryStore.saveLibrary(next)
                                        onLibraryChanged(next)
                                        coloringFolder = null
                                    }
                                },
                            ) { Text("Apply Color") }
                        }
                    }
                }
            }
        }

        // --- Dialog: Rename Folder ---
        renamingFolder?.let { target ->
            var newName by remember(target.id) { mutableStateOf(target.name) }
            AlertDialog(
                onDismissRequest = { renamingFolder = null },
                title = { Text("Rename Folder") },
                text = {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            scope.launch {
                                val next = libraryManifest.copy(
                                    folders = libraryManifest.folders.map {
                                        if (it.id == target.id) it.copy(name = newName.trim()) else it
                                    },
                                )
                                libraryStore.saveLibrary(next)
                                onLibraryChanged(next)
                                renamingFolder = null
                            }
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { renamingFolder = null }) { Text("Cancel") } },
            )
        }

        // --- Dialog: Rename Notebook ---
        renamingNotebook?.let { target ->
            var newTitle by remember(target.id) { mutableStateOf(target.title) }
            AlertDialog(
                onDismissRequest = { renamingNotebook = null },
                title = { Text("Rename Notebook") },
                text = {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Button(
                        enabled = newTitle.isNotBlank(),
                        onClick = {
                            scope.launch {
                                val trimmed = newTitle.trim()
                                val nbStore = NotebookStore(context, target.id)
                                val m = nbStore.loadManifest()
                                nbStore.saveManifest(m.copy(title = trimmed))
                                val next = libraryManifest.copy(
                                    notebooks = libraryManifest.notebooks.map {
                                        if (it.id == target.id) it.copy(title = trimmed, updatedAtMs = System.currentTimeMillis()) else it
                                    },
                                )
                                libraryStore.saveLibrary(next)
                                onLibraryChanged(next)
                                renamingNotebook = null
                            }
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { renamingNotebook = null }) { Text("Cancel") } },
            )
        }

        // --- Dialog: Move Notebook to Folder ---
        movingNotebook?.let { target ->
            AlertDialog(
                onDismissRequest = { movingNotebook = null },
                title = { Text("Move '${target.title}' to Folder") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val next = libraryManifest.copy(
                                            notebooks = libraryManifest.notebooks.map {
                                                if (it.id == target.id) it.copy(folderId = null, updatedAtMs = System.currentTimeMillis()) else it
                                            },
                                        )
                                        libraryStore.saveLibrary(next)
                                        onLibraryChanged(next)
                                        movingNotebook = null
                                    }
                                },
                        ) {
                            Text("All Notes (Root)", modifier = Modifier.padding(12.dp))
                        }
                        libraryManifest.folders.forEach { folder ->
                            val path = libraryStore.folderPathSegments(libraryManifest, folder.id).joinToString(" / ")
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val next = libraryManifest.copy(
                                                notebooks = libraryManifest.notebooks.map {
                                                    if (it.id == target.id) it.copy(folderId = folder.id, updatedAtMs = System.currentTimeMillis()) else it
                                                },
                                            )
                                            libraryStore.saveLibrary(next)
                                            onLibraryChanged(next)
                                            movingNotebook = null
                                        }
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = Color(folder.colorArgb), modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(path)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { movingNotebook = null }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun FolderGridCard(
    folder: LibraryFolder,
    itemCount: Int,
    onClick: () -> Unit,
    onColorClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val tint = Color(folder.colorArgb)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = tint.copy(alpha = 0.16f)),
        border = BorderStroke(1.5.dp, tint.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.28f)),
            ) {
                Icon(
                    Icons.Default.Folder,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$itemCount item(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1),
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Folder Options", tint = Color.White)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Color Folder") },
                        leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, tint = tint) },
                        onClick = {
                            menuExpanded = false
                            onColorClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename Folder") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRenameClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Folder") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotebookGridCard(
    entry: LibraryNotebookEntry,
    onOpen: () -> Unit,
    onSyncNow: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isSynced = entry.lastSyncedAtMs >= entry.updatedAtMs && entry.lastSyncedAtMs > 0L

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151C2B)),
        border = BorderStroke(1.dp, if (entry.isPdfNotebook) Color(0xFF00E5FF).copy(alpha = 0.45f) else Color(0xFF2D3A52)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (entry.isPdfNotebook) Color(0xFF00E5FF).copy(alpha = 0.18f)
                            else Color(0xFF39FF14).copy(alpha = 0.16f),
                        ),
                ) {
                    Icon(
                        imageVector = if (entry.isPdfNotebook) Icons.Default.PictureAsPdf else Icons.Default.Description,
                        contentDescription = null,
                        tint = if (entry.isPdfNotebook) Color(0xFF00E5FF) else Color(0xFF39FF14),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (entry.isPdfNotebook) "PDF Notebook" else "Notebook",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Notebook Options", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Sync to Drive Now") },
                            leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSyncNow()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Move to Folder") },
                            leadingIcon = { Icon(Icons.Default.DriveFileMove, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMove()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isSynced) Color(0xFF39FF14) else Color(0xFFFFCA28)),
                )
                Text(
                    text = if (isSynced) "Synced to Exports PDF" else "Pending Drive sync",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSynced) Color(0xFF39FF14) else Color(0xFFFFCA28),
                )
            }
        }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "Imported_PDF"
}
