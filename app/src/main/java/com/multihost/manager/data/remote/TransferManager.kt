package com.multihost.manager.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.multihost.manager.core.database.AppDatabase
import com.multihost.manager.core.database.TransferEntity
import com.multihost.manager.ftp.client.RemotePath
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object TransferType {
    const val UPLOAD = "UPLOAD"
    const val UPLOAD_OVERWRITE = "UPLOAD_OVERWRITE"
    const val DOWNLOAD = "DOWNLOAD"
}

object TransferStatus {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

private class Cancelled : RuntimeException()

/**
 * Runs transfers one at a time while the app process is alive. If Android kills the process,
 * unfinished transfers show as failed and can be retried. No resume: a retry starts over.
 */
@Singleton
class TransferManager @Inject constructor(
    @ApplicationContext private val context: Context,
    database: AppDatabase,
    private val remote: RemoteAccess,
) {
    private val dao = database.hostingDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Long>(Channel.UNLIMITED)
    private val cancelled = ConcurrentHashMap.newKeySet<Long>()
    private val ready = scope.async { dao.markInterruptedTransfers() }

    private val _progress = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val progress = _progress.asStateFlow()
    private val _errors = MutableStateFlow<Map<Long, String>>(emptyMap())
    val errors = _errors.asStateFlow()
    private val _completed = MutableStateFlow(0)
    /** Increases after every successful transfer, so open folders can refresh. */
    val completed = _completed.asStateFlow()

    val transfers = dao.observeTransfers()

    init {
        scope.launch {
            ready.await()
            for (id in queue) {
                try {
                    run(id)
                } catch (e: Exception) {
                    _errors.update { it + (id to e.userMessage()) }
                }
            }
        }
    }

    fun enqueue(accountId: Long, fileName: String, directory: String, uri: Uri, type: String) {
        scope.launch {
            ready.await()
            val id = dao.insertTransfer(
                TransferEntity(
                    hostingAccountId = accountId,
                    fileName = fileName,
                    remotePath = directory,
                    localPath = uri.toString(),
                    transferType = type,
                    status = TransferStatus.QUEUED,
                    progress = 0,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            queue.send(id)
        }
    }

    fun cancel(id: Long) {
        cancelled.add(id)
        scope.launch { dao.cancelQueuedTransfer(id) }
    }

    fun retry(id: Long) {
        scope.launch {
            cancelled.remove(id)
            _errors.update { it - id }
            dao.setTransfer(id, TransferStatus.QUEUED, 0)
            queue.send(id)
        }
    }

    fun clearFinished() {
        scope.launch { dao.clearFinishedTransfers() }
    }

    private suspend fun run(id: Long) {
        val row = dao.transfer(id) ?: return
        if (row.status != TransferStatus.QUEUED) return
        dao.setTransfer(id, TransferStatus.RUNNING, 0)
        val uri = Uri.parse(row.localPath)
        val download = row.transferType == TransferType.DOWNLOAD
        val label = if (download) "download" else "upload"
        var percent = 0
        fun report(done: Long, total: Long) {
            if (id in cancelled) throw Cancelled()
            val next = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            if (next != percent) {
                percent = next
                _progress.update { it + (id to next) }
            }
        }
        try {
            remote.use(row.hostingAccountId, forTransfer = true) { connection ->
                if (id in cancelled) throw Cancelled()
                if (download) {
                    val path = RemotePath.child(row.remotePath, row.fileName)
                    val total = connection.list(row.remotePath).find { it.name == row.fileName }?.size ?: 0
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Cannot write the local file")
                    output.use { sink -> connection.download(path, sink) { report(it, total) } }
                } else {
                    val total = sizeOf(uri)
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Cannot read the local file")
                    input.use { source ->
                        connection.upload(
                            source,
                            row.remotePath,
                            row.fileName,
                            row.transferType == TransferType.UPLOAD_OVERWRITE,
                        ) { report(it, total) }
                    }
                }
            }
            dao.setTransfer(id, TransferStatus.DONE, 100)
            remote.log(row.hostingAccountId, "File ${label}ed", row.fileName)
            _completed.update { it + 1 }
        } catch (e: Exception) {
            // Do not leave a half-written download that looks like a real file.
            if (download) runCatching { context.contentResolver.openOutputStream(uri, "wt")?.close() }
            if (id in cancelled) {
                dao.setTransfer(id, TransferStatus.CANCELLED, percent)
            } else {
                _errors.update { it + (id to e.userMessage()) }
                dao.setTransfer(id, TransferStatus.FAILED, percent)
                remote.log(row.hostingAccountId, "Failed $label", row.fileName, success = false)
            }
        } finally {
            _progress.update { it - id }
        }
    }

    private fun sizeOf(uri: Uri): Long =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
        } ?: 0L
}
