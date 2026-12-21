@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.multihost.manager.core.database.TransferEntity
import com.multihost.manager.core.ui.EmptyState
import com.multihost.manager.data.remote.TransferManager
import com.multihost.manager.data.remote.TransferStatus
import com.multihost.manager.data.remote.TransferType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class TransfersViewModel @Inject constructor(val manager: TransferManager) : ViewModel() {
    val transfers = manager.transfers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<TransferEntity>())
}

@Composable
fun TransfersScreen(viewModel: TransfersViewModel = hiltViewModel()) {
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val progress by viewModel.manager.progress.collectAsStateWithLifecycle()
    val errors by viewModel.manager.errors.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transfers") },
                actions = {
                    TextButton(onClick = viewModel.manager::clearFinished) { Text("Clear finished") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (transfers.isEmpty()) {
                item { EmptyState("No transfers", "Uploads and downloads appear here.") }
            }
            items(transfers, key = { it.id }) { transfer ->
                val active = transfer.status == TransferStatus.QUEUED ||
                    transfer.status == TransferStatus.RUNNING
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(transfer.fileName, style = MaterialTheme.typography.titleMedium)
                        val direction =
                            if (transfer.transferType == TransferType.DOWNLOAD) "Download" else "Upload"
                        val percent = progress[transfer.id] ?: transfer.progress
                        Text("$direction · ${transfer.status} · $percent%")
                        if (transfer.status == TransferStatus.RUNNING) {
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        errors[transfer.id]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (active) {
                            TextButton(onClick = { viewModel.manager.cancel(transfer.id) }) {
                                Text("Cancel")
                            }
                        } else if (transfer.status != TransferStatus.DONE) {
                            TextButton(onClick = { viewModel.manager.retry(transfer.id) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}
