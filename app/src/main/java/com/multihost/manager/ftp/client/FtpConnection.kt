package com.multihost.manager.ftp.client

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.KeyStore
import java.util.UUID
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient

enum class FtpSecurity { NONE, EXPLICIT, IMPLICIT }

data class FtpSettings(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val security: FtpSecurity,
) {
    // Keeps the password out of logs and crash reports.
    override fun toString() = "FtpSettings($security $host:$port)"
}

data class RemoteEntry(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long?,
)

/** The message is safe to show: a fixed text plus, at most, the server's reply line. */
class FtpException(message: String) : IOException(message)

object RemotePath {
    fun isValidName(name: String) =
        name.isNotBlank() && name != "." && name != ".." &&
            name.none { it == '/' || it == '\r' || it == '\n' || it == '\u0000' }

    fun child(directory: String, name: String): String {
        require(isValidName(name)) { "Invalid file name" }
        return directory.trimEnd('/') + "/" + name
    }

    fun parent(path: String): String = path.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
}

/**
 * One blocking FTP/FTPS session. Use from one background thread at a time.
 * [onBytes] receives the running byte count and may throw to cancel.
 */
class FtpConnection(private val settings: FtpSettings) : AutoCloseable {

    private val client: FTPClient = when (settings.security) {
        FtpSecurity.NONE -> FTPClient()
        FtpSecurity.EXPLICIT -> secureClient(implicit = false)
        FtpSecurity.IMPLICIT -> secureClient(implicit = true)
    }

    // Commons Net's default only checks certificate dates, so use the system trust store
    // and verify the host name.
    private fun secureClient(implicit: Boolean) = FTPSClient(implicit).apply {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        trustManager = factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        isEndpointCheckingEnabled = true
    }

    fun connect() {
        client.connectTimeout = CONNECT_TIMEOUT_MS
        client.defaultTimeout = TIMEOUT_MS
        client.controlEncoding = "UTF-8"
        client.listHiddenFiles = true
        step("connecting to the server") {
            if (settings.security == FtpSecurity.NONE) {
                // Some free hosts serve FTP over IPv4 only, so try an IPv4 address first.
                val addresses = InetAddress.getAllByName(settings.host)
                val address = addresses.firstOrNull { it is Inet4Address } ?: addresses.first()
                client.connect(address, settings.port)
            } else {
                // TLS certificate checks need the host name, not an address.
                client.connect(settings.host, settings.port)
            }
        }
        check(FTPReply.isPositiveCompletion(client.replyCode), "Server refused the connection")
        client.soTimeout = TIMEOUT_MS
        step("logging in") {
            check(client.login(settings.username, settings.password), "Login failed")
            (client as? FTPSClient)?.let {
                it.execPBSZ(0)
                it.execPROT("P")
                check(FTPReply.isPositiveCompletion(it.replyCode), "Server refused an encrypted data channel")
            }
            client.enterLocalPassiveMode()
            client.setDataTimeout(java.time.Duration.ofMillis(TIMEOUT_MS.toLong()))
            check(client.setFileType(FTP.BINARY_FILE_TYPE), "Binary mode was refused")
            client.sendCommand("OPTS", "UTF8 ON")
        }
    }

    /** Cheap check before reusing a connection that has been idle. */
    fun isAlive(): Boolean = client.isConnected && runCatching {
        client.soTimeout = PING_TIMEOUT_MS
        client.sendNoOp().also { client.soTimeout = TIMEOUT_MS }
    }.getOrDefault(false)

    fun list(directory: String): List<RemoteEntry> {
        step("opening the folder") {
            check(client.changeWorkingDirectory(directory), "Cannot open folder")
        }
        val files = step("reading the file list (data connection)") { client.listFiles() }
        check(FTPReply.isPositiveCompletion(client.replyCode), "Cannot list folder")
        return files.filterNotNull()
            .filter { it.name != "." && it.name != ".." }
            .map { RemoteEntry(it.name, it.isDirectory, it.size, it.timestamp?.timeInMillis) }
            .sortedWith(compareBy<RemoteEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun <T> step(name: String, block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        // Commons Net sometimes wraps the timeout in a plain IOException.
        if (e !is SocketTimeoutException && e.cause !is SocketTimeoutException) throw e
        throw FtpException("The server did not respond while $name. Try another network or a VPN.")
    }

    fun exists(directory: String, name: String) = list(directory).any { it.name == name }

    fun createDirectory(path: String) = check(client.makeDirectory(path), "Cannot create folder")

    fun rename(from: String, to: String) = check(client.rename(from, to), "Rename failed")

    fun delete(path: String, isDirectory: Boolean) {
        if (isDirectory) {
            check(client.removeDirectory(path), "Cannot delete folder (it must be empty)")
        } else {
            check(client.deleteFile(path), "Delete failed")
        }
    }

    /**
     * Uploads to a temporary name first, so a failed upload never damages the existing file.
     * An existing file is replaced only when [overwrite] is true.
     */
    fun upload(
        source: InputStream,
        directory: String,
        name: String,
        overwrite: Boolean,
        onBytes: (Long) -> Unit = {},
    ) {
        val target = RemotePath.child(directory, name)
        val existing = list(directory).find { it.name == name }
        if (existing != null) {
            if (existing.isDirectory) throw FtpException("A folder with this name already exists")
            if (!overwrite) throw FtpException("File already exists on the server")
        }
        val suffix = UUID.randomUUID().toString().take(8)
        val temporary = RemotePath.child(directory, ".mhm-$suffix.part")
        var complete = false
        try {
            val output = client.storeFileStream(temporary) ?: fail("Upload was refused")
            output.use { copy(source, it, onBytes) }
            check(client.completePendingCommand(), "Upload did not finish")
            complete = true
        } finally {
            if (!complete) runCatching { client.deleteFile(temporary) }
        }
        replace(temporary, target, existing != null, RemotePath.child(directory, ".mhm-$suffix.bak"))
    }

    private fun replace(temporary: String, target: String, targetExists: Boolean, backup: String) {
        if (client.rename(temporary, target)) return
        if (!targetExists) {
            client.deleteFile(temporary)
            fail("Could not move the uploaded file into place")
        }
        // Server cannot rename over an existing file: move the old one aside (not atomic).
        if (!client.rename(target, backup)) {
            client.deleteFile(temporary)
            fail("Could not replace the existing file")
        }
        if (!client.rename(temporary, target)) {
            val restored = client.rename(backup, target)
            fail(if (restored) "Replace failed; the old file was kept" else "Replace failed; the old file is at $backup")
        }
        client.deleteFile(backup)
    }

    fun download(path: String, sink: OutputStream, onBytes: (Long) -> Unit = {}) {
        val input = client.retrieveFileStream(path) ?: fail("Download was refused")
        input.use { copy(it, sink, onBytes) }
        check(client.completePendingCommand(), "Download did not finish")
    }

    private fun copy(source: InputStream, sink: OutputStream, onBytes: (Long) -> Unit) {
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            sink.write(buffer, 0, count)
            total += count
            onBytes(total)
        }
        sink.flush()
    }

    /** Drops a broken connection without waiting for the server. */
    fun discard() {
        runCatching { client.disconnect() }
    }

    override fun close() {
        if (client.isConnected) {
            runCatching { client.logout() }
            runCatching { client.disconnect() }
        }
    }

    private fun check(ok: Boolean, message: String) {
        if (!ok) fail(message)
    }

    private fun fail(message: String): Nothing {
        val reply = client.replyString?.trim()?.take(200).orEmpty()
        throw FtpException(if (reply.isEmpty()) message else "$message. Server: $reply")
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 30_000
        const val TIMEOUT_MS = 60_000
        const val PING_TIMEOUT_MS = 10_000
    }
}
