@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.multihost.manager.core.ui.EmptyState
import com.multihost.manager.domain.model.Activity
import com.multihost.manager.domain.repository.HostingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ActivityViewModel @Inject constructor(repository: HostingRepository) : ViewModel() {
    val activities = repository.activities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<Activity>())
}

@Composable
fun ActivityScreen(viewModel: ActivityViewModel = hiltViewModel()) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var failedOnly by rememberSaveable { mutableStateOf(false) }
    val shown = activities.filter {
        (!failedOnly || !it.success) &&
            "${it.action} ${it.description}".contains(query, ignoreCase = true)
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Activity") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search log") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!failedOnly, { failedOnly = false }, { Text("All") })
                    FilterChip(failedOnly, { failedOnly = true }, { Text("Failed") })
                }
            }
            if (shown.isEmpty()) {
                item { EmptyState("No entries", "Matching activity appears here.") }
            }
            items(shown, key = { it.id }) {
                ListItem(
                    headlineContent = { Text(it.action) },
                    supportingContent = { Text(it.description) },
                    overlineContent = {
                        Text(
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                .format(Date(it.timestamp)),
                        )
                    },
                )
            }
        }
    }
}
