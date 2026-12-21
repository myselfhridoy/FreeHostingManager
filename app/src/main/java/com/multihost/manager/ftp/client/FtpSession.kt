package com.multihost.manager.ftp.client

/** Keeps one logged-in connection for reuse, because logging in again for every action is slow. */
class FtpSession(private val settings: FtpSettings) {

    private var connection: FtpConnection? = null

    @Synchronized
    fun <T> use(block: (FtpConnection) -> T): T {
        val current = connection?.takeIf { it.isAlive() } ?: open()
        return try {
            block(current)
        } catch (e: Throwable) {
            // The reply stream may be out of step after an error, so start clean next time.
            current.discard()
            connection = null
            throw e
        }
    }

    private fun open(): FtpConnection {
        connection?.discard()
        connection = null
        val fresh = FtpConnection(settings)
        try {
            fresh.connect()
        } catch (e: Throwable) {
            fresh.discard()
            throw e
        }
        connection = fresh
        return fresh
    }
}
