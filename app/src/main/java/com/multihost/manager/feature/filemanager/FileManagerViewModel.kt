package com.multihost.manager.feature.filemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.multihost.manager.data.remote.RemoteAccess
import com.multihost.manager.data.remote.TransferManager
import com.multihost.manager.data.remote.TransferType
import com.multihost.manager.data.remote.userMessage
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.model.Protocol
import com.multihost.manager.domain.repository.HostingRepository
import com.multihost.manager.ftp.client.FtpConnection
import com.multihost.manager.ftp.client.RemoteEntry
import com.multihost.manager.ftp.client.RemotePath
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PickedFile(val uri: Uri, val name: String)

@HiltViewModel
class FileManagerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: HostingRepository,
    private val remote: RemoteAccess,
    private val transfers: TransferManager,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val accountId: Long = savedState["accountId"] ?: 0L

    var account by mutableStateOf<HostingAccount?>(null)
        private set
    var path by mutableStateOf("/")
        private set
    var entries by mutableStateOf(emptyList<RemoteEntry>())
        private set
    var selected by mutableStateOf(emptySet<String>())
        private set
    var busy by mutableStateOf(true)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    /** Picked files waiting for the user to decide about names that already exist. */
    var pendingUpload by mutableStateOf<List<PickedFile>?>(null)
        private set

    val isPlainFtp get() = account?.protocol == Protocol.FTP

    init {
        viewModelScope.launch {
            val loaded = repository.account(accountId)
            if (loaded == null) {
                busy = false
                message = "Account not found"
            } else {
                account = loaded
                load(loaded.rootDirectory, logConnection = true)
            }
        }
        viewModelScope.launch {
            transfers.completed.drop(1).collect { if (!busy) load(path) }
        }
    }

    fun open(directory: String) {
        if (busy) return
        selected = emptySet()
        viewModelScope.launch { load(directory) }
    }

    fun refresh() = open(path)

    private suspend fun load(directory: String, logConnection: Boolean = false) {
        busy = true
        try {
            val result = remote.use(accountId) { it.list(directory) }
            path = directory
            entries = result
            selected = selected.intersect(result.map { it.name }.toSet())
            if (logConnection) remote.log(accountId, "Connected", account?.name.orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.userMessage()
            if (logConnection) {
                remote.log(accountId, "Connection failed", account?.name.orEmpty(), success = false)
            }
        } finally {
            busy = false
        }
    }

    private fun change(action: String, description: String, operation: (FtpConnection) -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                remote.use(accountId, block = operation)
                remote.log(accountId, action, description)
                selected = emptySet()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.userMessage()
                remote.log(accountId, "$action failed", description, success = false)
            }
            val error = message
            load(path)
            if (error != null) message = error
        }
    }

    fun createFolder(name: String) {
        val folder = name.trim()
        if (!RemotePath.isValidName(folder)) {
            message = "Invalid folder name"
            return
        }
        val target = RemotePath.child(path, folder)
        change("Folder created", target) { it.createDirectory(target) }
    }

    fun rename(entry: RemoteEntry, newName: String) {
        val name = newName.trim()
        if (!RemotePath.isValidName(name) || entries.any { it.name == name }) {
            message = "Choose a valid name that is not already used"
            return
        }
        val from = RemotePath.child(path, entry.name)
        val to = RemotePath.child(path, name)
        change("Renamed", "$from to $name") { it.rename(from, to) }
    }

    fun deleteSelected() {
        val targets = entries.filter { it.name in selected }
        val directory = path
        change("Deleted", targets.joinToString { it.name }) { connection ->
            targets.forEach { connection.delete(RemotePath.child(directory, it.name), it.isDirectory) }
        }
    }

    fun toggle(name: String) {
        selected = if (name in selected) selected - name else selected + name
    }

    fun clearSelection() {
        selected = emptySet()
    }

    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    keepAccess(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    displayName(uri)?.takeIf(RemotePath::isValidName)?.let { PickedFile(uri, it) }
                }
            }
            if (files.size < uris.size) message = "Some files could not be read and were skipped"
            val existing = entries.map { it.name }.toSet()
            if (files.any { it.name in existing }) pendingUpload = files else upload(files, false)
        }
    }

    fun confirmUpload(replace: Boolean) {
        val files = pendingUpload ?: return
        pendingUpload = null
        val existing = entries.map { it.name }.toSet()
        upload(if (replace) files else files.filter { it.name !in existing }, replace)
    }

    fun dismissUpload() {
        pendingUpload = null
    }

    private fun upload(files: List<PickedFile>, replace: Boolean) {
        val existing = entries.map { it.name }.toSet()
        files.forEach {
            val type = if (replace && it.name in existing) {
                TransferType.UPLOAD_OVERWRITE
            } else {
                TransferType.UPLOAD
            }
            transfers.enqueue(accountId, it.name, path, it.uri, type)
        }
        if (files.isNotEmpty()) message = "${files.size} upload(s) queued. See the Transfers tab."
    }

    /** Downloads the selected files (not folders) into a folder the user picked. */
    fun downloadTo(tree: Uri) {
        val files = entries.filter { it.name in selected && !it.isDirectory }
        val directory = path
        selected = emptySet()
        viewModelScope.launch {
            val queued = withContext(Dispatchers.IO) {
                keepAccess(
                    tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                val parent = DocumentsContract.buildDocumentUriUsingTree(
                    tree,
                    DocumentsContract.getTreeDocumentId(tree),
                )
                files.count { entry ->
                    // The provider adds a number instead of overwriting an existing local file.
                    val target = runCatching {
                        DocumentsContract.createDocument(
                            context.contentResolver,
                            parent,
                            "application/octet-stream",
                            entry.name,
                        )
                    }.getOrNull()
                    if (target != null) {
                        transfers.enqueue(accountId, entry.name, directory, target, TransferType.DOWNLOAD)
                    }
                    target != null
                }
            }
            message = "$queued of ${files.size} download(s) queued. See the Transfers tab."
        }
    }

    private fun keepAccess(uri: Uri, flags: Int) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
}
