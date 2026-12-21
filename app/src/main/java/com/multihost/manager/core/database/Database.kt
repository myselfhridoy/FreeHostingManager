package com.multihost.manager.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "hosting_accounts")
data class HostingAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val provider: String,
    val hostname: String,
    val port: Int,
    val username: String,
    val encryptedCredentialReference: String,
    val protocol: String,
    val rootDirectory: String,
    val tag: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "websites",
    foreignKeys = [
        ForeignKey(
            entity = HostingAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["hostingAccountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("hostingAccountId")],
)
data class WebsiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hostingAccountId: Long,
    val domain: String,
    val remoteDirectory: String,
    val label: String,
)

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = HostingAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["hostingAccountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("hostingAccountId")],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hostingAccountId: Long,
    val fileName: String,
    val remotePath: String,
    val localPath: String,
    val transferType: String,
    val status: String,
    val progress: Int,
    val createdAt: Long,
)

/** No foreign key on purpose: the log survives account deletion. */
@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hostingAccountId: Long?,
    val action: String,
    val description: String,
    val timestamp: Long,
    val status: String,
)

@Dao
interface HostingDao {
    @Query("SELECT * FROM hosting_accounts ORDER BY name COLLATE NOCASE")
    fun observeAccounts(): Flow<List<HostingAccountEntity>>

    @Query("SELECT * FROM hosting_accounts WHERE id = :id")
    suspend fun account(id: Long): HostingAccountEntity?

    @Insert
    suspend fun insert(account: HostingAccountEntity): Long

    @Update
    suspend fun update(account: HostingAccountEntity)

    @Query("DELETE FROM hosting_accounts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM websites")
    fun observeWebsiteCount(): Flow<Int>

    @Query("SELECT * FROM websites WHERE hostingAccountId = :accountId ORDER BY id")
    suspend fun websites(accountId: Long): List<WebsiteEntity>

    @Query("DELETE FROM websites WHERE hostingAccountId = :accountId")
    suspend fun deleteWebsites(accountId: Long)

    @Insert
    suspend fun insertWebsites(websites: List<WebsiteEntity>)

    @Query("SELECT * FROM transfers ORDER BY createdAt DESC LIMIT 5")
    fun observeRecentTransfers(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers ORDER BY createdAt DESC, id DESC")
    fun observeTransfers(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun transfer(id: Long): TransferEntity?

    @Insert
    suspend fun insertTransfer(transfer: TransferEntity): Long

    @Query("UPDATE transfers SET status = :status, progress = :progress WHERE id = :id")
    suspend fun setTransfer(id: Long, status: String, progress: Int)

    @Query("UPDATE transfers SET status = 'CANCELLED' WHERE id = :id AND status = 'QUEUED'")
    suspend fun cancelQueuedTransfer(id: Long)

    @Query("UPDATE transfers SET status = 'FAILED' WHERE status IN ('QUEUED', 'RUNNING')")
    suspend fun markInterruptedTransfers()

    @Query("DELETE FROM transfers WHERE status NOT IN ('QUEUED', 'RUNNING')")
    suspend fun clearFinishedTransfers()

    @Query("SELECT * FROM activities ORDER BY timestamp DESC, id DESC LIMIT 500")
    fun observeActivities(): Flow<List<ActivityEntity>>

    @Insert
    suspend fun log(activity: ActivityEntity)
}

@Database(
    entities = [
        HostingAccountEntity::class,
        WebsiteEntity::class,
        TransferEntity::class,
        ActivityEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun hostingDao(): HostingDao
}
