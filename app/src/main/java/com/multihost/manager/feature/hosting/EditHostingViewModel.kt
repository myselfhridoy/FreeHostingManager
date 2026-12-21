package com.multihost.manager.feature.hosting

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.model.Protocol
import com.multihost.manager.domain.model.Provider
import com.multihost.manager.domain.model.Website
import com.multihost.manager.domain.repository.HostingRepository
import com.multihost.manager.domain.usecase.AccountValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class AccountForm(
    val name: String = "",
    val provider: Provider = Provider.INFINITYFREE,
    val protocol: Protocol = Protocol.FTP,
    val hostname: String = "",
    val port: String = Protocol.FTP.defaultPort.toString(),
    val username: String = "",
    val password: String = "",
    val rootDirectory: String = "/",
    val tag: String = "",
    /** One website per line: domain, optionally followed by a space and its folder. */
    val websites: String = "",
)

@HiltViewModel
class EditHostingViewModel @Inject constructor(
    private val repository: HostingRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val accountId: Long = savedState["accountId"] ?: 0L
    val isNew = accountId == 0L

    // Kept in memory only, never in SavedStateHandle, so the password is not written to disk.
    var form by mutableStateOf(AccountForm())
        private set
    var errors by mutableStateOf(emptyMap<AccountValidator.Field, String>())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(!isNew)
        private set
    var saved by mutableStateOf(false)
        private set

    private var original: HostingAccount? = null

    init {
        if (!isNew) load()
    }

    private fun load() {
        viewModelScope.launch {
            try {
                val account = repository.account(accountId) ?: error("missing")
                val websites = repository.websites(accountId)
                original = account
                form = AccountForm(
                    name = account.name,
                    provider = account.provider,
                    protocol = account.protocol,
                    hostname = account.hostname,
                    port = account.port.toString(),
                    username = account.username,
                    rootDirectory = account.rootDirectory,
                    tag = account.tag,
                    websites = websites.joinToString("\n") { "${it.domain} ${it.remoteDirectory}" },
                )
                busy = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Could not load this account"
            }
        }
    }

    fun update(change: AccountForm) {
        form = change
    }

    fun selectProtocol(protocol: Protocol) {
        form = form.copy(protocol = protocol, port = protocol.defaultPort.toString())
    }

    fun passwordRequired(): Boolean {
        val old = original ?: return true
        return old.hostname != form.hostname.trim() ||
            old.port != form.port.toIntOrNull() ||
            old.username != form.username.trim() ||
            old.protocol != form.protocol
    }

    fun save() {
        if (busy) return
        val input = form
        errors = AccountValidator.validate(
            input.name,
            input.hostname,
            input.port,
            input.username,
            input.password,
            input.rootDirectory,
            passwordRequired(),
        )
        if (errors.isNotEmpty()) return

        val websites = input.websites.lines().filter { it.isNotBlank() }.map { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            Website(
                domain = parts[0],
                remoteDirectory = AccountValidator.normalizeDirectory(parts.getOrElse(1) { input.rootDirectory }),
            )
        }
        val invalid = websites.firstOrNull { !AccountValidator.isValidHost(it.domain) }
        if (invalid != null) {
            message = "Invalid domain: ${invalid.domain}"
            return
        }

        busy = true
        message = null
        viewModelScope.launch {
            try {
                repository.save(
                    HostingAccount(
                        id = accountId,
                        name = input.name.trim(),
                        provider = input.provider,
                        hostname = input.hostname.trim(),
                        port = input.port.toInt(),
                        username = input.username.trim(),
                        protocol = input.protocol,
                        rootDirectory = AccountValidator.normalizeDirectory(input.rootDirectory),
                        tag = input.tag.trim(),
                    ),
                    input.password.ifEmpty { null },
                    websites,
                )
                form = form.copy(password = "")
                saved = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Exception text is deliberately not shown or logged.
                message = "Could not save the account"
                busy = false
            }
        }
    }
}
