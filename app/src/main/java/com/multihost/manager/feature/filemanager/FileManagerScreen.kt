@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.multihost.manager.feature.filemanager

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.multihost.manager.core.ui.EmptyState
import com.multihost.manager.ftp.client.RemoteEntry
import com.multihost.manager.ftp.client.RemotePath
import java.text.DateFormat
import java.util.Date

@Composable
fun FileManagerScreen(onBack: () -> Unit, viewModel: FileManagerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { viewModel.onFilesPicked(it) }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let(viewModel::downloadTo) }

    var query by rememberSaveable { mutableStateOf("") }
    var newFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<RemoteEntry?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val path = viewModel.path
    val selected = viewModel.selected

    BackHandler(enabled = selected.isNotEmpty() || path != "/") {
        if (selected.isNotEmpty()) viewModel.clearSelection() else viewModel.open(RemotePath.parent(path))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selected.isEmpty()) viewModel.account?.name ?: "Files" else "${selected.size} selected",
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close files")
                    }
                },
                actions = {
                    if (selected.isEmpty()) {
                        IconButton(onClick = viewModel::refresh, enabled = !viewModel.busy) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                        IconButton(onClick = { newFolder = true }, enabled = !viewModel.busy) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "New folder")
                        }
                        IconButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !viewModel.busy) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Upload files")
                        }
                    } else {
                        val single = viewModel.entries.singleOrNull { selected == setOf(it.name) }
                        if (single != null) {
                            IconButton(onClick = { renaming = single }) {
                                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename")
                            }
                        }
                        if (viewModel.entries.any { it.name in selected && !it.isDirectory }) {
                            IconButton(onClick = { folderPicker.launch(null) }) {
                                Icon(Icons.Default.Download, contentDescription = "Download files")
                            }
                        }
                        IconButton(onClick = { confirmDelete = true }, enabled = !viewModel.busy) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (viewModel.isPlainFtp) {
                Text(
                    "Plain FTP: not encrypted",
                    Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { viewModel.open("/") }) { Text("root") }
                var crumb = ""
                path.split('/').filter { it.isNotEmpty() }.forEach { part ->
                    crumb += "/$part"
                    val target = crumb
                    TextButton(onClick = { viewModel.open(target) }) { Text("/ $part") }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search this folder") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (viewModel.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            viewModel.message?.let {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary)
            }
            val shown = viewModel.entries.filter { it.name.contains(query, ignoreCase = true) }
            LazyColumn(Modifier.weight(1f)) {
                if (shown.isEmpty() && !viewModel.busy) {
                    item { EmptyState("Nothing to show", "Upload a file or create a folder.") }
                }
                items(shown, key = { it.name }) { entry ->
                    val details = listOfNotNull(
                        if (entry.isDirectory) "Folder" else Formatter.formatShortFileSize(context, entry.size),
                        entry.modified?.let {
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                        },
                    ).joinToString(" · ")
                    ListItem(
                        headlineContent = { Text(entry.name) },
                        supportingContent = { Text(details) },
                        leadingContent = {
                            Icon(
                                if (entry.isDirectory) Icons.Default.Folder
                                else Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = null,
                            )
                        },
                        trailingContent = {
                            Checkbox(
                                checked = entry.name in selected,
                                onCheckedChange = { viewModel.toggle(entry.name) },
                            )
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = {
                                if (entry.isDirectory && selected.isEmpty()) {
                                    query = ""
                                    viewModel.open(RemotePath.child(path, entry.name))
                                } else {
                                    viewModel.toggle(entry.name)
                                }
                            },
                            onLongClick = { viewModel.toggle(entry.name) },
                        ),
                    )
                }
            }
        }
    }

    if (newFolder) {
        NameDialog("New folder", "", onDismiss = { newFolder = false }) {
            viewModel.createFolder(it)
            newFolder = false
        }
    }
    renaming?.let { entry ->
        NameDialog("Rename", entry.name, onDismiss = { renaming = null }) {
            viewModel.rename(entry, it)
            renaming = null
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected.size} item(s) from the server?") },
            text = { Text("This cannot be undone:\n" + selected.take(8).joinToString("\n")) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSelected()
                    confirmDelete = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (viewModel.pendingUpload != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissUpload,
            title = { Text("Some files already exist") },
            text = { Text("Replace the files on the server, or upload only the new ones?") },
            confirmButton = { TextButton(onClick = { viewModel.confirmUpload(true) }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { viewModel.confirmUpload(false) }) { Text("Only new") } },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
