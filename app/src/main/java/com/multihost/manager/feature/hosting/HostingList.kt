@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.hosting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.multihost.manager.core.ui.EmptyState
import com.multihost.manager.data.remote.RemoteAccess
import com.multihost.manager.data.remote.userMessage
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.repository.HostingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HostingListViewModel @Inject constructor(
    private val repository: HostingRepository,
    private val remote: RemoteAccess,
) : ViewModel() {

    /** null means still loading. */
    val accounts = repository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as List<HostingAccount>?)

    /** Text for the snackbar: errors and connection test results. */
    val error = MutableStateFlow<String?>(null)

    fun test(account: HostingAccount) {
        viewModelScope.launch {
            error.value = "Testing ${account.name}…"
            try {
                remote.use(account.id) { it.list(account.rootDirectory) }
                remote.log(account.id, "Connection test", account.name)
                error.value = "${account.name}: connection works"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                remote.log(account.id, "Connection test failed", account.name, success = false)
                error.value = "${account.name}: ${e.userMessage()}"
            }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            try {
                repository.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = "Could not delete the account"
            }
        }
    }
}

@Composable
fun HostingListScreen(
    onEdit: (Long) -> Unit,
    onFiles: (Long) -> Unit,
    viewModel: HostingListViewModel = hiltViewModel(),
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<HostingAccount?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.error.compareAndSet(it, null)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Hosting accounts") }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(0) }) {
                Icon(Icons.Default.Add, contentDescription = "Add account")
            }
        },
    ) { padding ->
        val all = accounts ?: return@Scaffold
        val shown = all.filter {
            "${it.name} ${it.tag} ${it.hostname} ${it.provider.label}".contains(query, ignoreCase = true)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search name, tag or host") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (shown.isEmpty()) {
                item {
                    if (all.isEmpty()) {
                        EmptyState("No hosting accounts", "Tap + to add your first account.")
                    } else {
                        EmptyState("No matches", "Try a different search.")
                    }
                }
            }
            items(shown, key = { it.id }) { account ->
                Card(onClick = { onFiles(account.id) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(account.name, style = MaterialTheme.typography.titleMedium)
                            Text("${account.provider.label} · ${account.protocol.label}")
                            Text("${account.hostname}:${account.port}")
                            if (account.tag.isNotBlank()) {
                                Text(account.tag, color = MaterialTheme.colorScheme.primary)
                            }
                            Row {
                                TextButton(onClick = { onFiles(account.id) }) { Text("Files") }
                                TextButton(onClick = { viewModel.test(account) }) { Text("Test") }
                            }
                        }
                        IconButton(onClick = { onEdit(account.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ${account.name}")
                        }
                        IconButton(onClick = { pendingDelete = account }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete ${account.name}")
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${account.name}?") },
            text = { Text("The saved password and domain list are removed from this phone. Files on the server are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(account.id)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}
