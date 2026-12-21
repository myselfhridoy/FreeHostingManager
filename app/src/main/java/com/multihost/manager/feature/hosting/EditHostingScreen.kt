@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multihost.manager.feature.hosting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.multihost.manager.domain.model.Protocol
import com.multihost.manager.domain.model.Provider
import com.multihost.manager.domain.usecase.AccountValidator.Field

@Composable
fun EditHostingScreen(onDone: () -> Unit, viewModel: EditHostingViewModel = hiltViewModel()) {
    val form = viewModel.form
    val errors = viewModel.errors

    LaunchedEffect(viewModel.saved) { if (viewModel.saved) onDone() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isNew) "Add account" else "Edit account") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Input("Name", form.name, errors[Field.NAME]) { viewModel.update(form.copy(name = it)) }
            Choice("Provider", form.provider.label, Provider.entries, { it.label }) {
                viewModel.update(form.copy(provider = it))
            }
            Choice("Protocol", form.protocol.label, Protocol.entries, { it.label }) {
                viewModel.selectProtocol(it)
            }
            if (form.protocol == Protocol.FTP) {
                Text(
                    "Warning: plain FTP sends your password and files without encryption. " +
                        "Use FTPS or SFTP if your host supports it.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Input("Hostname", form.hostname, errors[Field.HOSTNAME], KeyboardType.Uri) {
                viewModel.update(form.copy(hostname = it))
            }
            Input("Port", form.port, errors[Field.PORT], KeyboardType.Number) {
                viewModel.update(form.copy(port = it))
            }
            Input("Username", form.username, errors[Field.USERNAME], KeyboardType.Email) {
                viewModel.update(form.copy(username = it))
            }
            Input(
                label = if (viewModel.passwordRequired()) "Password" else "New password (blank keeps current)",
                value = form.password,
                error = errors[Field.PASSWORD],
                keyboard = KeyboardType.Password,
            ) { viewModel.update(form.copy(password = it)) }
            Input("Root directory", form.rootDirectory, errors[Field.ROOT], KeyboardType.Uri) {
                viewModel.update(form.copy(rootDirectory = it))
            }
            Input("Folder / tag (optional)", form.tag, null) { viewModel.update(form.copy(tag = it)) }
            OutlinedTextField(
                value = form.websites,
                onValueChange = { viewModel.update(form.copy(websites = it)) },
                label = { Text("Websites (optional)") },
                supportingText = { Text("One per line: domain folder, e.g. mysite.com /htdocs") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            viewModel.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = viewModel::save, enabled = !viewModel.busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (viewModel.busy) "Please wait…" else "Save")
            }
        }
    }
}

@Composable
private fun Input(
    label: String,
    value: String,
    error: String?,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
        visualTransformation = if (keyboard == KeyboardType.Password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun <T> Choice(
    label: String,
    selected: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selected")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        open = false
                    },
                )
            }
        }
    }
}
