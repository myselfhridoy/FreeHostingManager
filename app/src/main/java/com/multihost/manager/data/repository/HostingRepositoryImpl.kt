package com.multihost.manager.data.repository

import androidx.room.withTransaction
import com.multihost.manager.core.database.ActivityEntity
import com.multihost.manager.core.database.AppDatabase
import com.multihost.manager.core.database.HostingAccountEntity
import com.multihost.manager.core.database.WebsiteEntity
import com.multihost.manager.core.security.CredentialStore
import com.multihost.manager.domain.model.Activity
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.model.Protocol
import com.multihost.manager.domain.model.Provider
import com.multihost.manager.domain.model.Transfer
import com.multihost.manager.domain.model.Website
import com.multihost.manager.domain.repository.HostingRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class HostingRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val credentials: CredentialStore,
) : HostingRepository {

    private val dao = database.hostingDao()

    override val accounts: Flow<List<HostingAccount>> =
        dao.observeAccounts().map { list -> list.map { it.toModel() } }

    override val websiteCount: Flow<Int> = dao.observeWebsiteCount()

    override val activities: Flow<List<Activity>> = dao.observeActivities().map { list ->
        list.map { Activity(it.id, it.action, it.description, it.timestamp, it.status == SUCCESS) }
    }

    override val recentTransfers: Flow<List<Transfer>> = dao.observeRecentTransfers().map { list ->
        list.map { Transfer(it.id, it.fileName, it.status, it.progress) }
    }

    override suspend fun account(id: Long): HostingAccount? = dao.account(id)?.toModel()

    override suspend fun websites(accountId: Long): List<Website> =
        dao.websites(accountId).map { Website(it.domain, it.remoteDirectory, it.label) }

    /** [password] null keeps the stored one (edits only). */
    override suspend fun save(account: HostingAccount, password: String?, websites: List<Website>) {
        // NonCancellable: leaving the screen must not leave a secret without its row.
        withContext(Dispatchers.IO + NonCancellable) {
            val existing = if (account.id == 0L) null else dao.account(account.id)
            check(account.id == 0L || existing != null) { "Account no longer exists" }

            val newReference = password?.let { credentials.save(it) }
            val reference = newReference
                ?: requireNotNull(existing?.encryptedCredentialReference) { "Password required" }
            try {
                database.withTransaction {
                    val now = System.currentTimeMillis()
                    val entity = account.toEntity(reference, existing?.createdAt ?: now, now)
                    val id = if (existing == null) {
                        dao.insert(entity)
                    } else {
                        dao.update(entity)
                        entity.id
                    }
                    dao.deleteWebsites(id)
                    dao.insertWebsites(
                        websites.map {
                            WebsiteEntity(
                                hostingAccountId = id,
                                domain = it.domain,
                                remoteDirectory = it.remoteDirectory,
                                label = it.label,
                            )
                        },
                    )
                    val action = if (existing == null) "Account added" else "Account modified"
                    dao.log(activity(id, action, account.name, now))
                }
            } catch (e: Exception) {
                newReference?.let { credentials.delete(it) }
                throw e
            }
            if (newReference != null) {
                existing?.let { credentials.delete(it.encryptedCredentialReference) }
            }
        }
    }

    override suspend fun delete(id: Long) {
        withContext(Dispatchers.IO + NonCancellable) {
            val existing = dao.account(id) ?: return@withContext
            database.withTransaction {
                dao.delete(id)
                dao.log(activity(id, "Account deleted", existing.name, System.currentTimeMillis()))
            }
            credentials.delete(existing.encryptedCredentialReference)
        }
    }

    private fun activity(accountId: Long, action: String, name: String, time: Long) =
        ActivityEntity(
            hostingAccountId = accountId,
            action = action,
            description = name,
            timestamp = time,
            status = SUCCESS,
        )

    private fun HostingAccountEntity.toModel() = HostingAccount(
        id = id,
        name = name,
        provider = Provider.entries.find { it.name == provider } ?: Provider.OTHER,
        hostname = hostname,
        port = port,
        username = username,
        protocol = Protocol.valueOf(protocol),
        rootDirectory = rootDirectory,
        tag = tag,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun HostingAccount.toEntity(reference: String, created: Long, updated: Long) =
        HostingAccountEntity(
            id = id,
            name = name,
            provider = provider.name,
            hostname = hostname,
            port = port,
            username = username,
            encryptedCredentialReference = reference,
            protocol = protocol.name,
            rootDirectory = rootDirectory,
            tag = tag,
            createdAt = created,
            updatedAt = updated,
        )

    private companion object {
        const val SUCCESS = "SUCCESS"
    }
}
