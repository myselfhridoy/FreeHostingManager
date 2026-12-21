package com.multihost.manager.data.remote

import com.multihost.manager.core.database.ActivityEntity
import com.multihost.manager.core.database.AppDatabase
import com.multihost.manager.core.security.CredentialStore
import com.multihost.manager.domain.model.Protocol
import com.multihost.manager.ftp.client.FtpConnection
import com.multihost.manager.ftp.client.FtpException
import com.multihost.manager.ftp.client.FtpSecurity
import com.multihost.manager.ftp.client.FtpSession
import com.multihost.manager.ftp.client.FtpSettings
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Connects to a saved account and writes remote operations to the activity log. */
@Singleton
class RemoteAccess @Inject constructor(
    database: AppDatabase,
    private val credentials: CredentialStore,
) {
    private val dao = database.hostingDao()

    // Browsing and transfers use separate sessions, so a long upload does not block the folder view.
    private val sessions = ConcurrentHashMap<Pair<Long, Boolean>, Pair<Long, FtpSession>>()

    suspend fun <T> use(
        accountId: Long,
        forTransfer: Boolean = false,
        block: (FtpConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
        val account = dao.account(accountId) ?: throw FtpException("Account not found")
        val security = when (Protocol.valueOf(account.protocol)) {
            Protocol.FTP -> FtpSecurity.NONE
            Protocol.FTPS_EXPLICIT -> FtpSecurity.EXPLICIT
            Protocol.FTPS_IMPLICIT -> FtpSecurity.IMPLICIT
            Protocol.SFTP, Protocol.CPANEL ->
                throw FtpException("SFTP and cPanel are not supported yet. Use FTP or FTPS.")
        }
        val settings = FtpSettings(
            account.hostname,
            account.port,
            account.username,
            credentials.read(account.encryptedCredentialReference),
            security,
        )
        // An edited account (new updatedAt) gets a new session.
        val entry = sessions.compute(accountId to forTransfer) { _, old ->
            if (old != null && old.first == account.updatedAt) old
            else account.updatedAt to FtpSession(settings)
        }!!
        entry.second.use(block)
    }

    suspend fun log(accountId: Long, action: String, description: String, success: Boolean = true) {
        dao.log(
            ActivityEntity(
                hostingAccountId = accountId,
                action = action,
                description = description,
                timestamp = System.currentTimeMillis(),
                status = if (success) "SUCCESS" else "FAILED",
            ),
        )
    }
}

fun Throwable.userMessage(): String = when (this) {
    is FtpException -> message ?: "Server error"
    is SSLException -> "Secure connection failed (certificate or TLS problem)"
    is UnknownHostException -> "Host not found. Check the hostname and your internet."
    is SocketTimeoutException -> "The server did not respond in time"
    else -> "Network or file error"
}
