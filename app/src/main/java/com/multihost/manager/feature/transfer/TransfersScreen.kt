@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.transfer

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.multihost.manager.core.ui.EmptyState

@Composable
fun TransfersScreen() {
    Scaffold(topBar = { TopAppBar(title = { Text("Transfers") }) }) { padding ->
        EmptyState(
            "Transfers are not available yet",
            "Uploads and downloads are planned for Phase 3.",
            Modifier.padding(padding),
        )
    }
}
