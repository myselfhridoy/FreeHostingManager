@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.multihost.manager.domain.model.Activity
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.model.Transfer
import com.multihost.manager.domain.repository.HostingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardState(
    val accounts: List<HostingAccount> = emptyList(),
    val websites: Int = 0,
    val activities: List<Activity> = emptyList(),
    val transfers: List<Transfer> = emptyList(),
)

@HiltViewModel
class DashboardViewModel @Inject constructor(repository: HostingRepository) : ViewModel() {
    val state = combine(
        repository.accounts,
        repository.websiteCount,
        repository.activities,
        repository.recentTransfers,
    ) { accounts, websites, activities, transfers ->
        DashboardState(accounts, websites, activities.take(5), transfers)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())
}

@Composable
fun DashboardScreen(
    onAddAccount: () -> Unit,
    onOpenHosting: () -> Unit,
    onOpenActivity: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("MultiHost Manager") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat("Hosting accounts", state.accounts.size, Modifier.weight(1f))
                    Stat("Websites", state.websites, Modifier.weight(1f))
                }
            }
            item {
                Section("Connection status") {
                    Text("Connection testing is not available in this version (planned for Phase 2).")
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onAddAccount, modifier = Modifier.weight(1f)) {
                        Text("Add account")
                    }
                    OutlinedButton(onClick = onOpenHosting, modifier = Modifier.weight(1f)) {
                        Text("View accounts")
                    }
                }
            }
            item {
                Section("Providers") {
                    if (state.accounts.isEmpty()) Text("No accounts yet")
                    state.accounts.groupingBy { it.provider }.eachCount().forEach { (provider, count) ->
                        Text("${provider.label}: $count")
                    }
                }
            }
            item {
                Section("Recent activity") {
                    if (state.activities.isEmpty()) Text("Nothing recorded yet")
                    state.activities.forEach { Text("${it.action}: ${it.description}") }
                    OutlinedButton(onClick = onOpenActivity) { Text("Full log") }
                }
            }
            item {
                Section("Recent transfers") {
                    if (state.transfers.isEmpty()) Text("No transfers yet")
                    state.transfers.forEach { Text("${it.fileName}: ${it.status} ${it.progress}%") }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.headlineLarge)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
