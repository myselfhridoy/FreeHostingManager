@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.multihost.manager.core.ui.ThemeMode

@Composable
fun SettingsScreen(themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text("Theme", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
            ThemeMode.entries.forEach { mode ->
                ListItem(
                    headlineContent = { Text(mode.label) },
                    leadingContent = { RadioButton(selected = mode == themeMode, onClick = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = mode == themeMode, onClick = { onThemeChange(mode) }),
                )
            }
            Text("Security", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
            Text(
                "Passwords are encrypted with a key held in Android Keystore. App data is excluded " +
                    "from backup, and screenshots are blocked.",
                Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
